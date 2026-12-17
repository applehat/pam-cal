package com.pamcal.clock

import android.app.AlarmManager
import android.content.Context
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

/** Sets the system clock and time zone. Returns true only when the clock really moved. */
fun interface TimeSetter {
    fun set(epochMs: Long, zoneId: String?): Boolean
}

/** Runs one command as root. False when there is no su, it refuses, or it fails. */
fun interface RootShell {
    fun run(command: String): Boolean
}

/** The real thing: `su -c <command>`. The frame answers with no prompt (docs/hardware.md). */
object SuShell : RootShell {
    override fun run(command: String): Boolean = try {
        val p = ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
        // Drain output so a chatty command cannot block on a full pipe.
        Thread { runCatching { p.inputStream.readBytes() } }.apply { isDaemon = true }.start()
        if (!p.waitFor(5, TimeUnit.SECONDS)) {
            p.destroy()
            false
        } else {
            p.exitValue() == 0
        }
    } catch (e: Exception) {
        false
    }
}

/**
 * Sets the clock as root with toybox `date`, the only way a sideloaded app can on
 * this frame (AlarmManager.setTime needs a system app). Checked on the frame
 * 2026-12-16: `date -u MMDDhhmmYYYY.ss` sets it right; `date -u @seconds` does
 * too and is the one fallback. Plain `date @seconds` (no -u) set it six hours
 * late, the zone offset, and `date -s` is refused, so neither is used. Success is
 * checked by reading the clock back, never by trusting an exit code.
 */
class SystemTimeSetter(
    private val context: Context?,
    private val shell: RootShell = SuShell,
    private val nowMs: () -> Long = System::currentTimeMillis,
) : TimeSetter {

    override fun set(epochMs: Long, zoneId: String?): Boolean {
        if (zoneId != null) setZone(zoneId)
        val secs = epochMs / 1000
        val utc = Instant.ofEpochSecond(secs).atZone(ZoneOffset.UTC)
        val commands = listOf(
            "date -u ${utc.format(DateTimeFormatter.ofPattern("MMddHHmmyyyy.ss"))}",
            "date -u @$secs",
        )
        for (c in commands) {
            shell.run(c)
            if (close(epochMs)) return true
        }
        return false
    }

    private fun close(epochMs: Long) = Math.abs(nowMs() - epochMs) < 60_000

    private fun setZone(zoneId: String) {
        if (!zoneId.matches(Regex("[A-Za-z0-9_+\\-/]+"))) return
        val am = context?.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        try {
            am?.setTimeZone(zoneId)
            return
        } catch (e: Throwable) {
        }
        // Keep it across reboots, then tell the alarm service now (IAlarmManager.setTimeZone is call 3 on 8.1).
        shell.run("setprop persist.sys.timezone $zoneId")
        shell.run("service call alarm 3 s16 $zoneId")
    }
}
