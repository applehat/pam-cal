package com.pamcal.net

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import com.pamcal.App
import com.pamcal.ui.Popover
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * Add plans from a phone: a pop-over on the calendar ([popover], holding [ConnectView]). While it
 * is open the calendar runs its own Wi‑Fi (the open PamCal network, or Android's hotspot if that
 * cannot start: [Hotspot]) and the phone page's server on port 8080. On the PamCal network it
 * also answers every name with its own address ([DnsServer]) and every other web site with the
 * calendar (the phones' sign-in page). Done, ten minutes without a request to the page, or the
 * calendar leaving the glass stops it all, and the calendar's Wi‑Fi ends off. If PamCal dies with
 * it up, the next start takes it down (NamedWifi's marker).
 *
 * It lives in the calendar's own window, so turning the frame lays the card out again and the
 * hotspot and the server carry on.
 *
 * [onClosed] is told after it closes, by any route, so the calendar can count its own time again.
 */
class UseMyPhone(private val activity: Activity, private val onClosed: () -> Unit) {

    private val main = Handler(Looper.getMainLooper())
    val view = ConnectView(activity)
    val popover = Popover(activity, view)
    private val hotspot = Hotspot(activity) { onHotspot(it) }
    private var server: HttpServer? = null
    private var dns: DnsServer? = null
    private var deniedOnce = false
    private var turningLocationOn = false
    /** The network is meant to run: open, and the calendar on the glass. */
    private var running = false

    /** Ten minutes; a debug build can be given less, once, through DebugHooks (to measure the close). */
    private var idleMs = IDLE_MS

    private val idle = Runnable {
        Log.i(TAG, "ten minutes without a request, closing")
        close()
    }

    val isOpen: Boolean get() = popover.isOpen

    private val stopper = Runnable { stopNetwork() }

    init {
        view.onDone = { close() }
        view.onButton = { onMessageButton() }
    }

    /** Shows the card at once, in its starting state, and starts the Wi‑Fi. */
    fun open() {
        if (isOpen) return
        idleMs = IDLE_MS
        if (com.pamcal.BuildConfig.DEBUG && debugIdleMs > 0) {
            idleMs = debugIdleMs
            debugIdleMs = 0
        }
        // A close a moment ago may not have stopped the last network yet.
        main.removeCallbacks(stopper)
        if (running) stopNetwork()
        onHotspot(Hotspot.State.Starting)
        popover.show()
        startNetwork()
    }

    /** Done, the ten-minute close, Back: the card goes in one picture, then everything stops. */
    fun close() {
        if (!isOpen) return
        popover.hide()
        // The calendar's picture first; the teardown's root work runs on its own thread anyway.
        main.post(stopper)
        onClosed()
    }

    /** The calendar came back to the glass (from Android's location settings, say). */
    fun onActivityStart() {
        if (isOpen) startNetwork()
    }

    /** The calendar left the glass: as the old screen did on leaving, stop everything. */
    fun onActivityStop() {
        if (running) stopNetwork()
    }

    private fun startNetwork() {
        if (running) return
        running = true
        poke()
        hotspot.start()
    }

    private fun stopNetwork() {
        running = false
        main.removeCallbacks(idle)
        server?.stop()
        server = null
        dns?.stop()
        dns = null
        hotspot.stop()
        Log.i(TAG, "server and hotspot stopped")
    }

    /** Restarts the ten-minute clock. */
    private fun poke() {
        main.removeCallbacks(idle)
        main.postDelayed(idle, idleMs)
    }

    private fun onHotspot(state: Hotspot.State) {
        when (state) {
            is Hotspot.State.Ready -> {
                if (!running) return
                startServer(state)
                view.screen = if (state.named) {
                    ConnectView.Screen.Steps(state.ssid, "", WifiText.NAMED_URL, state.phoneJoined, fallbackUrl = WifiText.pageUrl(state.address))
                } else {
                    ConnectView.Screen.Steps(state.ssid, state.password, WifiText.pageUrl(state.address), state.phoneJoined)
                }
            }
            Hotspot.State.Off, Hotspot.State.Starting ->
                view.screen = ConnectView.Screen.Message(ConnectView.STARTING_TITLE, ConnectView.STARTING_TEXT, null)
            Hotspot.State.NeedPermission -> view.screen = ConnectView.Screen.Message(
                "PamCal needs your OK first",
                "To make its own Wi-Fi, PamCal needs a permission that Android calls \"location\". " +
                    "PamCal does not track where it is. It only asks so it can turn on its Wi-Fi.",
                if (deniedOnce && !activity.shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_COARSE_LOCATION)) "Open settings" else "Give the OK",
            )
            Hotspot.State.LocationOff -> view.screen = ConnectView.Screen.Message(
                "Location is turned off",
                "Android will only start the calendar's own Wi-Fi when the location setting is on. " +
                    "PamCal does not track where it is.",
                if (turningLocationOn) null else "Turn it on",
            )
            is Hotspot.State.Failed -> {
                server?.stop()
                server = null
                dns?.stop()
                dns = null
                view.screen = ConnectView.Screen.Message(state.why, FAILED_TEXT, "Try again")
            }
        }
    }

    private fun onMessageButton() {
        when (hotspot.state) {
            Hotspot.State.NeedPermission ->
                if (deniedOnce && !activity.shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_COARSE_LOCATION)) {
                    activity.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", activity.packageName, null)))
                } else {
                    activity.requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), REQUEST_LOCATION)
                }
            Hotspot.State.LocationOff -> turnLocationOn()
            is Hotspot.State.Failed -> {
                hotspot.stop()
                hotspot.start()
            }
            Hotspot.State.Off -> hotspot.start()
            else -> {}
        }
    }

    /** From the activity's onRequestPermissionsResult. True when the answer was ours. */
    fun onPermissionsResult(requestCode: Int, grantResults: IntArray): Boolean {
        if (requestCode != REQUEST_LOCATION) return false
        if (!isOpen) return true
        if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            hotspot.start()
        } else {
            deniedOnce = true
            onHotspot(Hotspot.State.NeedPermission)
        }
        return true
    }

    /**
     * The frame has no status bar and no Back button, so sending Pam into Settings could strand
     * her there. It is rooted (docs/hardware.md), so try that first, and open Settings only if it fails.
     */
    private fun turnLocationOn() {
        turningLocationOn = true
        onHotspot(Hotspot.State.LocationOff)
        Thread {
            val ok = try {
                val p = ProcessBuilder("su", "-c", "settings put secure location_providers_allowed +gps").redirectErrorStream(true).start()
                p.inputStream.readBytes()
                p.waitFor(10, TimeUnit.SECONDS) && p.exitValue() == 0
            } catch (e: Exception) {
                false
            }
            main.post {
                turningLocationOn = false
                if (!isOpen) return@post
                if (ok && hotspot.locationOn()) {
                    hotspot.stop()
                    hotspot.start()
                } else {
                    onHotspot(Hotspot.State.LocationOff)
                    try {
                        activity.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                    } catch (e: Exception) {
                        Log.w(TAG, "no location settings: $e")
                    }
                }
            }
        }.start()
    }

    private fun startServer(ready: Hotspot.State.Ready) {
        if (ready.named && dns == null) {
            dns = DnsServer(java.net.InetAddress.getByName(ready.address).address).also {
                try {
                    it.start()
                } catch (e: IOException) {
                    // pam.cal will not resolve; the numeric address still works.
                    Log.w(TAG, "name server could not start: $e")
                }
            }
        }
        if (server != null) return
        val app = App.from(activity)
        val api = PhoneApi(
            store = app.store,
            clock = app.clock,
            showHolidays = { app.settings.showHolidays },
            files = AssetFiles(activity),
            thread = MainThread,
        )
        val own = setOf(ready.address)
        val named = ready.named
        val s = HttpServer({ req ->
            // On the PamCal network any other web site (the phones' connectivity checks among them)
            // is sent to the calendar. Only a request to the calendar's own page holds off the
            // ten-minute close: phones keep checking for internet as long as they are joined.
            val redirect = if (named) Captive.redirectFor(req, own) else null
            if (redirect == null) main.post { if (server != null) poke() }
            redirect ?: api.handle(req)
        }, onRequest = { from ->
            // A request from the calendar itself (adb forward, a test) is not a phone.
            if (Hotspot.isAnotherDevice(from)) main.post { if (server != null) hotspot.noteClient() }
        })
        try {
            s.start()
            server = s
            Log.i(TAG, "server listening on ${HttpServer.PORT}")
        } catch (e: IOException) {
            Log.w(TAG, "server could not start: $e")
            hotspot.stop()
            onHotspot(Hotspot.State.Failed("PamCal could not open the calendar page."))
        }
    }

    /** The phone page from assets/phone/, read once and kept while the card is open. */
    private class AssetFiles(activity: Activity) : PageFiles {
        private val assets = activity.applicationContext.assets
        private val cache = ConcurrentHashMap<String, ByteArray>()

        override fun read(path: String): ByteArray? {
            cache[path]?.let { return it }
            return try {
                assets.open("phone/$path").use { it.readBytes() }.also { cache[path] = it }
            } catch (e: IOException) {
                null
            }
        }
    }

    /** The store's listeners redraw the month, so store calls from the server run on the main thread. */
    private object MainThread : StoreThread {
        private val handler = Handler(Looper.getMainLooper())

        override fun <T> call(block: () -> T): T {
            if (Looper.myLooper() == Looper.getMainLooper()) return block()
            val task = FutureTask(block)
            check(handler.post(task)) { "main thread is gone" }
            try {
                return task.get(6, TimeUnit.SECONDS)
            } catch (e: ExecutionException) {
                throw e.cause ?: e
            } catch (e: TimeoutException) {
                task.cancel(false)
                throw IllegalStateException("main thread busy")
            }
        }
    }

    companion object {
        private const val TAG = "PamCalConnect"
        const val REQUEST_LOCATION = 1
        const val IDLE_MS = 10 * 60 * 1000L
        const val FAILED_TEXT = "Tap Try again. If it keeps failing, turn PamCal off and on."

        /** Debug builds only: the next Use my phone closes after this many ms, once. */
        @Volatile
        var debugIdleMs = 0L
    }
}
