package com.pamcal.net

import com.pamcal.data.SqlitePlanStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * The phone API over the real store, for the one rule both enforce: at most 120 characters,
 * counted in code points (tools/phone-dev/API.md). Before they agreed, 120 emoji passed the API
 * and the store refused them as 240 characters.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [27])
class PhoneApiStoreTest {
    private val store = SqlitePlanStore(RuntimeEnvironment.getApplication(), null)
    private val api = PhoneApi(store, FakeClock(), { true }, { null }, nowMs = { 1_797_352_800_000L }, frameZone = { "America/Chicago" })

    @After fun close() = store.close()

    @Test fun emojiCountOnceInTheApiAndTheStore() {
        val cake = "🎂"
        val full = "Party " + cake.repeat(114)
        assertEquals(120, full.codePointCount(0, full.length))
        val r = api.handle(request("POST", "/api/plans", """{"date":"2031-03-05","text":"$full"}"""))
        assertEquals(String(r.body), 201, r.status)
        assertEquals(full, r.json()["text"])
        val day = LocalDate.of(2031, 3, 5)
        assertEquals(listOf(full), store.plansFor(day..day).map { it.text })

        assertEquals(400, api.handle(request("POST", "/api/plans", """{"date":"2031-03-05","text":"$full!"}""")).status)
        assertEquals(1, store.plansFor(day..day).size)
    }
}
