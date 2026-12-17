package com.pamcal.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)

private fun plan(
    id: Long,
    start: LocalDate,
    text: String = "Plan $id",
    end: LocalDate? = null,
    time: Int? = null,
    repeat: Repeat = Repeat.NONE,
    position: Int = 0,
) = Plan(id, start, end, time, text, repeat, position)

private val NO_SKIPS = emptyMap<Long, Set<LocalDate>>()

private fun grid(year: Int, month: Int, weekStart: DayOfWeek = DayOfWeek.SUNDAY, plans: List<Plan> = emptyList(),
                 skips: Map<Long, Set<LocalDate>> = NO_SKIPS, today: LocalDate = d(2026, 12, 15), holidays: Boolean = true) =
    MonthGrid.build(year, month, today, weekStart, plans, skips, holidays)

class MonthGridTest {
    @Test
    fun december2026StartsOnTuesdayWithFiveRows() {
        val g = grid(2026, 12)
        assertEquals(5, g.rows)
        assertEquals(35, g.days.size)
        assertEquals(d(2026, 11, 29), g.days[0].date)
        assertEquals(DayOfWeek.SUNDAY, g.columns[0])
        val first = g.days.first { it.inMonth }
        assertEquals(d(2026, 12, 1), first.date)
        assertEquals(2, g.days.indexOf(first)) // Sunday, Monday, then Tuesday
        assertEquals(DayOfWeek.TUESDAY, first.date.dayOfWeek)
    }

    @Test
    fun august2026HasSixRowsAndFebruary2026HasFour() {
        assertEquals(6, grid(2026, 8).rows)
        assertEquals(42, grid(2026, 8).days.size)
        assertEquals(4, grid(2026, 2).rows)
        assertEquals(d(2026, 2, 1), grid(2026, 2).days[0].date) // Feb 1 2026 is a Sunday
    }

    @Test
    fun theSameMonthsWithTheWeekStartingOnMonday() {
        val dec = grid(2026, 12, DayOfWeek.MONDAY)
        assertEquals(5, dec.rows)
        assertEquals(DayOfWeek.MONDAY, dec.columns[0])
        assertEquals(DayOfWeek.SUNDAY, dec.columns[6])
        assertEquals(d(2026, 11, 30), dec.days[0].date)
        assertEquals(1, dec.days.indexOf(dec.days.first { it.inMonth })) // Tuesday is the second column
        assertEquals(6, grid(2026, 8, DayOfWeek.MONDAY).rows) // Aug 1 is a Saturday: lead of 5, 36 boxes need six rows
        assertEquals(5, grid(2026, 2, DayOfWeek.MONDAY).rows) // Feb 1 is a Sunday: lead of 6, 34 boxes
    }

    @Test
    fun otherMonthDaysCarryNothing() {
        val p = plan(1, d(2026, 11, 29), "Nov" , repeat = Repeat.WEEK)
        val g = grid(2026, 12, plans = listOf(p))
        val faint = g.days[0]
        assertFalse(faint.inMonth)
        assertTrue(faint.plans.isEmpty() && faint.ribbons.isEmpty())
        assertNull(faint.holiday)
    }

    @Test
    fun todayAndPastAreMarked() {
        val g = grid(2026, 12, today = d(2026, 12, 15))
        val cells = g.days.filter { it.inMonth }.associateBy { it.date.dayOfMonth }
        assertTrue(cells[15]!!.isToday)
        assertFalse(cells[15]!!.isPast)
        assertTrue(cells[14]!!.isPast)
        assertFalse(cells[16]!!.isPast)
        assertEquals(1, g.days.count { it.isToday })
    }

    @Test
    fun holidaysCanBeTurnedOffAndAreNeverOnFaintDays() {
        val on = grid(2026, 12).days.filter { it.holiday != null }.map { it.date.dayOfMonth }
        assertEquals(listOf(24, 25, 31), on)
        assertTrue(grid(2026, 12, holidays = false).days.all { it.holiday == null })
        // Jan 1 2027 shows in December's last row as a faint box: no holiday there.
        val last = grid(2026, 12).days.last()
        assertEquals(d(2027, 1, 2), last.date)
    }

    @Test
    fun fourDayPlanFromDec24GivesARibbonOn24To27WithWordsOn24And27() {
        val p = plan(7, d(2026, 12, 24), "Kids visiting", end = d(2026, 12, 27))
        val g = grid(2026, 12, plans = listOf(p))
        val cells = g.days.filter { it.inMonth }.associateBy { it.date.dayOfMonth }
        for (day in 1..31) {
            val r = cells[day]!!.ribbons
            if (day in 24..27) assertEquals("day $day", 1, r.size) else assertTrue("day $day", r.isEmpty())
        }
        val shows = (24..27).filter { cells[it]!!.ribbons.single().showsText }
        assertEquals(listOf(24, 27), shows) // Sunday the 27th starts a new week row
        assertEquals(DayOfWeek.SUNDAY, d(2026, 12, 27).dayOfWeek)
        val first = cells[24]!!.ribbons.single()
        assertTrue(first.isStart); assertFalse(first.isEnd)
        assertEquals(3, first.runLength) // 24, 25, 26 to the end of the row
        assertTrue(cells[27]!!.ribbons.single().isEnd)
        assertEquals(1, cells[27]!!.ribbons.single().runLength)
        assertEquals(d(2026, 12, 27), first.through)
        assertTrue(cells[24]!!.plans.isEmpty())
    }

    @Test
    fun ribbonSlotsAreStableAcrossBoxes() {
        val a = plan(1, d(2026, 12, 22), "A", end = d(2026, 12, 25))
        val b = plan(2, d(2026, 12, 23), "B", end = d(2026, 12, 24))
        val g = grid(2026, 12, plans = listOf(b, a))
        val cells = g.days.filter { it.inMonth }.associateBy { it.date.dayOfMonth }
        assertEquals(listOf(1L), cells[22]!!.ribbons.map { it.planId })
        assertEquals(listOf(1L, 2L), cells[23]!!.ribbons.map { it.planId })
        assertEquals(listOf(1L, 2L), cells[24]!!.ribbons.map { it.planId })
        assertEquals(listOf(1L), cells[25]!!.ribbons.map { it.planId })
    }

    @Test
    fun aRunThatPassesTheEndOfTheMonthStopsAtTheLastBox() {
        val p = plan(1, d(2026, 12, 30), "NYE trip", end = d(2027, 1, 2))
        val g = grid(2026, 12, plans = listOf(p))
        val cells = g.days.filter { it.inMonth }.associateBy { it.date.dayOfMonth }
        assertEquals(2, cells[30]!!.ribbons.single().runLength)
        assertFalse(cells[31]!!.ribbons.single().isEnd)
        assertTrue(g.days.last().ribbons.isEmpty())
    }

    @Test
    fun aRunThatStartedLastMonthShowsItsWordsOnTheFirst() {
        val p = plan(1, d(2026, 11, 28), "Cruise", end = d(2026, 12, 3))
        val cells = grid(2026, 12, plans = listOf(p)).days.filter { it.inMonth }.associateBy { it.date.dayOfMonth }
        assertTrue(cells[1]!!.ribbons.single().showsText)
        assertFalse(cells[1]!!.ribbons.single().isStart)
        assertFalse(cells[2]!!.ribbons.single().showsText)
        assertTrue(cells[3]!!.ribbons.single().isEnd)
    }

    @Test
    fun plansInABoxAreNoTimeFirstThenTimedInOrder() {
        val day = d(2026, 12, 18)
        val plans = listOf(
            plan(1, day, "late", time = 17 * 60, position = 0),
            plan(2, day, "second plain", position = 2),
            plan(3, day, "early", time = 9 * 60 + 30, position = 1),
            plan(4, day, "first plain", position = 1),
        )
        val cell = grid(2026, 12, plans = plans).days.first { it.date == day }
        assertEquals(listOf("first plain", "second plain", "early", "late"), cell.plans.map { it.text })
    }
}

class HolidaysTest {
    @Test
    fun thanksgiving2026IsNovember26() = assertEquals(d(2026, 11, 26), Holidays.forYear(2026).entries.first { it.value == listOf("Thanksgiving") }.key)

    @Test
    fun easter2027IsMarch28() = assertEquals(d(2027, 3, 28), Holidays.easter(2027))

    @Test
    fun knownEasters() {
        assertEquals(d(2024, 3, 31), Holidays.easter(2024))
        assertEquals(d(2025, 4, 20), Holidays.easter(2025))
        assertEquals(d(2026, 4, 5), Holidays.easter(2026))
        assertEquals(d(2038, 4, 25), Holidays.easter(2038))
        assertEquals(d(2285, 3, 22), Holidays.easter(2285))
    }

    @Test
    fun theWholePrintedList2026() {
        val all = Holidays.forYear(2026).mapValues { it.value.single() }
        val expected = mapOf(
            d(2026, 1, 1) to "New Year's Day",
            d(2026, 1, 19) to "M.L. King Day",
            d(2026, 2, 14) to "Valentine's Day",
            d(2026, 2, 16) to "Presidents' Day",
            d(2026, 3, 17) to "St. Patrick's Day",
            d(2026, 3, 26) to "Cameron's Birthday",
            d(2026, 4, 5) to "Easter",
            d(2026, 5, 10) to "Mother's Day",
            d(2026, 5, 25) to "Memorial Day",
            d(2026, 6, 19) to "Juneteenth",
            d(2026, 6, 21) to "Father's Day",
            d(2026, 7, 4) to "Independence Day",
            d(2026, 9, 7) to "Labor Day",
            d(2026, 10, 12) to "Columbus Day",
            d(2026, 10, 31) to "Halloween",
            d(2026, 11, 11) to "Veterans Day",
            d(2026, 11, 26) to "Thanksgiving",
            d(2026, 12, 24) to "Christmas Eve",
            d(2026, 12, 25) to "Christmas Day",
            d(2026, 12, 31) to "New Year's Eve",
        )
        assertEquals(expected, all)
    }

    @Test
    fun fatherDayAndJuneteenthShareAJune19InSomeYears() {
        // June 19 2022 was a Sunday: the third Sunday.
        assertEquals("Father's Day", Holidays.on(d(2022, 6, 19)))
        assertEquals(listOf("Father's Day", "Juneteenth"), Holidays.namesOn(d(2022, 6, 19)))
    }

    @Test
    fun stPatricksAndTheBirthdayArePrintedEveryYear() {
        for (y in listOf(2026, 2027, 2030)) {
            assertEquals("St. Patrick's Day", Holidays.on(d(y, 3, 17)))
            assertEquals(Holidays.CAMERONS_BIRTHDAY, Holidays.on(d(y, 3, 26)))
        }
        // The month the phone page and the frame both read has them.
        val march = MonthGrid.build(2027, 3, d(2027, 3, 1), java.time.DayOfWeek.SUNDAY, emptyList(), emptyMap(), true)
        assertEquals("Cameron's Birthday", march.days.first { it.date == d(2027, 3, 26) }.holiday)
        assertEquals("St. Patrick's Day", Recurrence.itemsOn(d(2027, 3, 17), emptyList(), emptyMap(), true).holiday)
        assertNull(Recurrence.itemsOn(d(2027, 3, 17), emptyList(), emptyMap(), false).holiday)
    }

    @Test
    fun easterOnTheBirthdayPrintsEasterFirst() {
        val y = (2026..2300).first { Holidays.easter(it) == d(it, 3, 26) }
        assertEquals(listOf("Easter", "Cameron's Birthday"), Holidays.namesOn(d(y, 3, 26)))
        assertEquals("Easter", Holidays.on(d(y, 3, 26)))
    }

    @Test
    fun notEveryDayHasOne() = assertNull(Holidays.on(d(2026, 12, 18)))
}

class RecurrenceTest {
    private fun on(date: LocalDate, plans: List<Plan>, skips: Map<Long, Set<LocalDate>> = NO_SKIPS) =
        Recurrence.itemsOn(date, plans, skips).plans.map { it.planId }

    @Test
    fun aYearlyPlanWrittenIn2026ShowsIn2027() {
        val p = plan(1, d(2026, 12, 18), "Anniversary", repeat = Repeat.YEAR)
        assertEquals(listOf(1L), on(d(2027, 12, 18), listOf(p)))
        assertEquals(listOf(1L), on(d(2040, 12, 18), listOf(p)))
        assertTrue(on(d(2025, 12, 18), listOf(p)).isEmpty()) // none before it
        assertTrue(on(d(2027, 12, 19), listOf(p)).isEmpty())
    }

    @Test
    fun aWeeklyPlanShowsOnEveryMatchingWeekdayAfterItsStartAndNoneBefore() {
        val p = plan(1, d(2026, 12, 18), repeat = Repeat.WEEK)
        for (k in 0..60) assertEquals(listOf(1L), on(d(2026, 12, 18).plusDays(7L * k), listOf(p)))
        for (k in 1..60) assertTrue(on(d(2026, 12, 18).minusDays(7L * k), listOf(p)).isEmpty())
        assertTrue(on(d(2026, 12, 19), listOf(p)).isEmpty())
        // Across a daylight saving change nothing moves: dates are not instants.
        assertEquals(listOf(1L), on(d(2027, 3, 19), listOf(p)))
    }

    @Test
    fun everyTwoWeeksSkipsTheWeekBetween() {
        val p = plan(1, d(2026, 12, 18), repeat = Repeat.TWO_WEEKS)
        assertEquals(listOf(1L), on(d(2027, 1, 1), listOf(p)))
        assertTrue(on(d(2026, 12, 25), listOf(p)).isEmpty())
        assertTrue(on(d(2026, 12, 4), listOf(p)).isEmpty())
    }

    @Test
    fun aSkippedDayIsMissingAndTheRestRemain() {
        val p = plan(1, d(2026, 12, 4), repeat = Repeat.WEEK)
        val skips = mapOf(1L to setOf(d(2026, 12, 18)))
        assertTrue(on(d(2026, 12, 18), listOf(p), skips).isEmpty())
        assertEquals(listOf(1L), on(d(2026, 12, 11), listOf(p), skips))
        assertEquals(listOf(1L), on(d(2026, 12, 25), listOf(p), skips))
        // Another plan's skip does not touch this one.
        assertEquals(listOf(1L), on(d(2026, 12, 18), listOf(p), mapOf(2L to setOf(d(2026, 12, 18)))))
    }

    @Test
    fun aMonthlyPlanOnJanuary31ShowsOnFebruary28Of2027() {
        val p = plan(1, d(2027, 1, 31), repeat = Repeat.MONTH)
        assertEquals(listOf(1L), on(d(2027, 2, 28), listOf(p)))
        assertTrue(on(d(2027, 2, 27), listOf(p)).isEmpty())
        assertEquals(listOf(1L), on(d(2027, 3, 31), listOf(p)))
        assertEquals(listOf(1L), on(d(2027, 4, 30), listOf(p)))
        assertTrue(on(d(2027, 4, 29), listOf(p)).isEmpty())
        assertEquals(listOf(1L), on(d(2028, 2, 29), listOf(p))) // leap year: the 29th
        assertTrue(on(d(2027, 1, 30), listOf(p)).isEmpty())
    }

    @Test
    fun aMonthlyPlanNeverShowsBeforeItsStart() {
        val p = plan(1, d(2026, 12, 18), repeat = Repeat.MONTH)
        assertTrue(on(d(2026, 11, 18), listOf(p)).isEmpty())
        assertEquals(listOf(1L), on(d(2027, 1, 18), listOf(p)))
        // Start on the 31st in a short month's neighbour: Jan 31 2027 start, nothing on Jan 30.
    }

    @Test
    fun aYearlyPlanOnFebruary29FallsOnFebruary28InOtherYears() {
        val p = plan(1, d(2028, 2, 29), repeat = Repeat.YEAR)
        assertEquals(listOf(1L), on(d(2029, 2, 28), listOf(p)))
        assertTrue(on(d(2029, 3, 1), listOf(p)).isEmpty())
        assertEquals(listOf(1L), on(d(2032, 2, 29), listOf(p)))
        assertTrue(on(d(2032, 2, 28), listOf(p)).isEmpty())
    }

    @Test
    fun aYearlyRunRepeatsTheWholeRunAcrossNewYear() {
        val p = plan(1, d(2026, 12, 30), "Ski trip", end = d(2027, 1, 2), repeat = Repeat.YEAR)
        val items = Recurrence.itemsOn(d(2028, 1, 1), listOf(p), NO_SKIPS)
        val r = items.ribbons.single()
        assertEquals(d(2028, 1, 2), r.through)
        assertFalse(r.isStart)
        assertTrue(Recurrence.itemsOn(d(2027, 12, 30), listOf(p), NO_SKIPS).ribbons.single().isStart)
        assertTrue(Recurrence.itemsOn(d(2028, 1, 3), listOf(p), NO_SKIPS).ribbons.isEmpty())
    }

    @Test
    fun erasingOneDayOfARunErasesThatYearsRibbonOnly() {
        val p = plan(1, d(2026, 12, 24), end = d(2026, 12, 27), repeat = Repeat.YEAR)
        val skips = mapOf(1L to setOf(d(2027, 12, 25)))
        assertTrue(Recurrence.itemsOn(d(2027, 12, 24), listOf(p), skips).ribbons.isEmpty())
        assertTrue(Recurrence.itemsOn(d(2027, 12, 27), listOf(p), skips).ribbons.isEmpty())
        assertEquals(1, Recurrence.itemsOn(d(2028, 12, 24), listOf(p), skips).ribbons.size)
        assertEquals(1, Recurrence.itemsOn(d(2026, 12, 24), listOf(p), skips).ribbons.size)
    }

    @Test
    fun aPlainPlanShowsOnItsDayOnly() {
        val p = plan(1, d(2026, 12, 18))
        assertEquals(listOf(1L), on(d(2026, 12, 18), listOf(p)))
        assertTrue(on(d(2026, 12, 25), listOf(p)).isEmpty())
        assertTrue(on(d(2026, 12, 17), listOf(p)).isEmpty())
    }

    @Test
    fun holidayAppearsOnTheDayItemsAndCanBeHidden() {
        assertEquals("Christmas Day", Recurrence.itemsOn(d(2026, 12, 25), emptyList(), NO_SKIPS).holiday)
        assertNull(Recurrence.itemsOn(d(2026, 12, 25), emptyList(), NO_SKIPS, showHolidays = false).holiday)
    }
}

class ComingUpTest {
    @Test
    fun onDecember30ItReachesIntoJanuary() {
        val plans = listOf(
            plan(1, d(2026, 12, 31), "NYE party"),
            plan(2, d(2027, 1, 5), "Dentist"),
            plan(3, d(2027, 1, 20), "Taxes"),
            plan(4, d(2026, 12, 29), "Yesterday"),
            plan(5, d(2026, 12, 30), "Today"),
        )
        val up = ComingUp.build(d(2026, 12, 30), plans, NO_SKIPS, 3)
        assertEquals(listOf(d(2026, 12, 31), d(2027, 1, 5), d(2027, 1, 20)), up.map { it.date })
        assertEquals(listOf("NYE party"), up[0].plans.map { it.text })
    }

    @Test
    fun limitStopsTheList() {
        val plans = (1..10).map { plan(it.toLong(), d(2026, 12, 15).plusDays(it.toLong())) }
        assertEquals(4, ComingUp.build(d(2026, 12, 15), plans, NO_SKIPS, 4).size)
        assertTrue(ComingUp.build(d(2026, 12, 15), plans, NO_SKIPS, 0).isEmpty())
    }

    @Test
    fun repeatsAppearAndSkipsAreHonored() {
        val p = plan(1, d(2026, 12, 4), "Yoga", repeat = Repeat.WEEK)
        val skips = mapOf(1L to setOf(d(2026, 12, 18)))
        val up = ComingUp.build(d(2026, 12, 15), listOf(p), skips, 3)
        assertEquals(listOf(d(2026, 12, 25), d(2027, 1, 1), d(2027, 1, 8)), up.map { it.date })
    }

    @Test
    fun aRunIsListedOnItsFirstDayOnlyAndFirst() {
        val run = plan(1, d(2026, 12, 24), "Kids visiting", end = d(2026, 12, 27))
        val other = plan(2, d(2026, 12, 24), "Church", time = 17 * 60)
        val up = ComingUp.build(d(2026, 12, 15), listOf(other, run), NO_SKIPS, 5)
        assertEquals(listOf(d(2026, 12, 24)), up.map { it.date })
        assertEquals(listOf("Kids visiting", "Church"), up[0].plans.map { it.text })
        // Already under way on the next day: not listed again.
        val later = ComingUp.build(d(2026, 12, 24), listOf(other, run), NO_SKIPS, 5)
        assertTrue(later.isEmpty())
    }

    @Test
    fun aYearlyPlanIsListedOnlyWhenItsDayIsInTheWindow() {
        val p = plan(1, d(2020, 1, 20), "Birthday", repeat = Repeat.YEAR)
        // 36 days away: not in one month, in three.
        assertTrue(ComingUp.build(d(2026, 12, 15), listOf(p), NO_SKIPS, 3).isEmpty())
        assertEquals(listOf(d(2027, 1, 20)), ComingUp.build(d(2026, 12, 15), listOf(p), NO_SKIPS, 3, ComingUp.Span.THREE_MONTHS).map { it.date })
        // Almost a year away is never listed now.
        val q = plan(2, d(2020, 12, 14), "Anniversary", repeat = Repeat.YEAR)
        assertTrue(ComingUp.build(d(2026, 12, 15), listOf(q), NO_SKIPS, 3, ComingUp.Span.THREE_MONTHS).isEmpty())
    }

    // ------------------------------------------------- how far ahead it looks

    /** One plan on each of the next 120 days. */
    private fun daily(today: LocalDate) = (1..120L).map { plan(it, today.plusDays(it), "Day $it") }

    private fun listed(today: LocalDate, span: ComingUp.Span) =
        ComingUp.build(today, daily(today), NO_SKIPS, 1000, span).map { it.date }

    @Test
    fun eachSpanEndsOnItsLastDay() {
        val today = d(2026, 12, 16)
        for ((span, days) in listOf(ComingUp.Span.WEEK to 7, ComingUp.Span.TWO_WEEKS to 14, ComingUp.Span.MONTH to 30, ComingUp.Span.THREE_MONTHS to 90)) {
            val days2 = listed(today, span)
            assertEquals("$span first", today.plusDays(1), days2.first())
            assertEquals("$span last included", today.plusDays(days.toLong()), days2.last())
            assertEquals("$span count", days, days2.size)
            assertFalse("$span first excluded", today.plusDays(days + 1L) in days2)
        }
        assertEquals(d(2026, 12, 23), ComingUp.window(today, ComingUp.Span.WEEK).endInclusive)
        assertEquals(d(2026, 12, 30), ComingUp.window(today, ComingUp.Span.TWO_WEEKS).endInclusive)
        assertEquals(d(2027, 1, 15), ComingUp.window(today, ComingUp.Span.MONTH).endInclusive)
        assertEquals(d(2027, 3, 16), ComingUp.window(today, ComingUp.Span.THREE_MONTHS).endInclusive)
        assertEquals(ComingUp.Span.MONTH, ComingUp.Span.DEFAULT)
    }

    @Test
    fun oneMonthIsThirtyDaysNotTheRestOfTheMonth() {
        // On the 30th "the rest of the month" would be one day; 30 days reaches January 29.
        val w = ComingUp.window(d(2026, 12, 30), ComingUp.Span.MONTH)
        assertEquals(d(2026, 12, 31), w.start)
        assertEquals(d(2027, 1, 29), w.endInclusive)
        // Month end: January 31 plus a week is February 7.
        assertEquals(d(2027, 2, 7), ComingUp.window(d(2027, 1, 31), ComingUp.Span.WEEK).endInclusive)
    }

    @Test
    fun theWindowCrossesTheYearEndAndALeapDay() {
        val plans = listOf(plan(1, d(2027, 1, 6), "In"), plan(2, d(2027, 1, 7), "Out"))
        assertEquals(listOf(d(2027, 1, 6)), ComingUp.build(d(2026, 12, 30), plans, NO_SKIPS, 5, ComingUp.Span.WEEK).map { it.date })
        // 2028 is a leap year: from February 22 a week ends on February 29, which is listed; March 1 is not.
        val leap = listOf(plan(1, d(2028, 2, 29), "Leap"), plan(2, d(2028, 3, 1), "March"))
        assertEquals(d(2028, 2, 29), ComingUp.window(d(2028, 2, 22), ComingUp.Span.WEEK).endInclusive)
        assertEquals(listOf(d(2028, 2, 29)), ComingUp.build(d(2028, 2, 22), leap, NO_SKIPS, 5, ComingUp.Span.WEEK).map { it.date })
        // Thirty days from February 1 of a leap year is March 2 (29 days in February).
        assertEquals(d(2028, 3, 2), ComingUp.window(d(2028, 2, 1), ComingUp.Span.MONTH).endInclusive)
    }

    @Test
    fun aWeeklyPlanIsListedOncePerWeekInTheWindowAndTheCapHolds() {
        val p = plan(1, d(2026, 12, 4), "Yoga", repeat = Repeat.WEEK)
        // Fridays: December 18 and 25, January 1 and 8 (the window ends Thursday, January 14).
        assertEquals(4, ComingUp.build(d(2026, 12, 15), listOf(p), NO_SKIPS, 12).size)
        assertEquals(13, ComingUp.build(d(2026, 12, 15), listOf(p), NO_SKIPS, 100, ComingUp.Span.THREE_MONTHS).size)
        // The calendar asks for 12 rows at most; that cap holds with any span.
        assertEquals(12, ComingUp.build(d(2026, 12, 15), listOf(p), NO_SKIPS, 12, ComingUp.Span.THREE_MONTHS).size)
        assertEquals(12, ComingUp.build(d(2026, 12, 15), daily(d(2026, 12, 15)), NO_SKIPS, 12).size)
    }

    // ------------------------------------------------- the month label

    @Test
    fun aDayInAnotherMonthNamesItsMonth() {
        val today = d(2026, 12, 16)
        assertNull(ComingUp.monthLabel(d(2026, 12, 17), today))
        assertNull(ComingUp.monthLabel(d(2026, 12, 31), today))
        assertEquals("JAN", ComingUp.monthLabel(d(2027, 1, 1), today))
        assertEquals("MAR", ComingUp.monthLabel(d(2027, 3, 16), today))
        // The year only past eleven months, which no span reaches.
        assertEquals("NOV", ComingUp.monthLabel(d(2027, 11, 16), today))
        assertEquals("NOV 2027", ComingUp.monthLabel(d(2027, 11, 17), today))
        assertEquals("FEB", ComingUp.monthLabel(d(2027, 2, 1), d(2027, 1, 31)))
    }

    @Test
    fun holidaysAreNotListed() {
        assertTrue(ComingUp.build(d(2026, 12, 15), listOf(plan(1, d(2020, 1, 1))), NO_SKIPS, 5).isEmpty())
    }
}

class CellFitTest {
    // A fake measurer: a plan is as many lines as it has 10-character chunks. widthPx is ignored.
    private val measurer = TextMeasurer { text, _, lead -> maxOf(1, (text.length + lead + 9) / 10) }
    private val metrics = CellMetrics(planLinePx = 32, planGapPx = 8, morePx = 31, ribbonPx = 42, holidayLinePx = 26, maxRibbons = 2)

    private fun cell(plans: List<DayPlan>, ribbons: List<RibbonPart> = emptyList(), holiday: String? = null) =
        DayCell(d(2026, 12, 18), true, false, false, holiday, ribbons, plans)

    private fun dp(id: Long, text: String, time: Int? = null) = DayPlan(id, text, time, Repeat.NONE)

    private fun rib(id: Long) = RibbonPart(id, "R$id", true, true, true, 1, d(2026, 12, 18))

    @Test
    fun threePlansInRoomForTwoGivesOnePlanAndTwoMore() {
        // line 10 chars: plan 2 needs two lines. All three: 32 + 8 + 64 + 8 + 32 = 144. Room for "two".
        val c = cell(listOf(dp(1, "Dentist"), dp(2, "Bake cookies now!"), dp(3, "Call")))
        val out = CellFit.fit(c, 170, 100, metrics, measurer)
        assertEquals(listOf(1L), out.plans.map { it.plan.planId })
        assertEquals(1, out.plans.single().maxLines)
        assertEquals(2, out.hiddenCount)
    }

    @Test
    fun everythingThatFitsShowsWithNoMoreLine() {
        val c = cell(listOf(dp(1, "Dentist"), dp(2, "Call")))
        val out = CellFit.fit(c, 170, 100, metrics, measurer)
        assertEquals(2, out.plans.size)
        assertEquals(0, out.hiddenCount)
    }

    @Test
    fun theMoreLineTakesRoomItself() {
        // Two one-line plans take 72, three take 112. Two plus "+1 more" take 103.
        val c = cell(listOf(dp(1, "A"), dp(2, "B"), dp(3, "C")))
        val out = CellFit.fit(c, 170, 80, metrics, measurer)
        assertEquals(1, out.plans.size)
        assertEquals(2, out.hiddenCount)
        val roomy = CellFit.fit(c, 170, 112, metrics, measurer)
        assertEquals(3, roomy.plans.size)
        val tight = CellFit.fit(c, 170, 111, metrics, measurer)
        assertEquals(2, tight.plans.size) // 72 + 31 = 103 fits two with "+1 more"
        assertEquals(1, tight.hiddenCount)
    }

    @Test
    fun oneLongPlanAloneIsCutToTheLinesThatFit() {
        val c = cell(listOf(dp(1, "x".repeat(60)))) // six lines
        val out = CellFit.fit(c, 170, 100, metrics, measurer)
        assertEquals(1, out.plans.size)
        assertEquals(3, out.plans.single().maxLines) // 100 / 32
        assertEquals(0, out.hiddenCount)
    }

    @Test
    fun aLongPlanWithRibbonsHiddenLeavesRoomForTheMoreLine() {
        val c = cell(listOf(dp(1, "x".repeat(60))), ribbons = listOf(rib(1), rib(2), rib(3)))
        val out = CellFit.fit(c, 170, 42 * 2 + 100, metrics, measurer)
        assertEquals(2, out.ribbons.size)
        assertEquals(1, out.hiddenCount) // the third ribbon
        assertEquals(2, out.plans.single().maxLines) // (100 - 31) / 32
    }

    @Test
    fun holidaysTakeHeightButAreNeverCounted() {
        val plans = listOf(dp(1, "A"), dp(2, "B"))
        val without = CellFit.fit(cell(plans), 170, 72, metrics, measurer)
        assertEquals(2, without.plans.size)
        val with = CellFit.fit(cell(plans, holiday = "Christmas Eve"), 170, 72, metrics, measurer)
        assertEquals(1, with.plans.size)
        assertEquals(1, with.hiddenCount) // only the dropped plan; the holiday is not counted
        val alone = CellFit.fit(cell(emptyList(), holiday = "Christmas Eve"), 170, 72, metrics, measurer)
        assertEquals(0, alone.hiddenCount)
        assertTrue(alone.plans.isEmpty())
    }

    @Test
    fun inABoxNoTimeComesFirstThenTimedInOrderWhateverOrderTheyAreGiven() {
        val c = cell(listOf(dp(1, "late", 17 * 60), dp(2, "plain"), dp(3, "early", 9 * 60), dp(4, "plain2")))
        val out = CellFit.fit(c, 170, 1000, metrics, measurer)
        assertEquals(listOf(2L, 4L, 3L, 1L), out.plans.map { it.plan.planId })
    }

    @Test
    fun theTimeIsMeasuredInFrontOfTheWords() {
        // "3pm " + 6 chars = 10: one line. With 7 chars it is 11: two lines.
        val short = CellFit.fit(cell(listOf(dp(1, "Dentis", 15 * 60))), 170, 1000, metrics, measurer)
        assertEquals(1, short.plans.single().maxLines)
        val long = CellFit.fit(cell(listOf(dp(1, "Dentist", 15 * 60))), 170, 1000, metrics, measurer)
        assertEquals(2, long.plans.single().maxLines)
        // With a real lead width the measurer gets it.
        var seen = -1
        CellFit.fit(cell(listOf(dp(1, "Dentist", 15 * 60))), 170, 1000, metrics, { _, _, lead -> seen = lead; 1 }, timeLead = { 44 })
        assertEquals(44, seen)
    }

    @Test
    fun atLeastOneLineEvenInAnEmptyBox() {
        val c = cell(listOf(dp(1, "x".repeat(60))))
        assertEquals(1, CellFit.fit(c, 170, 5, metrics, measurer).plans.single().maxLines)
    }

    @Test
    fun aSecondPlanThatNeedsTwoLinesIsTheOneDropped() {
        // docs/design.md "Fitting plans in a box": three plans in room for two, the second needs two lines.
        val c = cell(listOf(dp(1, "Dentist"), dp(2, "Bake cookies now!"), dp(3, "Call")))
        val out = CellFit.fit(c, 170, 105, metrics, measurer)
        assertEquals(1, out.plans.size)
        assertEquals("+2 more", "+${out.hiddenCount} more")
    }
}

class FormatTest {
    @Test
    fun shortTimes() {
        assertEquals("3pm", Format.shortTime(15 * 60))
        assertEquals("9:30am", Format.shortTime(9 * 60 + 30))
        assertEquals("12pm", Format.shortTime(12 * 60))
        assertEquals("12am", Format.shortTime(0))
        assertEquals("12:05am", Format.shortTime(5))
        assertEquals("11:59pm", Format.shortTime(23 * 60 + 59))
        assertEquals("1am", Format.shortTime(60))
    }

    @Test
    fun longTimes() {
        assertEquals("3:00 PM", Format.longTime(15 * 60))
        assertEquals("12:30 PM", Format.longTime(12 * 60 + 30))
        assertEquals("12:00 AM", Format.longTime(0))
        assertEquals("9:05 AM", Format.longTime(9 * 60 + 5))
    }

    @Test
    fun repeatCaptions() {
        val fri = d(2026, 12, 18)
        assertEquals("Every Friday", Format.repeatCaption(Repeat.WEEK, fri))
        assertEquals("Every other Friday", Format.repeatCaption(Repeat.TWO_WEEKS, fri))
        assertEquals("The 18th of every month", Format.repeatCaption(Repeat.MONTH, fri))
        assertEquals("Every December 18", Format.repeatCaption(Repeat.YEAR, fri))
        assertNull(Format.repeatCaption(Repeat.NONE, fri))
        assertEquals("The 1st of every month", Format.repeatCaption(Repeat.MONTH, d(2026, 12, 1)))
        assertEquals("The 22nd of every month", Format.repeatCaption(Repeat.MONTH, d(2026, 12, 22)))
        assertEquals("The 23rd of every month", Format.repeatCaption(Repeat.MONTH, d(2026, 12, 23)))
        assertEquals("The 11th of every month", Format.repeatCaption(Repeat.MONTH, d(2026, 12, 11)))
        assertEquals("The 31st of every month", Format.repeatCaption(Repeat.MONTH, d(2026, 12, 31)))
    }

    @Test
    fun throughWords() {
        assertEquals("Through Sunday the 27th", Format.throughCaption(d(2026, 12, 27)))
        assertEquals("Through Sunday, December 27", Format.throughChip(d(2026, 12, 27)))
    }
}
