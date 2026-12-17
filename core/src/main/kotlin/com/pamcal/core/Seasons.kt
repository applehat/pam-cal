package com.pamcal.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.MonthDay
import java.time.temporal.ChronoUnit

/**
 * Which look the home screen wears on a given day: a season, the owner's birthday, and the
 * birthday countdown. Pure dates, no clock and no colors: the screens pass today in and draw
 * the look themselves (com.pamcal.ui.Themes holds the palette and ornament of each season).
 *
 * The look follows today, never the month on screen.
 *
 * Adding a season is one line in [TABLE] here, a name and a [DateRule], plus its palette and
 * ornament in com.pamcal.ui.Themes. A test there fails if a season in [TABLE] has no look.
 */
object Seasons {

    /** The days of one season that starts in [daysIn]'s year, first and last included. */
    fun interface DateRule {
        fun daysIn(year: Int): ClosedRange<LocalDate>
    }

    /** A season: a name (also its key in the screens' table) and the days it covers. */
    class Season(val name: String, val rule: DateRule) {
        /** A run may cross New Year, so the run that began the year before is asked too. */
        fun covers(date: LocalDate): Boolean = date in rule.daysIn(date.year) || date in rule.daysIn(date.year - 1)
        override fun toString() = name
    }

    // ------------------------------------------------------------- the rules

    /** Thanksgiving Day: the fourth Thursday of November. */
    fun thanksgiving(year: Int): LocalDate = Holidays.nth(year, Month.NOVEMBER, DayOfWeek.THURSDAY, 4)

    private fun oneDay(date: (Int) -> LocalDate) = DateRule { y -> date(y)..date(y) }
    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)

    // Holidays: the day itself. To give one a run of days again, change its rule here, for
    // example Season("Christmas") { y -> thanksgiving(y).plusDays(1)..d(y, 12, 26) }.
    /** The second Sunday of May. */
    val MOTHERS_DAY = Season("Mother's Day", oneDay { y -> Holidays.nth(y, Month.MAY, DayOfWeek.SUNDAY, 2) })
    /** The third Sunday of June. */
    val FATHERS_DAY = Season("Father's Day", oneDay { y -> Holidays.nth(y, Month.JUNE, DayOfWeek.SUNDAY, 3) })
    /** December 31 and January 1: a run that crosses the year, which [Season.covers] allows. */
    val NEW_YEAR = Season("New Year's") { y -> d(y, 12, 31)..d(y + 1, 1, 1) }
    /** Christmas Eve and Christmas Day. */
    val CHRISTMAS = Season("Christmas") { y -> d(y, 12, 24)..d(y, 12, 25) }
    val THANKSGIVING = Season("Thanksgiving", oneDay { y -> thanksgiving(y) })
    val HALLOWEEN = Season("Halloween", oneDay { y -> d(y, 10, 31) })
    val JULY_4 = Season("Fourth of July", oneDay { y -> d(y, 7, 4) })
    /** Easter Sunday. */
    val EASTER = Season("Easter", oneDay { y -> Holidays.easter(y) })
    val ST_PATRICKS = Season("St. Patrick's Day", oneDay { y -> d(y, 3, 17) })
    val VALENTINES = Season("Valentine's Day", oneDay { y -> d(y, 2, 14) })

    // The four plain seasons: every day no holiday takes.
    /** December 1 through the last day of February. */
    val WINTER = Season("Winter") { y -> d(y, 12, 1)..d(y + 1, 3, 1).minusDays(1) }
    val SPRING = Season("Spring") { y -> d(y, 3, 1)..d(y, 5, 31) }
    /** The original look: the plain screen, plus the summer ornament in the header. */
    val SUMMER = Season("Summer") { y -> d(y, 6, 1)..d(y, 8, 31) }
    val AUTUMN = Season("Autumn") { y -> d(y, 9, 1)..d(y, 11, 30) }

    /**
     * Every season, in the order they are tried: the first that covers a day wins. The birthday
     * comes before all of them (see [lookOn]). If Easter falls on March 17 it is Easter.
     */
    val TABLE: List<Season> = listOf(
        MOTHERS_DAY, FATHERS_DAY, NEW_YEAR, CHRISTMAS, THANKSGIVING, HALLOWEEN, JULY_4,
        EASTER, ST_PATRICKS, VALENTINES,
        WINTER, SPRING, SUMMER, AUTUMN,
    )

    // ---------------------------------------------------------- the birthday

    /** Cameron's birthday. On this day the birthday look outranks every season. */
    val BIRTHDAY: MonthDay = MonthDay.of(3, 26)

    /** The countdown shows on this many days before the birthday (March 19 to 25). */
    const val COUNTDOWN_DAYS = 7

    fun isBirthday(date: LocalDate): Boolean = MonthDay.from(date) == BIRTHDAY

    /** The birthday in [year]. */
    fun birthdayIn(year: Int): LocalDate = BIRTHDAY.atYear(year)

    /** Days from [date] to the birthday, 1 to [COUNTDOWN_DAYS], or null outside the countdown. */
    fun daysUntilBirthday(date: LocalDate): Int? {
        val days = ChronoUnit.DAYS.between(date, birthdayIn(date.year)).toInt()
        return days.takeIf { it in 1..COUNTDOWN_DAYS }
    }

    // ---------------------------------------------------------------- the look

    /**
     * What one day wears. [season] is null on the birthday (it outranks them all) and in the
     * [PLAIN] look. [countdown] is the days left to the birthday during the week before it, else
     * null; the season of the day still shows beside it.
     */
    data class Look(val season: Season?, val birthday: Boolean, val countdown: Int?) {
        companion object {
            /** The original look with no ornament: what Settings' "Seasonal looks: Off" shows on every day. */
            val PLAIN = Look(null, birthday = false, countdown = null)
        }
    }

    fun seasonOn(date: LocalDate, table: List<Season> = TABLE): Season? = table.firstOrNull { it.covers(date) }

    fun lookOn(date: LocalDate, table: List<Season> = TABLE): Look =
        if (isBirthday(date)) Look(null, birthday = true, countdown = null)
        else Look(seasonOn(date, table), birthday = false, countdown = daysUntilBirthday(date))
}
