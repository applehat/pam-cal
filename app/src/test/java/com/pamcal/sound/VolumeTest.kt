package com.pamcal.sound

import org.junit.Assert.*
import org.junit.Test

class VolumeTest {
    @Test fun fiveStepsOnTheFramesFifteen() {
        assertEquals(listOf(3, 6, 9, 12, 15), (1..5).map { Volume.index(it, 15) })
    }

    @Test fun nearestStep() {
        assertEquals(3, Volume.level(10, 15))   // the frame's music volume as found
        assertEquals(1, Volume.level(0, 15))
        assertEquals(5, Volume.level(15, 15))
        assertEquals(4, Volume.level(11, 15))
    }

    @Test fun stepsAreClamped() {
        assertEquals(3, Volume.index(0, 15))
        assertEquals(15, Volume.index(9, 15))
    }
}
