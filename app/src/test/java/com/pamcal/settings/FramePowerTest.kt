package com.pamcal.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The power commands with a fake shell: nothing here restarts anything. */
class FramePowerTest {

    private val calls = ArrayList<String>()

    private val steps = object : FramePower.Steps {
        override fun saveTrustedTime(action: FramePower.Action) { calls.add("save") }
        override fun failed() { calls.add("failed") }
        override fun closeStore() { calls.add("close") }
    }

    private fun power(vararg exits: Int?): FramePower {
        val queue = ArrayDeque(exits.toList())
        return FramePower(steps) { c -> calls.add(c); if (queue.isEmpty()) 1 else queue.removeFirst() }
    }

    @Test fun restartSavesClosesThenAsksAndroid() {
        assertTrue(power(0).restart())
        assertEquals(listOf("save", "close", "svc power reboot"), calls)
    }

    @Test fun turnOffSavesClosesThenAsksAndroid() {
        assertTrue(power(0).turnOff())
        assertEquals(listOf("save", "close", "svc power shutdown"), calls)
    }

    @Test fun aFailedSvcFallsBackToTheKernel() {
        assertTrue(power(1, 0).restart())
        assertEquals(listOf("save", "close", "svc power reboot", "reboot"), calls)
        calls.clear()
        assertTrue(power(255, 0).turnOff())
        assertEquals(listOf("save", "close", "svc power shutdown", "reboot -p"), calls)
    }

    @Test fun svcStillRunningIsUnderWayAndNothingElseRuns() {
        assertTrue(power(null).turnOff())
        assertEquals(listOf("save", "close", "svc power shutdown"), calls)
    }

    @Test fun noRootIsFalseAfterTryingBoth() {
        assertFalse(power(127, 127).restart())
        assertEquals(listOf("save", "close", "svc power reboot", "reboot", "failed"), calls)
    }

    @Test fun aFailingStepDoesNotStopTheCommand() {
        val bad = object : FramePower.Steps {
            override fun saveTrustedTime(action: FramePower.Action) { calls.add("save"); throw IllegalStateException() }
            override fun closeStore() { calls.add("close"); throw IllegalStateException() }
        }
        assertTrue(FramePower(bad) { c -> calls.add(c); 0 }.restart())
        assertEquals(listOf("save", "close", "svc power reboot"), calls)
    }
}
