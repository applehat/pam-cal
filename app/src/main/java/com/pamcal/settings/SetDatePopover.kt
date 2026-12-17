package com.pamcal.settings

import android.content.Context
import com.pamcal.AppClock
import com.pamcal.ui.Popover
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Set the date and time, as a pop-over on the calendar. Settings opens it on request and the
 * welcome's "Fix the date and time" opens it after a boot; either way it is the same card.
 * Set or Cancel closes it.
 */
class SetDatePopover(context: Context, private val clock: AppClock, private val onClosed: () -> Unit) {

    val view = SetDateView(context)
    val popover = Popover(context, view)

    val isOpen: Boolean get() = popover.isOpen

    init {
        view.onCancel = { close() }
        view.onSet = {
            val at = view.chosen().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            if (clock.setTime(at, null)) close() else {
                view.message = Words.NOT_TAKEN
                view.invalidate()
            }
        }
    }

    fun open() {
        if (isOpen) return
        view.message = null
        view.clockLooksWrong = !clock.looksRight()
        view.load(startingPoint(clock))
        view.invalidate()
        popover.show()
    }

    fun close() {
        if (!isOpen) return
        popover.hide()
        onClosed()
    }

    companion object {
        /**
         * Where the fields start: the calendar's best guess of now (AppClock.bestGuessMs), the same
         * one the welcome goes by. When the clock looks right that is the clock; when it went back
         * to the floor after a power cut, it is the last trusted time plus this boot's uptime.
         */
        fun startingPoint(clock: AppClock): LocalDateTime {
            if (clock.looksRight()) {
                val m = clock.nowMinutes()
                return LocalDateTime.of(clock.today(), LocalTime.of(m / 60, m % 60))
            }
            return Instant.ofEpochMilli(clock.bestGuessMs()).atZone(ZoneId.systemDefault()).toLocalDateTime().withSecond(0).withNano(0)
        }
    }
}
