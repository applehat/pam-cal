package com.pamcal.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the home screen on the desktop, through Android's own Canvas and
 * text code (Robolectric native graphics, Android 8.1 = API 27, the frame's
 * version), and writes PNGs to docs/screenshots/.
 * The plans go through the real SqlitePlanStore and HomeController, and every
 * state is reached by tapping and typing, as on the frame.
 *
 * Run: gradlew :app:testDebugUnitTest --tests com.pamcal.ui.HomeScreenshotTest
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [27])
class HomeScreenshotTest {

    private fun december(wide: Boolean) = SampleData.december().let { Harness(it.today, it.plans, wide) }
    private val d18 = "day:2026-12-18"

    @Test fun wideHome() = december(true).shoot("wide-home")
    @Test fun tallHome() = december(false).shoot("tall-home")
    @Test fun wideSixRow() = SampleData.august().let { Harness(it.today, it.plans, true) }.shoot("wide-sixrow")
    @Test fun tallSixRow() = SampleData.august().let { Harness(it.today, it.plans, false) }.shoot("tall-sixrow")
    @Test fun wideEmpty() = SampleData.december(empty = true).let { Harness(it.today, it.plans, true) }.shoot("wide-empty")

    @Test fun wideDay() = day(true)
    @Test fun tallDay() = day(false)
    private fun day(wide: Boolean) = december(wide).run { tap(d18); shoot(if (wide) "wide-day" else "tall-day") }

    @Test fun wideWrite() = write(true)
    @Test fun tallWrite() = write(false)
    private fun write(wide: Boolean) = december(wide).run {
        tap(d18)
        tap("write")
        type("Bake cookies at 3pm")
        pass(WriteSheet.OFFER_DELAY_MS)
        shoot(if (wide) "wide-write" else "tall-write", keyboard = true)
    }

    @Test fun wideTime() = time(true)
    @Test fun tallTime() = time(false)
    private fun time(wide: Boolean) = december(wide).run {
        tap(d18)
        tap("write")
        type("Bake cookies at 3pm every Friday")
        pass(WriteSheet.OFFER_DELAY_MS)
        tap("offer:TIME")
        tap("offer:REPEAT")
        tap("more")
        shoot(if (wide) "wide-time" else "tall-time")
    }

    @Test fun wideDays() = december(true).run {
        tap("day:2026-12-24")
        tap("write")
        type("Kids visiting")
        tap("more")
        tap("days:more")
        repeat(2) { tap("through:next") }
        shoot("wide-days")
    }

    // Not in the mock: built from the same parts, for the coordinator to look at.

    @Test fun wideTaken() = taken(true)
    @Test fun tallTaken() = taken(false)
    private fun taken(wide: Boolean) = december(wide).run {
        tap(d18)
        tap("write")
        type("Bake cookies at 3pm")
        pass(WriteSheet.OFFER_DELAY_MS)
        tap("offer:TIME")
        shoot(if (wide) "wide-taken" else "tall-taken", keyboard = true)
    }

    @Test fun wideErase() = erase(true)
    @Test fun tallErase() = erase(false)
    private fun erase(wide: Boolean) = december(wide).run {
        // Thursday the 17th: "Trash day", every week. The edit sheet, then its Erase question.
        tap("day:2026-12-17")
        tap("plan:1")
        shoot(if (wide) "wide-edit" else "tall-edit", keyboard = true)
        tap("erase")
        shoot(if (wide) "wide-erase" else "tall-erase")
    }

    // Coming up crossing into the next month: the January rows name their month (FRI / 8 / JAN).
    // Today December 26; one month reaches January 25, so the March plan is left out.

    private fun crossing(wide: Boolean, span: com.pamcal.core.ComingUp.Span = com.pamcal.core.ComingUp.Span.MONTH) =
        SampleData.crossing().let { Harness(it.today, it.plans, wide).apply { settings.comingUp = span; settings.changed() } }

    @Test fun wideComingUpNextMonth() = crossing(true).shoot("wide-comingup-next")
    @Test fun tallComingUpNextMonth() = crossing(false).shoot("tall-comingup-next")

    @Test fun comingUpFollowsTheSetting() {
        val dates = { h: Harness -> h.layout.panel.comingUp.map { it.date.toString() } }
        assertEquals(listOf("2026-12-28", "2026-12-31", "2027-01-02"), dates(crossing(true, com.pamcal.core.ComingUp.Span.WEEK)))
        assertEquals(listOf("2026-12-28", "2026-12-31", "2027-01-02", "2027-01-08", "2027-01-19"), dates(crossing(true)))
        val three = crossing(true, com.pamcal.core.ComingUp.Span.THREE_MONTHS)
        assertEquals("2027-03-04", dates(three).last())
        // Changed in Settings while the calendar is up: the panel follows at once.
        three.settings.comingUp = com.pamcal.core.ComingUp.Span.TWO_WEEKS
        three.settings.changed()
        assertEquals(listOf("2026-12-28", "2026-12-31", "2027-01-02", "2027-01-08"), dates(three))
    }
}
