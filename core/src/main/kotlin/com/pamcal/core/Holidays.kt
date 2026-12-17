package com.pamcal.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month

/**
 * The printed holidays, by rule, for any year. Names are the ones a US wall
 * calendar prints. The list: the US federal holidays
 * plus Christmas Eve, New Year's Eve, Valentine's Day, Easter, Mother's Day,
 * Father's Day and Halloween, and the owner's two: St. Patrick's Day and the
 * owner's birthday. A holiday is printed on its real date, never on the weekday it is
 * "observed".
 *
 * Nothing here reads the clock.
 */
object Holidays {

    const val ST_PATRICKS = "St. Patrick's Day"

    /** The owner's birthday, printed every year on [com.pamcal.core.Seasons.BIRTHDAY]. The one name that may wrap to two lines in a wide box. */
    const val CAMERONS_BIRTHDAY = "Cameron's Birthday"

    /** Every printed holiday of [year], in date order. Two can share a day (Father's Day and Juneteenth some years). */
    fun forYear(year: Int): Map<LocalDate, List<String>> {
        val out = sortedMapOf<LocalDate, MutableList<String>>()
        fun add(date: LocalDate, name: String) { out.getOrPut(date) { mutableListOf() }.add(name) }

        add(LocalDate.of(year, 1, 1), "New Year's Day")
        add(nth(year, Month.JANUARY, DayOfWeek.MONDAY, 3), "M.L. King Day")
        add(LocalDate.of(year, 2, 14), "Valentine's Day")
        add(nth(year, Month.FEBRUARY, DayOfWeek.MONDAY, 3), "Presidents' Day")
        add(LocalDate.of(year, 3, 17), ST_PATRICKS)
        add(easter(year), "Easter")
        // After Easter, so that in a year Easter falls on March 26 Easter is the one printed.
        add(Seasons.BIRTHDAY.atYear(year), CAMERONS_BIRTHDAY)
        add(nth(year, Month.MAY, DayOfWeek.SUNDAY, 2), "Mother's Day")
        add(last(year, Month.MAY, DayOfWeek.MONDAY), "Memorial Day")
        add(nth(year, Month.JUNE, DayOfWeek.SUNDAY, 3), "Father's Day")
        if (year >= 2021) add(LocalDate.of(year, 6, 19), "Juneteenth")
        add(LocalDate.of(year, 7, 4), "Independence Day")
        add(nth(year, Month.SEPTEMBER, DayOfWeek.MONDAY, 1), "Labor Day")
        add(nth(year, Month.OCTOBER, DayOfWeek.MONDAY, 2), "Columbus Day")
        add(LocalDate.of(year, 10, 31), "Halloween")
        add(LocalDate.of(year, 11, 11), "Veterans Day")
        add(nth(year, Month.NOVEMBER, DayOfWeek.THURSDAY, 4), "Thanksgiving")
        add(LocalDate.of(year, 12, 24), "Christmas Eve")
        add(LocalDate.of(year, 12, 25), "Christmas Day")
        add(LocalDate.of(year, 12, 31), "New Year's Eve")
        return out
    }

    /** What is printed in the box on [date], or null. When two share a day (Father's Day and Juneteenth) only the first is printed; [namesOn] has both. */
    fun on(date: LocalDate): String? = namesOn(date).firstOrNull()

    fun namesOn(date: LocalDate): List<String> = forYear(date.year)[date].orEmpty()

    /** Easter Sunday, Gregorian calendar (the Meeus/Jones/Butcher method). */
    fun easter(year: Int): LocalDate {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31
        val day = (h + l - 7 * m + 114) % 31 + 1
        return LocalDate.of(year, month, day)
    }

    /** The [n]th [dow] of a month, n counted from 1. */
    fun nth(year: Int, month: Month, dow: DayOfWeek, n: Int): LocalDate {
        val first = LocalDate.of(year, month, 1)
        val shift = (dow.value - first.dayOfWeek.value + 7) % 7
        return first.plusDays((shift + 7L * (n - 1)))
    }

    /** The last [dow] of a month. */
    fun last(year: Int, month: Month, dow: DayOfWeek): LocalDate {
        val end = LocalDate.of(year, month, 1).plusMonths(1).minusDays(1)
        val back = (end.dayOfWeek.value - dow.value + 7) % 7
        return end.minusDays(back.toLong())
    }
}
