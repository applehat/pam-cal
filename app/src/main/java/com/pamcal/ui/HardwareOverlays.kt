package com.pamcal.ui

import android.util.Log
import com.pamcal.clock.RootShell
import com.pamcal.clock.SuShell

/**
 * Hardware overlays off, through root, at every start of PamCal (they come back on at each boot).
 *
 * With them on, every switch between two windows on this frame (Android settings and back, the
 * keyboard, a turn) flashed the glass black three times, below Android, where no recording sees
 * it. With them off SurfaceFlinger composes every layer on the GPU and hands the display one
 * picture; the owner compared both by eye on 2026-12-16 and chose off (docs/display-flash.md).
 *
 * The switch is SurfaceFlinger's own debug transaction 1008 ("disable hardware overlays", the
 * same as Developer options). Undo until the next boot: `service call SurfaceFlinger 1008 i32 0`.
 */
object HardwareOverlays {
    private const val TAG = "PamCalOverlays"

    /** What PamCal runs as root. */
    const val OFF_COMMAND = "service call SurfaceFlinger 1008 i32 1"

    /** Until the next boot; for docs/setup-a-calendar.md, never run by the app. */
    const val UNDO_COMMAND = "service call SurfaceFlinger 1008 i32 0"

    /** Turns them off once, as root, and says whether root took the command. Never throws. */
    fun turnOff(shell: RootShell = SuShell): Boolean {
        val ok = try {
            shell.run(OFF_COMMAND)
        } catch (e: Exception) {
            Log.w(TAG, "could not ask root: $e")
            false
        }
        if (ok) Log.i(TAG, "hardware overlays off") else Log.w(TAG, "hardware overlays could not be turned off; the calendar works as before")
        return ok
    }

    /** From App.onCreate: on a thread of its own, so a slow `su` never holds up the calendar. */
    fun turnOffAtStart(shell: RootShell = SuShell, run: (Runnable) -> Unit = { Thread(it, "pamcal-overlays").start() }) {
        run(Runnable { turnOff(shell) })
    }
}
