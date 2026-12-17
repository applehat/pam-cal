package com.pamcal.data

import com.pamcal.core.Plan
import java.time.LocalDate

/**
 * Where plans are kept. The frame's screens and the phone server both go
 * through this. SqlitePlanStore in :app is the real one; some desktop tests
 * use a fake.
 *
 * The store enforces the rules in docs/architecture.md "Plans": text at most 120
 * characters, trimmed, one line; a plan with an end has no time and repeats
 * only NONE or YEAR; the end is at most 31 days after the start. A plan that
 * breaks a rule is refused with IllegalArgumentException.
 */
interface PlanStore {

    /**
     * Every stored plan that can fall on a day in [range]: plans whose days
     * overlap it, and repeating plans that start on or before its last day.
     * Which days they actually land on is worked out by core/Recurrence.kt,
     * with [skipsFor].
     */
    fun plansFor(range: ClosedRange<LocalDate>): List<Plan>

    /** Days erased with "Just this day", by plan id, for days in [range]. */
    fun skipsFor(range: ClosedRange<LocalDate>): Map<Long, Set<LocalDate>>

    /**
     * Stores a new plan. Its id and position are ignored: the store gives it a
     * new id and puts it after the plans already on its day.
     * Returns the plan as stored.
     */
    fun add(plan: Plan): Plan

    /** Replaces the stored plan with the same id. For a repeating plan this changes every one of them. */
    fun edit(plan: Plan)

    /**
     * Erases a plan. With [onlyDay] null it is erased every time. With a day,
     * only that day of a repeating plan is erased ("Just this day").
     */
    fun erase(id: Long, onlyDay: LocalDate? = null)

    /** Called after any change has been written. */
    fun addListener(listener: Listener)

    fun removeListener(listener: Listener)

    fun interface Listener {
        fun onPlansChanged()
    }
}
