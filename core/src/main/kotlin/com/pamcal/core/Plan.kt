package com.pamcal.core

import java.time.LocalDate

/**
 * One plan, as stored. This is the contract between core/, data/, ui/ and net/.
 * docs/architecture.md "Plans" is the source; change both together, in their own commit.
 *
 * @property id Row id. 0 for a plan not stored yet.
 * @property start The plan's day (column start_date).
 * @property end Last day, set only when the plan runs more than one day (end_date).
 *   At most 31 days after [start]. A plan with an end has no time, and its repeat
 *   is [Repeat.NONE] or [Repeat.YEAR].
 * @property timeMinutes Minutes after midnight, or null for no time (time_min).
 * @property text The words: at most 120 characters, trimmed, one line.
 * @property repeat How it repeats. Repeats have no end date.
 * @property position Order among the plans on the same day, the order she wrote them.
 */
data class Plan(
    val id: Long,
    val start: LocalDate,
    val end: LocalDate?,
    val timeMinutes: Int?,
    val text: String,
    val repeat: Repeat,
    val position: Int,
)

/** How a plan repeats. [wire] is the value in the database and in the phone calls. */
enum class Repeat(val wire: String) {
    NONE("none"),
    WEEK("week"),
    TWO_WEEKS("2week"),
    MONTH("month"),
    YEAR("year");

    companion object {
        fun fromWire(value: String): Repeat =
            entries.firstOrNull { it.wire == value }
                ?: throw IllegalArgumentException("Unknown repeat: $value")
    }
}
