package com.pamcal.sound

import org.junit.Assert.*
import org.junit.Test

class StartupRuleTest {
    private val boot5 = BootMark(5, "879d28ff-e077-4be0-bd0b-96db379d6dab", 40_000)

    @Test fun firstStartEverPlays() {
        assertEquals(StartupChoice.PLAY, StartupRule.decide(true, boot5, null, bootAnimationPlays = false))
    }

    @Test fun secondStartOnTheSameBootDoesNotPlay() {
        // Reopened, or the process was killed and came back, hours later on the same boot.
        val later = boot5.copy(elapsedMs = 9_000_000)
        assertEquals(StartupChoice.NOT_FIRST_START, StartupRule.decide(true, later, boot5, false))
    }

    @Test fun aNewBootPlaysAgain() {
        val next = BootMark(6, "0c1d2e3f-0000-4000-8000-000000000001", 25_000)
        assertEquals(StartupChoice.PLAY, StartupRule.decide(true, next, boot5, false))
    }

    @Test fun aNewBootThatRanLongerStillCounts() {
        // Uptime alone would call this the same boot; the boot count knows better.
        val next = BootMark(6, null, 900_000)
        assertEquals(StartupChoice.PLAY, StartupRule.decide(true, next, boot5, false))
    }

    @Test fun offNeverPlays() {
        assertEquals(StartupChoice.TURNED_OFF, StartupRule.decide(false, boot5, null, false))
    }

    @Test fun bootAnimationAlreadyPlayedIt() {
        assertEquals(StartupChoice.BOOT_ANIMATION_PLAYED, StartupRule.decide(true, boot5, null, bootAnimationPlays = true))
    }

    @Test fun boot_idIsUsedWhenThereIsNoCount() {
        val a = BootMark(null, "aaa", 10_000)
        assertTrue(a.copy(elapsedMs = 50_000).sameBootAs(a))
        assertFalse(BootMark(null, "bbb", 50_000).sameBootAs(a))
    }

    @Test fun uptimeIsTheLastResort() {
        val a = BootMark(null, null, 60_000)
        assertTrue(BootMark(null, null, 70_000).sameBootAs(a))
        assertFalse(BootMark(null, null, 20_000).sameBootAs(a))
    }

    @Test fun marksSurviveStorage() {
        assertEquals(boot5, BootMark.decode(boot5.encode()))
        val bare = BootMark(null, null, 1234)
        assertEquals(bare, BootMark.decode(bare.encode()))
        assertNull(BootMark.decode(null))
        assertNull(BootMark.decode("garbage"))
    }

    @Test fun bootAnimationPlaysOnlyWithAudioAndPermission() {
        assertFalse(StartupRule.bootAnimationPlays(zipHasAudio = false, playSoundProp = null, bootReason = null))
        assertTrue(StartupRule.bootAnimationPlays(true, null, null))       // unset means allowed
        assertTrue(StartupRule.bootAnimationPlays(true, "", ""))
        assertTrue(StartupRule.bootAnimationPlays(true, "1", null))
        assertFalse(StartupRule.bootAnimationPlays(true, "0", null))
        assertFalse(StartupRule.bootAnimationPlays(true, "false", null))
        assertFalse(StartupRule.bootAnimationPlays(true, null, "kernel_panic"))
        assertFalse(StartupRule.bootAnimationPlays(true, null, "watchdog"))
        assertTrue(StartupRule.bootAnimationPlays(true, null, "reboot"))
    }
}
