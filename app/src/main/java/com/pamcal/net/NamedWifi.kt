package com.pamcal.net

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Log
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * The open "PamCal" Wi-Fi: Android's own tethering, started through root ([RootWifiMain]), with
 * the calendar's firewall sending the Wi-Fi's port 80 to the page's server (8080) and its DNS
 * questions to [DnsServer], and never passing anything on. docs/phone-wifi.md, "Use my phone: the PamCal Wi-Fi".
 *
 * The calendar's Wi-Fi is only ever its own network or off: there is no home network. Wi-Fi is
 * switched off before the network starts and again after it stops, and [atAppStart] switches it
 * off when PamCal starts.
 *
 * Everything here blocks (root commands), so it runs on one background thread, in order: a
 * clean-up queued at start always finishes before a later [up].
 */
object NamedWifi {
    private const val TAG = "PamCalWifi"
    const val SSID = "PamCal"
    /** Android's tethering always gives the hotspot this address (docs/hardware.md). */
    const val ADDRESS = "192.168.43.1"
    const val INTERFACE = "wlan0"
    /** Present while the network or its firewall rules may be up, so a later start can undo them. */
    private const val MARK = "named-wifi-up"

    val queue = Executors.newSingleThreadExecutor { r -> Thread(r, "pamcal-wifi").apply { isDaemon = true } }

    /** What runs a root command. Tests replace it. */
    var shell: Shell = Su

    fun interface Shell {
        /** Runs [command] as root, or as the system user with [asSystem]; returns the exit code and output. */
        fun run(command: String, asSystem: Boolean, timeoutSeconds: Long): Pair<Int, String>
    }

    /**
     * Starts the network. Blocks: call on [queue]. True when it is on the air; on false nothing of
     * it is left up.
     */
    fun up(context: Context): Boolean {
        val app = context.applicationContext
        mark(app).writeText("up")
        wifiOff(app)
        val apk = app.applicationInfo.sourceDir
        val (code, out) = shell.run("CLASSPATH=$apk app_process /system/bin ${RootWifiMain::class.java.name} up $SSID", asSystem = true, timeoutSeconds = 30)
        Log.i(TAG, "up: $code ${out.trim()}")
        if (code != 0 || !out.contains("ok")) {
            down(app)
            return false
        }
        val (rc, rout) = shell.run(Firewall.up(), asSystem = false, timeoutSeconds = 15)
        if (rc != 0) {
            Log.w(TAG, "firewall: $rc ${rout.trim()}")
            down(app)
            return false
        }
        return true
    }

    /** Stops the network and takes the firewall rules away. Blocks: call on [queue]. Safe to repeat. */
    fun down(context: Context) {
        val app = context.applicationContext
        val apk = app.applicationInfo.sourceDir
        val (code, out) = shell.run("CLASSPATH=$apk app_process /system/bin ${RootWifiMain::class.java.name} down", asSystem = true, timeoutSeconds = 30)
        Log.i(TAG, "down: $code ${out.trim()}")
        shell.run(Firewall.down(), asSystem = false, timeoutSeconds = 15)
        wifiOff(app)
        mark(app).delete()
    }

    /**
     * When PamCal starts: switches Wi-Fi off, and if an earlier run died with the network up,
     * takes it down. Returns at once; the work is queued.
     */
    fun atAppStart(context: Context) {
        val app = context.applicationContext
        queue.execute {
            try {
                if (mark(app).exists()) {
                    Log.w(TAG, "the PamCal Wi-Fi was left up: taking it down")
                    down(app)
                } else {
                    wifiOff(app)
                }
            } catch (e: Exception) {
                Log.w(TAG, "start clean-up failed: $e")
            }
        }
    }

    /** Wi-Fi off, through Android (no root needed). It never joins a network. */
    fun wifiOff(context: Context) {
        try {
            val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            @Suppress("DEPRECATION")
            if (wifi.isWifiEnabled) wifi.isWifiEnabled = false
        } catch (e: Exception) {
            Log.w(TAG, "could not switch Wi-Fi off: $e")
        }
    }

    private fun mark(app: Context) = File(app.filesDir, MARK)

    /** The calendar's firewall while the PamCal Wi-Fi is up. Own chains, so taking them away touches nothing else. */
    object Firewall {
        private const val NAT = "pamcal_pre"
        private const val FWD = "pamcal_fwd"
        private const val IPT = "iptables -w"

        fun up(): String = listOf(
            down(),
            "$IPT -t nat -N $NAT",
            "$IPT -t nat -A $NAT -p tcp --dport 80 -j REDIRECT --to-ports ${HttpServer.PORT}",
            "$IPT -t nat -A $NAT -p udp --dport 53 -j REDIRECT --to-ports ${DnsServer.PORT}",
            "$IPT -t nat -I PREROUTING -i $INTERFACE -j $NAT",
            "$IPT -N $FWD",
            "$IPT -A $FWD -j DROP",
            "$IPT -I FORWARD -i $INTERFACE -j $FWD",
            "$IPT -I FORWARD -o $INTERFACE -j $FWD",
        ).joinToString(" && ")

        /** Takes every PamCal rule and chain away; fine to run when there are none. Always succeeds. */
        fun down(): String = listOf(
            "while $IPT -t nat -D PREROUTING -i $INTERFACE -j $NAT 2>/dev/null; do :; done",
            "$IPT -t nat -F $NAT 2>/dev/null",
            "$IPT -t nat -X $NAT 2>/dev/null",
            "while $IPT -D FORWARD -i $INTERFACE -j $FWD 2>/dev/null; do :; done",
            "while $IPT -D FORWARD -o $INTERFACE -j $FWD 2>/dev/null; do :; done",
            "$IPT -F $FWD 2>/dev/null",
            "$IPT -X $FWD 2>/dev/null",
            "true",
        ).joinToString("; ")
    }

    /** `su -c`, or `su 1000 -c` for the system user. */
    object Su : Shell {
        override fun run(command: String, asSystem: Boolean, timeoutSeconds: Long): Pair<Int, String> = try {
            val args = if (asSystem) listOf("su", "1000", "-c", command) else listOf("su", "-c", command)
            val p = ProcessBuilder(args).redirectErrorStream(true).start()
            val out = StringBuilder()
            val reader = Thread { runCatching { out.append(p.inputStream.bufferedReader().readText()) } }.apply { isDaemon = true; start() }
            if (!p.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                p.destroy()
                -1 to "timed out"
            } else {
                reader.join(1_000)
                p.exitValue() to synchronized(out) { out.toString() }
            }
        } catch (e: Exception) {
            -1 to e.toString()
        }
    }
}
