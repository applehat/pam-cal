package com.pamcal.ui

import android.graphics.RectF
import com.pamcal.core.Seasons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * Every look, in both hangs, written to docs/screenshots/ (wide-xmas.png, tall-xmas.png and so
 * on). The months and plans are the mock's (SampleData). Where the mock
 * drew a day from the old run of days, today is the holiday itself, because holiday looks now
 * show on the day only.
 *
 * Run: gradlew :app:testDebugUnitTest --tests com.pamcal.ui.ThemeScreenshotTest
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [27])
class ThemeScreenshotTest {

    private fun shoot(name: String, sample: SampleData.Sample) {
        Harness(sample.today, sample.plans, wide = true, looks = true).shoot("wide-$name")
        Harness(sample.today, sample.plans, wide = false, looks = true).shoot("tall-$name")
    }

    // The first five holidays and the birthday.
    @Test fun christmas() = shoot("xmas", SampleData.decemberOn(25))
    @Test fun easter() = shoot("easter", SampleData.april(5))
    @Test fun july4() = shoot("july4", SampleData.july(4))
    @Test fun halloween() = shoot("halloween", SampleData.october(31))
    @Test fun thanksgiving() = shoot("thanksgiving", SampleData.november(26))
    @Test fun birthday() = shoot("birthday", SampleData.march2027(26))
    /** March 23, 2027: plain spring, three days to go. */
    @Test fun birthdayEve() = shoot("birthday-eve", SampleData.march2027(23))

    // More holidays and the four plain seasons.
    @Test fun valentine() = shoot("valentine", SampleData.february(14))
    @Test fun newYear() = shoot("newyear", SampleData.decemberOn(31))
    @Test fun stPatricks() = shoot("stpat", SampleData.march2026(17))
    @Test fun mothers() = shoot("mothers", SampleData.may(10))
    @Test fun fathers() = shoot("fathers", SampleData.june(21))
    @Test fun spring() = shoot("spring", SampleData.april(20))
    @Test fun summer() = shoot("summer", SampleData.august())
    /** September 2026: the longest month name and year. */
    @Test fun autumn() = shoot("autumn", SampleData.september(18))
    @Test fun winter() = shoot("winter", SampleData.january2027(12))

    // Not in the mocks, for the coordinator to look at.

    /** Paging away from today: the look stays today's; the ornament gives way to "Back to today". */
    @Test fun christmasNextMonth() {
        val s = SampleData.decemberOn(25)
        for (wide in listOf(true, false)) Harness(s.today, s.plans, wide, looks = true).run {
            tap("next")
            assertEquals(Themes.CHRISTMAS.name, layout.look.theme.name)
            shoot(if (wide) "wide-xmas-next" else "tall-xmas-next")
        }
    }

    /** The birthday with its day open: the two built-in lines have no pencil and cannot be tapped. */
    @Test fun birthdayDayOpen() {
        val s = SampleData.march2027(26)
        for (wide in listOf(true, false)) Harness(s.today, s.plans, wide, looks = true).run {
            tap("day:2027-03-26")
            render()
            assertNull(layout.panel.targets.find("plan:-1"))
            assertNull(layout.panel.targets.find("plan:-2"))
            shoot(if (wide) "wide-birthday-day" else "tall-birthday-day")
        }
    }

    /** The countdown on its last day: "1 day until". */
    @Test fun birthdayOneDay() = SampleData.march2027(25).let {
        Harness(it.today, it.plans, true, looks = true).shoot("wide-birthday-1day")
    }

    // ---------------------------------------------------------------- checks

    @Test fun everySeasonHasALook() {
        for (s in Seasons.TABLE) assertNotNull("no theme for ${s.name}", Themes.BY_SEASON[s.name])
    }

    @Test fun summerIsTheOriginalPalette() {
        assertEquals(Palette(), Themes.SUMMER.palette)
        assertNull(Themes.SUMMER.edge)
        assertNotNull(Themes.SUMMER.ornament)
    }

    @Test fun seasonalLooksOffIsPlain() {
        val s = SampleData.decemberOn(25)
        val h = Harness(s.today, s.plans, looks = true)
        assertEquals(Themes.CHRISTMAS.name, h.layout.look.theme.name)
        h.settings.seasonalLooks = false
        h.settings.changed()
        assertSame(ScreenLook.PLAIN, h.layout.look)
    }

    /** Off: the birthday is the original green look too, with no built-in lines. The printed day stays. */
    @Test fun seasonalLooksOffOnTheBirthday() {
        val s = SampleData.march2027(26)
        val h = Harness(s.today, s.plans, looks = false)
        assertSame(ScreenLook.PLAIN, h.layout.look)
        val box = h.layout.month.model!!.days.first { it.date == LocalDate.of(2027, 3, 26) }
        assertTrue(box.plans.none { Birthday.isBuiltIn(it.planId) })
        assertEquals("Cameron's Birthday", box.holiday)
        assertTrue(h.layout.panel.todayItems!!.plans.none { Birthday.isBuiltIn(it.planId) })
    }

    @Test fun theLookFollowsTodayNotTheMonthOnScreen() {
        val s = SampleData.october(31)
        val h = Harness(s.today, s.plans, looks = true)
        repeat(3) { h.tap("next") }
        assertEquals(Themes.HALLOWEEN.name, h.layout.look.theme.name)
        h.clock.moveTo(LocalDate.of(2026, 11, 1))
        assertEquals(Themes.AUTUMN.name, h.layout.look.theme.name)
    }

    @Test fun theOrnamentGivesWayThenHides() {
        val o = Themes.CHRISTMAS.ornament!!
        assertEquals(5, Ornaments.fit(o, 600f, 1160f)!!.size)
        val some = Ornaments.fit(o, 900f, 1160f)!!
        assertTrue(some.size in Ornaments.MIN_PIECES until 5)
        assertNull(Ornaments.fit(o, 1100f, 1160f))
    }

    @Test fun decemberShowsTheWholeOrnamentWhereTheMockDoes() {
        val s = SampleData.decemberOn(25)
        val h = Harness(s.today, s.plans, looks = true)
        h.render()
        assertEquals(5, h.layout.month.ornamentPieces)
    }

    @Test fun confettiNeverTouchesWords() {
        val s = SampleData.march2027(26)
        for (wide in listOf(true, false)) {
            val h = Harness(s.today, s.plans, wide, looks = true)
            h.render()
            val deco = h.layout.deco
            assertTrue(deco.confettiShown > 40)
            val words = (h.layout.month.inked.map { RectF(it) } +
                h.layout.panel.inked.map { RectF(it).apply { offset(h.layout.panel.left.toFloat(), h.layout.panel.top.toFloat()) } })
            for (b in Ornaments.confetti(DecoView.CONFETTI_SEED, DecoView.CONFETTI_COUNT, h.w.toFloat(), h.h.toFloat())) {
                val kept = words.none { RectF.intersects(RectF(it).apply { inset(-DecoView.KEEP_CLEAR, -DecoView.KEEP_CLEAR) }, b.bounds) }
                if (kept) assertFalse(words.any { RectF.intersects(it, b.bounds) })
            }
            assertEquals(DecoView.CONFETTI_COUNT, deco.confettiShown + deco.confettiLeftOut)
        }
    }

    @Test fun builtInLinesComeFirstAndAreNotStored() {
        val s = SampleData.march2027(23)
        val h = Harness(s.today, s.plans, looks = true)
        val up = h.layout.panel.comingUp.first { it.date == LocalDate.of(2027, 3, 26) }
        assertEquals(Birthday.PLANS, up.plans.take(2))
        assertTrue(h.store.plansFor(LocalDate.of(2027, 3, 26)..LocalDate.of(2027, 3, 26)).none { it.id < 0 })
    }

    @Test fun printedDaysAdded() {
        val s = SampleData.march2026(14)
        val h = Harness(s.today, s.plans, looks = true)
        val m = h.layout.month.model!!
        assertEquals("St. Patrick's Day", m.days.first { it.date == LocalDate.of(2026, 3, 17) }.holiday)
        assertEquals("Cameron's Birthday", m.days.first { it.date == LocalDate.of(2026, 3, 26) }.holiday)
    }
}
