package com.pamcal.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.util.Log
import android.view.View
import android.view.WindowManager
import com.pamcal.App
import com.pamcal.BuildConfig
import com.pamcal.watch.CrashLog
import com.pamcal.watch.DebugHooks
import com.pamcal.watch.SafeModeView
import com.pamcal.core.ScreenRest
import com.pamcal.settings.FrameSettings
import com.pamcal.sound.StartupSong

/**
 * The frame's Home app: the month and the panel, full screen with the bars hidden and the screen
 * kept on. Its orientation follows the "How it hangs" setting (docs/architecture.md "How it hangs"). The month, the panel and the
 * sheet are HomeLayout; what they show and do is HomeController.
 */
class HomeActivity : Activity() {

    lateinit var home: HomeLayout
        private set
    lateinit var controller: HomeController
        private set

    /** Use my phone, Settings, Set the date and the welcome: pop-overs in this one window. */
    lateinit var layers: Layers
        private set
    private var keyboard: KeyboardWatch? = null
    private val app get() = App.from(this)
    private val orientationListener = Runnable { applyOrientation() }

    /** Screen rest (RestKeeper, ScreenLight). */
    lateinit var rest: RestKeeper
        private set
    private lateinit var light: ScreenLight
    private val main = Handler(Looper.getMainLooper())
    private val restTick = object : Runnable {
        override fun run() {
            rest.update()
            main.postDelayed(this, REST_TICK_MS)
        }
    }
    /** True from a finger that woke a dark screen until it lifts: none of it reaches the calendar. */
    private var swallowing = false

    /** True when this start is the safe screen (CrashLog.safeMode): nothing else on it is built. */
    private var safe = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        applyOrientation()
        // More than three crashes in five minutes: the plain safe screen, and none of the calendar,
        // the seasonal looks, the song or the welcome, which are the likeliest culprits.
        if (CrashLog.safeMode(this)) {
            showSafeMode()
            return
        }
        if (BuildConfig.DEBUG) DebugHooks.atStart(this, intent)
        app.settings.addListener(orientationListener)
        home = HomeLayout(this)
        controller = HomeController(home, app.store, app.clock, app.settings, ::openByName)
        layers = Layers(this, home, ::layersChanged)
        controller.held = { layers.anyOpen }
        hideBars()
        setContentView(layers.root)
        light = ScreenLight(this)
        rest = RestKeeper(
            light,
            settings = { (app.settings as? FrameSettings)?.rest ?: ScreenRest.RestSettings.DEFAULT },
            // Under the welcome the clock is not confirmed yet, so the night rule never applies.
            clockTrusted = { app.clock.looksRight() && !layers.welcome.isOpen },
            minuteOfDay = { app.clock.nowMinutes() },
            elapsedMs = { SystemClock.elapsedRealtime() },
        )
        // The write sheet, Use my phone, Settings and Set the date never rest; the welcome may dim.
        rest.busy = { home.sheet.isOpen || layers.busy }
        controller.onPoke = { rest.touched() }
        controller.onIdle = { rest.update() }
        controller.start()
        // The write sheet's first open took 620 ms on the frame (its blurred shadow, text layouts
        // and the parser). Do that once the calendar is up and idle, before anyone taps.
        android.os.Looper.myQueue().addIdleHandler {
            when {
                isDestroyed -> false
                home.sheet.width == 0 -> true
                else -> { home.sheet.warmUp(); false }
            }
        }
        // Once per boot: the owner's jingle (unless the boot animation already played it), and over
        // it the welcome, which asks whether the date is still right. The frame has no clock chip,
        // so after any power cut the date is wrong (docs/hardware.md, no working clock). Both use the same signal.
        if (savedInstanceState == null) {
            val start = StartupSong.claimStart(this)
            StartupSong.onAppStart(this, (app.settings as? FrameSettings)?.startupSong ?: true, start)
            if (start.first) openByName(HomeController.WELCOME)
        }
        if (BuildConfig.DEBUG) DebugHooks.onIntent(this, intent)
    }

    private fun showSafeMode() {
        safe = true
        Log.w(TAG, "safe mode: crashed more than three times in five minutes")
        val view = SafeModeView(this)
        view.onTryAgain = {
            CrashLog.clear(this)
            recreate()
        }
        view.onRestart = {
            view.message = SafeModeView.RESTARTING
            view.failed = false
            view.invalidate()
            Thread {
                val ok = com.pamcal.settings.FramePower(object : com.pamcal.settings.FramePower.Steps {
                    override fun saveTrustedTime(action: com.pamcal.settings.FramePower.Action) = app.clock.recordStop(action.stopKind)
                    override fun failed() = app.clock.clearStop()
                    override fun closeStore() { (app.store as? com.pamcal.data.SqlitePlanStore)?.close() }
                }).restart()
                if (!ok) main.post { view.message = SafeModeView.RESTART_FAILED; view.failed = true; view.invalidate() }
            }.start()
        }
        hideBars()
        setContentView(view)
    }

    override fun onResume() {
        super.onResume()
        hideBars()
        // Android does not always start a dead service again (not after its crash dialog was closed),
        // so the calendar makes sure its watcher runs each time it comes to the front.
        com.pamcal.watch.WatchLink.start(this)
        if (safe) return
        controller.resume()
        rest.resume()
        layers.onResume()
        main.removeCallbacks(restTick)
        main.postDelayed(restTick, REST_TICK_MS)
        if (keyboard == null) keyboard = KeyboardWatch(this) { h -> home.sheet.keyboardHeight = h }
        home.post { keyboard?.start(home) }
    }

    override fun onPause() {
        super.onPause()
        if (safe) return
        controller.pause()
        layers.onPause()
        main.removeCallbacks(restTick)
        rest.pause()
        swallowing = false
        keyboard?.stop()
    }

    override fun onDestroy() {
        if (safe) {
            app.settings.removeListener(orientationListener)
            super.onDestroy()
            return
        }
        controller.stop()
        light.release()
        app.settings.removeListener(orientationListener)
        super.onDestroy()
    }

    /**
     * Every touch goes through here first. A touch on a resting screen brings the light back;
     * if the screen was off, that whole touch, down to the lift, only wakes it.
     */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (safe) return super.dispatchTouchEvent(ev)
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            swallowing = rest.touchDown()
            if (swallowing) controller.poke()
        }
        if (swallowing) {
            if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) swallowing = false
            return true
        }
        return super.dispatchTouchEvent(ev)
    }

    /** The Home key while already home: back to rest. */
    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (safe) return
        if (intent?.hasCategory(Intent.CATEGORY_HOME) == true) {
            // As the Home key: the calendar with nothing over it but an unanswered welcome.
            layers.closeForHome()
            controller.goToRest()
        }
        if (BuildConfig.DEBUG) DebugHooks.onIntent(this, intent)
    }

    /** Back closes the top pop-over, else the sheet, else goes back to rest. The Home app never finishes. */
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (safe) return
        if (!layers.back()) controller.back()
    }

    override fun onStart() {
        super.onStart()
        if (!safe) layers.onStart()
    }

    override fun onStop() {
        if (!safe) layers.onStop()
        super.onStop()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        if (!safe) layers.onPermissionsResult(requestCode, grantResults)
    }

    /** A pop-over opened or closed: the calendar stops or starts counting towards rest. */
    private fun layersChanged() {
        if (!::rest.isInitialized) return
        if (layers.anyOpen) controller.pause() else controller.resume()
        rest.update()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideBars()
    }

    private fun hideBars() {
        // The frame is Android 8.1; WindowInsetsController, which replaces these flags, is API 30.
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }

    private fun applyOrientation() {
        val want = app.settings.hang.screenOrientation
        if (requestedOrientation != want) requestedOrientation = want
    }

    /** Opens a pop-over over the calendar (HomeController.CONNECT, SETTINGS, SET_DATE, WELCOME). False for an unknown name. */
    fun openByName(name: String): Boolean {
        if (safe) return false
        if (layers.open(name)) return true
        Log.w(TAG, "no pop-over called $name")
        return false
    }

    private companion object {
        const val TAG = "PamCal"
        const val REST_TICK_MS = 15_000L
    }
}
