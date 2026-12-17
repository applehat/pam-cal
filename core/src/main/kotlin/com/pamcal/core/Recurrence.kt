package com.pamcal.core

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * Which plans fall on a day. Rules (docs/architecture.md "Plans", docs/design.md "Behavior"):
 *
 * - [Repeat.NONE]: the plan's own days, [Plan.start] through [Plan.end].
 * - [Repeat.WEEK] / [Repeat.TWO_WEEKS]: every 7 / 14 days from the start, never before it.
 * - [Repeat.MONTH]: the start's day of the month, never before the start. A 29th, 30th or 31st
 *   falls on the last day of a shorter month.
 * - [Repeat.YEAR]: the start's month and day. February 29 falls on February 28 in other years.
 *   A yearly plan that runs several days repeats the whole run.
 * - No repeat has an end date.
 * - A skip (`skips[planId]`) removes one occurrence. A one-day occurrence is removed when its
 *   day is in the set. A run of days is removed whole when ANY of its days is in the set, so
 *   "Just this day" on one box of a ribbon erases that ribbon for that year, not one box of it.
 *
 * Nothing here reads the clock.
 */
object Recurrence {

    /** One occurrence of a plan: [start] through [end], both days included. One day when they are equal. */
    data class Occurrence(val plan: Plan, val start: LocalDate, val end: LocalDate) {
        val isRun: Boolean get() = end > start
    }

    /** True for a plan that runs more than one day. */
    fun isRun(plan: Plan): Boolean = plan.end != null && plan.end > plan.start

    /** The occurrence of [plan] that covers [date], ignoring skips, or null. */
    fun occurrenceCovering(plan: Plan, date: LocalDate): Occurrence? {
        if (date < plan.start) return null
        val length = if (isRun(plan)) ChronoUnit.DAYS.between(plan.start, plan.end) else 0L
        fun hit(start: LocalDate): Occurrence? =
            if (start >= plan.start && start <= date && date <= start.plusDays(length)) {
                Occurrence(plan, start, start.plusDays(length))
            } else {
                null
            }
        return when (plan.repeat) {
            Repeat.NONE -> hit(plan.start)
            Repeat.WEEK -> everyDays(plan, date, 7, ::hit)
            Repeat.TWO_WEEKS -> everyDays(plan, date, 14, ::hit)
            Repeat.MONTH -> {
                val here = YearMonth.from(date)
                (0L..2L).firstNotNullOfOrNull { back ->
                    val ym = here.minusMonths(back)
                    hit(ym.atDay(minOf(plan.start.dayOfMonth, ym.lengthOfMonth())))
                }
            }
            Repeat.YEAR -> (0..1).firstNotNullOfOrNull { back ->
                val ym = YearMonth.of(date.year - back, plan.start.month)
                hit(ym.atDay(minOf(plan.start.dayOfMonth, ym.lengthOfMonth())))
            }
        }
    }

    private fun everyDays(plan: Plan, date: LocalDate, period: Long, hit: (LocalDate) -> Occurrence?): Occurrence? {
        val gone = ChronoUnit.DAYS.between(plan.start, date)
        return hit(plan.start.plusDays(gone - Math.floorMod(gone, period)))
    }

    /** The occurrence of [plan] on [date] unless it was skipped. */
    fun occurrenceOn(plan: Plan, date: LocalDate, skips: Map<Long, Set<LocalDate>>): Occurrence? {
        val occurrence = occurrenceCovering(plan, date) ?: return null
        val skipped = skips[plan.id]
        if (skipped.isNullOrEmpty()) return occurrence
        var d = occurrence.start
        while (d <= occurrence.end) {
            if (d in skipped) return null
            d = d.plusDays(1)
        }
        return occurrence
    }

    /**
     * Everything on [date]. [DayItems.plans] holds the plans of one day in display order (no time
     * first, as written, then timed, earliest first). [DayItems.ribbons] holds the runs of days
     * covering it in a stable order. On a [RibbonPart] made here, `showsText` is true only on the
     * run's first day and `runLength` counts to the run's last day: MonthGrid refines both for the
     * week rows of a month. The holiday is null when [showHolidays] is false.
     */
    fun itemsOn(
        date: LocalDate,
        plans: List<Plan>,
        skips: Map<Long, Set<LocalDate>>,
        showHolidays: Boolean = true,
    ): DayItems {
        val all = occurrencesOn(date, plans, skips)
        return DayItems(
            date = date,
            holiday = if (showHolidays) Holidays.on(date) else null,
            ribbons = ribbonsOf(date, all),
            plans = dayPlansOf(all),
        )
    }

    /** All occurrences on [date], not yet ordered. */
    internal fun occurrencesOn(date: LocalDate, plans: List<Plan>, skips: Map<Long, Set<LocalDate>>): List<Occurrence> =
        plans.mapNotNull { occurrenceOn(it, date, skips) }

    internal fun ribbonsOf(date: LocalDate, occurrences: List<Occurrence>): List<RibbonPart> =
        occurrences.filter { it.isRun }
            .sortedWith(compareBy<Occurrence>({ it.start }, { it.plan.id }))
            .map {
                RibbonPart(
                    planId = it.plan.id,
                    text = it.plan.text,
                    isStart = it.start == date,
                    isEnd = it.end == date,
                    showsText = it.start == date,
                    runLength = (ChronoUnit.DAYS.between(date, it.end) + 1).toInt(),
                    through = it.end,
                )
            }

    internal fun dayPlansOf(occurrences: List<Occurrence>): List<DayPlan> =
        occurrences.filter { !it.isRun }
            .map { it.plan }
            .sortedWith(displayOrder)
            .map { DayPlan(it.id, it.text, it.timeMinutes, it.repeat) }

    /** No time first, in the order she wrote them; then timed, earliest first. Ties by position, then id. */
    internal val displayOrder: Comparator<Plan> = Comparator { a, b ->
        val ta = a.timeMinutes
        val tb = b.timeMinutes
        when {
            ta == null && tb != null -> -1
            ta != null && tb == null -> 1
            ta != null && tb != null && ta != tb -> ta.compareTo(tb)
            a.position != b.position -> a.position.compareTo(b.position)
            else -> a.id.compareTo(b.id)
        }
    }
}
