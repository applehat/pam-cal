package com.pamcal.net

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import java.io.File
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface

/**
 * The calendar's own Wi-Fi. First the open "PamCal" network through root ([NamedWifi]); if that
 * cannot start, Android's local-only hotspot (WifiManager.startLocalOnlyHotspot: on this
 * calendar "AndroidShare_NNNN" with a fresh 12-letter password each time). Either way the
 * address is 192.168.43.1 on wlan0, and [State.Ready] carries the name and password really on
 * the air. The calendar's Wi-Fi is otherwise off: it never joins a network.
 *
 * All calls and callbacks are on the main thread.
 */
class Hotspot(context: Context, private val listener: (State) -> Unit) {

    sealed class State {
        object Off : State()
        /** Android wants the location permission before it starts a hotspot. */
        object NeedPermission : State()
        /** Location is switched off in Settings, and Android 8.1 refuses a hotspot without it. */
        object LocationOff : State()
        object Starting : State()
        data class Failed(val why: String) : State()
        /**
         * Up. [phoneJoined] turns true once a phone is on it (and stays true). [named] is the open
         * PamCal network, with pam.cal and the sign-in page; otherwise the local-only hotspot.
         */
        data class Ready(val ssid: String, val password: String, val address: String, val phoneJoined: Boolean, val named: Boolean = false) : State()
    }

    private val app = context.applicationContext
    private val wifi = app.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val main = Handler(Looper.getMainLooper())
    private var reservation: WifiManager.LocalOnlyHotspotReservation? = null
    private var device: String? = null
    private var generation = 0
    /** The open PamCal network is up (or going down) for this screen. */
    private var named = false

    var state: State = State.Off
        private set(value) {
            if (field == value) return
            field = value
            listener(value)
        }

    fun hasPermission(): Boolean =
        app.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            app.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun locationOn(): Boolean =
        @Suppress("DEPRECATION")
        Settings.Secure.getInt(app.contentResolver, Settings.Secure.LOCATION_MODE, Settings.Secure.LOCATION_MODE_OFF) !=
            Settings.Secure.LOCATION_MODE_OFF

    /** Starts the open PamCal network, or the local-only hotspot if that fails. */
    fun start() {
        if (state is State.Starting || state is State.Ready) return
        val gen = ++generation
        state = State.Starting
        NamedWifi.queue.execute {
            val ok = try {
                NamedWifi.up(app)
            } catch (e: Exception) {
                Log.w(TAG, "PamCal Wi-Fi failed: $e")
                false
            }
            main.post {
                if (gen != generation) {
                    // Closed while it was starting: take it down again.
                    if (ok) NamedWifi.queue.execute { NamedWifi.down(app) }
                    return@post
                }
                if (ok) {
                    Log.i(TAG, "hotspot up: ${NamedWifi.SSID} (open)")
                    named = true
                    device = NamedWifi.INTERFACE
                    state = State.Ready(NamedWifi.SSID, "", NamedWifi.ADDRESS, phoneJoined = false, named = true)
                    watchForPhone(gen)
                } else {
                    Log.w(TAG, "PamCal Wi-Fi did not start: falling back to Android's hotspot")
                    state = State.Off
                    startLocalOnly()
                }
            }
        }
    }

    private fun startLocalOnly(retry: Boolean = true) {
        if (state is State.Starting || state is State.Ready) return
        if (!hasPermission()) { state = State.NeedPermission; return }
        if (!locationOn()) { state = State.LocationOff; return }
        val gen = ++generation
        state = State.Starting
        // Off first, so closing the hotspot leaves Wi-Fi off rather than joining a network.
        NamedWifi.wifiOff(app)
        try {
            wifi.startLocalOnlyHotspot(object : WifiManager.LocalOnlyHotspotCallback() {
                override fun onStarted(r: WifiManager.LocalOnlyHotspotReservation) {
                    kept.add(r)
                    if (gen != generation) { r.close(); return }
                    reservation = r
                    @Suppress("DEPRECATION")
                    val c = r.wifiConfiguration
                    @Suppress("DEPRECATION")
                    val ssid = c?.SSID?.removeSurrounding("\"").orEmpty()
                    @Suppress("DEPRECATION")
                    val pass = c?.preSharedKey?.removeSurrounding("\"").orEmpty()
                    Log.i(TAG, "hotspot up: $ssid")
                    waitForAddress(gen, ssid, pass, System.currentTimeMillis())
                }

                override fun onStopped() {
                    if (gen != generation) return
                    reservation = null
                    state = State.Failed("The calendar's own Wi-Fi stopped by itself.")
                }

                override fun onFailed(reason: Int) {
                    if (gen != generation) return
                    Log.w(TAG, "hotspot failed: $reason")
                    state = State.Failed(
                        when (reason) {
                            ERROR_INCOMPATIBLE_MODE -> "The calendar's own Wi-Fi is busy with something else."
                            ERROR_NO_CHANNEL -> "PamCal could not find a free Wi-Fi channel."
                            ERROR_TETHERING_DISALLOWED -> "PamCal is not allowed its own Wi-Fi here."
                            else -> "PamCal could not start its Wi-Fi."
                        },
                    )
                }
            }, main)
        } catch (e: SecurityException) {
            Log.w(TAG, "hotspot refused: $e")
            state = if (!locationOn()) State.LocationOff else State.NeedPermission
        } catch (e: IllegalStateException) {
            // "Caller already has an active LocalOnlyHotspot request": an earlier request from this
            // process is still pending. Cancel it and ask once more.
            Log.w(TAG, "hotspot refused: $e")
            if (retry && cancelPending()) {
                state = State.Off
                startLocalOnly(retry = false)
            } else {
                state = State.Failed("The calendar's own Wi-Fi is busy with something else.")
            }
        }
    }

    /** Closes the hotspot. The calendar's Wi-Fi ends off. */
    fun stop() {
        generation++
        main.removeCallbacksAndMessages(null)
        if (named) {
            named = false
            NamedWifi.queue.execute { NamedWifi.down(app) }
            Log.i(TAG, "hotspot closed")
        }
        // Asked but not answered yet: withdraw the request, or the next start is refused.
        if (reservation == null && state is State.Starting) cancelPending()
        reservation?.let {
            try {
                it.close()
            } catch (e: Exception) {
                Log.w(TAG, "close failed: $e")
            }
            Log.i(TAG, "hotspot closed")
        }
        reservation = null
        device = null
        state = State.Off
    }

    /**
     * A phone has joined: it is in the hotspot's ARP table, or the server heard from an address
     * that is not the frame's own ([isAnotherDevice]). Step 2 lights up.
     */
    fun noteClient() {
        val s = state
        if (s is State.Ready && !s.phoneJoined) state = s.copy(phoneJoined = true)
    }

    // The address shows up on the interface a moment after onStarted.
    private fun waitForAddress(gen: Int, ssid: String, pass: String, since: Long) {
        if (gen != generation) return
        val found = apAddress()
        if (found != null || System.currentTimeMillis() - since > 8_000) {
            device = found?.first ?: "wlan0"
            state = State.Ready(ssid, pass, found?.second ?: SPIKE_ADDRESS, phoneJoined = false)
            watchForPhone(gen)
        } else {
            main.postDelayed({ waitForAddress(gen, ssid, pass, since) }, 300)
        }
    }

    /** Every second: has a phone joined? And for the PamCal network, is it still on the air? */
    private fun watchForPhone(gen: Int) {
        if (gen != generation) return
        val s = state
        if (s !is State.Ready) return
        if (s.named && apState() != AP_ENABLED) {
            Log.w(TAG, "the PamCal Wi-Fi went off by itself")
            named = false
            NamedWifi.queue.execute { NamedWifi.down(app) }
            state = State.Failed("The calendar's own Wi-Fi stopped by itself.")
            return
        }
        if (!s.phoneJoined) {
            val joined = try {
                ArpTable.neighbours(File("/proc/net/arp").readText(), device, s.address.substringBeforeLast('.') + ".").any { it != s.address }
            } catch (e: Exception) {
                false
            }
            if (joined) noteClient()
        }
        main.postDelayed({ watchForPhone(gen) }, 1_000)
    }

    /** WifiManager.getWifiApState(), hidden on Android 8.1; AP_ENABLED when it cannot be read. */
    private fun apState(): Int = try {
        WifiManager::class.java.getMethod("getWifiApState").invoke(wifi) as Int
    } catch (e: Exception) {
        AP_ENABLED
    }

    /**
     * WifiManager.cancelLocalOnlyHotspotRequest(), hidden but present on Android 8.1 (API 27 has no
     * hidden-API limits). Withdraws a request that has not been answered. True if it ran.
     */
    private fun cancelPending(): Boolean = try {
        WifiManager::class.java.getMethod("cancelLocalOnlyHotspotRequest").invoke(wifi)
        Log.i(TAG, "pending hotspot request withdrawn")
        true
    } catch (e: Exception) {
        Log.w(TAG, "could not withdraw the pending request: $e")
        false
    }

    companion object {
        private const val TAG = "PamCalHotspot"
        /** WifiManager.WIFI_AP_STATE_ENABLED. */
        private const val AP_ENABLED = 13

        /**
         * Every reservation Android ever handed out, kept for good. A reservation that is only
         * garbage collected runs close() from its finalizer, and on Android 8.1 that stops
         * whichever hotspot this app has up now: the calendar's Wi-Fi vanished at random,
         * 1 to 35 seconds into a later visit, with no callback (found 2026-12-16).
         */
        private val kept = java.util.Collections.synchronizedList(ArrayList<WifiManager.LocalOnlyHotspotReservation>())
        /** The address the hotspot always has on this frame (docs/hardware.md). Used if the interface cannot be read. */
        const val SPIKE_ADDRESS = "192.168.43.1"

        /**
         * True when [from] is some other device: not loopback, not unset, and not an address of
         * one of the frame's own interfaces. Requests through `adb forward` come from 127.0.0.1.
         */
        fun isAnotherDevice(from: InetAddress, own: () -> Collection<InetAddress> = ::ownAddresses): Boolean =
            !from.isLoopbackAddress && !from.isAnyLocalAddress && from !in own()

        private fun ownAddresses(): List<InetAddress> = try {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().flatMap { it.inetAddresses.toList() }
        } catch (e: Exception) {
            emptyList()
        }

        /** (interface, IPv4 address) of the hotspot: the 192.168.43.x one if there is one. */
        fun apAddress(): Pair<String, String>? = try {
            val all = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { ni -> ni.inetAddresses.toList().filterIsInstance<Inet4Address>().map { ni.name to it.hostAddress } }
            all.firstOrNull { it.second.startsWith("192.168.43.") }
        } catch (e: Exception) {
            null
        }
    }
}
