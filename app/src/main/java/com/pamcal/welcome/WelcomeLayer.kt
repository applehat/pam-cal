package com.pamcal.welcome

import android.os.Handler
import android.os.Looper
import android.view.View
import com.pamcal.AppClock
import com.pamcal.AppSettings
import com.pamcal.core.Seasons
import com.pamcal.ui.ScreenLook
import com.pamcal.ui.Themes
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * The welcome, on PamCal's first start after each boot: a layer over the whole calendar, in the
 * calendar's own window, so answering it changes one picture and no window ([view], full size and
 * opaque, as the welcome screen always looked). It never goes away by itself: a calendar on the
 * wrong day is worse than a question waiting. Back does nothing. The time on it turns over with
 * the clock. The calendar's screen rest keeps the night rule off while it is up.
 *
 * Two versions (docs/clock.md "The welcome after each boot"): "Is this still right?" with the clock's date and time when
 * the clock looks right (as after a clean Restart, when PamCal has already set it), and "lost
 * track" when it does not, which shows no time as now, only when it was last right, and offers
 * only Fix. Then, if Set the date closes without setting the clock (Cancel, its two idle minutes,
 * the Home intent), the welcome comes back: the calendar never shows a day it knows is wrong
 * without a question over it.
 */
class WelcomeLayer(
    context: android.content.Context,
    private val clock: AppClock,
    private val settings: AppSettings,
    openSetDate: () -> Unit,
    private val onClosed: () -> Unit,
) {
    val view = WelcomeView(context).apply { visibility = View.GONE }

    /** Lost track and Fix was tapped: Set the date is up in its place. */
    private var awaitingFix = false
    private val actions = WelcomeActions(clock, {
        awaitingFix = WelcomeActions.lostTrack(clock)
        openSetDate()
    }) { close() }
    private val main = Handler(Looper.getMainLooper())
    private val clockListener = Runnable { show() }

    private val tick = object : Runnable {
        override fun run() {
            show()
            // Wake at the next whole minute, so the time on screen turns over with the clock.
            val ms = System.currentTimeMillis()
            main.postDelayed(this, (60_000 - ms % 60_000 + 50).coerceIn(250, 60_050))
        }
    }

    val isOpen: Boolean get() = view.visibility == View.VISIBLE

    init {
        view.onYes = { actions.yes() }
        view.onFix = { actions.fix() }
        // Touches never fall through to the calendar under it.
        view.isClickable = true
    }

    fun open() {
        if (isOpen) return
        clock.addListener(clockListener)
        show()
        view.visibility = View.VISIBLE
        main.removeCallbacks(tick)
        main.post(tick)
    }

    /**
     * Set the date closed. If it was opened by the lost-track Fix and the clock still looks wrong,
     * the welcome opens again; true when it did.
     */
    fun setDateClosed(): Boolean {
        if (!awaitingFix) return false
        awaitingFix = false
        if (clock.looksRight()) return false
        open()
        return true
    }

    private fun close() {
        if (!isOpen) return
        view.visibility = View.GONE
        main.removeCallbacks(tick)
        clock.removeListener(clockListener)
        onClosed()
    }

    /** The calendar left the glass or came back: the minute tick only runs while it shows. */
    fun onActivityPause() = main.removeCallbacks(tick)

    fun onActivityResume() {
        if (!isOpen) return
        main.removeCallbacks(tick)
        main.post(tick)
    }

    private fun show() {
        val zone = ZoneId.systemDefault()
        val lost = WelcomeActions.lostTrack(clock)
        // The day for the look: the clock's when it looks right, else the best guess, which is
        // what Set the date opens on, so the two always agree.
        val today = if (lost) Instant.ofEpochMilli(clock.bestGuessMs()).atZone(zone).toLocalDate() else clock.today()
        view.today = today
        view.minutes = clock.nowMinutes()
        view.lostTrack = lost
        view.lastKnown = clock.lastTrustedMs()?.let { LocalDateTime.ofInstant(Instant.ofEpochMilli(it), zone) }
        view.look = if (!settings.seasonalLooks) ScreenLook.PLAIN else Themes.forLook(Seasons.lookOn(today), today)
        view.invalidate()
    }
}
