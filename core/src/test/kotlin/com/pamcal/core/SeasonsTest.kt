package com.pamcal.core

import com.pamcal.core.Seasons.AUTUMN
import com.pamcal.core.Seasons.CHRISTMAS
import com.pamcal.core.Seasons.EASTER
import com.pamcal.core.Seasons.FATHERS_DAY
import com.pamcal.core.Seasons.HALLOWEEN
import com.pamcal.core.Seasons.JULY_4
import com.pamcal.core.Seasons.MOTHERS_DAY
import com.pamcal.core.Seasons.NEW_YEAR
import com.pamcal.core.Seasons.SPRING
import com.pamcal.core.Seasons.ST_PATRICKS
import com.pamcal.core.Seasons.SUMMER
import com.pamcal.core.Seasons.Season
import com.pamcal.core.Seasons.THANKSGIVING
import com.pamcal.core.Seasons.VALENTINES
import com.pamcal.core.Seasons.WINTER
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SeasonsTest {

    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)

    private fun season(date: LocalDate, expected: Season) =
        assertEquals("season on $date", expected.name, Seasons.lookOn(date).season?.name)

    /** The holiday's own day or days wear its look; the day either side is [around]. */
    private fun holiday(first: LocalDate, last: LocalDate, look: Season, before: Season, after: Season) {
        season(first.minusDays(1), before)
        var day = first
        while (day <= last) { season(day, look); day = day.plusDays(1) }
        season(last.plusDays(1), after)
    }

    private fun boundaries(y: Int, thanksgiving: LocalDate, easter: LocalDate, mothers: LocalDate, fathers: LocalDate) {
        holiday(d(y, 1, 1), d(y, 1, 1), NEW_YEAR, NEW_YEAR, WINTER)
        holiday(d(y, 2, 14), d(y, 2, 14), VALENTINES, WINTER, WINTER)
        // Winter ends with February, leap day included.
        season(d(y, 3, 1).minusDays(1), WINTER)
        season(d(y, 3, 1), SPRING)
        holiday(d(y, 3, 17), d(y, 3, 17), ST_PATRICKS, SPRING, SPRING)
        holiday(easter, easter, EASTER, SPRING, SPRING)
        holiday(mothers, mothers, MOTHERS_DAY, SPRING, SPRING)
        season(d(y, 5, 31), SPRING)
        season(d(y, 6, 1), SUMMER)
        holiday(fathers, fathers, FATHERS_DAY, SUMMER, SUMMER)
        holiday(d(y, 7, 4), d(y, 7, 4), JULY_4, SUMMER, SUMMER)
        season(d(y, 8, 31), SUMMER)
        season(d(y, 9, 1), AUTUMN)
        holiday(d(y, 10, 31), d(y, 10, 31), HALLOWEEN, AUTUMN, AUTUMN)
        holiday(thanksgiving, thanksgiving, THANKSGIVING, AUTUMN, AUTUMN)
        season(d(y, 11, 30), AUTUMN)
        season(d(y, 12, 1), WINTER)
        holiday(d(y, 12, 24), d(y, 12, 25), CHRISTMAS, WINTER, WINTER)
        holiday(d(y, 12, 31), d(y, 12, 31), NEW_YEAR, WINTER, NEW_YEAR)
    }

    @Test fun boundaries2026() = boundaries(2026, d(2026, 11, 26), d(2026, 4, 5), d(2026, 5, 10), d(2026, 6, 21))
    @Test fun boundaries2027() = boundaries(2027, d(2027, 11, 25), d(2027, 3, 28), d(2027, 5, 9), d(2027, 6, 20))
    @Test fun boundaries2028() = boundaries(2028, d(2028, 11, 23), d(2028, 4, 16), d(2028, 5, 14), d(2028, 6, 18))

    @Test fun mothersAndFathersDay2026() {
        season(d(2026, 5, 10), MOTHERS_DAY)
        season(d(2026, 6, 21), FATHERS_DAY)
    }

    @Test fun newYearCrossesTheYear() {
        for (y in 2026..2029) {
            season(d(y, 12, 30), WINTER)
            season(d(y, 12, 31), NEW_YEAR)
            season(d(y + 1, 1, 1), NEW_YEAR)
            season(d(y + 1, 1, 2), WINTER)
        }
    }

    @Test fun thanksgivingOnThe22nd() {
        // 2029: November 1 is a Thursday, so the fourth Thursday is the 22nd.
        assertEquals(d(2029, 11, 22), Seasons.thanksgiving(2029))
        holiday(d(2029, 11, 22), d(2029, 11, 22), THANKSGIVING, AUTUMN, AUTUMN)
    }

    @Test fun thanksgivingOnThe28th() {
        // 2030: November 1 is a Friday, so the fourth Thursday is the 28th.
        assertEquals(d(2030, 11, 28), Seasons.thanksgiving(2030))
        holiday(d(2030, 11, 28), d(2030, 11, 28), THANKSGIVING, AUTUMN, AUTUMN)
    }

    @Test fun easterNeverMeetsStPatricksButTheOrderWouldDecide() {
        // Easter falls March 22 to April 25, so never on March 17; Easter is tried first anyway.
        for (y in 1900..2200) assertTrue(Holidays.easter(y) >= d(y, 3, 22))
        assertTrue(Seasons.TABLE.indexOf(EASTER) < Seasons.TABLE.indexOf(ST_PATRICKS))
    }

    @Test fun birthdayOutranksEaster() {
        // Easter on March 26 happens (2062, for one): the birthday wins.
        val y = (2026..2200).first { Holidays.easter(it) == d(it, 3, 26) }
        val look = Seasons.lookOn(d(y, 3, 26))
        assertTrue(look.birthday)
        assertNull(look.season)
        assertNull(look.countdown)
        season(d(y, 3, 25), SPRING)
    }

    @Test fun birthday2027() {
        // Easter 2027 is March 28, two days after.
        assertEquals(d(2027, 3, 28), Holidays.easter(2027))
        assertTrue(Seasons.lookOn(d(2027, 3, 26)).birthday)
        season(d(2027, 3, 25), SPRING)
        season(d(2027, 3, 27), SPRING)
        season(d(2027, 3, 28), EASTER)
    }

    @Test fun birthdayOutranksAnySeasonInTheTable() {
        val everyDay = Season("Every day") { y -> d(y, 1, 1)..d(y, 12, 31) }
        val look = Seasons.lookOn(d(2027, 3, 26), listOf(everyDay))
        assertTrue(look.birthday)
        assertNull(look.season)
    }

    @Test fun birthdayEveryYearOnlyThatDay() {
        for (y in 2026..2030) {
            assertTrue(Seasons.lookOn(d(y, 3, 26)).birthday)
            assertFalse(Seasons.lookOn(d(y, 3, 25)).birthday)
            assertFalse(Seasons.lookOn(d(y, 3, 27)).birthday)
        }
    }

    @Test fun countdownMarch19Through25() {
        for (y in 2026..2028) {
            assertNull(Seasons.lookOn(d(y, 3, 18)).countdown)
            assertEquals(7, Seasons.lookOn(d(y, 3, 19)).countdown)
            assertEquals(3, Seasons.lookOn(d(y, 3, 23)).countdown)
            assertEquals(1, Seasons.lookOn(d(y, 3, 25)).countdown)
            assertNull(Seasons.lookOn(d(y, 3, 26)).countdown)
            assertNull(Seasons.lookOn(d(y, 3, 27)).countdown)
        }
    }

    @Test fun countdownKeepsTheSeasonOfTheDay() {
        val s = Seasons.lookOn(d(2027, 3, 23))
        assertEquals(SPRING.name, s.season?.name)
        assertEquals(3, s.countdown)
        // Easter 2008 was March 23: Easter and the countdown together.
        assertEquals(d(2008, 3, 23), Holidays.easter(2008))
        val e = Seasons.lookOn(d(2008, 3, 23))
        assertEquals(EASTER.name, e.season?.name)
        assertEquals(3, e.countdown)
    }

    @Test fun stPatricks2027AndTheCountdown() {
        season(d(2027, 3, 17), ST_PATRICKS)
        assertNull(Seasons.lookOn(d(2027, 3, 17)).countdown)
        season(d(2027, 3, 18), SPRING)
        assertEquals(7, Seasons.lookOn(d(2027, 3, 19)).countdown)
    }

    @Test fun everyDayHasASeason() {
        var date = d(2026, 1, 1)
        while (date < d(2031, 1, 1)) {
            val look = Seasons.lookOn(date)
            if (!look.birthday) assertNotNull("no season on $date", look.season)
            date = date.plusDays(1)
        }
    }

    @Test fun plainLookHasNothing() {
        val p = Seasons.Look.PLAIN
        assertNull(p.season)
        assertFalse(p.birthday)
        assertNull(p.countdown)
    }
}
