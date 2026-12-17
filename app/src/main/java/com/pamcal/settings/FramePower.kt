package com.pamcal.settings

import java.util.concurrent.TimeUnit

/**
 * Restart and Turn off, from Settings. The frame has no power menu (SystemUI is disabled), so
 * PamCal does it as root.
 *
 * Order: save the last trusted time, close the plan store, then the command. The clean framework
 * way first (`svc power reboot` / `svc power shutdown`: Android stops every app and writes its
 * files before the power goes), and the kernel's own (`reboot` / `reboot -p`) only when that
 * one plainly failed, with a non-zero exit. A command still running when [PowerShell] gives up
 * waiting is taken as under way: `svc power` waits for the shutdown it started and never comes
 * back, and a second, harder command must not race it.
 */
class FramePower(
    private val steps: Steps,
    private val shell: PowerShell = SuPowerShell(),
) {
    /** What runs before the command. */
    interface Steps {
        /** Saves the time and the clean-stop record for [action] (AppClock.recordStop). */
        fun saveTrustedTime(action: Action)

        /** Every command failed: the frame stays on, so the clean-stop record must go. */
        fun failed() {}
        fun closeStore()
    }

    enum class Action(val commands: List<String>, val stopKind: com.pamcal.core.BootClock.StopKind) {
        RESTART(listOf("svc power reboot", "reboot"), com.pamcal.core.BootClock.StopKind.RESTART),
        TURN_OFF(listOf("svc power shutdown", "reboot -p"), com.pamcal.core.BootClock.StopKind.TURN_OFF),
    }

    /** True when a command was accepted or is under way; false when every one failed (no root, refused). */
    fun run(action: Action): Boolean {
        runCatching { steps.saveTrustedTime(action) }
        runCatching { steps.closeStore() }
        for (c in action.commands) {
            val exit = shell.run(c)
            if (exit == null || exit == 0) return true
        }
        runCatching { steps.failed() }
        return false
    }

    fun restart() = run(Action.RESTART)
    fun turnOff() = run(Action.TURN_OFF)
}

/** Runs one command as root. Returns its exit code, or null if it was still running when the wait ran out. */
fun interface PowerShell {
    fun run(command: String): Int?
}

/** `su -c <command>`. No su, or su refusing, is a non-zero code (127 when su could not be started at all). */
class SuPowerShell(private val waitSeconds: Long = 10) : PowerShell {
    override fun run(command: String): Int? = try {
        val p = ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
        Thread { runCatching { p.inputStream.readBytes() } }.apply { isDaemon = true }.start()
        if (p.waitFor(waitSeconds, TimeUnit.SECONDS)) p.exitValue() else null
    } catch (e: Exception) {
        127
    }
}
