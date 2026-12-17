package com.pamcal.core

import org.junit.Assert.assertEquals
import org.junit.Test

class RepeatTest {
    @Test
    fun wireValuesMatchThePlan() {
        assertEquals(listOf("none", "week", "2week", "month", "year"), Repeat.entries.map { it.wire })
        for (r in Repeat.entries) assertEquals(r, Repeat.fromWire(r.wire))
    }

    @Test(expected = IllegalArgumentException::class)
    fun unknownWireValueIsRefused() {
        Repeat.fromWire("daily")
    }
}
