package com.pamcal.settings

import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.pamcal.clock.RootShell
import com.pamcal.clock.SuShell

/**
 * Android's own Settings app. The frame has no system bars (systemui is
 * disabled), so nobody can leave it with a Back or Home button. PamCal only
 * opens it when it can float a "Back to the calendar" button over it, which
 * needs the "draw over other apps" grant ([OverlayService]).
 */
object AndroidSettings {
    private fun intent() = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /**
     * Options for an instant switch: no slide, no dim, no fade. Android's own
     * task-open animation drew half-moved pictures of both screens for about
     * a quarter second, and the way back showed one black frame.
     */
    fun noAnimation(context: Context): android.os.Bundle =
        android.app.ActivityOptions.makeCustomAnimation(context, 0, 0).toBundle()

    /** False when nothing can handle the intent: the Settings row is then left out. */
    fun available(context: Context): Boolean = intent().resolveActivity(context.packageManager) != null

    /** The grant is made once, by adb, before the gift is given. If it is missing, try root; else give up. */
    fun overlayGranted(context: Context, shell: RootShell = SuShell): Boolean {
        if (Settings.canDrawOverlays(context)) return true
        shell.run("appops set ${context.packageName} SYSTEM_ALERT_WINDOW allow")
        return Settings.canDrawOverlays(context)
    }

    /** Opens Android's Settings with the way back in place. Returns false, and opens nothing, when it cannot. */
    fun open(context: Context, shell: RootShell = SuShell): Boolean {
        if (!available(context)) return false
        if (!overlayGranted(context, shell)) return false
        OverlayService.show(context)
        com.pamcal.watch.WatchLink.androidSettingsOpened(context)
        return try {
            context.startActivity(intent(), noAnimation(context))
            true
        } catch (e: Exception) {
            OverlayService.pamcalInFront()
            false
        }
    }
}
