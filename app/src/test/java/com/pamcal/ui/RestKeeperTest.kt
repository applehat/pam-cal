package com.pamcal.ui

import com.pamcal.core.ScreenRest
import com.pamcal.core.ScreenRest.Rest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RestKeeperTest {
    private var now = 0L
    private var minute = 23 * 60
    private var trusted = true
    private var settings = ScreenRest.RestSettings(atNight = ScreenRest.AtNight.OFF)
    private val shown = ArrayList<Rest>()
    private val keeper = RestKeeper({ shown.add(it) }, { settings }, { trusted }, { minute }, { now })

    private fun minutes(m: Double) { now += (m * 60_000).toLong() }

    @Test fun restsAfterTwoMinutesAtNightAndATapOnlyWakesIt() {
        keeper.resume()
        minutes(1.9); keeper.update()
        assertEquals(Rest.BRIGHT, keeper.state)
        minutes(0.1); keeper.update()
        assertEquals(Rest.OFF, keeper.state)
        assertTrue("the waking touch is swallowed", keeper.touchDown())
        assertEquals(Rest.BRIGHT, keeper.state)
        minutes(1.0); keeper.update()
        assertEquals(Rest.BRIGHT, keeper.state)
        minutes(1.0); keeper.update()
        assertEquals("rests again two minutes after the wake", Rest.OFF, keeper.state)
        assertEquals(listOf(Rest.OFF, Rest.BRIGHT, Rest.OFF), shown)
    }

    @Test fun aTapOnADimScreenGoesThrough() {
        settings = settings.copy(atNight = ScreenRest.AtNight.DIM)
        keeper.resume()
        minutes(5.0); keeper.update()
        assertEquals(Rest.DIM, keeper.state)
        assertFalse(keeper.touchDown())
        assertEquals(Rest.BRIGHT, keeper.state)
    }

    @Test fun aTapOnABrightScreenGoesThrough() {
        keeper.resume()
        assertFalse(keeper.touchDown())
        assertTrue(shown.isEmpty())
    }

    @Test fun neverRestsWhileBusyOrPaused() {
        var sheet = true
        keeper.busy = { sheet }
        keeper.resume()
        minutes(30.0); keeper.update()
        assertEquals(Rest.BRIGHT, keeper.state)
        sheet = false
        keeper.update()
        assertEquals(Rest.OFF, keeper.state)
        keeper.pause()
        assertEquals(Rest.BRIGHT, keeper.state)
        minutes(30.0); keeper.update()
        assertEquals("another screen in front: stays bright", Rest.BRIGHT, keeper.state)
    }

    @Test fun resumeStartsAFreshTwoMinutes() {
        keeper.resume()
        minutes(30.0)
        keeper.pause()
        keeper.resume()
        keeper.update()
        assertEquals(Rest.BRIGHT, keeper.state)
    }

    @Test fun typingKeepsItBright() {
        keeper.resume()
        repeat(10) { minutes(1.5); keeper.touched(); keeper.update() }
        assertEquals(Rest.BRIGHT, keeper.state)
    }

    @Test fun nightEndsBright() {
        keeper.resume()
        minutes(10.0); keeper.update()
        assertEquals(Rest.OFF, keeper.state)
        minute = 6 * 60; keeper.update()
        assertEquals(Rest.BRIGHT, keeper.state)
    }

    @Test fun aDoubtfulClockSkipsNightButNotLeftAlone() {
        trusted = false
        keeper.resume()
        minutes(10.0); keeper.update()
        assertEquals(Rest.BRIGHT, keeper.state)
        settings = settings.copy(leftAlone = ScreenRest.LeftAlone.DIM_15)
        minutes(5.0); keeper.update()
        assertEquals(Rest.DIM, keeper.state)
    }
}
