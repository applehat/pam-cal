package com.pamcal.core

import java.time.LocalTime
import java.time.ZonedDateTime

/**
 * Screen rest: whether the frame's screen is bright, dimmed, or off right now. A pure rule, no
 * Android, so every case is tested on the desktop. docs/design.md "Screen rest".
 *
 * The frame has no light or proximity sensor, so the rule is all timing:
 * - **At night** (from [RestSettings.nightStart] to [RestSettings.nightEnd], which may cross
 *   midnight) the screen dims or goes off, once nobody has touched it for [IDLE_MINUTES]. This
 *   needs a clock that looks right; with a doubtful clock the night rule is skipped.
 * - **When left alone** the screen dims after 15 minutes or an hour without a touch, day or
 *   night, clock or no clock. After a touch has woken it, it dims again after [IDLE_MINUTES].
 *
 * The idle wait is the same two minutes as the calendar's return to today, so both happen together.
 */
object ScreenRest {

    enum class Rest { BRIGHT, DIM, OFF }

    /** The "At night" row. */
    enum class AtNight { STAY_ON, DIM, OFF }

    /** The "When left alone" row. [minutes] is the wait before dimming, null for never. */
    enum class LeftAlone(val minutes: Int?) { STAY_BRIGHT(null), DIM_15(15), DIM_60(60) }

    /** Nothing rests until nobody has touched the screen for this long. */
    const val IDLE_MINUTES = 2

    /** The night times move in steps of this many minutes. */
    const val STEP_MINUTES = 30

    const val MINUTES_PER_DAY = 24 * 60

    data class RestSettings(
        val atNight: AtNight = AtNight.DIM,
        /** Minutes after midnight. 10:00 PM. */
        val nightStart: Int = 22 * 60,
        /** Minutes after midnight. 6:00 AM. */
        val nightEnd: Int = 6 * 60,
        val leftAlone: LeftAlone = LeftAlone.STAY_BRIGHT,
    ) {
        companion object {
            val DEFAULT = RestSettings()
        }
    }

    /**
     * True when [minuteOfDay] falls in the night from [start] (included) to [end] (not included).
     * A night that starts later than it ends crosses midnight. Start equal to end is no night at all.
     */
    fun isNight(minuteOfDay: Int, start: Int, end: Int): Boolean {
        val t = Math.floorMod(minuteOfDay, MINUTES_PER_DAY)
        val s = Math.floorMod(start, MINUTES_PER_DAY)
        val e = Math.floorMod(end, MINUTES_PER_DAY)
        return when {
            s == e -> false
            s < e -> t in s until e
            else -> t >= s || t < e
        }
    }

    /**
     * What the screen should be.
     *
     * @param minuteOfDay wall-clock minutes after midnight, as the frame's clock reads now.
     * @param minutesSinceTouch real time since the last touch (not wall time: a clock set forward
     *   or a daylight-saving change does not count as time left alone).
     * @param clockTrusted false when the clock does not look right; the night rule is then skipped.
     * @param woken true when a touch woke the screen from rest and it has not rested since; the
     *   "left alone" wait is then only [IDLE_MINUTES].
     */
    fun decide(
        minuteOfDay: Int,
        settings: RestSettings,
        minutesSinceTouch: Double,
        clockTrusted: Boolean,
        woken: Boolean = false,
    ): Rest {
        if (minutesSinceTouch < IDLE_MINUTES) return Rest.BRIGHT
        if (clockTrusted && settings.atNight != AtNight.STAY_ON &&
            isNight(minuteOfDay, settings.nightStart, settings.nightEnd)
        ) {
            return if (settings.atNight == AtNight.OFF) Rest.OFF else Rest.DIM
        }
        val wait = settings.leftAlone.minutes ?: return Rest.BRIGHT
        return if (woken || minutesSinceTouch >= wait) Rest.DIM else Rest.BRIGHT
    }

    fun decide(time: LocalTime, settings: RestSettings, minutesSinceTouch: Double, clockTrusted: Boolean, woken: Boolean = false): Rest =
        decide(time.hour * 60 + time.minute, settings, minutesSinceTouch, clockTrusted, woken)

    /** The wall-clock time of [now], in its own zone: on a daylight-saving day the night still starts at the time on the clock. */
    fun decide(now: ZonedDateTime, settings: RestSettings, minutesSinceTouch: Double, clockTrusted: Boolean, woken: Boolean = false): Rest =
        decide(now.toLocalTime(), settings, minutesSinceTouch, clockTrusted, woken)

    /** One step later or earlier ([steps] may be negative), wrapping round the day. */
    fun step(minuteOfDay: Int, steps: Int): Int = Math.floorMod(minuteOfDay + steps * STEP_MINUTES, MINUTES_PER_DAY)
}
