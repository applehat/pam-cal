package com.pamcal.ui

import com.pamcal.core.ScreenRest
import com.pamcal.core.ScreenRest.Rest

/**
 * Keeps the home screen bright, dimmed or off by ScreenRest's rule (docs/design.md "Screen rest").
 * No Android in here, so it is tested on the desktop; HomeActivity feeds it touches and ticks and
 * gives it a [Screen] that really changes the light.
 *
 * - It rests only while the calendar is in front ([resume] .. [pause]) and nothing is [busy]
 *   (the write sheet). Any other PamCal screen, and Android's Settings, pause it bright.
 * - A touch while resting brings the light back at once. [touchDown] says whether that touch
 *   must be swallowed: it was off, so the touch only wakes it and must not tap what is under it.
 * - Time since the last touch is real time ([elapsedMs]), never the wall clock.
 */
class RestKeeper(
    private val screen: Screen,
    private val settings: () -> ScreenRest.RestSettings,
    private val clockTrusted: () -> Boolean,
    private val minuteOfDay: () -> Int,
    private val elapsedMs: () -> Long,
) {
    fun interface Screen {
        fun show(rest: Rest)
    }

    /** True while something on the screen is in use and must never rest: the write sheet. */
    var busy: () -> Boolean = { false }

    var state: Rest = Rest.BRIGHT
        private set

    private var lastTouch = elapsedMs()
    private var woken = false
    private var active = false

    /** Someone did something: a touch, typing, a sheet opened. The two minutes start again. */
    fun touched() {
        lastTouch = elapsedMs()
    }

    /** A finger came down. Wakes a resting screen. True when the touch must go no further. */
    fun touchDown(): Boolean {
        touched()
        if (state == Rest.BRIGHT) return false
        val wasOff = state == Rest.OFF
        woken = true
        set(Rest.BRIGHT)
        return wasOff
    }

    /** Looks again: on every tick, and when the calendar goes back to rest. */
    fun update() {
        val want = if (!active || busy()) Rest.BRIGHT else ScreenRest.decide(
            minuteOfDay(), settings(), (elapsedMs() - lastTouch) / 60_000.0, clockTrusted(), woken,
        )
        set(want)
    }

    /** The calendar is in front again: a fresh two minutes, bright. */
    fun resume() {
        active = true
        woken = false
        touched()
        set(Rest.BRIGHT)
    }

    /** Another screen is in front, or the app is going away: bright, and undo anything done as root. */
    fun pause() {
        active = false
        set(Rest.BRIGHT)
    }

    /**
     * Debug builds only (DebugHooks): rest now, to measure waking. The next tick or touch goes
     * by the rule again.
     */
    fun restNowForDebug(rest: Rest) {
        if (!active) return
        woken = false
        set(rest)
    }

    private fun set(rest: Rest) {
        if (rest == state) return
        state = rest
        screen.show(rest)
    }
}
