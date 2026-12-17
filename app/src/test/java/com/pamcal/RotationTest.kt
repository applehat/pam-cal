package com.pamcal

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import com.pamcal.settings.FrameSettings
import com.pamcal.settings.SetDateView
import com.pamcal.ui.HomeActivity
import com.pamcal.ui.HomeController
import com.pamcal.ui.HomeLayout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.YearMonth

/**
 * Turning the frame. PamCal's one activity names the size and orientation changes in its
 * configChanges, so a turn reaches it as onConfigurationChanged and the same activity, with the
 * same views and everything in them, carries on. Robolectric makes the activity again when an
 * activity does not handle a change, which is what these tests would catch.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [27])
class RotationTest {

    private fun <T : android.app.Activity> turn(c: ActivityController<T>, toTall: Boolean): T {
        val before = c.get()
        val conf = Configuration(before.resources.configuration).apply {
            orientation = if (toTall) Configuration.ORIENTATION_PORTRAIT else Configuration.ORIENTATION_LANDSCAPE
            val a = screenWidthDp; val b = screenHeightDp
            screenWidthDp = if (toTall) minOf(a, b) else maxOf(a, b)
            screenHeightDp = if (toTall) maxOf(a, b) else minOf(a, b)
        }
        c.configurationChange(conf)
        shadowOf(Looper.getMainLooper()).idle()
        assertSame("the activity was made again", before, c.get())
        return c.get()
    }

    private fun contentOf(a: android.app.Activity): View = (a.findViewById<ViewGroup>(android.R.id.content)).getChildAt(0)

    private fun layOut(v: View, w: Int, h: Int) {
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
    }

    @Test fun homeKeepsTheMonthTheOpenDayAndTheWordsBeingTyped() {
        val c = Robolectric.buildActivity(HomeActivity::class.java).setup()
        val home = c.get()
        val ctl = home.controller
        ctl.changeMonth(1)
        val month = ctl.shown
        val day = month.atDay(14)
        ctl.select(day)
        shadowOf(Looper.getMainLooper()).idle()
        home.home.sheet.openAdd(day)
        home.home.sheet.input.setText("Dentist at 3")
        home.home.sheet.input.setSelection(8)

        for (tall in listOf(true, false, true)) {
            val same = turn(c, tall)
            layOut(same.home, if (tall) 1080 else 1920, if (tall) 1920 else 1080)
            assertEquals(month, same.controller.shown)
            assertEquals(day, same.controller.selected)
            assertTrue(same.home.sheet.isOpen)
            assertEquals("Dentist at 3", same.home.sheet.input.text.toString())
            assertEquals(8, same.home.sheet.input.selectionStart)
            // It lays itself out for the size it was given: month over the panel when tall.
            assertEquals(tall, HomeLayout.isTall(same.home.width, same.home.height))
            if (tall) assertTrue(same.home.panel.top >= same.home.month.bottom) else assertTrue(same.home.panel.left >= same.home.month.right)
        }
        assertNotEquals(YearMonth.now(), month)
    }

    @Test fun homeAsksForTheSensorTheSettingSays() {
        val c = Robolectric.buildActivity(HomeActivity::class.java).setup()
        val settings = App.from(c.get()).settings as FrameSettings
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR, c.get().requestedOrientation)
        settings.setHang(Hang.TALL)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT, c.get().requestedOrientation)
        settings.setHang(Hang.WIDE)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, c.get().requestedOrientation)
        settings.setHang(Hang.AUTOMATIC)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR, c.get().requestedOrientation)
    }

    /** The calendar as the frame starts it, with the welcome of a first start answered. */
    private fun home(): ActivityController<HomeActivity> {
        val c = Robolectric.buildActivity(HomeActivity::class.java).setup()
        c.get().layers.welcome.view.onYes()
        shadowOf(Looper.getMainLooper()).idle()
        return c
    }

    @Test fun settingsChoosesTheHangAndSurvivesTheTurnItCauses() {
        val c = home()
        val layers = c.get().layers
        assertTrue(c.get().openByName(HomeController.SETTINGS))
        val view = layers.settings.view
        assertEquals(Hang.AUTOMATIC, view.hang)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR, c.get().requestedOrientation)
        view.onHang(Hang.TALL)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT, c.get().requestedOrientation)
        assertEquals(Hang.TALL, view.hang)
        val same = turn(c, toTall = true)
        assertSame(view, same.layers.settings.view)
        assertTrue(same.layers.settings.isOpen)
        assertEquals(Hang.TALL, (App.from(same).settings).hang)
    }

    @Test fun setTheDateKeepsWhatWasDialledIn() {
        val c = home()
        c.get().openByName(HomeController.SET_DATE)
        val view: SetDateView = c.get().layers.setDate.view
        view.load(LocalDateTime.of(2027, 3, 9, 16, 45))
        val chosen = view.chosen()
        val same = turn(c, toTall = true)
        assertTrue(same.layers.setDate.isOpen)
        assertEquals(chosen, same.layers.setDate.view.chosen())
        turn(c, toTall = false)
        assertEquals(chosen, view.chosen())
    }

    @Test fun useMyPhoneStaysOpenThroughATurnSoItsWifiIsNotAskedForTwice() {
        val c = home()
        c.get().openByName(HomeController.CONNECT)
        val phone = c.get().layers.phone
        val view = phone.view
        turn(c, toTall = true)
        turn(c, toTall = false)
        assertTrue(phone.isOpen)
        assertSame(view, c.get().layers.phone.view)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR, c.get().requestedOrientation)
        phone.close()
    }

    @Test fun everyPopOverLaysItselfOutForTheGlassItIsGiven() {
        val c = home()
        val layers = c.get().layers
        layers.open(HomeController.CONNECT)
        layers.open(HomeController.SETTINGS)
        for (tall in listOf(true, false)) {
            val w = if (tall) 1080 else 1920
            val h = if (tall) 1920 else 1080
            layOut(layers.root, w, h)
            for (p in listOf(layers.phone.popover, layers.settings.popover)) {
                assertEquals(w, p.width)
                assertEquals(h, p.height)
                assertEquals(w - 2 * com.pamcal.ui.Popover.MARGIN, p.content.width)
                assertEquals(h - 2 * com.pamcal.ui.Popover.MARGIN, p.content.height)
            }
        }
        layers.phone.close()
    }
}
