package com.pamcal.settings

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import com.pamcal.App
import com.pamcal.data.SqlitePlanStore
import com.pamcal.sound.StartupSong
import com.pamcal.sound.Volume
import com.pamcal.ui.Popover
import com.pamcal.ui.Tokens

/**
 * Settings, as a pop-over on the calendar: the rows scroll inside one large card ([popover]), and
 * "Back to the calendar" closes it. Restart and Turn off ask first on [confirm], a second card
 * over the whole glass. Set the date is its own pop-over ([onSetDate] opens it above this one).
 *
 * Left untouched for two minutes it closes by itself, as the old Settings screen did, but never
 * while Restart or Turn off is under way.
 */
class SettingsPopover(
    private val activity: Activity,
    private val onSetDate: () -> Unit,
    private val onClosed: () -> Unit,
) {
    private val app = App.from(activity)
    private val settings = app.settings as FrameSettings
    private val main = Handler(Looper.getMainLooper())
    private val refresh = Runnable { show() }
    private var asking: FramePower.Action? = null
    private var previewing = false
    private var dimmedWindow = false

    val view = SettingsView(activity)
    val scroll = SettingsScroll(activity, view)
    val popover = Popover(activity, scroll)
    val confirm = ConfirmSheet(activity).apply {
        visibility = View.GONE
        onCancel = { closeConfirm() }
        onYes = { asking?.let { act(it) } }
    }

    val isOpen: Boolean get() = popover.isOpen
    val confirmOpen: Boolean get() = confirm.visibility == View.VISIBLE

    /** A restart or turn-off command is running: nothing may close Settings now. */
    val working: Boolean get() = confirmOpen && confirm.state == ConfirmSheet.State.WORKING

    init {
        view.apply {
            onBack = { close() }
            onSetDate = { this@SettingsPopover.onSetDate() }
            onWeekStart = { settings.setWeekStart(it) }
            onHolidays = { settings.setShowHolidays(it) }
            onSeasonalLooks = { settings.setSeasonalLooks(it) }
            onComingUp = { settings.setComingUp(it) }
            onHang = { settings.setHang(it) }
            onBrightness = { level -> setBrightness(level) }
            onStartupSong = { on -> setStartupSong(on) }
            onVolume = { level -> setVolume(level) }
            onAndroidSettings = { openAndroidSettings() }
            onAtNight = { settings.setAtNight(it) }
            onNightStart = { settings.setNightStart(it) }
            onNightEnd = { settings.setNightEnd(it) }
            onLeftAlone = { settings.setLeftAlone(it) }
            onRestart = { ask(FramePower.Action.RESTART) }
            onTurnOff = { ask(FramePower.Action.TURN_OFF) }
        }
    }

    fun open() {
        if (isOpen) return
        view.androidSettingsNote = null
        settings.addListener(refresh)
        app.clock.addListener(refresh)
        show()
        scroll.scrollTo(0, 0)
        view.scrollTop = 0f
        popover.show()
    }

    /** Back to the calendar, in one picture. A command already sent carries on. */
    fun close() {
        if (!isOpen) return
        if (working) return
        closeConfirm()
        popover.hide()
        settings.removeListener(refresh)
        app.clock.removeListener(refresh)
        stopPreview()
        if (dimmedWindow) {
            dimmedWindow = false
            activity.window.attributes = activity.window.attributes.also {
                it.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
        }
        onClosed()
    }

    /** The calendar left the glass (Android settings opened): a question is dropped, the song stops. */
    fun onActivityPause() {
        if (confirmOpen && confirm.state == ConfirmSheet.State.ASKING) closeConfirm()
        stopPreview()
    }

    private fun stopPreview() {
        if (previewing) { StartupSong.stop(); previewing = false }
    }

    // ------------------------------------------------------ restart, turn off

    private fun ask(action: FramePower.Action) {
        asking = action
        confirm.ask(action)
        confirm.visibility = View.VISIBLE
    }

    fun closeConfirm() {
        if (working) return
        asking = null
        confirm.visibility = View.GONE
        confirm.state = ConfirmSheet.State.ASKING
    }

    /**
     * Saves the clock, closes the plans, then asks root to restart or power off (FramePower).
     * The card says it is working; if every command failed it says so and keeps Cancel. If the
     * frame is still on a minute after a command was accepted, that is called a failure too.
     */
    private fun act(action: FramePower.Action) {
        confirm.state = ConfirmSheet.State.WORKING
        val power = FramePower(object : FramePower.Steps {
            override fun saveTrustedTime(action: FramePower.Action) = app.clock.recordStop(action.stopKind)
            override fun failed() = app.clock.clearStop()
            override fun closeStore() { (app.store as? SqlitePlanStore)?.close() }
        })
        Thread {
            val ok = power.run(action)
            main.post {
                if (!ok) failed() else main.postDelayed({ if (confirm.state == ConfirmSheet.State.WORKING) failed() }, STILL_ON_MS)
            }
        }.start()
    }

    private fun failed() {
        confirm.state = ConfirmSheet.State.FAILED
        // Still on: the next boot must not take this for a clean restart.
        app.clock.clearStop()
    }

    private fun openAndroidSettings() {
        if (AndroidSettings.open(activity)) view.androidSettingsNote = null
        else view.androidSettingsNote = Words.ANDROID_SETTINGS_REFUSED
        view.invalidate()
    }

    private fun setStartupSong(on: Boolean) {
        settings.setStartupSong(on)
        if (!on) { StartupSong.stop(); previewing = false }
    }

    /** Sets the music stream, then plays the song so the new level can be heard. A tap while it plays only changes the level. */
    private fun setVolume(level: Int) {
        Volume.set(activity, level)
        view.volume = Volume.level(activity)
        view.invalidate()
        if (!StartupSong.isPlaying) { StartupSong.play(activity); previewing = true }
    }

    private fun setBrightness(level: Int) {
        view.brightness = level
        view.invalidate()
        Thread {
            val ok = Brightness.set(activity, level)
            if (!ok) main.post {
                // No way to change the system setting: at least dim this window while Settings is open.
                dimmedWindow = true
                activity.window.attributes = activity.window.attributes.also { it.screenBrightness = Brightness.value(level) / 255f }
            }
        }.start()
    }

    private fun show() {
        val clock = app.clock
        val today = clock.today()
        val m = clock.nowMinutes()
        val h12 = (m / 60 % 12).let { if (it == 0) 12 else it }
        view.weekStart = settings.weekStart
        view.showHolidays = settings.showHolidays
        view.seasonalLooks = settings.seasonalLooks
        view.comingUp = settings.comingUp
        view.hang = settings.hang
        view.brightness = Brightness.level(activity)
        view.startupSong = settings.startupSong
        view.volume = Volume.level(activity)
        view.clockLooksWrong = !clock.looksRight()
        view.dateLine = "${Tokens.Words.WEEKDAYS[today.dayOfWeek.value % 7]}, ${Tokens.Words.MONTHS[today.monthValue - 1]} ${today.dayOfMonth}, ${today.year} · " +
            "$h12:${(m % 60).toString().padStart(2, '0')} ${if (m / 60 >= 12) "PM" else "AM"}"
        view.showAndroidSettings = AndroidSettings.available(activity)
        view.rest = settings.rest
        view.requestLayout()
        view.version = runCatching { activity.packageManager.getPackageInfo(activity.packageName, 0).versionName }.getOrNull() ?: ""
        view.invalidate()
    }

    private companion object {
        const val STILL_ON_MS = 60_000L
    }
}
