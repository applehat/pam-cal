package com.pamcal.watch

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.pamcal.App
import com.pamcal.BuildConfig
import com.pamcal.data.SqlitePlanStore

/**
 * Ways to break the calendar on purpose, to prove it comes back (docs/crash-recovery.md "Coming back after a
 * crash"). Debug builds only: every entry returns at once when [BuildConfig.DEBUG] is false, so in
 * a release build they are dead code. Reached only by adb, with an extra on HomeActivity's intent:
 *
 *     am start -n com.pamcal/.ui.HomeActivity --ei debug_freeze 600        # main thread asleep 600 s
 *     ... --ei debug_freeze 600 --ez debug_as_resting true                 # the same, as if resting
 *     am start -n com.pamcal/.ui.HomeActivity --ei debug_crash_starts 5    # the next 5 starts crash
 *     am start -n com.pamcal/.ui.HomeActivity --ez debug_crash_in_write true  # crash inside a plan write
 *
 * Moves between screens (docs/display-flash.md), sent as root with the Home
 * intent, so the one calendar gets them (an `am start -n` from the shell makes a second one):
 *
 *     su -c am start -a android.intent.action.MAIN -c android.intent.category.HOME -p com.pamcal --el debug_connect_idle_ms 8000
 *         # opens Use my phone, which closes by itself after 8 s instead of ten minutes, once
 *     su -c am start -a android.intent.action.MAIN -c android.intent.category.HOME -p com.pamcal --es debug_rest DIM
 *         # or OFF: the calendar rests now
 *     su -c am start -a android.intent.action.MAIN -c android.intent.category.HOME -p com.pamcal --es debug_hang TALL
 *         # or WIDE, AUTOMATIC: How it hangs, saved as Settings saves it, with the calendar in front
 *     su -c am start -a android.intent.action.MAIN -c android.intent.category.HOME -p com.pamcal --ez debug_welcome true
 *         # the welcome over the calendar, as after a boot (the boot marker is not touched)
 */
object DebugHooks {
    private const val TAG = "PamCalDebug"
    private const val PREFS = "pamcal_debug"
    private const val CRASH_STARTS = "crash_starts"

    /** From HomeActivity.onCreate, before anything is built. May throw, on purpose. */
    fun atStart(context: Context, intent: Intent?) {
        if (!BuildConfig.DEBUG) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val left = prefs.getInt(CRASH_STARTS, 0)
        if (left > 0) {
            prefs.edit().putInt(CRASH_STARTS, left - 1).commit()
            throw IllegalStateException("debug_crash_starts: a crash at start on purpose, $left left before this one")
        }
    }

    /** From HomeActivity.onCreate and onNewIntent, once the calendar is up. */
    fun onIntent(context: Context, intent: Intent?) {
        if (!BuildConfig.DEBUG || intent == null) return
        val crashes = intent.getIntExtra("debug_crash_starts", 0)
        if (crashes > 0) {
            // This one is the first; the rest happen as Android starts the calendar again.
            intent.removeExtra("debug_crash_starts")
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(CRASH_STARTS, crashes - 1).commit()
            throw IllegalStateException("debug_crash_starts: the first of $crashes crashes, on purpose")
        }
        val freeze = intent.getIntExtra("debug_freeze", 0)
        if (freeze > 0) {
            intent.removeExtra("debug_freeze")
            // As if the screen were resting: the watcher then leaves a silent app alone, and only
            // Android's own "isn't responding" (after a touch) brings it back.
            if (intent.getBooleanExtra("debug_as_resting", false)) WatchLink.resting(context, true)
            Handler(Looper.getMainLooper()).postDelayed({
                Log.w(TAG, "freezing the main thread for $freeze s")
                Thread.sleep(freeze * 1000L)
                Log.w(TAG, "main thread awake again")
            }, 500)
        }
        // To measure moves between screens (docs/display-flash.md).
        val idleMs = intent.getLongExtra("debug_connect_idle_ms", 0L)
        if (idleMs > 0) {
            intent.removeExtra("debug_connect_idle_ms")
            com.pamcal.net.UseMyPhone.debugIdleMs = idleMs
            (context as? com.pamcal.ui.HomeActivity)?.openByName(com.pamcal.ui.HomeController.CONNECT)
        }
        if (intent.getBooleanExtra("debug_welcome", false)) {
            intent.removeExtra("debug_welcome")
            // The welcome as a boot opens it, over the calendar; nothing about the boot is changed.
            (context as? com.pamcal.ui.HomeActivity)?.openByName(com.pamcal.ui.HomeController.WELCOME)
        }
        intent.getStringExtra("debug_hang")?.let { name ->
            intent.removeExtra("debug_hang")
            // The same as tapping How it hangs in Settings, but with the calendar in front.
            val hang = runCatching { com.pamcal.Hang.valueOf(name) }.getOrNull() ?: return@let
            (App.from(context).settings as? com.pamcal.settings.FrameSettings)?.setHang(hang)
        }
        intent.getStringExtra("debug_rest")?.let { name ->
            intent.removeExtra("debug_rest")
            val rest = runCatching { com.pamcal.core.ScreenRest.Rest.valueOf(name) }.getOrNull() ?: return@let
            // After the Home intent's own return to rest has been drawn.
            Handler(Looper.getMainLooper()).postDelayed({
                (context as? com.pamcal.ui.HomeActivity)?.rest?.restNowForDebug(rest)
            }, 1_000)
        }
        if (intent.getBooleanExtra("debug_crash_in_write", false)) {
            intent.removeExtra("debug_crash_in_write")
            Handler(Looper.getMainLooper()).postDelayed({
                val db = (App.from(context).store as SqlitePlanStore).writableDatabase
                db.beginTransaction()
                db.execSQL(
                    "INSERT INTO plan(start_date, end_date, time_min, text, repeat, position, updated_at) " +
                        "VALUES ('2026-12-31', NULL, NULL, 'debug: half-written plan', 'none', 99, 0)",
                )
                Log.w(TAG, "crashing with a plan write half done")
                throw IllegalStateException("debug_crash_in_write: a crash inside a plan write, on purpose")
            }, 500)
        }
    }
}
