package com.pamcal.core

/**
 * What the calendar knows about the time after a boot. The frame has no clock chip: after any
 * power-off it comes up at Android's floor (docs/hardware.md, no working clock), so the system clock alone can be
 * days wrong. Nothing here reads a clock; every time is passed in.
 *
 * Two clocks are in play. The wall clock (epoch ms), which is what the calendar shows and what
 * can be wrong. And the uptime clock (`SystemClock.elapsedRealtime`), which counts exactly from
 * the start of this boot, including deep sleep, and cannot be set: so within one boot the time
 * passed is always known, and across a boot at least this boot's uptime has passed.
 */
object BootClock {

    /** Which boot something happened on: Android's boot count, and the kernel's random boot id. */
    data class Boot(val count: Int?, val id: String?) {
        /** True only when both are known to be the same boot; unknown is "not the same". */
        fun sameAs(other: Boot): Boolean = when {
            count != null && other.count != null -> count == other.count
            !id.isNullOrEmpty() && !other.id.isNullOrEmpty() -> id == other.id
            else -> false
        }

        /** True when this boot is known to come straight after [earlier]: no boot between. */
        fun follows(earlier: Boot): Boolean = when {
            count != null && earlier.count != null -> count == earlier.count + 1
            // No counts: only "a different boot" can be told, which is the best there is.
            !id.isNullOrEmpty() && !earlier.id.isNullOrEmpty() -> id != earlier.id
            else -> false
        }
    }

    /** A moment the calendar wrote down: the wall clock it trusted, on which boot, at what uptime. */
    data class Mark(val wallMs: Long, val boot: Boot, val elapsedMs: Long) {
        fun encode(): String = "$wallMs|${boot.count ?: ""}|${boot.id ?: ""}|$elapsedMs"

        companion object {
            fun decode(s: String?): Mark? {
                val p = s?.split('|') ?: return null
                if (p.size != 4) return null
                val wall = p[0].toLongOrNull() ?: return null
                val elapsed = p[3].toLongOrNull() ?: return null
                return Mark(wall, Boot(p[1].toIntOrNull(), p[2].ifEmpty { null }), elapsed)
            }
        }
    }

    /** How the calendar last went down on purpose, from Settings (or the safe screen's Restart). */
    enum class StopKind { RESTART, TURN_OFF }

    /** The clean-stop record: what was pressed and the trusted moment just before the command. */
    data class CleanStop(val kind: StopKind, val at: Mark) {
        fun encode(): String = "${kind.name}|${at.encode()}"

        companion object {
            fun decode(s: String?): CleanStop? {
                val i = s?.indexOf('|') ?: return null
                if (i < 0) return null
                val kind = runCatching { StopKind.valueOf(s.substring(0, i)) }.getOrNull() ?: return null
                return CleanStop(kind, Mark.decode(s.substring(i + 1)) ?: return null)
            }
        }
    }

    /**
     * What a clean restart cannot measure: from the moment PamCal saved the time to the kernel
     * starting its uptime clock again. That is Android shutting down after `svc power reboot`
     * (it stops every app and syncs; a few seconds on this frame) plus the Rockchip loader before
     * the kernel (a second or two). Not measured by rebooting the owner's frame (not allowed): an
     * assumption, and a few seconds either way is well inside what the welcome's question catches.
     * Everything after the kernel starts is measured exactly by the uptime clock.
     */
    const val SHUTDOWN_AND_LOADER_MS = 10_000L

    /**
     * A clean-stop record older than this, in uptime, than the last trusted save on its boot
     * means the frame kept running after the command: the restart did not happen.
     */
    const val STOP_MUST_BE_LAST_MS = 3 * 60_000L

    /**
     * The calendar's best guess of now. The system clock if it [looksRight]; otherwise the last
     * trusted time plus what is known to have passed since: on the same boot, exactly the uptime
     * between; on a later boot, at least this boot's uptime (the time the frame was off is
     * unknown, so the guess is the earliest the time can be). With nothing saved, the system
     * clock, which is all there is.
     */
    fun bestGuess(nowMs: Long, looksRight: Boolean, saved: Mark?, boot: Boot, elapsedMs: Long): Long {
        if (looksRight || saved == null) return nowMs
        val passed = if (boot.sameAs(saved.boot)) elapsedMs - saved.elapsedMs else elapsedMs
        return saved.wallMs + passed.coerceAtLeast(0L)
    }

    /**
     * After a clean Restart: the time to set the clock to at start, or null when this start is
     * not the boot right after a clean Restart. The gap is only the restart itself: the stop's
     * time, plus [SHUTDOWN_AND_LOADER_MS], plus this boot's uptime so far.
     *
     * Null (so the welcome says the calendar lost track) when: there is no record; it was Turn off
     * (how long it stayed off is unknown); the record is from this boot (the restart has not
     * happened, or failed); this is not the very next boot (it restarted, then lost power); or
     * the trusted time was saved later on the stop's boot, or more than [STOP_MUST_BE_LAST_MS]
     * after the stop (the frame kept running after the command).
     */
    fun afterCleanRestart(stop: CleanStop?, saved: Mark?, boot: Boot, elapsedMs: Long): Long? {
        if (stop == null || stop.kind != StopKind.RESTART) return null
        if (stop.at.boot.sameAs(boot) || !boot.follows(stop.at.boot)) return null
        if (saved != null) {
            if (!saved.boot.sameAs(stop.at.boot)) return null
            if (saved.elapsedMs - stop.at.elapsedMs > STOP_MUST_BE_LAST_MS) return null
        }
        return stop.at.wallMs + SHUTDOWN_AND_LOADER_MS + elapsedMs.coerceAtLeast(0L)
    }
}
