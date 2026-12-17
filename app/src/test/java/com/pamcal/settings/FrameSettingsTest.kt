package com.pamcal.settings

import android.content.Context
import org.robolectric.RuntimeEnvironment
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import com.pamcal.Hang
import android.content.pm.ActivityInfo
import java.time.DayOfWeek

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [27])
class FrameSettingsTest {
    private val ctx: Context get() = RuntimeEnvironment.getApplication()

    @Test fun defaults() {
        val s = FrameSettings(ctx)
        assertEquals(DayOfWeek.SUNDAY, s.weekStart)
        assertTrue(s.showHolidays)
        assertEquals(Hang.AUTOMATIC, s.hang)
        assertTrue(s.startupSong)
        assertTrue(s.seasonalLooks)
        assertEquals(com.pamcal.core.ScreenRest.RestSettings.DEFAULT, s.rest)
    }

    @Test fun comingUpIsOneMonthUntilChangedAndKeeps() {
        assertEquals(com.pamcal.core.ComingUp.Span.MONTH, FrameSettings(ctx).comingUp)
        FrameSettings(ctx).setComingUp(com.pamcal.core.ComingUp.Span.TWO_WEEKS)
        assertEquals(com.pamcal.core.ComingUp.Span.TWO_WEEKS, FrameSettings(ctx).comingUp)
        // A value from some later version that this one does not know: the default.
        ctx.getSharedPreferences("pamcal_settings", 0).edit().putString("coming_up", "SIX_MONTHS").commit()
        assertEquals(com.pamcal.core.ComingUp.Span.MONTH, FrameSettings(ctx).comingUp)
    }

    @Test fun restPersistsAndWraps() {
        val s = FrameSettings(ctx)
        s.setAtNight(com.pamcal.core.ScreenRest.AtNight.OFF)
        s.setNightStart(-30)
        s.setNightEnd(7 * 60)
        s.setLeftAlone(com.pamcal.core.ScreenRest.LeftAlone.DIM_60)
        val r = FrameSettings(ctx).rest
        assertEquals(com.pamcal.core.ScreenRest.AtNight.OFF, r.atNight)
        assertEquals(23 * 60 + 30, r.nightStart)
        assertEquals(7 * 60, r.nightEnd)
        assertEquals(com.pamcal.core.ScreenRest.LeftAlone.DIM_60, r.leftAlone)
    }

    @Test fun persistAcrossInstances() {
        val s = FrameSettings(ctx)
        s.setWeekStart(DayOfWeek.MONDAY)
        s.setShowHolidays(false)
        s.setHang(Hang.TALL)
        s.setStartupSong(false)
        s.setSeasonalLooks(false)
        val again = FrameSettings(ctx)
        assertFalse(again.seasonalLooks)
        assertFalse(again.startupSong)
        assertEquals(DayOfWeek.MONDAY, again.weekStart)
        assertFalse(again.showHolidays)
        assertEquals(Hang.TALL, again.hang)
    }

    @Test fun listenersAreToldOnEachChangeAndNotAfterRemoval() {
        val s = FrameSettings(ctx)
        var n = 0
        val r = Runnable { n++ }
        s.addListener(r)
        s.setHang(Hang.WIDE)
        s.setWeekStart(DayOfWeek.SATURDAY)
        assertEquals(2, n)
        s.removeListener(r)
        s.setShowHolidays(false)
        assertEquals(2, n)
    }

    @Test fun startupSongGoesBackOnAndTellsListeners() {
        val s = FrameSettings(ctx)
        var n = 0
        s.addListener { n++ }
        s.setStartupSong(false)
        assertFalse(FrameSettings(ctx).startupSong)
        s.setStartupSong(true)
        assertTrue(FrameSettings(ctx).startupSong)
        assertEquals(2, n)
    }

    @Test fun anOldTallInstallMovesToAutomatic() {
        // What 0.0.1 wrote: a "tall" true/false and no "hang".
        ctx.getSharedPreferences("pamcal_settings", Context.MODE_PRIVATE).edit().putBoolean("tall", true).putInt("week_start", 1).commit()
        val s = FrameSettings(ctx)
        assertEquals(Hang.AUTOMATIC, s.hang)
        assertEquals(DayOfWeek.MONDAY, s.weekStart)   // the other choices are kept
        assertFalse(ctx.getSharedPreferences("pamcal_settings", Context.MODE_PRIVATE).contains("tall"))
        // The move happens once: a lock chosen afterwards stays.
        s.setHang(Hang.WIDE)
        assertEquals(Hang.WIDE, FrameSettings(ctx).hang)
    }

    @Test fun anOldWideInstallMovesToAutomaticToo() {
        ctx.getSharedPreferences("pamcal_settings", Context.MODE_PRIVATE).edit().putBoolean("tall", false).commit()
        assertEquals(Hang.AUTOMATIC, FrameSettings(ctx).hang)
    }

    @Test fun aValueFromSomeLaterVersionReadsAsAutomatic() {
        ctx.getSharedPreferences("pamcal_settings", Context.MODE_PRIVATE).edit().putString("hang", "SIDEWAYS").commit()
        assertEquals(Hang.AUTOMATIC, FrameSettings(ctx).hang)
    }

    @Test fun eachChoiceAsksForTheRightOrientation() {
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR, Hang.AUTOMATIC.screenOrientation)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, Hang.WIDE.screenOrientation)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT, Hang.TALL.screenOrientation)
    }

    @Test fun listenerSeesTheNewValue() {
        val s = FrameSettings(ctx)
        var seen: DayOfWeek? = null
        s.addListener { seen = s.weekStart }
        s.setWeekStart(DayOfWeek.MONDAY)
        assertEquals(DayOfWeek.MONDAY, seen)
    }
}
