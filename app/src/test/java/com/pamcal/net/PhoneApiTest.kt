package com.pamcal.net

import com.pamcal.core.Plan
import com.pamcal.core.Repeat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

@Suppress("UNCHECKED_CAST")
class PhoneApiTest {

    private val store = FakeStore()
    private val clock = FakeClock()
    private var now = 1_797_352_800_000L
    private val files = mapOf("index.html" to "<title>PamCal</title>".toByteArray(), "fonts/Figtree[wght].ttf" to ByteArray(2000))
    private val api = PhoneApi(store, clock, { true }, { files[it] }, nowMs = { now }, frameZone = { "America/Chicago" })

    private fun call(method: String, target: String, body: String? = null) = api.handle(request(method, target, body))

    private fun assertError(r: HttpResponse, status: Int, code: String) {
        assertEquals(String(r.body), status, r.status)
        assertEquals(HttpResponse.JSON, r.contentType)
        val j = r.json()
        assertEquals(code, j["error"])
        assertTrue(j["message"] is String)
    }

    private fun days(y: Int, m: Int) = call("GET", "/api/month?y=$y&m=$m").json()["days"] as List<Map<String, Any>>
    private fun textsOn(date: String): List<String> {
        val d = LocalDate.parse(date)
        return (days(d.year, d.monthValue).first { it["date"] == date }["items"] as List<Map<String, Any>>).map { it["text"] as String }
    }

    // ---------------------------------------------------------------- routing

    @Test fun pageAndDecodedFontPath() {
        val r = call("GET", "/")
        assertEquals(200, r.status)
        assertEquals("text/html; charset=utf-8", r.contentType)
        val f = call("GET", "/fonts/Figtree%5Bwght%5D.ttf")
        assertEquals(200, f.status)
        assertEquals("font/ttf", f.contentType)
        assertEquals(2000, f.body.size)
    }

    @Test fun climbingOutAndMissingFilesAre404() {
        for (p in listOf("/..%2f..%2fPLAN.md", "/../PLAN.md", "/fonts/..%2Findex.html", "/%2e%2e/x", "/nothing.js", "/fonts", "/fonts/", "/a%5Cb", "/bad%zz"))
            assertEquals(p, 404, call("GET", p).status)
    }

    @Test fun safePathRules() {
        assertEquals("index.html", PhoneApi.safePath("/"))
        assertEquals("Fraunces[SOFT,WONK,opsz,wght].ttf", PhoneApi.safePath("/Fraunces%5BSOFT%2CWONK%2Copsz%2Cwght%5D.ttf"))
        assertNull(PhoneApi.safePath("/fonts/../x"))
        assertNull(PhoneApi.safePath("//etc/passwd"))
    }

    @Test fun fileMethodsOtherThanGetAre405() {
        assertEquals(405, call("POST", "/", "{}").status)
        assertEquals(200, call("HEAD", "/").status)
    }

    @Test fun unknownCallsAndWrongMethods() {
        assertError(call("GET", "/api/nothing"), 404, "not_found")
        assertError(call("GET", "/api/plans"), 405, "method_not_allowed")
        assertError(call("POST", "/api/month?y=2031&m=3", "{}"), 405, "method_not_allowed")
        assertError(call("GET", "/api/time"), 405, "method_not_allowed")
        assertError(call("POST", "/api/plans/3", "{}"), 405, "method_not_allowed")
        assertError(call("PUT", "/api/plans/abc", "{}"), 404, "not_found")
        assertEquals("PUT, DELETE", call("GET", "/api/plans/1").headers["Allow"])
    }

    // ------------------------------------------------------------------ month

    @Test fun monthShape() {
        val j = call("GET", "/api/month?y=2026&m=12").json()
        assertEquals(2026L, (j["y"] as JsonNumber).toLong())
        assertEquals(12L, (j["m"] as JsonNumber).toLong())
        assertEquals("2026-12-15", j["today"])
        val d = j["days"] as List<Map<String, Any>>
        assertEquals(31, d.size)
        assertEquals("2026-12-01", d[0]["date"])
        assertEquals(JsonNull, d[0]["holiday"])
        assertEquals("Christmas Eve", d[23]["holiday"])
        assertEquals(28, days(2031, 2).size)
        assertEquals(29, days(2032, 2).size)
        assertEquals(400, call("GET", "/api/month?y=2026&m=012").status)
        assertEquals(200, call("GET", "/api/month?y=2026&m=09").status)
    }

    @Test fun monthHidesHolidaysWhenTheSettingIsOff() {
        val off = PhoneApi(store, clock, { false }, { null })
        val d = off.handle(request("GET", "/api/month?y=2026&m=12")).json()["days"] as List<Map<String, Any>>
        assertEquals(JsonNull, d[23]["holiday"])
    }

    @Test fun badMonthQueries() {
        for (q in listOf("", "?y=2031", "?m=3", "?y=2031&m=13", "?y=2031&m=0", "?y=abc&m=3", "?y=31&m=3", "?y=1999&m=1", "?y=2100&m=1"))
            assertError(call("GET", "/api/month$q"), 400, "bad_request")
    }

    @Test fun dayOrderRunsThenUntimedThenTimed() {
        call("POST", "/api/plans", """{"date":"2030-06-09","text":"Late","time":900}""")
        call("POST", "/api/plans", """{"date":"2030-06-09","text":"Plain one"}""")
        call("POST", "/api/plans", """{"date":"2030-06-09","text":"Early","time":540}""")
        call("POST", "/api/plans", """{"date":"2030-06-09","text":"Plain two"}""")
        call("POST", "/api/plans", """{"date":"2030-06-08","text":"Ribbon","endDate":"2030-06-10"}""")
        assertEquals(listOf("Ribbon", "Plain one", "Plain two", "Early", "Late"), textsOn("2030-06-09"))
    }

    @Test fun repeatsAndRunsCarryTheFirstRunsDates() {
        val id = (call("POST", "/api/plans", """{"date":"2031-03-26","text":"Trip","endDate":"2031-03-28","repeat":"year"}""").json()["id"] as JsonNumber).toLong()
        val d = days(2032, 3).first { it["date"] == "2032-03-27" }["items"] as List<Map<String, Any>>
        val it = d.single()
        assertEquals(id, (it["id"] as JsonNumber).toLong())
        assertEquals("2031-03-26", it["startDate"])
        assertEquals("2031-03-28", it["endDate"])
        assertEquals(listOf("endDate", "id", "repeat", "startDate", "text", "time"), it.keys.sorted())
    }

    // ------------------------------------------------------------------ plans

    @Test fun addTrimsAndDefaults() {
        val r = call("POST", "/api/plans", """{"date":"2031-03-05","text":"  Bake cookies  ","time":900}""")
        assertEquals(201, r.status)
        val p = r.json()
        assertEquals("Bake cookies", p["text"])
        assertEquals(900L, (p["time"] as JsonNumber).toLong())
        assertEquals(JsonNull, p["endDate"])
        assertEquals("none", p["repeat"])
        assertEquals("2031-03-05", p["startDate"])
        val bare = call("POST", "/api/plans", """{"date":"2031-03-06","text":"Bare","extra":[1,{"x":2}]}""").json()
        assertEquals(JsonNull, bare["time"])
        assertEquals("none", bare["repeat"])
    }

    @Test fun addRefusesEveryBrokenRule() {
        val bad = listOf(
            """{"date":"2031-03-05","text":""}""",
            """{"date":"2031-03-05","text":"   "}""",
            """{"date":"2031-03-05","text":"${"x".repeat(121)}"}""",
            """{"date":"2031-03-05","text":"a\nb"}""",
            """{"date":"2031-03-05","text":"x","time":1440}""",
            """{"date":"2031-03-05","text":"x","time":-1}""",
            """{"date":"2031-03-05","text":"x","time":3.5}""",
            """{"date":"2031-03-05","text":"x","time":"3pm"}""",
            """{"date":"2031-03-05","text":"x","repeat":"daily"}""",
            """{"date":"2031-02-30","text":"x"}""",
            """{"date":"tomorrow","text":"x"}""",
            """{"date":"1999-12-31","text":"x"}""",
            """{"text":"x"}""",
            """{"date":"2031-03-05"}""",
            """{"date":"2031-03-05","text":"x","endDate":"2031-03-05"}""",
            """{"date":"2031-03-05","text":"x","endDate":"2031-03-04"}""",
            """{"date":"2031-03-05","text":"x","endDate":"2031-04-06"}""",
            """{"date":"2031-03-05","text":"x","endDate":"2031-03-07","time":600}""",
            """{"date":"2031-03-05","text":"x","endDate":"2031-03-07","repeat":"week"}""",
            """{"date":"2031-03-05","text":"x","endDate":"2031-03-07","repeat":"month"}""",
            "{nope", "[1,2]", "null", "",
        )
        for (b in bad) assertError(call("POST", "/api/plans", b), 400, "bad_request")
        assertEquals(0, store.plans.size)
    }

    @Test fun limitsThatAreAllowed() {
        assertEquals(201, call("POST", "/api/plans", """{"date":"2031-03-05","text":"${"x".repeat(120)}"}""").status)
        assertEquals(201, call("POST", "/api/plans", """{"date":"2031-03-05","text":"Long run","endDate":"2031-04-05"}""").status)
        // 120 letters counted as code points: 120 emoji is 240 UTF-16 units.
        assertEquals(400, call("POST", "/api/plans", """{"date":"2031-03-05","text":"${"🎂".repeat(121)}"}""").status)
    }

    @Test fun editReplacesFieldsAndKeepsFirstDay() {
        val id = (call("POST", "/api/plans", """{"date":"2031-03-12","text":"Dentist","time":600}""").json()["id"] as JsonNumber).toLong()
        val r = call("PUT", "/api/plans/$id", """{"text":"Dentist, new office","time":null,"endDate":null,"repeat":"week"}""")
        assertEquals(200, r.status)
        assertEquals("2031-03-12", r.json()["startDate"])
        assertEquals("week", r.json()["repeat"])
        assertTrue(textsOn("2031-03-19").contains("Dentist, new office"))
        // A field left out means null, not "keep it".
        val r2 = call("PUT", "/api/plans/$id", """{"text":"Dentist"}""").json()
        assertEquals("none", r2["repeat"])
        assertEquals(JsonNull, r2["time"])
    }

    @Test fun editChecksRulesFromTheStoredFirstDay() {
        val id = (call("POST", "/api/plans", """{"date":"2031-03-13","text":"Edit me"}""").json()["id"] as JsonNumber).toLong()
        assertError(call("PUT", "/api/plans/$id", """{"text":""}"""), 400, "bad_request")
        assertError(call("PUT", "/api/plans/$id", """{"text":"x","time":5,"endDate":"2031-03-14"}"""), 400, "bad_request")
        assertError(call("PUT", "/api/plans/$id", """{"text":"x","endDate":"2031-03-13"}"""), 400, "bad_request")
        assertEquals("Edit me", store.plans[id]!!.text)
        assertError(call("PUT", "/api/plans/999999999", """{"text":"x"}"""), 404, "not_found")
    }

    @Test fun eraseEveryTimeAndJustOneDay() {
        assertError(call("DELETE", "/api/plans/999999999"), 404, "not_found")
        val single = (call("POST", "/api/plans", """{"date":"2031-03-15","text":"Single"}""").json()["id"] as JsonNumber).toLong()
        assertEquals(mapOf("ok" to true), call("DELETE", "/api/plans/$single?date=2031-03-15").json())
        assertFalse(store.plans.containsKey(single))

        val id = (call("POST", "/api/plans", """{"date":"2031-03-03","text":"Skippy","repeat":"week"}""").json()["id"] as JsonNumber).toLong()
        assertEquals(200, call("DELETE", "/api/plans/$id?date=2031-03-17").status)
        assertFalse(textsOn("2031-03-17").contains("Skippy"))
        assertTrue(textsOn("2031-03-24").contains("Skippy"))
        assertError(call("DELETE", "/api/plans/$id?date=2031-03-17"), 404, "not_found")
        assertError(call("DELETE", "/api/plans/$id?date=2031-03-18"), 404, "not_found")
        assertError(call("DELETE", "/api/plans/$id?date=nope"), 400, "bad_request")
        assertEquals(200, call("DELETE", "/api/plans/$id").status)
        assertFalse(store.plans.containsKey(id))
    }

    @Test fun writesGoThroughTheStoreThread() {
        val seen = ArrayList<String>()
        val threaded = PhoneApi(store, clock, { true }, { null }, thread = object : StoreThread {
            override fun <T> call(block: () -> T): T { seen.add("call"); return block() }
        })
        threaded.handle(request("POST", "/api/plans", """{"date":"2031-03-05","text":"x"}"""))
        threaded.handle(request("GET", "/api/month?y=2031&m=3"))
        assertEquals(2, seen.size)
        assertEquals(1, store.changes)
    }

    // ----------------------------------------------------------------- offers

    @Test fun offersFromThePlanParser() {
        val o = (call("GET", "/api/offers?date=2026-12-18&text=Bake+cookies%20at%203pm").json()["offers"] as List<Map<String, Any>>).single()
        assertEquals("time", o["kind"])
        assertEquals("Set the time to 3:00 PM", o["label"])
        assertEquals("3:00 PM", o["chip"])
        assertEquals(900L, ((o["set"] as Map<String, Any>)["time"] as JsonNumber).toLong())
        assertEquals("Bake cookies", o["textAfter"])
        assertTrue((o["note"] as String).contains("at 3pm"))

        val rep = (call("GET", "/api/offers?date=2026-12-18&text=Trash%20day%20every%20week").json()["offers"] as List<Map<String, Any>>).first { it["kind"] == "repeat" }
        assertEquals("Every week", rep["chip"])
        assertEquals("Trash day", rep["textAfter"])

        val bday = (call("GET", "/api/offers?date=2026-12-18&text=Ruthie%20birthday").json()["offers"] as List<Map<String, Any>>).single()
        assertEquals("Ruthie birthday", bday["textAfter"])
        assertEquals("year", (bday["set"] as Map<String, Any>)["repeat"])

        val days = (call("GET", "/api/offers?date=2026-12-24&text=Kids%20visiting%20until%20Sunday").json()["offers"] as List<Map<String, Any>>).single()
        assertEquals("2026-12-27", (days["set"] as Map<String, Any>)["endDate"])
        assertEquals("Through Sunday, December 27", days["chip"])
    }

    @Test fun noOffersAndBadOfferQueries() {
        for (t in listOf("Buy%203%20pies", "Bus%2012", "Call%20555-0142", ""))
            assertEquals(mapOf("offers" to emptyList<Any>()), call("GET", "/api/offers?date=2026-12-18&text=$t").json())
        assertError(call("GET", "/api/offers?date=nope&text=x"), 400, "bad_request")
        assertError(call("GET", "/api/offers?text=x"), 400, "bad_request")
        assertError(call("GET", "/api/offers?date=2026-12-18"), 400, "bad_request")
        assertError(call("GET", "/api/offers?date=2026-12-18&text=" + "a".repeat(401)), 400, "bad_request")
    }

    // ------------------------------------------------------------------- time

    @Test fun timeWithinTwoMinutesIsLeftAlone() {
        val j = call("POST", "/api/time", """{"epochMs":${now + 60_000},"zone":"America/Chicago"}""").json()
        assertEquals(true, j["ok"])
        assertEquals(false, j["changed"])
        assertEquals("2026-12-15", j["today"])
        assertTrue(clock.sets.isEmpty())
    }

    @Test fun timeOffByMoreThanTwoMinutesSetsTheClock() {
        val j = call("POST", "/api/time", """{"epochMs":${now + 3_600_000},"zone":"America/New_York"}""").json()
        assertEquals(true, j["changed"])
        assertEquals(listOf((now + 3_600_000) to "America/New_York"), clock.sets)
    }

    @Test fun aNewZoneAloneIsTaken() {
        val j = call("POST", "/api/time", """{"epochMs":$now,"zone":"Europe/London"}""").json()
        assertEquals(false, j["changed"])
        assertEquals(listOf(now to "Europe/London"), clock.sets)
        call("POST", "/api/time", """{"epochMs":$now,"zone":null}""")
        assertEquals(1, clock.sets.size)
    }

    @Test fun timeRefusesNonsense() {
        for (b in listOf("{}", """{"epochMs":"now","zone":"UTC"}""", """{"epochMs":$now,"zone":"Mars/Olympus"}""", """{"epochMs":5,"zone":"UTC"}""", """{"epochMs":$now,"zone":7}""", "[]"))
            assertError(call("POST", "/api/time", b), 400, "bad_request")
    }

    // ----------------------------------------------------------------- errors

    @Test fun storeFailuresBecomeJsonErrors() {
        val broken = object : com.pamcal.data.PlanStore by store {
            override fun plansFor(range: ClosedRange<LocalDate>): List<Plan> = throw IllegalStateException("boom")
        }
        val a = PhoneApi(broken, clock, { true }, { null })
        assertError(a.handle(request("GET", "/api/month?y=2026&m=12")), 500, "server_error")
        assertError(a.handle(request("PUT", "/api/plans/1", """{"text":"x"}""")), 500, "server_error")
    }

    @Test fun repeatEnumMatchesWire() {
        assertEquals(Repeat.TWO_WEEKS, Repeat.fromWire("2week"))
    }
}
