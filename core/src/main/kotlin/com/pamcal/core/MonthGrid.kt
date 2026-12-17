package com.pamcal.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** Builds the month the screens draw. Nothing here reads the clock: [today] is passed in. */
object MonthGrid {

    /**
     * @param month 1 to 12.
     * @param weekStart The first column: SUNDAY by default in the app.
     * @param plans Every stored plan that can fall in the month (see PlanStore.plansFor), with
     *   the grid's faint days included if the caller wants them skipped anyway: they carry nothing.
     * @param skips Days erased with "Just this day", by plan id.
     * @param showHolidays False hides every printed holiday.
     */
    fun build(
        year: Int,
        month: Int,
        today: LocalDate,
        weekStart: DayOfWeek,
        plans: List<Plan>,
        skips: Map<Long, Set<LocalDate>>,
        showHolidays: Boolean,
    ): MonthModel {
        val ym = YearMonth.of(year, month)
        val first = ym.atDay(1)
        val lead = (first.dayOfWeek.value - weekStart.value + 7) % 7
        val rows = (lead + ym.lengthOfMonth() + 6) / 7
        val gridStart = first.minusDays(lead.toLong())
        val holidays = if (showHolidays) Holidays.forYear(year) else emptyMap()
        val lastOfMonth = ym.atEndOfMonth()

        val days = (0 until rows * 7).map { i ->
            val date = gridStart.plusDays(i.toLong())
            val inMonth = YearMonth.from(date) == ym
            if (!inMonth) {
                return@map DayCell(date, false, date == today, date < today, null, emptyList(), emptyList())
            }
            val all = Recurrence.occurrencesOn(date, plans, skips)
            val col = i % 7
            val ribbons = Recurrence.ribbonsOf(date, all).map { part ->
                val toRowEnd = 7 - col
                val toMonthEnd = (ChronoUnit.DAYS.between(date, lastOfMonth) + 1).toInt()
                val toRunEnd = (ChronoUnit.DAYS.between(date, part.through) + 1).toInt()
                part.copy(
                    showsText = part.isStart || col == 0 || date.dayOfMonth == 1,
                    runLength = minOf(toRunEnd, toRowEnd, toMonthEnd),
                )
            }
            DayCell(
                date = date,
                inMonth = true,
                isToday = date == today,
                isPast = date < today,
                holiday = holidays[date]?.firstOrNull(),
                ribbons = ribbons,
                plans = Recurrence.dayPlansOf(all),
            )
        }
        return MonthModel(
            year = year,
            month = month,
            columns = (0 until 7).map { weekStart.plus(it.toLong()) },
            rows = rows,
            days = days,
        )
    }
}
