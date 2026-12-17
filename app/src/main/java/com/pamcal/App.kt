package com.pamcal

import android.app.Application
import android.content.Context
import android.content.pm.ActivityInfo
import com.pamcal.data.PlanStore
import com.pamcal.data.SqlitePlanStore
import com.pamcal.clock.FrameClock
import com.pamcal.settings.FrameSettings
import com.pamcal.settings.OverlayService
import java.time.DayOfWeek
import java.time.LocalDate

/*
 * The three things every screen and the phone server share, and where to get them:
 * the plan store, the clock and the settings. App.onCreate makes the real ones; the
 * desktop tests pass their own.
 */

/** What day and time it is. The frame has no clock chip, so this can be wrong after a power cut until someone sets it. */
interface AppClock {
    fun today(): LocalDate

    /** Minutes after midnight, now. */
    fun nowMinutes(): Int

    /**
     * False when the clock is plainly wrong: earlier than when this app was built, or earlier
     * than the last time the app saw a clock it trusted.
     */
    fun looksRight(): Boolean

    /**
     * The best guess at the time when the clock looks wrong: the last trusted time the app saved,
     * or null if there is none. The set-the-date screen starts from it.
     */
    fun lastTrustedMs(): Long? = null

    /**
     * The calendar's best guess of now (core BootClock.bestGuess): the clock itself when it looks
     * right, otherwise the last trusted time plus what the uptime clock says has passed since.
     * The welcome and Set the date both start from this, so they always agree.
     */
    fun bestGuessMs(): Long = lastTrustedMs()?.takeIf { !looksRight() }
        ?: today().atTime(nowMinutes() / 60, nowMinutes() % 60).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** Restart or Turn off is about to run: save the time and that it was a clean stop. */
    fun recordStop(kind: com.pamcal.core.BootClock.StopKind) = markTrusted()

    /** The restart or turn-off did not happen after all: forget the clean-stop record. */
    fun clearStop() {}

    /**
     * Saves now as the last trusted time, at once. Someone said the clock is right, or the
     * frame is about to restart or turn off and the clock looks right.
     */
    fun markTrusted() {}

    /**
     * Sets the frame's clock. [zoneId] is an IANA zone such as "America/Chicago", or null to keep the zone.
     * Returns false if it could not be set. Listeners are told when it changes.
     */
    fun setTime(epochMs: Long, zoneId: String?): Boolean

    /** Called on the main thread when the day changes: at midnight, and whenever the clock is set. */
    fun addListener(listener: Runnable)

    fun removeListener(listener: Runnable)
}

/**
 * How the frame hangs, and so which way up every PamCal screen is. Screens lay themselves out
 * wide or tall from the size they are given, never from this setting.
 */
enum class Hang(
    /** The ActivityInfo.SCREEN_ORIENTATION_* every PamCal activity asks for. */
    val screenOrientation: Int,
) {
    /** Follow the accelerometer, all four ways up. */
    AUTOMATIC(ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR),
    /** Locked wide (1920 x 1080), either way up. */
    WIDE(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE),
    /** Locked tall (1080 x 1920), either way up. */
    TALL(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT),
}

/** The choices on the Settings screen. */
interface AppSettings {
    /** First column of the month. Sunday unless changed. */
    val weekStart: DayOfWeek

    /** Printed holidays on or off. On unless changed. */
    val showHolidays: Boolean

    /** How the frame hangs: follow the sensor, or lock wide or tall. Automatic unless changed. */
    val hang: Hang

    /** The seasonal, holiday and birthday looks. Off is the original green look on every day. On unless changed. */
    val seasonalLooks: Boolean

    /** How far ahead Coming up looks: the "Coming up shows" row. One month (30 days) unless changed. */
    val comingUp: com.pamcal.core.ComingUp.Span get() = com.pamcal.core.ComingUp.Span.DEFAULT

    /** Called on the main thread after any setting changes. */
    fun addListener(listener: Runnable)

    fun removeListener(listener: Runnable)
}

class App : Application() {
    lateinit var store: PlanStore
        private set
    lateinit var clock: AppClock
        private set
    lateinit var settings: AppSettings
        private set

    override fun onCreate() {
        super.onCreate()
        // Every process writes its crashes down first (watch/CrashLog). The watcher's own process
        // (com.pamcal:watch) needs nothing else: no plans, no clock, no settings.
        val process = com.pamcal.watch.CrashLog.processName()
        // (Not under the desktop tests: ending the process there would end the test run.)
        if (android.os.Build.FINGERPRINT != "robolectric") com.pamcal.watch.CrashLog.install(this, process)
        if (process.endsWith(":watch")) return
        store = SqlitePlanStore(this)
        clock = FrameClock.create(this)
        settings = FrameSettings(this)
        // If an earlier run died with the screen switched off as root, switch it back on.
        com.pamcal.ui.ScreenLight.restoreAtStart(this)
        // The floating "Back to the calendar" button over Android's Settings goes away as soon as any PamCal screen is in front.
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: android.app.Activity) = OverlayService.pamcalInFront()
            override fun onActivityCreated(activity: android.app.Activity, savedInstanceState: android.os.Bundle?) {}
            override fun onActivityStarted(activity: android.app.Activity) {}
            override fun onActivityPaused(activity: android.app.Activity) {}
            override fun onActivityStopped(activity: android.app.Activity) {}
            override fun onActivitySaveInstanceState(activity: android.app.Activity, outState: android.os.Bundle) {}
            override fun onActivityDestroyed(activity: android.app.Activity) {}
        })
        // The watcher in its own process, and the main thread's answer to its pings.
        com.pamcal.watch.WatchLink.Pulse.register(this)
        com.pamcal.watch.WatchLink.start(this)
        // The calendar's Wi-Fi is only ever its own network (Use my phone) or off. After a boot, or
        // after PamCal died with its network up, put it back to off.
        if (android.os.Build.FINGERPRINT != "robolectric") com.pamcal.net.NamedWifi.atAppStart(this)
        // Hardware overlays off (they come back at each boot): the owner's choice against the
        // black flashes on window switches (docs/display-flash.md).
        if (android.os.Build.FINGERPRINT != "robolectric") com.pamcal.ui.HardwareOverlays.turnOffAtStart()
    }

    companion object {
        fun from(context: Context): App = context.applicationContext as App
    }
}
