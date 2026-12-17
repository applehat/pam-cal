package com.pamcal.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class HttpParserTest {

    private fun problem(raw: String): HttpResponse {
        try {
            HttpParser.read(raw.byteInputStream(Charsets.ISO_8859_1))
        } catch (p: HttpProblem) {
            return p.response
        }
        fail("expected a refusal")
        throw AssertionError()
    }

    @Test fun readsRequestLineHeadersAndBody() {
        val r = request("POST", "/api/plans?x=1", """{"a":1}""")
        assertEquals("POST", r.method)
        assertEquals("/api/plans", r.path)
        assertEquals("1", r.query["x"])
        assertEquals("application/json", r.headers["content-type"])
        assertEquals("""{"a":1}""", r.bodyText)
    }

    @Test fun queryDecodesPercentAndPlus() {
        val q = HttpParser.parseQuery("date=2026-12-18&text=Bake+cookies%20at%203pm&e=%E2%80%9Chi%E2%80%9D&empty=")
        assertEquals("Bake cookies at 3pm", q["text"])
        assertEquals("“hi”", q["e"])
        assertEquals("", q["empty"])
    }

    @Test fun pathIsLeftEncoded() {
        val r = request("GET", "/fonts/Figtree%5Bwght%5D.ttf")
        assertEquals("/fonts/Figtree%5Bwght%5D.ttf", r.path)
    }

    @Test fun brokenPercentIsBadRequest() {
        assertEquals(400, problem("GET /api/offers?text=%G1 HTTP/1.1\r\n\r\n").status)
        assertEquals(400, problem("GET /api/offers?text=abc% HTTP/1.1\r\n\r\n").status)
    }

    @Test fun bodyOver8KiBIs413WithoutReadingIt() {
        val r = problem("POST /api/plans HTTP/1.1\r\nContent-Length: 8193\r\n\r\n")
        assertEquals(413, r.status)
        assertEquals("too_large", r.json()["error"])
    }

    @Test fun exactly8KiBIsAllowed() {
        val body = "x".repeat(8192)
        val r = HttpParser.read("POST /a HTTP/1.1\r\nContent-Length: 8192\r\n\r\n$body".byteInputStream())!!
        assertEquals(8192, r.body.size)
    }

    @Test fun chunkedAndBadLengthsAreRefused() {
        assertEquals(400, problem("POST /a HTTP/1.1\r\nTransfer-Encoding: chunked\r\n\r\n").status)
        assertEquals(400, problem("POST /a HTTP/1.1\r\nContent-Length: -4\r\n\r\n").status)
        assertEquals(400, problem("POST /a HTTP/1.1\r\nContent-Length: lots\r\n\r\n").status)
    }

    @Test fun garbageRequestLinesAreRefused() {
        assertEquals(400, problem("hello\r\n\r\n").status)
        assertEquals(400, problem("GET nothing HTTP/1.1\r\n\r\n").status)
        assertEquals(400, problem("GET / SPDY/3\r\n\r\n").status)
        assertEquals(400, problem("GET / HTTP/1.1\r\nno colon here\r\n\r\n").status)
    }

    @Test fun headOver8KiBIsRefused() {
        val r = problem("GET / HTTP/1.1\r\nX: " + "a".repeat(9000) + "\r\n\r\n")
        assertEquals(431, r.status)
    }

    @Test fun emptyConnectionIsNull() {
        assertNull(HttpParser.read("".byteInputStream()))
    }

    @Test fun cutOffRequestIsAnIoError() {
        try {
            HttpParser.read("GET / HTTP/1.1\r\nHost".byteInputStream())
            fail()
        } catch (e: java.io.EOFException) {
        }
        try {
            HttpParser.read("POST / HTTP/1.1\r\nContent-Length: 10\r\n\r\nabc".byteInputStream())
            fail()
        } catch (e: java.io.EOFException) {
        }
    }

    @Test fun responseHasLengthAndCloses() {
        val out = java.io.ByteArrayOutputStream()
        HttpResponse.json(200, mapOf("ok" to true)).writeTo(out)
        val s = out.toString("UTF-8")
        assertTrue(s.startsWith("HTTP/1.1 200 OK\r\n"))
        assertTrue(s.contains("Content-Type: application/json; charset=utf-8\r\n"))
        assertTrue(s.contains("Cache-Control: no-store\r\n"))
        assertTrue(s.contains("Content-Length: 11\r\n"))
        assertTrue(s.contains("Connection: close\r\n"))
        assertTrue(s.endsWith("\r\n\r\n{\"ok\":true}"))
    }

    @Test fun jsonKeepsIntegersApartFromFractions() {
        @Suppress("UNCHECKED_CAST")
        val m = Json.parse("""{"a":900,"b":3.5,"c":null,"d":"x\n\u00e9","e":[true,false]}""") as Map<String, Any>
        assertTrue((m["a"] as JsonNumber).isInteger)
        assertTrue(!(m["b"] as JsonNumber).isInteger)
        assertEquals(JsonNull, m["c"])
        assertEquals("x\né", m["d"])
        assertEquals(listOf(true, false), m["e"])
        assertEquals("""{"s":"a\"b\\c\n","n":null,"l":[1,2]}""", Json.write(linkedMapOf("s" to "a\"b\\c\n", "n" to null, "l" to listOf(1, 2L))))
    }

    @Test fun badJsonThrows() {
        for (t in listOf("{nope", "", "{\"a\":}", "[1,]", "{\"a\":1} x", "01", "\"\\q\"")) {
            try {
                Json.parse(t)
                fail(t)
            } catch (e: JsonException) {
            }
        }
    }
}
