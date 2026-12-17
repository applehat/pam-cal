package com.pamcal.core

import com.pamcal.core.BootClock.Boot
import com.pamcal.core.BootClock.CleanStop
import com.pamcal.core.BootClock.Mark
import com.pamcal.core.BootClock.StopKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class BootClockTest {
    private val zone = ZoneId.of("America/Chicago")
    private fun ms(y: Int, mo: Int, d: Int, h: Int, mi: Int, s: Int = 0) =
        ZonedDateTime.of(y, mo, d, h, mi, s, 0, zone).toInstant().toEpochMilli()

    /** The floor this frame wakes at after any power-off (docs/hardware.md, no working clock). */
    private val floor = ms(2026, 12, 15, 19, 7)
    private val boot6 = Boot(6, "six")
    private val boot7 = Boot(7, "seven")

    // ------------------------------------------------------------ best guess

    @Test fun aClockThatLooksRightIsItsOwnBestGuess() {
        val saved = Mark(ms(2026, 12, 16, 17, 41), boot6, 1_000_000)
        assertEquals(ms(2026, 12, 20, 9, 0), BootClock.bestGuess(ms(2026, 12, 20, 9, 0), true, saved, boot7, 50_000))
    }

    @Test fun afterAPowerCutItIsTheLastSaveAndAtLeastThisBootsUptime() {
        // Saved at 5:41 PM on boot 6; the power went; boot 7 has been up 70 s; the clock reads the floor.
        val saved = Mark(ms(2026, 12, 16, 17, 41), boot6, 9_000_000)
        assertEquals(ms(2026, 12, 16, 17, 42, 10), BootClock.bestGuess(floor, false, saved, boot7, 70_000))
    }

    @Test fun onTheSameBootTheUptimeBetweenIsExact() {
        // Someone set the clock back by hand on boot 6, 10 minutes after the last save.
        val saved = Mark(ms(2026, 12, 16, 17, 41), boot6, 1_000_000)
        assertEquals(ms(2026, 12, 16, 17, 51), BootClock.bestGuess(floor, false, saved, boot6, 1_600_000))
    }

    @Test fun nothingSavedLeavesOnlyTheClock() {
        assertEquals(floor, BootClock.bestGuess(floor, false, null, boot7, 70_000))
    }

    @Test fun anUnknownBootCountsAsAnotherBoot() {
        val saved = Mark(ms(2026, 12, 16, 17, 41), Boot(null, null), 9_000_000)
        assertEquals(ms(2026, 12, 16, 17, 42), BootClock.bestGuess(floor, false, saved, Boot(null, null), 60_000))
    }

    // ------------------------------------------------------- clean restart

    private val stopAt = Mark(ms(2026, 12, 16, 17, 41, 30), boot6, 9_000_000)

    @Test fun aCleanRestartIsTheStopPlusTheShutdownPlusThisBootsUptime() {
        val restart = CleanStop(StopKind.RESTART, stopAt)
        // Up 45 s on the next boot: 17:41:30 + 10 s + 45 s.
        assertEquals(ms(2026, 12, 16, 17, 42, 25), BootClock.afterCleanRestart(restart, stopAt, boot7, 45_000))
        assertEquals(10_000L, BootClock.SHUTDOWN_AND_LOADER_MS)
        // A tick that saved once more while Android was shutting down does not spoil it.
        assertEquals(ms(2026, 12, 16, 17, 42, 25), BootClock.afterCleanRestart(restart, stopAt.copy(wallMs = stopAt.wallMs + 20_000, elapsedMs = stopAt.elapsedMs + 20_000), boot7, 45_000))
        // Boot ids only, no counts: a different id is the next boot.
        val noCounts = CleanStop(StopKind.RESTART, stopAt.copy(boot = Boot(null, "six")))
        assertEquals(ms(2026, 12, 16, 17, 42, 25), BootClock.afterCleanRestart(noCounts, null, Boot(null, "seven"), 45_000))
    }

    @Test fun turnOffIsLostTrack() {
        assertNull(BootClock.afterCleanRestart(CleanStop(StopKind.TURN_OFF, stopAt), stopAt, boot7, 45_000))
    }

    @Test fun noRecordIsLostTrack() {
        assertNull(BootClock.afterCleanRestart(null, stopAt, boot7, 45_000))
    }

    @Test fun aRestartThatHasNotHappenedYetIsIgnored() {
        // The process started again on the same boot (a crash while the command runs).
        assertNull(BootClock.afterCleanRestart(CleanStop(StopKind.RESTART, stopAt), stopAt, boot6, 9_010_000))
    }

    @Test fun aRestartThenAPowerCutIsLostTrack() {
        // Boot 7 came from the restart, but the power then went: this is boot 8.
        assertNull(BootClock.afterCleanRestart(CleanStop(StopKind.RESTART, stopAt), stopAt, Boot(8, "eight"), 45_000))
        // A trusted save on a later boot than the stop: the record is stale.
        assertNull(BootClock.afterCleanRestart(CleanStop(StopKind.RESTART, stopAt), Mark(ms(2026, 12, 17, 9, 0), boot7, 100_000), Boot(8, "eight"), 45_000))
    }

    @Test fun aRestartThatFailedAndKeptRunningIsLostTrack() {
        // The frame stayed on for an hour after the command (saves went on), then the power went.
        val later = stopAt.copy(wallMs = stopAt.wallMs + 3_600_000, elapsedMs = stopAt.elapsedMs + 3_600_000)
        assertNull(BootClock.afterCleanRestart(CleanStop(StopKind.RESTART, stopAt), later, boot7, 45_000))
    }

    // ------------------------------------------------------------ records

    @Test fun marksAndStopsSurviveTheirText() {
        val m = Mark(1797383232000, Boot(6, "879d28ff-1"), 123_456)
        assertEquals(m, Mark.decode(m.encode()))
        assertEquals(Mark(5, Boot(null, null), 7), Mark.decode("5|||7"))
        val s = CleanStop(StopKind.RESTART, m)
        assertEquals(s, CleanStop.decode(s.encode()))
        assertNull(CleanStop.decode("REBOOT|1|2|3|4"))
        assertNull(CleanStop.decode("RESTART|1|2"))
        assertNull(Mark.decode(null))
        assertNull(Mark.decode("garbage"))
    }

    @Test fun bootsCompare() {
        assertTrue(Boot(7, "a").follows(Boot(6, "b")))
        assertFalse(Boot(8, "a").follows(Boot(6, "b")))
        assertFalse(Boot(null, null).follows(Boot(6, "b")))
        assertTrue(Boot(6, "a").sameAs(Boot(6, "b")))
        assertFalse(Boot(null, null).sameAs(Boot(null, null)))
    }
}
