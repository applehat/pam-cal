package com.pamcal.welcome

import com.pamcal.AppClock

/** What the two buttons do. No Android, so it is tested on the desktop. */
class WelcomeActions(
    private val clock: AppClock,
    private val openSetDate: () -> Unit,
    private val close: () -> Unit,
) {
    /** "Yes, that's right": the clock is trusted from now, and the calendar is shown. */
    fun yes() {
        clock.markTrusted()
        close()
    }

    /** "Fix the date and time": the set-the-date screen, and the calendar after it. */
    fun fix() {
        openSetDate()
        close()
    }

    companion object {
        /** True when the screen says the frame lost track of the time, and offers no "Yes". */
        fun lostTrack(clock: AppClock): Boolean = !clock.looksRight()
    }
}
