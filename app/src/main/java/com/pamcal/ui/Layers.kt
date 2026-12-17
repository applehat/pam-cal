package com.pamcal.ui

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import com.pamcal.App
import com.pamcal.net.UseMyPhone
import com.pamcal.settings.SetDatePopover
import com.pamcal.settings.SettingsPopover
import com.pamcal.welcome.WelcomeLayer

/**
 * Everything PamCal shows over the calendar, in the calendar's own window: Use my phone, Settings
 * with its Restart and Turn off questions, Set the date, and the welcome after a boot. Nothing in
 * PamCal starts another PamCal activity; on this frame a switch between two windows flashed the
 * glass black (docs/display-flash.md). [root] is the window's content: the calendar at the bottom,
 * then each layer, hidden until opened, in this order from the bottom:
 *
 *   calendar, Use my phone, Settings, Restart/Turn off question, Set the date, welcome
 *
 * [onChanged] is told whenever a layer opens or closes, so the calendar can stop and start its own
 * clock for returning to today, and its screen rest.
 */
class Layers(private val activity: Activity, home: View, private val onChanged: () -> Unit) {

    private val app = App.from(activity)
    private val main = Handler(Looper.getMainLooper())

    val phone = UseMyPhone(activity) { changed() }
    // Set the date closing after the lost-track Fix, with the clock still wrong, brings the welcome back.
    val setDate = SetDatePopover(activity, app.clock) { welcome.setDateClosed(); changed() }
    val settings = SettingsPopover(activity, onSetDate = { open(SET_DATE) }, onClosed = { changed() })
    val welcome = WelcomeLayer(activity, app.clock, app.settings, openSetDate = { open(SET_DATE) }, onClosed = { changed() })

    val root = FrameLayout(activity).apply {
        addView(home)
        addView(phone.popover)
        addView(settings.popover)
        addView(settings.confirm)
        addView(setDate.popover)
        addView(welcome.view)
    }

    /** Settings and Set the date close after two minutes untouched, as their screens used to. */
    private val idle = Runnable { idleClose() }

    init {
        settings.popover.onTouched = { touched() }
        setDate.popover.onTouched = { touched() }
        settings.confirm.setOnTouchListener { _, _ -> touched(); false }
    }

    /** Any layer is up. The calendar does not return to today under it. */
    val anyOpen: Boolean get() = phone.isOpen || settings.isOpen || setDate.isOpen || welcome.isOpen

    /** A layer that must keep the screen bright: everything but the welcome, which may dim. */
    val busy: Boolean get() = phone.isOpen || settings.isOpen || setDate.isOpen

    /** Opens [name] ([CONNECT], [SETTINGS], [SET_DATE], [WELCOME]). False for a name it does not know. */
    fun open(name: String): Boolean {
        when (name) {
            CONNECT -> phone.open()
            SETTINGS -> settings.open()
            SET_DATE -> setDate.open()
            WELCOME -> welcome.open()
            else -> return false
        }
        changed()
        return true
    }

    /** The Back key: closes the top layer. False when none took it. The welcome stays until answered. */
    fun back(): Boolean = when {
        welcome.isOpen -> true
        setDate.isOpen -> { setDate.close(); true }
        settings.confirmOpen -> { settings.closeConfirm(); true }
        settings.isOpen -> { settings.close(); true }
        phone.isOpen -> { phone.close(); true }
        else -> false
    }

    /**
     * The Home intent (the gold button over Android settings, the watcher): the calendar comes
     * forward with nothing over it, as when it cleared the screens above it. The welcome stays.
     */
    fun closeForHome() {
        setDate.close()
        settings.close()
        phone.close()
    }

    fun onStart() = phone.onActivityStart()
    fun onStop() = phone.onActivityStop()

    fun onResume() {
        welcome.onActivityResume()
        armIdle()
    }

    fun onPause() {
        main.removeCallbacks(idle)
        settings.onActivityPause()
        welcome.onActivityPause()
    }

    fun onPermissionsResult(requestCode: Int, grantResults: IntArray): Boolean =
        phone.onPermissionsResult(requestCode, grantResults)

    private fun touched() = armIdle()

    private fun armIdle() {
        main.removeCallbacks(idle)
        if ((settings.isOpen || setDate.isOpen) && !settings.working) main.postDelayed(idle, Tokens.Time.REST_AFTER_MS)
    }

    private fun idleClose() {
        when {
            settings.working -> return
            setDate.isOpen -> setDate.close()
            settings.isOpen -> settings.close()
        }
    }

    private fun changed() {
        armIdle()
        onChanged()
    }

    companion object {
        const val CONNECT = "connect"
        const val SETTINGS = "settings"
        const val SET_DATE = "set-date"
        const val WELCOME = "welcome"
    }
}
