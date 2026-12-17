package com.pamcal.core

/**
 * The rules that keep PamCal on the glass after a crash (docs/crash-recovery.md "Coming back after a crash").
 * No Android in here, so they are tested on the desktop; app/.../watch/ feeds them what it sees.
 *
 * Times are uptime (Android's elapsedRealtime) on one boot, never the wall clock: the frame has
 * no clock chip and its date jumps. A boot is told apart by [Moment.boot], any string that is the
 * same for the whole of one boot and different on the next.
 */
object CrashRule {
    /** More than this many crashes ... */
    const val LIMIT = 3

    /** ... within this much uptime, and the next start opens the safe screen. */
    const val WINDOW_MS = 5 * 60_000L

    /** A moment on one boot. */
    data class Moment(val boot: String, val elapsedMs: Long)

    /**
     * True when the app has crashed (or was killed frozen) more than [LIMIT] times in the last
     * [WINDOW_MS] of this boot, not counting crashes from before [clearedAt] ("Try again").
     * Crashes on another boot never count: a restart of the frame is a fresh start.
     */
    fun safeMode(crashes: List<Moment>, now: Moment, clearedAt: Moment? = null): Boolean =
        recent(crashes, now, clearedAt) > LIMIT

    /** How many of [crashes] count towards safe mode at [now]. */
    fun recent(crashes: List<Moment>, now: Moment, clearedAt: Moment? = null): Int {
        val cleared = clearedAt?.takeIf { it.boot == now.boot }?.elapsedMs
        return crashes.count {
            it.boot == now.boot &&
                it.elapsedMs <= now.elapsedMs &&
                now.elapsedMs - it.elapsedMs <= WINDOW_MS &&
                (cleared == null || it.elapsedMs > cleared)
        }
    }
}

/**
 * The watcher's rule (app/.../watch/WatchService): every [TICK_MS] it looks at the app and decides
 * whether to leave it alone, bring the calendar back to the front, or kill a frozen app and start
 * it again.
 *
 * It must never fight the owner: while Android's own Settings is open through PamCal's
 * "Android settings" row, and while the screen is resting (dim or off), a living app is left
 * alone. Android itself restarts a Home app that died, so the watcher only steps in when that has
 * not happened after a grace period.
 */
object WatchRule {
    /** How often the watcher looks, and pings the main thread. One small binder call and one broadcast. */
    const val TICK_MS = 10_000L

    /**
     * No answer from the main thread for this long and it counts as frozen: four pings in a row
     * went unanswered. Android's own ANR is 5 s, but only when someone touches the glass; a frozen
     * calendar nobody touches is found only here.
     */
    const val FROZEN_MS = 45_000L

    /** A new main process gets this long to draw before its silence counts. Start-up on this frame can take 10 s. */
    const val START_GRACE_MS = 30_000L

    /** Dead, or not in front, for this long before the watcher steps in. Android usually restarts Home in 1 to 3 s. */
    const val AWAY_MS = 15_000L

    /** With Android settings open and the app (and so its gold way back) dead, the watcher waits this long. */
    const val SETTINGS_ORPHAN_MS = 2 * 60_000L

    /** Android settings opened this recently still counts as open even if a PamCal screen was seen in front. */
    const val SETTINGS_OPENING_MS = 10_000L

    enum class Act {
        /** Leave it alone. */
        NOTHING,
        /** The app is not in front (or not running): start the calendar. */
        START_HOME,
        /** The app is in front but its main thread has stopped answering, or Android shows an error over it: kill it and start the calendar. */
        RESTART,
        /** Android shows an error dialog for the app while the owner is in Android settings: kill it, which takes the dialog away, and nothing more. */
        KILL,
    }

    /** What the watcher sees, all times in uptime ms. */
    data class Seen(
        val now: Long,
        /** The main process is running. */
        val alive: Boolean,
        /** A PamCal screen is the one in front (the main process is the foreground app). */
        val inFront: Boolean,
        /** When the main thread last answered a ping; the start of the current main process counts as an answer. */
        val lastAnswer: Long,
        /** When the current main process was first seen (for [START_GRACE_MS]). */
        val processSince: Long,
        /** Since when it has been dead, or not in front; null while it is alive and in front. */
        val awaySince: Long?,
        /** When the "Android settings" row last opened Android's Settings, or null if that is over. */
        val androidSettingsSince: Long?,
        /** The calendar has dimmed or switched off its screen (screen rest). */
        val resting: Boolean,
        /**
         * Android lists the main process as crashed or not responding: its "has stopped" or "isn't
         * responding" dialog is up. Killing the process takes the dialog away with it.
         */
        val inError: Boolean = false,
    )

    fun decide(s: Seen): Act {
        // A dialog from Android over the calendar is never left up, resting or not: Pam cannot
        // answer it. (A frozen app at rest is found this way: a touch makes Android's ANR.)
        if (s.alive && s.inError) return if (s.androidSettingsSince != null) Act.KILL else Act.RESTART
        val away = s.awaySince?.let { s.now - it } ?: 0L
        if (!s.alive) {
            // Dead. Android restarts its Home app by itself; step in only if it has not.
            val wait = if (s.androidSettingsSince != null) SETTINGS_ORPHAN_MS else AWAY_MS
            return if (away >= wait) Act.START_HOME else Act.NOTHING
        }
        if (s.androidSettingsSince != null) return Act.NOTHING
        if (s.resting) return Act.NOTHING
        if (!s.inFront) return if (away >= AWAY_MS) Act.START_HOME else Act.NOTHING
        return if (frozen(s)) Act.RESTART else Act.NOTHING
    }

    /** True when the main thread has been silent too long, past a fresh process's grace. */
    fun frozen(s: Seen): Boolean =
        s.now - s.processSince >= START_GRACE_MS && s.now - s.lastAnswer >= FROZEN_MS

    /**
     * Whether Android settings still counts as open: it does until a PamCal screen is seen in front
     * after the first few seconds (the calendar can still be in front the moment the row is tapped).
     */
    fun androidSettingsStillOpen(since: Long?, now: Long, inFront: Boolean): Long? = when {
        since == null -> null
        inFront && now - since >= SETTINGS_OPENING_MS -> null
        else -> since
    }
}
