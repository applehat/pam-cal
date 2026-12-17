package com.pamcal.core

import com.pamcal.core.CrashRule.Moment
import com.pamcal.core.WatchRule.Act
import com.pamcal.core.WatchRule.Seen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashRuleTest {
    private val boot = "6|abc"
    private fun at(s: Long, b: String = boot) = Moment(b, s * 1000)

    @Test fun threeCrashesIsNotYetSafeMode() {
        val crashes = listOf(at(100), at(110), at(120))
        assertFalse(CrashRule.safeMode(crashes, at(130)))
        assertEquals(3, CrashRule.recent(crashes, at(130)))
    }

    @Test fun fourCrashesInFiveMinutesIsSafeMode() {
        assertTrue(CrashRule.safeMode(listOf(at(100), at(110), at(120), at(130)), at(131)))
        // The first and the last exactly five minutes apart still count.
        assertTrue(CrashRule.safeMode(listOf(at(100), at(200), at(300), at(400)), at(400)))
    }

    @Test fun crashesOlderThanFiveMinutesDoNotCount() {
        val crashes = listOf(at(0), at(10), at(20), at(400), at(410))
        assertFalse(CrashRule.safeMode(crashes, at(420)))
        assertEquals(2, CrashRule.recent(crashes, at(420)))
        // Spread over a long day, even twenty crashes never make safe mode.
        val spread = (0 until 20).map { at(it * 400L) }
        assertFalse(CrashRule.safeMode(spread, at(20 * 400L)))
    }

    @Test fun anotherBootIsAFreshStart() {
        val crashes = listOf(at(100, "5|old"), at(110, "5|old"), at(120, "5|old"), at(130, "5|old"))
        assertFalse(CrashRule.safeMode(crashes, at(140)))
        assertEquals(0, CrashRule.recent(crashes, at(140)))
    }

    @Test fun tryAgainForgetsTheCrashesBeforeIt() {
        val crashes = listOf(at(100), at(110), at(120), at(130))
        assertTrue(CrashRule.safeMode(crashes, at(140)))
        assertFalse(CrashRule.safeMode(crashes, at(141), clearedAt = at(140)))
        // ... but four more after it make safe mode again.
        val more = crashes + listOf(at(150), at(160), at(170), at(180))
        assertTrue(CrashRule.safeMode(more, at(181), clearedAt = at(140)))
        // A "Try again" on another boot means nothing on this one.
        assertTrue(CrashRule.safeMode(crashes, at(140), clearedAt = at(135, "5|old")))
    }

    @Test fun aCrashFromTheFutureIsIgnored() {
        // Uptime only grows on one boot, so a later mark is from a boot with the same key: never count it.
        assertFalse(CrashRule.safeMode(listOf(at(500), at(510), at(520), at(530)), at(100)))
    }
}

class WatchRuleTest {
    private val t0 = 1_000_000L

    /** Alive, in front, answering, past its grace, not resting, Android settings closed. */
    private fun healthy(now: Long = t0) = Seen(
        now = now, alive = true, inFront = true, lastAnswer = now - 5_000, processSince = now - 600_000,
        awaySince = null, androidSettingsSince = null, resting = false,
    )

    @Test fun aHealthyAppIsLeftAlone() = assertEquals(Act.NOTHING, WatchRule.decide(healthy()))

    // ------------------------------------------------------------------ heartbeat

    @Test fun oneMissedPingIsNotFrozen() {
        val s = healthy().copy(lastAnswer = t0 - 25_000)
        assertFalse(WatchRule.frozen(s))
        assertEquals(Act.NOTHING, WatchRule.decide(s))
    }

    @Test fun twoMissedPingsIsFrozen() {
        val s = healthy().copy(lastAnswer = t0 - WatchRule.FROZEN_MS)
        assertTrue(WatchRule.frozen(s))
        assertEquals(Act.RESTART, WatchRule.decide(s))
    }

    @Test fun aNewProcessGetsItsGrace() {
        // Started 20 s ago and has never answered: still starting, not frozen.
        val s = healthy().copy(processSince = t0 - 20_000, lastAnswer = t0 - 60_000)
        assertFalse(WatchRule.frozen(s))
        // Past the grace and still silent since it started: frozen.
        val later = s.copy(now = t0 + 30_000)
        assertTrue(WatchRule.frozen(later))
    }

    // ------------------------------------------------------------- not in front

    @Test fun notInFrontForAMomentIsLeftAlone() {
        val s = healthy().copy(inFront = false, awaySince = t0 - 5_000)
        assertEquals(Act.NOTHING, WatchRule.decide(s))
    }

    @Test fun notInFrontForLongIsBroughtBack() {
        val s = healthy().copy(inFront = false, awaySince = t0 - WatchRule.AWAY_MS)
        assertEquals(Act.START_HOME, WatchRule.decide(s))
    }

    @Test fun deadAndAndroidHasNotRestartedIt() {
        assertEquals(Act.NOTHING, WatchRule.decide(healthy().copy(alive = false, inFront = false, awaySince = t0 - 3_000)))
        assertEquals(Act.START_HOME, WatchRule.decide(healthy().copy(alive = false, inFront = false, awaySince = t0 - 15_000)))
    }

    // ---------------------------------------------------------- do not interfere

    @Test fun androidSettingsOpenIsLeftAlone() {
        val s = healthy().copy(inFront = false, awaySince = t0 - 3_600_000, androidSettingsSince = t0 - 3_600_000)
        assertEquals(Act.NOTHING, WatchRule.decide(s))
        // Even if the main thread looks silent: it is in the background, so nothing is lost by waiting.
        assertEquals(Act.NOTHING, WatchRule.decide(s.copy(lastAnswer = t0 - 600_000)))
    }

    @Test fun androidSettingsOpenButTheWayBackDiedWaitsLonger() {
        val dead = healthy().copy(alive = false, inFront = false, androidSettingsSince = t0 - 600_000)
        assertEquals(Act.NOTHING, WatchRule.decide(dead.copy(awaySince = t0 - 60_000)))
        assertEquals(Act.START_HOME, WatchRule.decide(dead.copy(awaySince = t0 - WatchRule.SETTINGS_ORPHAN_MS)))
    }

    @Test fun androidSettingsEndsWhenPamCalIsSeenInFront() {
        // Tapped a moment ago: the calendar is still in front, it still counts as open.
        assertEquals(t0 - 2_000, WatchRule.androidSettingsStillOpen(t0 - 2_000, t0, inFront = true))
        // Settings in front: open.
        assertEquals(t0 - 60_000, WatchRule.androidSettingsStillOpen(t0 - 60_000, t0, inFront = false))
        // Back on a PamCal screen later: over.
        assertNull(WatchRule.androidSettingsStillOpen(t0 - 60_000, t0, inFront = true))
        assertNull(WatchRule.androidSettingsStillOpen(null, t0, inFront = false))
    }

    @Test fun aRestingScreenIsLeftAlone() {
        // Dim or dark: never woken by the watcher, even if the main thread is silent. A touch on a
        // frozen app makes Android's own ANR kill it, and Android brings Home back lit.
        val s = healthy().copy(resting = true, lastAnswer = t0 - 600_000)
        assertEquals(Act.NOTHING, WatchRule.decide(s))
        assertEquals(Act.NOTHING, WatchRule.decide(s.copy(inFront = false, awaySince = t0 - 600_000)))
    }

    @Test fun anAndroidErrorDialogIsNeverLeftUp() {
        // "isn't responding" or "has stopped" over the calendar: kill and start again, even resting.
        assertEquals(Act.RESTART, WatchRule.decide(healthy().copy(inError = true)))
        assertEquals(Act.RESTART, WatchRule.decide(healthy().copy(inError = true, resting = true)))
        // Over Android's Settings: kill it (the dialog goes with it), but leave the owner where they are.
        assertEquals(Act.KILL, WatchRule.decide(healthy().copy(inError = true, inFront = false, androidSettingsSince = t0 - 60_000)))
    }

    @Test fun aRestingAppThatDiedIsStillBroughtBack() {
        val s = healthy().copy(resting = true, alive = false, inFront = false, awaySince = t0 - 20_000)
        assertEquals(Act.START_HOME, WatchRule.decide(s))
    }
}
