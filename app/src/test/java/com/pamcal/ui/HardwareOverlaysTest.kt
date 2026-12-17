package com.pamcal.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [27])
class HardwareOverlaysTest {

    @Test fun asksRootForSurfaceFlingersDisableOverlaysSwitch() {
        val ran = ArrayList<String>()
        assertTrue(HardwareOverlays.turnOff { ran.add(it); true })
        assertEquals(listOf("service call SurfaceFlinger 1008 i32 1"), ran)
        assertEquals("service call SurfaceFlinger 1008 i32 0", HardwareOverlays.UNDO_COMMAND)
    }

    @Test fun aRefusalOrAnErrorIsOnlyLogged() {
        assertFalse(HardwareOverlays.turnOff { false })
        assertFalse(HardwareOverlays.turnOff { throw SecurityException("no su") })
    }

    @Test fun atStartItRunsOffTheCallersThreadOnce() {
        val ran = ArrayList<String>()
        val queued = ArrayList<Runnable>()
        HardwareOverlays.turnOffAtStart({ ran.add(it); true }) { queued.add(it) }
        assertTrue("nothing runs on the caller's thread", ran.isEmpty())
        assertEquals(1, queued.size)
        queued.single().run()
        assertEquals(listOf(HardwareOverlays.OFF_COMMAND), ran)
    }
}
