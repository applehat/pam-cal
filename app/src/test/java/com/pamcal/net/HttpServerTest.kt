package com.pamcal.net

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.net.ConnectException
import java.net.InetAddress
import java.net.Socket

/** The real socket server on a free port of this computer. */
class HttpServerTest {

    private val store = FakeStore()
    private val api = PhoneApi(store, FakeClock(), { true }, { if (it == "index.html") "<title>PamCal</title>".toByteArray() else null })
    private val clients = ArrayList<String>()
    private val server = HttpServer(api::handle, port = 0, bindAddress = InetAddress.getLoopbackAddress(),
        onRequest = { synchronized(clients) { clients.add(it.hostAddress!!) } }, requestDeadlineMs = 1_000)

    @After fun stop() = server.stop()

    private fun raw(text: String): String = Socket(InetAddress.getLoopbackAddress(), server.boundPort).use { s ->
        s.soTimeout = 5_000
        s.getOutputStream().write(text.toByteArray())
        s.getOutputStream().flush()
        s.getInputStream().readBytes().toString(Charsets.UTF_8)
    }

    @Test fun answersAndClosesEachConnection() {
        server.start()
        val r = raw("GET / HTTP/1.1\r\nHost: x\r\n\r\n")
        assertTrue(r, r.startsWith("HTTP/1.1 200 OK"))
        assertTrue(r.endsWith("<title>PamCal</title>"))
        val head = raw("HEAD / HTTP/1.1\r\n\r\n")
        assertTrue(head.endsWith("\r\n\r\n"))
        assertEquals(listOf("127.0.0.1", "127.0.0.1"), synchronized(clients) { clients.toList() })
    }

    @Test fun postsABodyThroughToTheStore() {
        server.start()
        val body = """{"date":"2031-03-05","text":"From the socket"}"""
        val r = raw("POST /api/plans HTTP/1.1\r\nContent-Type: application/json\r\nContent-Length: ${body.length}\r\n\r\n$body")
        assertTrue(r, r.startsWith("HTTP/1.1 201"))
        assertEquals("From the socket", store.plans.values.single().text)
    }

    @Test fun badRequestsDoNotTakeTheServerDown() {
        server.start()
        assertTrue(raw("nonsense\r\n\r\n").startsWith("HTTP/1.1 400"))
        assertTrue(raw("POST /api/plans HTTP/1.1\r\nContent-Length: 999999\r\n\r\n").startsWith("HTTP/1.1 413"))
        assertTrue(raw("GET / HTTP/1.1\r\nX: " + "a".repeat(10_000) + "\r\n\r\n").startsWith("HTTP/1.1 431"))
        assertEquals("", raw(""))
        // A client that says half a request and stalls is cut off after the deadline.
        Socket(InetAddress.getLoopbackAddress(), server.boundPort).use { s ->
            s.soTimeout = 5_000
            s.getOutputStream().write("GET / HTTP/1.1\r\n".toByteArray())
            val start = System.currentTimeMillis()
            assertEquals(-1, s.getInputStream().read())
            assertTrue(System.currentTimeMillis() - start < 4_000)
        }
        // Several at once, then a normal request still works.
        val threads = (1..20).map { Thread { runCatching { raw("GET /api/month?y=2026&m=12 HTTP/1.1\r\n\r\n") } } }
        threads.forEach { it.start() }
        threads.forEach { it.join() }
        assertTrue(raw("GET / HTTP/1.1\r\n\r\n").startsWith("HTTP/1.1 200"))
    }

    @Test fun refusesConnectionsOnceStopped() {
        server.start()
        val port = server.boundPort
        assertTrue(raw("GET / HTTP/1.1\r\n\r\n").startsWith("HTTP/1.1 200"))
        server.stop()
        try {
            Socket(InetAddress.getLoopbackAddress(), port).close()
            fail("still listening")
        } catch (e: ConnectException) {
        }
    }

    @Test fun wifiTextAndQr() {
        assertEquals("WIFI:T:WPA;S:AndroidShare_7884;P:990d2f424fe2;;", WifiText.joinQr("AndroidShare_7884", "990d2f424fe2"))
        assertEquals("WIFI:T:WPA;S:a\\;b\\,c\\:d\\\\e\\\"f;P:p\\;;;", WifiText.joinQr("a;b,c:d\\e\"f", "p;"))
        assertEquals("http://192.168.43.1:8080", WifiText.pageUrl("192.168.43.1"))
        assertEquals("990d 2f42 4fe2", WifiText.grouped("990d2f424fe2"))
        val m = ConnectView.encode(WifiText.joinQr("AndroidShare_7884", "990d2f424fe2"))!!
        assertTrue(m.width in 21..41)
    }

    @Test fun arpTableFindsCompleteNeighboursOnTheHotspot() {
        val empty = "IP address       HW type     Flags       HW address            Mask     Device\n"
        assertEquals(emptyList<String>(), ArpTable.neighbours(empty, "wlan0"))
        val t = empty +
            "192.168.43.57    0x1         0x2         3a:1c:42:9e:10:77     *        wlan0\n" +
            "192.168.43.60    0x1         0x0         00:00:00:00:00:00     *        wlan0\n" +
            "192.168.1.1      0x1         0x2         aa:bb:cc:dd:ee:ff     *        eth0\n"
        assertEquals(listOf("192.168.43.57"), ArpTable.neighbours(t, "wlan0"))
        assertEquals(listOf("192.168.43.57", "192.168.1.1"), ArpTable.neighbours(t, null))
    }

    /** Step 2 lights for a phone's request, never for one from the frame itself (adb forward, its own address). */
    @Test fun onlyAnotherDeviceCountsAsAPhone() {
        val own = listOf(InetAddress.getByName("192.168.43.1"), InetAddress.getByName("192.168.1.190"))
        fun phone(a: String) = Hotspot.isAnotherDevice(InetAddress.getByName(a)) { own }
        assertTrue(phone("192.168.43.57"))
        assertFalse(phone("127.0.0.1"))
        assertFalse(phone("::1"))
        assertFalse(phone("0.0.0.0"))
        assertFalse(phone("192.168.43.1"))
        assertFalse(phone("192.168.1.190"))
    }
}
