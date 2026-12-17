package com.pamcal.clock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.pamcal.AppClock
import com.pamcal.BuildConfig
import com.pamcal.core.BootClock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The frame's clock. It has no working clock chip (docs/hardware.md, no working clock): after a
 * power cut it boots at the day /system was last written, so this can be wrong.
 *
 * Two floors tell a wrong clock. [buildTimeMs] is when this APK was built, from
 * the build computer's clock (BuildConfig), not when it was installed: an install
 * while the frame's clock was wrong would set the floor wrong too. [trusted] is the
 * last time the app saw a clock it trusts, with the boot and the uptime it was saved
 * at: saved once a minute while it runs and looks right, whenever the clock is set,
 * and just before Restart or Turn off. A clock earlier than either is plainly wrong:
 * it went back, which after a power cut is what this frame does.
 *
 * When it is wrong, [bestGuessMs] is the calendar's best guess (BootClock.bestGuess): the last
 * trusted time plus what the uptime clock says has passed. The welcome and Set the date both
 * use it. After a clean Restart, [restoreAfterCleanRestart] sets the clock from the saved time.
 */
class FrameClock(
    private val buildTimeMs: Long,
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
    private val setter: TimeSetter,
    private val trusted: TrustedTime = TrustedTime.InMemory(),
    /** Which boot this is (Android's boot count and the kernel's boot id). */
    private val boot: () -> BootClock.Boot = { BootClock.Boot(null, null) },
    /** Uptime since this boot, `SystemClock.elapsedRealtime`. */
    private val elapsedMs: () -> Long = SystemClock::elapsedRealtime,
) : AppClock {

    private val main = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<Runnable>()
    private var lastDay: LocalDate = today()
    private var ticking = false

    override fun today(): LocalDate = Instant.ofEpochMilli(nowMs()).atZone(zone()).toLocalDate()

    override fun nowMinutes(): Int {
        val t = Instant.ofEpochMilli(nowMs()).atZone(zone())
        return t.hour * 60 + t.minute
    }

    override fun looksRight(): Boolean {
        val now = nowMs()
        if (buildTimeMs > 0L && now < buildTimeMs) return false
        val last = trusted.get()
        return last <= 0L || now >= last - SLACK_MS
    }

    override fun lastTrustedMs(): Long? = trusted.get().takeIf { it > 0L }

    override fun bestGuessMs(): Long = BootClock.bestGuess(nowMs(), looksRight(), trusted.mark(), boot(), elapsedMs())

    /** Saves now as the last trusted time: the clock was just set, or it looks right and a minute went by. */
    private fun trustNow(): BootClock.Mark = BootClock.Mark(nowMs(), boot(), elapsedMs()).also { trusted.put(it) }

    override fun markTrusted() { trustNow() }

    private fun saveIfDue() {
        if (looksRight() && nowMs() - trusted.get() >= SAVE_EVERY_MS) trustNow()
    }

    override fun recordStop(kind: BootClock.StopKind) {
        // Only a clock that looks right is worth carrying over a restart; otherwise the next boot
        // has nothing better than the last trusted time, which is the lost-track case.
        trusted.putStop(if (looksRight()) BootClock.CleanStop(kind, trustNow()) else null)
    }

    override fun clearStop() = trusted.putStop(null)

    /**
     * At the start of the process, before anything is drawn: if this is the boot right after a
     * clean Restart (BootClock.afterCleanRestart), sets the system clock to the saved time plus
     * the restart, and returns true. The record is used up once this is a later boot, whatever
     * the answer, so it can never act twice. Runs `su` (a few hundred ms) only in that one case.
     */
    fun restoreAfterCleanRestart(): Boolean {
        val stop = trusted.stop() ?: return false
        val thisBoot = boot()
        if (stop.at.boot.sameAs(thisBoot)) return false // the restart has not happened yet
        trusted.putStop(null)
        val at = BootClock.afterCleanRestart(stop, trusted.mark(), thisBoot, elapsedMs())
        Log.i(TAG, "clean stop ${stop.encode()} on boot $thisBoot: ${if (at == null) "not a clean restart" else "setting the clock to $at"}")
        if (at == null || looksRight() && nowMs() >= at - SLACK_MS) return false
        return setTime(at, null)
    }

    override fun setTime(epochMs: Long, zoneId: String?): Boolean {
        val ok = try {
            setter.set(epochMs, zoneId)
        } catch (e: Throwable) {
            false
        }
        if (ok) {
            trustNow()
            timeChanged()
        }
        return ok
    }

    override fun addListener(listener: Runnable) {
        listeners.addIfAbsent(listener)
    }

    override fun removeListener(listener: Runnable) {
        listeners.remove(listener)
    }

    /** Starts the midnight watch and listens for the system clock being set. Call once. */
    fun start(context: Context?) {
        if (ticking) return
        ticking = true
        context?.applicationContext?.registerReceiver(
            object : BroadcastReceiver() {
                override fun onReceive(c: Context?, intent: Intent?) {
                    // Someone set the clock on purpose (network time, Android's Settings, our own
                    // root `date`; on the frame every change sends this broadcast): trust it. Never
                    // a time before this APK was built, which is never right.
                    if (intent?.action == Intent.ACTION_TIME_CHANGED && (buildTimeMs <= 0L || nowMs() >= buildTimeMs)) trustNow()
                    timeChanged()
                }
            },
            IntentFilter().apply {
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
                addAction(Intent.ACTION_DATE_CHANGED)
            },
        )
        saveIfDue()
        schedule()
    }

    private fun timeChanged() {
        lastDay = today()
        notifyListeners()
    }

    /**
     * Postdelayed time stops in deep sleep and the wall clock can be set under
     * us, so this does not trust one long timer: it wakes at midnight or every
     * 30 seconds, whichever is sooner, and compares the day.
     */
    private val tick = Runnable {
        val d = today()
        if (d != lastDay) {
            lastDay = d
            notifyListeners()
        }
        saveIfDue()
        schedule()
    }

    private fun schedule() {
        val z = zone()
        val now = Instant.ofEpochMilli(nowMs())
        val midnight = now.atZone(z).toLocalDate().plusDays(1).atStartOfDay(z).toInstant().toEpochMilli()
        val wait = (midnight - nowMs() + 250).coerceIn(250L, MAX_WAIT_MS)
        main.removeCallbacks(tick)
        main.postDelayed(tick, wait)
    }

    private fun notifyListeners() {
        val run = Runnable { listeners.forEach { it.run() } }
        if (Looper.myLooper() == Looper.getMainLooper()) run.run() else main.post(run)
        // The clock may have moved far; the next wake-up must be measured from the new time.
        main.post { schedule() }
    }

    companion object {
        private const val TAG = "PamCalClock"
        private const val MAX_WAIT_MS = 30_000L

        /**
         * How often the trusted time is saved while the clock looks right, so that after a power
         * cut the best guess is when the power went, to within this. One small write a minute:
         * `shared_prefs/pamcal_clock.xml`, about 300 bytes, which Android rewrites whole (it
         * renames the old file to .bak first). 1,440 small writes a day is nothing to the eMMC's
         * wear levelling.
         */
        const val SAVE_EVERY_MS = 60_000L
        /** A clock this little behind the saved time is not called wrong (network time nudges it back a little). */
        const val SLACK_MS = 2 * 60_000L

        /** This boot, as the start-up song tells boots apart. */
        fun currentBoot(context: Context): BootClock.Boot =
            com.pamcal.sound.StartupSong.bootMark(context).let { BootClock.Boot(it.count, it.id) }

        /**
         * The real clock: the build time from BuildConfig, the trusted time in SharedPreferences.
         * After a clean Restart it sets the system clock first (restoreAfterCleanRestart).
         */
        fun create(context: Context): FrameClock {
            val app = context.applicationContext
            val boot by lazy { currentBoot(app) }
            return FrameClock(
                BuildConfig.BUILD_TIME_MS,
                setter = SystemTimeSetter(app),
                trusted = TrustedTime.Prefs(app),
                boot = { boot },
            ).also {
                runCatching { it.restoreAfterCleanRestart() }.onFailure { e -> Log.w(TAG, "restore after restart", e) }
                it.start(app)
            }
        }
    }
}

/**
 * The last time the app trusted the clock (epoch ms, or 0 for never), with the boot and uptime it
 * was saved at, and the clean-stop record left by Restart or Turn off.
 */
interface TrustedTime {
    fun get(): Long = mark()?.wallMs ?: 0L
    fun mark(): BootClock.Mark?
    fun put(mark: BootClock.Mark)
    /** Only the wall time, on no known boot (tests, and old saves from before the boot was kept). */
    fun put(ms: Long) = put(BootClock.Mark(ms, BootClock.Boot(null, null), 0L))
    fun stop(): BootClock.CleanStop?
    fun putStop(stop: BootClock.CleanStop?)

    class InMemory(ms: Long = 0L) : TrustedTime {
        private var mark: BootClock.Mark? = if (ms > 0L) BootClock.Mark(ms, BootClock.Boot(null, null), 0L) else null
        private var stop: BootClock.CleanStop? = null
        override fun mark() = mark
        override fun put(mark: BootClock.Mark) { this.mark = mark }
        override fun stop() = stop
        override fun putStop(stop: BootClock.CleanStop?) { this.stop = stop }
    }

    /**
     * In SharedPreferences `pamcal_clock`, written with commit() so a power cut right after cannot
     * lose it. `last_trusted_ms` stays as it was (older builds read it); `last_trusted_mark` adds
     * the boot and uptime ("wall|boot count|boot id|uptime"); `clean_stop` is "RESTART|" or
     * "TURN_OFF|" and a mark, removed at the next boot's start.
     */
    class Prefs(context: Context) : TrustedTime {
        private val prefs = context.applicationContext.getSharedPreferences("pamcal_clock", Context.MODE_PRIVATE)

        override fun mark(): BootClock.Mark? {
            val ms = prefs.getLong(KEY, 0L)
            if (ms <= 0L) return null
            return BootClock.Mark.decode(prefs.getString(MARK, null))?.takeIf { it.wallMs == ms }
                ?: BootClock.Mark(ms, BootClock.Boot(null, null), 0L)
        }

        override fun put(mark: BootClock.Mark) {
            prefs.edit().putLong(KEY, mark.wallMs).putString(MARK, mark.encode()).commit()
        }

        override fun stop() = BootClock.CleanStop.decode(prefs.getString(STOP, null))

        override fun putStop(stop: BootClock.CleanStop?) {
            val e = prefs.edit()
            if (stop == null) e.remove(STOP) else e.putString(STOP, stop.encode())
            e.commit()
        }

        private companion object {
            const val KEY = "last_trusted_ms"
            const val MARK = "last_trusted_mark"
            const val STOP = "clean_stop"
        }
    }
}
