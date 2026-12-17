package com.pamcal.ui

import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.view.WindowManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** HomeActivity as the frame starts it: through App, its real store, clock and settings. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [27])
class HomeActivityTest {

    @Test fun startsAsAFullScreenHomeThatKeepsTheScreenOn() {
        val activity = Robolectric.buildActivity(HomeActivity::class.java).setup().get()
        assertTrue(activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR, activity.requestedOrientation)
        assertTrue(activity.controller.atRest)
    }

    @Test fun answersTheHomeIntent() {
        val pm = RuntimeEnvironment.getApplication().packageManager
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addCategory(Intent.CATEGORY_DEFAULT)
        val found = pm.queryIntentActivities(home, PackageManager.MATCH_DEFAULT_ONLY).map { it.activityInfo.name }
        assertTrue(found.toString(), HomeActivity::class.java.name in found)
    }

    @Test fun opensEachPopOverInItsOwnWindowAndStartsNoActivity() {
        val activity = Robolectric.buildActivity(HomeActivity::class.java).setup().get()
        shadowOf(activity).clearNextStartedActivities()
        val layers = activity.layers
        // A first start opens the welcome over the calendar, as a layer.
        assertTrue(layers.welcome.isOpen)
        layers.welcome.view.onYes()
        assertFalse(layers.anyOpen)
        for (name in listOf(HomeController.CONNECT, HomeController.SETTINGS, HomeController.SET_DATE)) {
            assertTrue(activity.openByName(name))
            assertTrue(layers.anyOpen)
            assertNull("no other activity", shadowOf(activity).nextStartedActivity)
        }
        assertFalse(activity.openByName("nothing"))
        // Back closes them one at a time, from the top.
        assertTrue(layers.setDate.isOpen)
        @Suppress("DEPRECATION") activity.onBackPressed()
        assertFalse(layers.setDate.isOpen)
        assertTrue(layers.settings.isOpen)
        @Suppress("DEPRECATION") activity.onBackPressed()
        assertFalse(layers.settings.isOpen)
        assertTrue(layers.phone.isOpen)
        @Suppress("DEPRECATION") activity.onBackPressed()
        assertFalse(layers.anyOpen)
        assertNull(shadowOf(activity).nextStartedActivity)
    }

    @Test fun theCalendarNeverReturnsToTodayOrRestsUnderAPopOver() {
        val c = Robolectric.buildActivity(HomeActivity::class.java).setup()
        val activity = c.get()
        activity.layers.welcome.view.onYes()
        activity.controller.changeMonth(1)
        activity.openByName(HomeController.CONNECT)
        val looper = shadowOf(android.os.Looper.getMainLooper())
        // Long past the two minutes that would bring the calendar back to today.
        looper.idleFor(java.time.Duration.ofMinutes(5))
        assertTrue(activity.layers.phone.isOpen)
        assertFalse(activity.controller.atRest)
        assertEquals(com.pamcal.core.ScreenRest.Rest.BRIGHT, activity.rest.state)
        activity.layers.phone.close()
        looper.idleFor(java.time.Duration.ofMinutes(3))
        assertTrue("counts again once it closes", activity.controller.atRest)
    }

    @Test fun settingsClosesItselfAfterTwoMinutesUntouchedAndTheHomeIntentClosesIt() {
        val c = Robolectric.buildActivity(HomeActivity::class.java).setup()
        val activity = c.get()
        activity.layers.welcome.view.onYes()
        val looper = shadowOf(android.os.Looper.getMainLooper())
        activity.openByName(HomeController.SETTINGS)
        looper.idleFor(java.time.Duration.ofSeconds(110))
        assertTrue(activity.layers.settings.isOpen)
        looper.idleFor(java.time.Duration.ofSeconds(20))
        assertFalse(activity.layers.settings.isOpen)
        activity.openByName(HomeController.SETTINGS)
        c.newIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
        assertFalse(activity.layers.settings.isOpen)
    }

    @Test fun backNeverLeavesHome() {
        val controller = Robolectric.buildActivity(HomeActivity::class.java).setup()
        @Suppress("DEPRECATION")
        controller.get().onBackPressed()
        assertFalse(controller.get().isFinishing)
    }
}
