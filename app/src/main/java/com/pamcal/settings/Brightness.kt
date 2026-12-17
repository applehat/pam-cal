package com.pamcal.settings

import android.content.Context
import android.provider.Settings
import com.pamcal.clock.RootShell
import com.pamcal.clock.SuShell

/** Screen brightness in five steps. The system's own setting, so it holds on every screen and after a restart. */
object Brightness {
    const val STEPS = 5
    private val values = intArrayOf(20, 60, 110, 170, 255)

    /** 1 (dimmest) to [STEPS]. */
    fun level(context: Context): Int {
        val v = runCatching { Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) }.getOrDefault(128)
        var best = 0
        for (i in values.indices) if (Math.abs(values[i] - v) < Math.abs(values[best] - v)) best = i
        return best + 1
    }

    fun value(level: Int): Int = values[(level - 1).coerceIn(0, STEPS - 1)]

    /**
     * Writes the system setting. A normal app lacks WRITE_SETTINGS, so root is the fallback.
     * Returns false when neither worked; the caller can still dim its own window.
     */
    fun set(context: Context, level: Int, shell: RootShell = SuShell): Boolean {
        val v = value(level)
        try {
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, v)
            return true
        } catch (e: Throwable) {
        }
        return shell.run("settings put system screen_brightness_mode 0") and shell.run("settings put system screen_brightness $v")
    }
}
