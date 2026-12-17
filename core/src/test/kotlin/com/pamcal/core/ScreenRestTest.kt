package com.pamcal.core

import com.pamcal.core.ScreenRest.AtNight
import com.pamcal.core.ScreenRest.LeftAlone
import com.pamcal.core.ScreenRest.Rest
import com.pamcal.core.ScreenRest.RestSettings
import com.pamcal.core.ScreenRest.decide
import com.pamcal.core.ScreenRest.isNight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class ScreenRestTest {

    private fun m(h: Int, min: Int = 0) = h * 60 + min
    private val dim = RestSettings()                                  // the defaults: Dim, 10 PM to 6 AM, stay bright
    private val off = RestSettings(atNight = AtNight.OFF)
    private val stayOn = RestSettings(atNight = AtNight.STAY_ON)
    private val long = 600.0                                          // ten hours untouched

    @Test fun defaultsAreDimTenToSixAndStayBright() {
        assertEquals(AtNight.DIM, RestSettings.DEFAULT.atNight)
        assertEquals(m(22), RestSettings.DEFAULT.nightStart)
        assertEquals(m(6), RestSettings.DEFAULT.nightEnd)
        assertEquals(LeftAlone.STAY_BRIGHT, RestSettings.DEFAULT.leftAlone)
    }

    // --------------------------------------------------------------- night

    @Test fun nightCrossingMidnight() {
        assertFalse(isNight(m(21, 59), m(22), m(6)))
        assertTrue(isNight(m(22), m(22), m(6)))          // start is night
        assertTrue(isNight(m(23, 59), m(22), m(6)))
        assertTrue(isNight(0, m(22), m(6)))               // midnight
        assertTrue(isNight(m(3), m(22), m(6)))
        assertTrue(isNight(m(5, 59), m(22), m(6)))
        assertFalse(isNight(m(6), m(22), m(6)))           // end is day
        assertFalse(isNight(m(12), m(22), m(6)))
    }

    @Test fun nightWithinOneDay() {
        assertFalse(isNight(m(0, 59), m(1), m(5)))
        assertTrue(isNight(m(1), m(1), m(5)))
        assertTrue(isNight(m(4, 59), m(1), m(5)))
        assertFalse(isNight(m(5), m(1), m(5)))
        assertFalse(isNight(m(23), m(1), m(5)))
    }

    @Test fun nightStartingAtMidnightAndEndingAtMidnight() {
        assertTrue(isNight(0, 0, m(6)))
        assertFalse(isNight(m(23, 59), 0, m(6)))
        assertTrue(isNight(m(23, 59), m(20), 0))
        assertFalse(isNight(0, m(20), 0))
    }

    @Test fun startEqualToEndIsNever() {
        for (t in 0 until ScreenRest.MINUTES_PER_DAY step 7) {
            assertFalse(isNight(t, m(22), m(22)))
            assertFalse(isNight(t, 0, 0))
        }
        assertEquals(Rest.BRIGHT, decide(m(22), dim.copy(nightEnd = m(22)), long, true))
    }

    @Test fun dimAtNightStartAndBrightAtNightEnd() {
        assertEquals(Rest.BRIGHT, decide(m(21, 59), dim, long, true))
        assertEquals(Rest.DIM, decide(m(22), dim, long, true))
        assertEquals(Rest.DIM, decide(m(2), dim, long, true))
        assertEquals(Rest.DIM, decide(m(5, 59), dim, long, true))
        assertEquals(Rest.BRIGHT, decide(m(6), dim, long, true))
    }

    @Test fun offAtNight() {
        assertEquals(Rest.OFF, decide(m(22), off, long, true))
        assertEquals(Rest.OFF, decide(m(3), off, long, true))
        assertEquals(Rest.BRIGHT, decide(m(6), off, long, true))
    }

    @Test fun stayOnNeverRestsAtNight() {
        for (t in 0 until ScreenRest.MINUTES_PER_DAY step 30) assertEquals(Rest.BRIGHT, decide(t, stayOn, long, true))
    }

    @Test fun nightWaitsTwoMinutesAfterATouch() {
        assertEquals(Rest.BRIGHT, decide(m(23), off, 0.0, true))
        assertEquals(Rest.BRIGHT, decide(m(23), off, 1.99, true))
        assertEquals(Rest.OFF, decide(m(23), off, 2.0, true))
        assertEquals(Rest.BRIGHT, decide(m(23), dim, 1.5, true))
        assertEquals(Rest.DIM, decide(m(23), dim, 2.5, true))
    }

    @Test fun nightStartingWhileSomeoneUsesItWaitsForThemToStop() {
        // Touched at 9:59 PM: at 10:00 it is night, but only one minute has passed.
        assertEquals(Rest.BRIGHT, decide(m(22), dim, 1.0, true))
        assertEquals(Rest.DIM, decide(m(22, 1), dim, 2.0, true))
    }

    @Test fun aDoubtfulClockSkipsTheNightRule() {
        assertEquals(Rest.BRIGHT, decide(m(23), off, long, false))
        assertEquals(Rest.BRIGHT, decide(m(23), dim, long, false))
        // The left alone rule needs no clock.
        assertEquals(Rest.DIM, decide(m(23), off.copy(leftAlone = LeftAlone.DIM_15), long, false))
    }

    // ---------------------------------------------------------- left alone

    @Test fun leftAloneFifteenMinutes() {
        val s = stayOn.copy(leftAlone = LeftAlone.DIM_15)
        assertEquals(Rest.BRIGHT, decide(m(12), s, 14.9, true))
        assertEquals(Rest.DIM, decide(m(12), s, 15.0, true))
        assertEquals(Rest.DIM, decide(m(12), s, long, true))
    }

    @Test fun leftAloneOneHour() {
        val s = stayOn.copy(leftAlone = LeftAlone.DIM_60)
        assertEquals(Rest.BRIGHT, decide(m(12), s, 59.0, true))
        assertEquals(Rest.DIM, decide(m(12), s, 60.0, true))
    }

    @Test fun stayBrightNeverDimsByDay() {
        assertEquals(Rest.BRIGHT, decide(m(12), dim, 10_000.0, true))
        assertEquals(Rest.BRIGHT, decide(m(12), dim, 10_000.0, false))
    }

    @Test fun afterAWakeItRestsAgainAfterTwoMinutes() {
        val s = stayOn.copy(leftAlone = LeftAlone.DIM_60)
        assertEquals(Rest.BRIGHT, decide(m(12), s, 1.0, true, woken = true))
        assertEquals(Rest.DIM, decide(m(12), s, 2.0, true, woken = true))
        assertEquals(Rest.BRIGHT, decide(m(12), s, 2.0, true, woken = false))
        // At night it is two minutes anyway.
        assertEquals(Rest.OFF, decide(m(1), off, 2.0, true, woken = true))
        // Stay bright stays bright, woken or not.
        assertEquals(Rest.BRIGHT, decide(m(12), stayOn, 2.0, true, woken = true))
    }

    @Test fun nightOffOutranksLeftAloneDim() {
        val s = off.copy(leftAlone = LeftAlone.DIM_15)
        assertEquals(Rest.OFF, decide(m(23), s, long, true))
        assertEquals(Rest.DIM, decide(m(12), s, long, true))
        // Bright at night end only when left alone does not hold it dim.
        assertEquals(Rest.DIM, decide(m(6), s, long, true))
    }

    // ------------------------------------------------------------ the clock

    @Test fun localTimeAndZonedOverloadsAgree() {
        assertEquals(Rest.DIM, decide(LocalTime.of(22, 0), dim, long, true))
        assertEquals(Rest.BRIGHT, decide(LocalTime.of(21, 59, 59), dim, long, true))
        val chicago = ZoneId.of("America/Chicago")
        assertEquals(Rest.DIM, decide(ZonedDateTime.of(2026, 12, 16, 23, 30, 0, 0, chicago), dim, long, true))
    }

    @Test fun daylightSavingSpringForward() {
        // March 14, 2027 in Chicago: 2:00 AM jumps to 3:00 AM. A night of 1:30 to 3:00 is
        // half an hour long on the wall clock that day; the rule follows the wall clock.
        val chicago = ZoneId.of("America/Chicago")
        val s = off.copy(nightStart = m(1, 30), nightEnd = m(3))
        val before = ZonedDateTime.of(LocalDateTime.of(2027, 3, 14, 1, 59), chicago)
        val after = before.plusMinutes(1)                       // 3:00 AM CDT
        assertEquals(LocalTime.of(3, 0), after.toLocalTime())
        assertEquals(Rest.OFF, decide(before, s, long, true))
        assertEquals(Rest.BRIGHT, decide(after, s, long, true))
        // The default night spans the jump and stays night all through it.
        var t = ZonedDateTime.of(LocalDateTime.of(2027, 3, 13, 22, 0), chicago)
        val end = ZonedDateTime.of(LocalDateTime.of(2027, 3, 14, 6, 0), chicago)
        assertEquals(Duration.ofHours(7), Duration.between(t, end))
        while (t < end) { assertEquals("$t", Rest.DIM, decide(t, dim, long, true)); t = t.plusMinutes(10) }
        assertEquals(Rest.BRIGHT, decide(end, dim, long, true))
    }

    @Test fun daylightSavingFallBack() {
        // November 7, 2027 in Chicago: 2:00 AM CDT goes back to 1:00 AM CST. The default
        // night is nine real hours that day, and every minute of it is night.
        val chicago = ZoneId.of("America/Chicago")
        var t = ZonedDateTime.of(LocalDateTime.of(2027, 11, 6, 22, 0), chicago)
        val end = ZonedDateTime.of(LocalDateTime.of(2027, 11, 7, 6, 0), chicago)
        assertEquals(Duration.ofHours(9), Duration.between(t, end))
        while (t < end) { assertEquals("$t", Rest.OFF, decide(t, off, long, true)); t = t.plusMinutes(10) }
        assertEquals(Rest.BRIGHT, decide(end, off, long, true))
        // 1:30 AM happens twice; both are inside a 1:00 to 2:00 night.
        val s = off.copy(nightStart = m(1), nightEnd = m(2))
        val first = ZonedDateTime.of(LocalDateTime.of(2027, 11, 7, 1, 30), chicago).withEarlierOffsetAtOverlap()
        val second = first.withLaterOffsetAtOverlap()
        assertEquals(Duration.ofHours(1), Duration.between(first, second))
        assertEquals(Rest.OFF, decide(first, s, long, true))
        assertEquals(Rest.OFF, decide(second, s, long, true))
    }

    // --------------------------------------------------------------- steps

    @Test fun stepsWrapRoundTheDay() {
        assertEquals(m(22, 30), ScreenRest.step(m(22), 1))
        assertEquals(m(21, 30), ScreenRest.step(m(22), -1))
        assertEquals(0, ScreenRest.step(m(23, 30), 1))
        assertEquals(m(23, 30), ScreenRest.step(0, -1))
    }
}
