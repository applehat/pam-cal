package com.pamcal.core

import java.time.LocalDate
import java.time.YearMonth

/** The "Coming up" list. Nothing here reads the clock: [today] is passed in. */
object ComingUp {

    /**
     * How far ahead Coming up looks: the Settings row "Coming up shows". Each is a count of days
     * after today, so "1 month" is the next 30 days whatever the date, not the rest of this
     * calendar month (on the 30th that would show almost nothing). One month unless changed.
     */
    enum class Span(val days: Int) {
        WEEK(7),
        TWO_WEEKS(14),
        MONTH(30),
        THREE_MONTHS(90);

        companion object {
            val DEFAULT = MONTH
        }
    }

    /** The days Coming up looks at: from the day after [today] to [span]'s last day, both included. */
    fun window(today: LocalDate, span: Span): ClosedRange<LocalDate> = today.plusDays(1)..today.plusDays(span.days.toLong())

    /**
     * The next [limit] days in [window] that have at least one plan, nearest first. It walks
     * forward day by day, so it reaches into the next month when the window does. A run of days
     * is listed on its first day only, and ahead of that day's own plans, which are in display
     * order. A run that is already under way on the day after [today] is not listed. Holidays are
     * not plans and are never listed.
     *
     * [plans] must hold every plan that can fall in the window
     * (`PlanStore.plansFor(window(today, span))`), and [skips] their skips.
     */
    fun build(
        today: LocalDate,
        plans: List<Plan>,
        skips: Map<Long, Set<LocalDate>>,
        limit: Int,
        span: Span = Span.DEFAULT,
    ): List<UpcomingDay> {
        if (limit <= 0 || plans.isEmpty()) return emptyList()
        val out = ArrayList<UpcomingDay>()
        val range = window(today, span)
        var date = range.start
        while (date <= range.endInclusive && out.size < limit) {
            val all = Recurrence.occurrencesOn(date, plans, skips)
            if (all.isNotEmpty()) {
                val runs = Recurrence.ribbonsOf(date, all)
                    .filter { it.isStart }
                    .map { r ->
                        val repeat = plans.first { it.id == r.planId }.repeat
                        DayPlan(r.planId, r.text, null, repeat)
                    }
                val own = Recurrence.dayPlansOf(all)
                if (runs.isNotEmpty() || own.isNotEmpty()) out.add(UpcomingDay(date, runs + own))
            }
            date = date.plusDays(1)
        }
        return out
    }

    /**
     * The month a Coming up row must name, or null when [day] is in today's month and the row
     * keeps its plain look (weekday over the day number). "JAN"; with the year only when [day] is
     * more than 11 months away ("JAN 2028"), which the longest span (90 days) never reaches:
     * December looking into January needs no year.
     */
    fun monthLabel(day: LocalDate, today: LocalDate): String? {
        if (YearMonth.from(day) == YearMonth.from(today)) return null
        val short = Format.monthName(day.month).take(3).uppercase()
        return if (day > today.plusMonths(11)) "$short ${day.year}" else short
    }
}
