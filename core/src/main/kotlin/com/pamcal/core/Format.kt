package com.pamcal.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

/**
 * The words the screens print for times, repeats and runs of days. Pure
 * functions, English only, no locale lookups that could differ on the frame.
 */
object Format {

    /** In a box: "3pm", "9:30am", "12pm", "12am". */
    fun shortTime(minutes: Int): String {
        val (h12, m, pm) = split(minutes)
        val suffix = if (pm) "pm" else "am"
        return if (m == 0) "$h12$suffix" else "$h12:${two(m)}$suffix"
    }

    /** On the panel and in the sheet: "3:00 PM", "12:30 PM", "12:00 AM". */
    fun longTime(minutes: Int): String {
        val (h12, m, pm) = split(minutes)
        return "$h12:${two(m)} ${if (pm) "PM" else "AM"}"
    }

    /**
     * The line under the Repeats pills. Null for [Repeat.NONE].
     * "Every Friday", "Every other Friday", "The 18th of every month", "Every December 18".
     */
    fun repeatCaption(repeat: Repeat, date: LocalDate): String? = when (repeat) {
        Repeat.NONE -> null
        Repeat.WEEK -> "Every ${weekday(date.dayOfWeek)}"
        Repeat.TWO_WEEKS -> "Every other ${weekday(date.dayOfWeek)}"
        Repeat.MONTH -> "The ${ordinal(date.dayOfMonth)} of every month"
        Repeat.YEAR -> "Every ${monthName(date.month)} ${date.dayOfMonth}"
    }

    /** "Through Sunday the 27th", the day panel's line for a run of days. */
    fun throughCaption(through: LocalDate): String =
        "Through ${weekday(through.dayOfWeek)} the ${ordinal(through.dayOfMonth)}"

    /** "Through Sunday, December 27", the offer chip for a run of days. */
    fun throughChip(through: LocalDate): String =
        "Through ${weekday(through.dayOfWeek)}, ${monthName(through.month)} ${through.dayOfMonth}"

    /** "Repeat every week" and so on: the offer chip for a repeat. Null for [Repeat.NONE]. */
    fun repeatChip(repeat: Repeat): String? = when (repeat) {
        Repeat.NONE -> null
        Repeat.WEEK -> "Repeat every week"
        Repeat.TWO_WEEKS -> "Repeat every 2 weeks"
        Repeat.MONTH -> "Repeat every month"
        Repeat.YEAR -> "Repeat every year"
    }

    /** "1st", "2nd", "3rd", "11th", "22nd". */
    fun ordinal(n: Int): String {
        val tens = n % 100
        val suffix = if (tens in 11..13) "th" else when (n % 10) {
            1 -> "st"
            2 -> "nd"
            3 -> "rd"
            else -> "th"
        }
        return "$n$suffix"
    }

    fun weekday(d: DayOfWeek): String = d.getDisplayName(TextStyle.FULL, Locale.US)

    fun monthName(m: Month): String = m.getDisplayName(TextStyle.FULL, Locale.US)

    private fun two(n: Int) = if (n < 10) "0$n" else "$n"

    private fun split(minutes: Int): Triple<Int, Int, Boolean> {
        require(minutes in 0 until 24 * 60) { "Minutes after midnight out of range: $minutes" }
        val h = minutes / 60
        val h12 = if (h % 12 == 0) 12 else h % 12
        return Triple(h12, minutes % 60, h >= 12)
    }
}
