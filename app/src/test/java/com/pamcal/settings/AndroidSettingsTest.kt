package com.pamcal.settings

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.provider.Settings
import android.view.View
import com.pamcal.clock.RootShell
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [27])
class AndroidSettingsTest {
    private val ctx: Context get() = RuntimeEnvironment.getApplication()

    private fun installAndroidSettings() {
        val info = ResolveInfo().apply { activityInfo = ActivityInfo().apply { packageName = "com.android.settings"; name = "com.android.settings.Settings" } }
        shadowOf(ctx.packageManager).addResolveInfoForIntent(Intent(Settings.ACTION_SETTINGS), info)
    }

    @Test fun notAvailableWhenNothingHandlesTheIntent() {
        assertFalse(AndroidSettings.available(ctx))
        installAndroidSettings()
        assertTrue(AndroidSettings.available(ctx))
    }

    @Test fun theRowIsLeftOutWhenNothingHandlesTheIntent() {
        fun targets(show: Boolean): Int {
            val v = SettingsView(ctx).apply { showAndroidSettings = show }
            v.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY))
            v.layout(0, 0, 1920, 1080)
            v.draw(Canvas(Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)))
            return v.targets.size
        }
        assertEquals(targets(true) - 1, targets(false))
    }

    @Test fun refusesWithoutTheOverlayGrantAndOpensNothing() {
        installAndroidSettings()
        ShadowSettings.setCanDrawOverlays(false)
        val asked = ArrayList<String>()
        assertFalse(AndroidSettings.open(ctx, RootShell { asked.add(it); false }))
        assertTrue(asked.single().contains("appops set com.pamcal SYSTEM_ALERT_WINDOW allow"))
        assertNull(shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity)
        assertTrue(startedServices().none { it == OverlayService::class.java.name })
    }

    /** Every service started so far, by class name (the app also starts its watcher, watch/WatchService). */
    private fun startedServices(): List<String> {
        val app = shadowOf(RuntimeEnvironment.getApplication())
        return generateSequence { app.nextStartedService }.map { it.component!!.className }.toList()
    }

    @Test fun triesToGrantItThroughRootThenOpens() {
        installAndroidSettings()
        ShadowSettings.setCanDrawOverlays(false)
        assertTrue(AndroidSettings.open(ctx, RootShell { ShadowSettings.setCanDrawOverlays(true); true }))
        val app = shadowOf(RuntimeEnvironment.getApplication())
        val services = startedServices()
        assertTrue(services.contains(OverlayService::class.java.name))
        // The watcher is told, so it leaves Android's Settings alone.
        assertTrue(services.contains(com.pamcal.watch.WatchService::class.java.name))
        assertEquals(Settings.ACTION_SETTINGS, app.nextStartedActivity.action)
    }

    @Test fun serviceShowsTheButtonAndRemovesItWhenPamcalIsInFront() {
        val c = Robolectric.buildService(OverlayService::class.java).create()
        val service = c.get()
        c.startCommand(0, 1)
        assertNotNull(service.overlayView)
        OverlayService.pamcalInFront()
        assertNull(service.overlayView)
        assertTrue(shadowOf(service).isStoppedBySelf)
    }

    @Test fun anyPamcalScreenComingToTheFrontTakesTheButtonDown() {
        val c = Robolectric.buildService(OverlayService::class.java).create()
        c.startCommand(0, 1)
        assertNotNull(c.get().overlayView)
        Robolectric.buildActivity(com.pamcal.ui.HomeActivity::class.java).setup()
        assertNull(c.get().overlayView)
    }

    @Test fun theButtonIsAtLeast88PxTall() {
        val v = BackPillView(ctx)
        v.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        assertTrue(v.measuredHeight >= 88)
    }
}
