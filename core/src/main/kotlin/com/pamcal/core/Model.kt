package com.pamcal.core

import java.time.DayOfWeek
import java.time.LocalDate

/*
 * What the screens draw. This file is the contract between the :core worker,
 * who builds these values, and the screens worker, who draws them. The
 * coordinator owns it: ask before changing a name or a type here.
 *
 * Built by (all in com.pamcal.core, written by the :core worker):
 *   MonthGrid.build(year, month, today, weekStart, plans, skips, showHolidays): MonthModel
 *   CellFit.fit(day, widthPx, heightPx, metrics, measurer): CellLayout
 *   ComingUp.build(today, plans, skips, limit): List<UpcomingDay>
 *   Recurrence.itemsOn(date, plans, skips): DayItems
 */

/** One month, ready to draw: [rows] weeks of seven days, first row first. */
data class MonthModel(
    val year: Int,
    /** 1 to 12. */
    val month: Int,
    /** Seven days in column order, starting with the week's first day. */
    val columns: List<DayOfWeek>,
    /** 4, 5 or 6. */
    val rows: Int,
    /** rows * 7 days, including the faint days of the months before and after. */
    val days: List<DayCell>,
)

/** One box of the month. */
data class DayCell(
    val date: LocalDate,
    /** False for the faint days that belong to the month before or after. They carry no holiday, ribbons or plans. */
    val inMonth: Boolean,
    val isToday: Boolean,
    /** Before today. */
    val isPast: Boolean,
    /** The printed holiday, or null. */
    val holiday: String?,
    /** Plans that run more than one day and cover this day, in a stable order so a ribbon keeps its slot from box to box. */
    val ribbons: List<RibbonPart>,
    /** This day's own plans in display order: no time first, as written, then timed, earliest first. */
    val plans: List<DayPlan>,
)

/** The piece of a multi-day plan that falls in one box. */
data class RibbonPart(
    val planId: Long,
    val text: String,
    /** First day of the plan: round left end. */
    val isStart: Boolean,
    /** Last day of the plan: round right end. */
    val isEnd: Boolean,
    /** True on the plan's first day and on the first column of each later week row. */
    val showsText: Boolean,
    /** How many boxes the ribbon continues to the right in this row, this one included. The words may run across them. */
    val runLength: Int,
    /** The plan's last day, for "Through Sunday the 27th" on the day panel. */
    val through: LocalDate,
)

/** One plan as it falls on one day. */
data class DayPlan(
    val planId: Long,
    val text: String,
    /** Minutes after midnight, or null. */
    val timeMinutes: Int?,
    val repeat: Repeat,
)

/** Everything on one day, for the panel. */
data class DayItems(
    val date: LocalDate,
    val holiday: String?,
    val ribbons: List<RibbonPart>,
    val plans: List<DayPlan>,
)

/** One row of "Coming up": a day after today that has at least one plan. Multi-day plans appear on their first day only. */
data class UpcomingDay(
    val date: LocalDate,
    /** Multi-day plans starting that day first, then the day's plans in display order. */
    val plans: List<DayPlan>,
)

/** Measures wrapped text. The screens give :core an Android one; tests give it a fake. */
fun interface TextMeasurer {
    /** How many lines [text] takes when wrapped to [widthPx] at the plan size. [leadPx] is the width already used on the first line, by a time. */
    fun lineCount(text: String, widthPx: Int, leadPx: Int): Int
}

/** Pixel sizes CellFit needs. The screens fill this from Tokens for the hang and the number of rows. */
data class CellMetrics(
    /** Height of one line of plan text. */
    val planLinePx: Int,
    /** Space taken by the dotted line between two plans. */
    val planGapPx: Int,
    /** Height of the "+N more" line, with its gap. */
    val morePx: Int,
    /** Height one ribbon takes, with its gap. */
    val ribbonPx: Int,
    /** Height the holiday takes for a given number of lines. Wide is always one line; tall may wrap. */
    val holidayLinePx: Int,
    /** At most this many ribbons are drawn. The rest are counted in "+N more". */
    val maxRibbons: Int = 2,
)

/** What to draw in one box after fitting. Text is never shrunk: plans are dropped, cut, or counted. */
data class CellLayout(
    val ribbons: List<RibbonPart>,
    val plans: List<FittedPlan>,
    /** Plans and ribbons left out. 0 means no "+N more" line. */
    val hiddenCount: Int,
)

data class FittedPlan(
    val plan: DayPlan,
    /** Lines to draw. Fewer than the plan needs only when it is the single plan left and still too tall: end the last line with an ellipsis. */
    val maxLines: Int,
)
