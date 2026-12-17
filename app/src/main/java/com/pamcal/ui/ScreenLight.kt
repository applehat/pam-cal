package com.pamcal.ui

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import com.pamcal.clock.RootShell
import com.pamcal.clock.SuShell
import com.pamcal.core.ScreenRest.Rest
import java.io.File
import java.util.concurrent.Executors

/**
 * Changes the light of the home screen's glass. docs/hardware.md "Facts that shape the app".
 *
 * - Bright: the window asks for nothing, so the user's own Screen brightness setting holds.
 * - Dim: the window asks for [DIM_LEVEL] of 255. Only this window: the saved setting is never
 *   touched, and if the app dies Android drops the request by itself.
 * - Off: a black cover over the calendar, the window at its lowest (the system floor, 10), and
 *   then, as root, the panel's backlight `brightness` written to 0, which switches the
 *   pwm-backlight off. If the root write fails, the black cover at the floor is what remains,
 *   and it still wakes on a touch. When the window's request goes away (wake, pause, the app
 *   dying) Android writes the brightness again itself, so nothing is left dark.
 */
class ScreenLight(
    private val activity: Activity,
    private val shell: RootShell = SuShell,
) : RestKeeper.Screen {

    private val main = Handler(Looper.getMainLooper())
    private val root = Executors.newSingleThreadExecutor()
    private var rootDark = false
    private var current = Rest.BRIGHT

    /** Black, over everything, while the screen is off. Touches go through the activity first. */
    private val cover = View(activity).apply {
        setBackgroundColor(Color.BLACK)
        visibility = View.GONE
    }

    init {
        activity.addContentView(cover, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    override fun show(rest: Rest) {
        current = rest
        main.removeCallbacks(goDark)
        cover.visibility = if (rest == Rest.OFF) View.VISIBLE else View.GONE
        if (rest == Rest.OFF) cover.bringToFront()
        window(
            when (rest) {
                Rest.BRIGHT -> WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                Rest.DIM -> (DIM_LEVEL + 0.5f) / 255f
                Rest.OFF -> WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_OFF
            },
        )
        Log.i(TAG, "rest $rest")
        com.pamcal.watch.WatchLink.resting(activity, rest != Rest.BRIGHT)
        if (rest == Rest.OFF) main.postDelayed(goDark, RAMP_MS)
        else if (rootDark) undoRoot()
    }

    /** After Android has finished ramping down to its floor, switch the backlight off as root. */
    private val goDark = Runnable {
        if (current != Rest.OFF) return@Runnable
        rootDark = true
        root.execute {
            val ok = shell.run("echo 0 > $BRIGHTNESS")
            Log.i(TAG, "backlight off: ${if (ok) "ok" else "refused"}, reads ${read(BRIGHTNESS)}")
        }
    }

    /**
     * Android writes the brightness again when the window's request changes. If it has not
     * (the saved setting equals the floor), write the saved setting back as root.
     */
    private fun undoRoot() {
        rootDark = false
        val setting = savedBrightness(activity)
        root.execute {
            Thread.sleep(RAMP_MS)
            if (read(BRIGHTNESS) == "0") shell.run("echo $setting > $BRIGHTNESS")
            if (read(BL_POWER).let { it != null && it != "0" }) shell.run("echo 0 > $BL_POWER")
        }
    }

    private fun window(value: Float) {
        val w = activity.window
        val a = w.attributes
        if (a.screenBrightness == value) return
        a.screenBrightness = value
        w.attributes = a
    }

    fun release() {
        show(Rest.BRIGHT)
        root.shutdown()
    }

    companion object {
        private const val TAG = "PamCalRest"
        const val BACKLIGHT = "/sys/class/backlight/backlight"
        const val BRIGHTNESS = "$BACKLIGHT/brightness"
        const val BL_POWER = "$BACKLIGHT/bl_power"

        /** Dim, of 255. Chosen on the frame: see docs/hardware.md. */
        const val DIM_LEVEL = 12

        /** Android's own ramp from bright to its floor takes about a second on this frame. */
        const val RAMP_MS = 1500L

        private fun read(path: String): String? = runCatching { File(path).readText().trim() }.getOrNull()

        private fun savedBrightness(context: Context): Int =
            runCatching { Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) }.getOrDefault(200)

        /**
         * On every app start: if an earlier run died with the backlight switched off, switch it on.
         * Reads first (the files are world-readable) and only calls root when something is wrong.
         */
        fun restoreAtStart(context: Context, shell: RootShell = SuShell) {
            val app = context.applicationContext
            Thread {
                if (read(BL_POWER).let { it != null && it != "0" }) shell.run("echo 0 > $BL_POWER")
                if (read(BRIGHTNESS) == "0") shell.run("echo ${savedBrightness(app)} > $BRIGHTNESS")
            }.apply { isDaemon = true }.start()
        }
    }
}
