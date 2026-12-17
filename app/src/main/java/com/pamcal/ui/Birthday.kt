package com.pamcal.ui

import com.pamcal.core.DayItems
import com.pamcal.core.DayPlan
import com.pamcal.core.Holidays
import com.pamcal.core.MonthModel
import com.pamcal.core.Repeat
import com.pamcal.core.UpcomingDay
import java.time.LocalDate

/**
 * The owner's birthday on the home screen.
 * The printed "Cameron's Birthday" is one of core's Holidays, so the phone page has it too.
 */
object Birthday {

    const val NAME = "Cameron"
    /** The panel on the day: "Today is" over this. */
    const val TITLE = "Cameron’s Birthday!"
    /** In the striped box on the day, during the countdown and on the day itself. */
    const val BOX_TITLE = "Cameron’s Birthday!!!"
    const val TODAY_IS = "Today is"
    /** In the boxes either side of the birthday. */
    const val ARROW_BEFORE = "birthday →"
    const val ARROW_AFTER = "← birthday"

    /** The countdown card: "3" beside "days until" over "Cameron’s birthday". */
    fun countdownLines(days: Int): List<String> = listOf(if (days == 1) "day until" else "days until", "Cameron’s birthday")

    /**
     * The two built-in lines that are that day's first plans. They are not stored: ids below
     * zero mark them, so nothing can open, edit or erase them, and they never count in "+N more"
     * or push one of her own plans out of a box (MonthView fits her plans first).
     */
    val PLANS: List<DayPlan> = listOf(
        DayPlan(-1L, "Be extra nice to Cameron", null, Repeat.NONE),
        DayPlan(-2L, "Cake. A lot of cake.", null, Repeat.NONE),
    )

    fun isBuiltIn(planId: Long) = planId < 0

    /** The printed day on the birthday (core Holidays). */
    const val PRINTED_BIRTHDAY = Holidays.CAMERONS_BIRTHDAY

    // ---------------------------------------------- putting it on the screen

    /** The month with the built-in lines on [look]'s birthday. */
    fun dress(model: MonthModel, look: ScreenLook): MonthModel {
        val day = look.birthdayDate ?: return model
        return model.copy(days = model.days.map { c -> if (c.inMonth && c.date == day) c.copy(plans = PLANS + c.plans) else c })
    }

    /** One day's items with the built-in lines first on the birthday. */
    fun dress(items: DayItems, look: ScreenLook): DayItems =
        if (items.date == look.birthdayDate) items.copy(plans = PLANS + items.plans) else items

    /**
     * Coming up, with the birthday's built-in lines first on its day, a row of its own if it had
     * none. Only when the birthday falls inside Coming up's [window] (ComingUp.window).
     */
    fun dress(rows: List<UpcomingDay>, look: ScreenLook, window: ClosedRange<LocalDate>): List<UpcomingDay> {
        val day = look.birthdayDate ?: return rows
        if (day !in window) return rows
        val existing = rows.indexOfFirst { it.date == day }
        if (existing >= 0) return rows.toMutableList().also { it[existing] = UpcomingDay(day, PLANS + rows[existing].plans) }
        val at = rows.indexOfFirst { it.date > day }.let { if (it < 0) rows.size else it }
        return rows.toMutableList().also { it.add(at, UpcomingDay(day, PLANS)) }
    }
}
