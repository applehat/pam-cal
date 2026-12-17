package com.pamcal.clock

import android.os.Looper
import org.robolectric.RuntimeEnvironment
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import com.pamcal.core.BootClock
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [27])
class FrameClockTest {
    private val zone = ZoneId.of("America/Chicago")
    private fun ms(y: Int, mo: Int, d: Int, h: Int, mi: Int, s: Int = 0) =
        ZonedDateTime.of(y, mo, d, h, mi, s, 0, zone).toInstant().toEpochMilli()

    private var now = ms(2026, 12, 15, 23, 59, 40)

    private val saved = TrustedTime.InMemory()

    private fun clock(built: Long = ms(2026, 12, 15, 19, 7), setter: TimeSetter = TimeSetter { t, _ -> now = t; true }) =
        FrameClock(built, nowMs = { now }, zone = { zone }, setter = setter, trusted = saved)

    @Test fun readsTodayAndMinutes() {
        val c = clock()
        assertEquals(LocalDate.of(2026, 12, 15), c.today())
        assertEquals(23 * 60 + 59, c.nowMinutes())
    }

    @Test fun looksRightIsFalseBeforeBuildDate() {
        val built = ms(2026, 12, 15, 19, 7)
        now = ms(2026, 12, 15, 19, 6)
        assertFalse(clock(built).looksRight())
        now = ms(1970, 1, 1, 0, 0)
        assertFalse(clock(built).looksRight())
        now = ms(2026, 12, 15, 19, 7)
        assertTrue(clock(built).looksRight())
        now = ms(2027, 3, 1, 8, 0)
        assertTrue(clock(built).looksRight())
        // Build time unknown: never claim the clock is wrong.
        now = ms(1970, 1, 2, 0, 0)
        assertTrue(clock(0L).looksRight())
    }

    /** The power went off on Dec 20; the frame came back at its floor, Dec 15 19:07, after the build. */
    @Test fun aClockEarlierThanTheLastSavedTimeIsWrong() {
        saved.put(ms(2026, 12, 20, 14, 30))
        now = ms(2026, 12, 15, 19, 8)
        val c = clock(built = ms(2026, 12, 14, 9, 0))
        assertFalse(c.looksRight())
        assertEquals(ms(2026, 12, 20, 14, 30), c.lastTrustedMs())
        // A minute behind the saved time is a network nudge, not a power cut.
        now = ms(2026, 12, 20, 14, 29)
        assertTrue(c.looksRight())
        now = ms(2026, 12, 21, 8, 0)
        assertTrue(c.looksRight())
    }

    @Test fun nothingSavedYetMeansOnlyTheBuildTimeCounts() {
        now = ms(2026, 12, 15, 19, 8)
        val c = clock(built = ms(2026, 12, 14, 9, 0))
        assertNull(c.lastTrustedMs())
        assertTrue(c.looksRight())
    }

    @Test fun savesTheTimeEveryMinuteWhileRunningAndOnlyWhenItLooksRight() {
        now = ms(2026, 12, 16, 10, 0)
        val c = clock()
        c.start(RuntimeEnvironment.getApplication())
        assertEquals(ms(2026, 12, 16, 10, 0), saved.get())
        // The tick wakes every 30 s; the save is due once a minute has passed.
        now += 30_000; shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(30))
        assertEquals(ms(2026, 12, 16, 10, 0), saved.get())
        now += 30_000; shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(30))
        assertEquals(ms(2026, 12, 16, 10, 1), saved.get())
        repeat(20) { now += 30_000; shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(30)) }
        assertEquals(ms(2026, 12, 16, 10, 11), saved.get())
        assertEquals(60_000L, FrameClock.SAVE_EVERY_MS)
        // The clock jumps back (no one set it through the app): it looks wrong and nothing is saved over the good time.
        now = ms(2026, 12, 15, 19, 7)
        repeat(40) { now += 30_000; shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(30)) }
        assertFalse(c.looksRight())
        assertEquals(ms(2026, 12, 16, 10, 11), saved.get())
    }

    // ------------------------------------------------- after a boot

    private var boot = BootClock.Boot(6, "six")
    private var uptime = 0L

    private fun bootClock(setter: TimeSetter = TimeSetter { t, _ -> now = t; true }) =
        FrameClock(ms(2026, 12, 14, 9, 0), nowMs = { now }, zone = { zone }, setter = setter, trusted = saved, boot = { boot }, elapsedMs = { uptime })

    /** Running on boot 6 until [at], saving every minute; then the power goes and boot 7 comes up at the floor. */
    private fun powerCutAt(at: Long, then: (FrameClock) -> Unit) {
        now = at - 60_000
        uptime = 3_600_000
        bootClock().markTrusted()
        now = at; uptime += 60_000
        bootClock().markTrusted()
        boot = BootClock.Boot(7, "seven")
        uptime = 75_000
        now = ms(2026, 12, 15, 19, 7, 12) + uptime
        then(bootClock())
    }

    @Test fun afterAPowerCutTheBestGuessIsWhenThePowerWentPlusThisBoot() {
        powerCutAt(ms(2026, 12, 16, 17, 41)) { c ->
            assertFalse(c.looksRight())
            assertEquals(ms(2026, 12, 16, 17, 42, 15), c.bestGuessMs())
            // Set the date opens there too.
            assertEquals(java.time.LocalDateTime.of(2026, 12, 16, 17, 42), com.pamcal.settings.SetDatePopover.startingPoint(c))
            // No clean stop: nothing is set.
            assertFalse(c.restoreAfterCleanRestart())
            assertFalse(c.looksRight())
        }
    }

    @Test fun aClockThatLooksRightIsItsOwnBestGuess() {
        now = ms(2026, 12, 20, 9, 30)
        assertEquals(now, bootClock().bestGuessMs())
    }

    @Test fun aCleanRestartSetsTheClockToTheStopPlusTheRestart() {
        now = ms(2026, 12, 16, 17, 41, 30)
        uptime = 9_000_000
        val before = bootClock()
        before.recordStop(BootClock.StopKind.RESTART)
        assertEquals(BootClock.StopKind.RESTART, saved.stop()?.kind)
        assertEquals(now, saved.get())
        // The restart: boot 7, up 40 s, the clock at the floor.
        boot = BootClock.Boot(7, "seven")
        uptime = 40_000
        now = ms(2026, 12, 15, 19, 7, 52)
        val after = bootClock()
        assertTrue(after.restoreAfterCleanRestart())
        assertEquals(ms(2026, 12, 16, 17, 42, 20), now)
        assertTrue("the ordinary welcome", after.looksRight())
        assertNull("used up", saved.stop())
        // Once only: a second start on this boot (a crash) does nothing more.
        now += 5_000
        assertFalse(bootClock().restoreAfterCleanRestart())
    }

    @Test fun turnOffIsLostTrackAndTheRecordIsUsedUp() {
        now = ms(2026, 12, 16, 17, 41, 30)
        uptime = 9_000_000
        bootClock().recordStop(BootClock.StopKind.TURN_OFF)
        boot = BootClock.Boot(7, "seven")
        uptime = 40_000
        now = ms(2026, 12, 15, 19, 7, 52)
        val c = bootClock()
        assertFalse(c.restoreAfterCleanRestart())
        assertFalse(c.looksRight())
        assertNull(saved.stop())
        assertEquals(ms(2026, 12, 16, 17, 42, 10), c.bestGuessMs())
    }

    @Test fun aRestartThatHasNotHappenedKeepsItsRecordAndAFailedOneDropsIt() {
        now = ms(2026, 12, 16, 17, 41, 30)
        uptime = 9_000_000
        val c = bootClock()
        c.recordStop(BootClock.StopKind.RESTART)
        // The process starts again on the same boot (the command is still running): nothing happens.
        assertFalse(bootClock().restoreAfterCleanRestart())
        assertNotNull(saved.stop())
        // Every command failed: the record goes, so a later power cut is not taken for a restart.
        c.clearStop()
        assertNull(saved.stop())
    }

    @Test fun aClockThatLooksWrongAtTheStopLeavesNoRecord() {
        saved.put(BootClock.Mark(ms(2026, 12, 20, 9, 0), boot, 1_000))
        now = ms(2026, 12, 15, 19, 30)
        uptime = 2_000
        bootClock().recordStop(BootClock.StopKind.RESTART)
        assertNull(saved.stop())
    }

    @Test fun aRestoreThatCannotSetTheClockIsLostTrack() {
        now = ms(2026, 12, 16, 17, 41, 30)
        uptime = 9_000_000
        bootClock().recordStop(BootClock.StopKind.RESTART)
        boot = BootClock.Boot(7, "seven")
        uptime = 40_000
        now = ms(2026, 12, 15, 19, 7, 52)
        val c = bootClock(setter = { _, _ -> false })
        assertFalse(c.restoreAfterCleanRestart())
        assertFalse(c.looksRight())
    }

    @Test fun theTrustedTimeKeepsItsBootInThePrefs() {
        // The app under test has its own clock, which saved at start: begin empty.
        RuntimeEnvironment.getApplication().getSharedPreferences("pamcal_clock", 0).edit().clear().commit()
        val p = TrustedTime.Prefs(RuntimeEnvironment.getApplication())
        assertNull(p.mark())
        val m = BootClock.Mark(ms(2026, 12, 16, 17, 41), BootClock.Boot(6, "879d28ff"), 123_456)
        p.put(m)
        assertEquals(m, TrustedTime.Prefs(RuntimeEnvironment.getApplication()).mark())
        // A save by an older build (only last_trusted_ms) still reads, on no known boot.
        RuntimeEnvironment.getApplication().getSharedPreferences("pamcal_clock", 0).edit().putLong("last_trusted_ms", 5_000L).commit()
        assertEquals(BootClock.Mark(5_000L, BootClock.Boot(null, null), 0L), p.mark())
        val s = BootClock.CleanStop(BootClock.StopKind.RESTART, m)
        p.putStop(s)
        assertEquals(s, TrustedTime.Prefs(RuntimeEnvironment.getApplication()).stop())
        p.putStop(null)
        assertNull(p.stop())
    }

    @Test fun aTimeChangeToBeforeTheBuildIsNotTrusted() {
        val ctx = RuntimeEnvironment.getApplication()
        now = ms(2026, 12, 16, 10, 0)
        val c = clock(built = ms(2026, 12, 16, 9, 0))
        c.start(ctx)
        // Someone (a test, or a careless hand) sets the clock to the floor: the broadcast must not trust it.
        now = ms(2026, 12, 15, 19, 7)
        ctx.sendBroadcast(android.content.Intent(android.content.Intent.ACTION_TIME_CHANGED))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(ms(2026, 12, 16, 10, 0), saved.get())
    }


    @Test fun settingTheTimeIsTrustedEvenWhenItGoesBack() {
        saved.put(ms(2027, 3, 1, 0, 5))
        now = ms(2027, 3, 1, 0, 6)
        val c = clock()
        assertTrue(c.setTime(ms(2026, 12, 16, 9, 0), null))
        assertTrue(c.looksRight())
        assertEquals(ms(2026, 12, 16, 9, 0), saved.get())
    }

    @Test fun midnightListenerRunsOnceWhenTheDayChanges() {
        val c = clock()
        c.start(RuntimeEnvironment.getApplication())
        var calls = 0
        var onMain = false
        c.addListener { calls++; onMain = Looper.myLooper() == Looper.getMainLooper() }
        // 20 seconds to midnight, nothing yet.
        now += 10_000; shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(10))
        assertEquals(0, calls)
        now += 11_000; shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(11))
        assertEquals(1, calls)
        assertTrue(onMain)
        assertEquals(LocalDate.of(2026, 12, 16), c.today())
        // The next minute is the same day: no more calls.
        now += 60_000; shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(60))
        assertEquals(1, calls)
    }

    @Test fun removedListenerIsNotCalled() {
        val c = clock()
        c.start(RuntimeEnvironment.getApplication())
        var calls = 0
        val r = Runnable { calls++ }
        c.addListener(r)
        c.removeListener(r)
        now += 30_000; shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(30))
        assertEquals(0, calls)
    }

    @Test fun settingTheTimeNotifiesAndMovesToday() {
        val c = clock()
        var calls = 0
        c.addListener { calls++ }
        assertTrue(c.setTime(ms(2027, 1, 2, 8, 30), null))
        assertEquals(1, calls)
        assertEquals(LocalDate.of(2027, 1, 2), c.today())
        assertEquals(8 * 60 + 30, c.nowMinutes())
    }

    @Test fun settingTheTimeFailsCleanly() {
        val c = clock(setter = { _, _ -> false })
        var calls = 0
        c.addListener { calls++ }
        val before = now
        assertFalse(c.setTime(ms(2027, 1, 2, 8, 30), "America/Chicago"))
        assertEquals(0, calls)
        assertEquals(before, now)
        // A setter that throws is a failure, not a crash.
        assertFalse(clock(setter = { _, _ -> throw SecurityException("no") }).setTime(1L, null))
    }

    @Test fun systemSetterFallsBackToRootAndChecksTheClock() {
        var clockNow = 1_000_000_000_000L
        val ran = ArrayList<String>()
        val shell = RootShell { cmd -> ran.add(cmd); if (cmd.startsWith("date -u @")) clockNow = 1_800_000_000_000L; true }
        val s = SystemTimeSetter(null, shell) { clockNow }
        assertTrue(s.set(1_800_000_000_000L, null))
        // The first form did nothing, the fallback moved the clock. 1_800_000_000 s is 2027-01-15 08:00 UTC.
        assertEquals(listOf("date -u 011508002027.00", "date -u @1800000000"), ran)
        // The first form working is the end of it.
        ran.clear()
        val first = RootShell { cmd -> ran.add(cmd); clockNow = 1_900_000_000_000L; true }
        assertTrue(SystemTimeSetter(null, first) { clockNow }.set(1_900_000_000_000L, null))
        assertEquals(1, ran.size)
        // No su at all: false.
        assertFalse(SystemTimeSetter(null, { false }) { 0L }.set(1_800_000_000_000L, null))
        // An exit code of 0 that did not move the clock is not success.
        assertFalse(SystemTimeSetter(null, { true }) { 0L }.set(1_800_000_000_000L, null))
    }
}
