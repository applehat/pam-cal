package com.pamcal.net

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

/** The PamCal Wi-Fi's name server, sign-in redirect, join code and firewall, without Android. */
class CaptiveTest {

    private val calendar = byteArrayOf(192.toByte(), 168.toByte(), 43, 1)

    /** A standard query for [name], recursion desired, as phones send. */
    private fun query(name: String, type: Int = 1, id: Int = 0x1234): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        out.write(id shr 8); out.write(id and 0xFF)
        out.write(0x01); out.write(0x00)       // RD
        out.write(0); out.write(1); repeat(6) { out.write(0) }
        for (label in name.split('.')) { out.write(label.length); out.write(label.toByteArray()) }
        out.write(0)
        out.write(0); out.write(type); out.write(0); out.write(1)
        return out.toByteArray()
    }

    @Test fun everyNameIsTheCalendar() {
        for (name in listOf("pam.cal", "connectivitycheck.gstatic.com", "captive.apple.com", "www.example.org")) {
            val q = query(name)
            val r = DnsAnswer.reply(q, q.size, calendar)!!
            assertEquals(0x12, r[0].toInt() and 0xFF); assertEquals(0x34, r[1].toInt() and 0xFF)
            assertEquals("a reply, authoritative, recursion as asked, no error", 0x8500, ((r[2].toInt() and 0xFF) shl 8) or (r[3].toInt() and 0xFF))
            assertEquals("one answer", 1, r[7].toInt())
            assertArrayEquals(calendar, r.copyOfRange(r.size - 4, r.size))
            // The question comes back as asked.
            assertArrayEquals(q.copyOfRange(12, q.size), r.copyOfRange(12, q.size))
        }
    }

    @Test fun ipv6AndOtherTypesGetAnEmptyAnswer() {
        for (type in listOf(28, 65, 16)) {
            val q = query("pam.cal", type)
            val r = DnsAnswer.reply(q, q.size, calendar)!!
            assertEquals(0, r[7].toInt())
            assertEquals(q.size, r.size)
        }
    }

    @Test fun nonsenseIsDropped() {
        assertNull(DnsAnswer.reply(ByteArray(5), 5, calendar))
        val reply = query("pam.cal").also { it[2] = (it[2].toInt() or 0x80).toByte() }
        assertNull("a reply is not answered", DnsAnswer.reply(reply, reply.size, calendar))
        val two = query("pam.cal").also { it[5] = 2 }
        assertNull("two questions", DnsAnswer.reply(two, two.size, calendar))
        val cut = query("pam.cal")
        assertNull("cut short", DnsAnswer.reply(cut, cut.size - 3, calendar))
        val pointer = query("pam.cal").also { it[12] = 0xC0.toByte() }
        assertNull("a pointer in a question", DnsAnswer.reply(pointer, pointer.size, calendar))
    }

    @Test fun theServerAnswersOverUdp() {
        // A port that was free a moment ago.
        val port = DatagramSocket(0).use { it.localPort }
        val s = DnsServer(calendar, port)
        s.start()
        try {
            DatagramSocket().use { c ->
                c.soTimeout = 3_000
                val q = query("pam.cal")
                c.send(DatagramPacket(q, q.size, InetAddress.getLoopbackAddress(), port))
                val buf = ByteArray(512)
                val p = DatagramPacket(buf, buf.size)
                c.receive(p)
                assertArrayEquals(calendar, buf.copyOfRange(p.length - 4, p.length))
            }
        } finally {
            s.stop()
        }
    }

    private fun get(host: String?, path: String = "/") =
        HttpRequest("GET", path, emptyMap(), if (host == null) emptyMap() else mapOf("host" to host), ByteArray(0))

    @Test fun otherSitesAreSentToTheCalendar() {
        val own = setOf("192.168.43.1")
        for (host in listOf("connectivitycheck.gstatic.com", "captive.apple.com", "www.google.com:80", "example.org")) {
            val r = Captive.redirectFor(get(host, "/generate_204"), own)
            assertNotNull(host, r)
            assertEquals(302, r!!.status)
            assertEquals("http://pam.cal/", r.headers["Location"])
            assertEquals("no-store", r.headers["Cache-Control"])
        }
    }

    @Test fun theCalendarItselfIsAnswered() {
        val own = setOf("192.168.43.1")
        for (host in listOf("pam.cal", "PAM.CAL", "pam.cal:80", "192.168.43.1:8080", "192.168.43.1", "localhost:18080", "127.0.0.1:8080", "[::1]:8080", null)) {
            assertNull(host, Captive.redirectFor(get(host), own))
        }
    }

    @Test fun anOpenNetworkHasNoPasswordInItsCode() {
        assertEquals("WIFI:T:nopass;S:PamCal;;", WifiText.joinQr("PamCal", ""))
        assertEquals("WIFI:T:WPA;S:AndroidShare_1;P:abc;;", WifiText.joinQr("AndroidShare_1", "abc"))
        assertEquals("http://pam.cal", WifiText.NAMED_URL)
    }

    @Test fun anOldRouterIsNotAPhone() {
        val t = """
            IP address       HW type     Flags       HW address            Mask     Device
            192.168.1.1      0x1         0x2         02:00:00:00:00:01     *        wlan0
            192.168.43.72    0x1         0x2         7a:f8:13:32:90:7b     *        wlan0
        """.trimIndent()
        assertEquals(listOf("192.168.43.72"), ArpTable.neighbours(t, "wlan0", "192.168.43."))
        assertEquals(emptyList<String>(), ArpTable.neighbours(t.lines().take(2).joinToString("\n"), "wlan0", "192.168.43."))
    }

    @Test fun theFirewallComesAwayWhole() {
        val up = NamedWifi.Firewall.up()
        val down = NamedWifi.Firewall.down()
        assertTrue("up clears leftovers first", up.startsWith(down))
        for (rule in listOf("-t nat -I PREROUTING -i wlan0 -j pamcal_pre", "-I FORWARD -i wlan0 -j pamcal_fwd", "-I FORWARD -o wlan0 -j pamcal_fwd")) {
            assertTrue(rule, up.contains(rule))
            assertTrue("down undoes $rule", down.contains(rule.replace("-I ", "-D ")))
        }
        assertTrue(up.contains("--dport 80 -j REDIRECT --to-ports 8080"))
        assertTrue(up.contains("--dport 53 -j REDIRECT --to-ports ${DnsServer.PORT}"))
        assertTrue("nothing is passed on", up.contains("-A pamcal_fwd -j DROP"))
        for (chain in listOf("-t nat -X pamcal_pre", "-X pamcal_fwd")) assertTrue(chain, down.contains(chain))
    }
}
