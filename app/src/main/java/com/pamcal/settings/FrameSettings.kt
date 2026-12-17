package com.pamcal.settings

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.pamcal.AppSettings
import com.pamcal.Hang
import com.pamcal.core.ScreenRest
import java.time.DayOfWeek
import java.util.concurrent.CopyOnWriteArrayList

/** The choices on the Settings screen, kept in SharedPreferences and written with commit() so a power cut cannot lose one. */
class FrameSettings(context: Context) : AppSettings {
    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val main = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<Runnable>()

    override val weekStart: DayOfWeek
        get() = runCatching { DayOfWeek.of(prefs.getInt(WEEK_START, DayOfWeek.SUNDAY.value)) }.getOrDefault(DayOfWeek.SUNDAY)

    override val showHolidays: Boolean get() = prefs.getBoolean(HOLIDAYS, true)

    init {
        // Before Automatic there was a "tall" true/false. The owner wants every frame to follow
        // the sensor, so old installs move to Automatic: the old choice is dropped, once.
        if (prefs.contains(OLD_TALL)) prefs.edit().remove(OLD_TALL).commit()
    }

    override val hang: Hang
        get() = runCatching { Hang.valueOf(prefs.getString(HANG, null) ?: return Hang.AUTOMATIC) }.getOrDefault(Hang.AUTOMATIC)

    /** The owner's jingle once per boot (sound/StartupSong). On unless changed. */
    val startupSong: Boolean get() = prefs.getBoolean(STARTUP_SONG, true)

    override val seasonalLooks: Boolean get() = prefs.getBoolean(SEASONAL_LOOKS, true)

    fun setSeasonalLooks(on: Boolean) = save { putBoolean(SEASONAL_LOOKS, on) }

    override val comingUp: com.pamcal.core.ComingUp.Span
        get() = runCatching { com.pamcal.core.ComingUp.Span.valueOf(prefs.getString(COMING_UP, null) ?: return com.pamcal.core.ComingUp.Span.DEFAULT) }
            .getOrDefault(com.pamcal.core.ComingUp.Span.DEFAULT)

    fun setComingUp(span: com.pamcal.core.ComingUp.Span) = save { putString(COMING_UP, span.name) }

    fun setWeekStart(day: DayOfWeek) = save { putInt(WEEK_START, day.value) }

    fun setShowHolidays(on: Boolean) = save { putBoolean(HOLIDAYS, on) }

    fun setHang(hang: Hang) = save { putString(HANG, hang.name) }

    fun setStartupSong(on: Boolean) = save { putBoolean(STARTUP_SONG, on) }

    /** Screen rest: At night, Night is from, When left alone. Defaults in ScreenRest.RestSettings. */
    val rest: ScreenRest.RestSettings
        get() {
            val d = ScreenRest.RestSettings.DEFAULT
            return ScreenRest.RestSettings(
                atNight = runCatching { ScreenRest.AtNight.valueOf(prefs.getString(AT_NIGHT, null) ?: d.atNight.name) }.getOrDefault(d.atNight),
                nightStart = Math.floorMod(prefs.getInt(NIGHT_START, d.nightStart), ScreenRest.MINUTES_PER_DAY),
                nightEnd = Math.floorMod(prefs.getInt(NIGHT_END, d.nightEnd), ScreenRest.MINUTES_PER_DAY),
                leftAlone = runCatching { ScreenRest.LeftAlone.valueOf(prefs.getString(LEFT_ALONE, null) ?: d.leftAlone.name) }.getOrDefault(d.leftAlone),
            )
        }

    fun setAtNight(v: ScreenRest.AtNight) = save { putString(AT_NIGHT, v.name) }
    fun setNightStart(minutes: Int) = save { putInt(NIGHT_START, Math.floorMod(minutes, ScreenRest.MINUTES_PER_DAY)) }
    fun setNightEnd(minutes: Int) = save { putInt(NIGHT_END, Math.floorMod(minutes, ScreenRest.MINUTES_PER_DAY)) }
    fun setLeftAlone(v: ScreenRest.LeftAlone) = save { putString(LEFT_ALONE, v.name) }

    private fun save(edit: android.content.SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(edit).commit()
        val run = Runnable { listeners.forEach { it.run() } }
        if (Looper.myLooper() == Looper.getMainLooper()) run.run() else main.post(run)
    }

    override fun addListener(listener: Runnable) {
        listeners.addIfAbsent(listener)
    }

    override fun removeListener(listener: Runnable) {
        listeners.remove(listener)
    }

    private companion object {
        const val FILE = "pamcal_settings"
        const val WEEK_START = "week_start"
        const val HOLIDAYS = "show_holidays"
        const val OLD_TALL = "tall"
        const val HANG = "hang"
        const val STARTUP_SONG = "startup_song"
        const val SEASONAL_LOOKS = "seasonal_looks"
        const val COMING_UP = "coming_up"
        const val AT_NIGHT = "rest_at_night"
        const val NIGHT_START = "rest_night_start"
        const val NIGHT_END = "rest_night_end"
        const val LEFT_ALONE = "rest_left_alone"
    }
}
