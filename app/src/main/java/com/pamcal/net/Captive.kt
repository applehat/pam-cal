package com.pamcal.net

import android.util.Log
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.SocketException
import java.nio.charset.StandardCharsets

/**
 * The calendar's Wi-Fi answers every name with its own address and every web page with a
 * sign-in page that is the calendar. That makes `http://pam.cal` work, and it makes phones
 * treat the Wi-Fi as one with a sign-in page: an iPhone opens the calendar by itself right
 * after joining, and an Android phone shows "Sign in to Wi-Fi network", whose page goes over
 * the calendar's Wi-Fi even when the phone keeps mobile data as its main connection.
 * docs/phone-wifi.md, "Use my phone: the PamCal Wi-Fi".
 */
object Captive {
    const val NAME = "pam.cal"
    const val HOME = "http://$NAME/"

    /**
     * A redirect to [HOME] for a request to any other web site: the phones' connectivity checks
     * (connectivitycheck.gstatic.com/generate_204, captive.apple.com/hotspot-detect.html) and
     * anything else a phone tries. Null for a request to the calendar itself: by [NAME], by one
     * of [ownHosts] (its numeric address), or with no Host at all.
     */
    fun redirectFor(req: HttpRequest, ownHosts: Collection<String>): HttpResponse? {
        val host = hostOf(req.headers["host"] ?: return null)
        if (host.isEmpty() || host == NAME || host in ownHosts || host == "localhost" || host == "127.0.0.1" || host == "::1") return null
        val body = "<!DOCTYPE html><html><head><title>PamCal</title></head><body><a href=\"$HOME\">Open PamCal</a></body></html>"
        return HttpResponse(302, "text/html; charset=utf-8", body.toByteArray(StandardCharsets.UTF_8),
            mapOf("Location" to HOME, "Cache-Control" to "no-store"))
    }

    /** "Pam.Cal:80" to "pam.cal", "[::1]:8080" to "::1". */
    fun hostOf(header: String): String {
        val h = header.trim().lowercase()
        if (h.startsWith("[")) return h.substringAfter('[').substringBefore(']')
        return h.substringBefore(':')
    }
}

/**
 * A name server that answers every A question with one address. Only what phones send: one
 * standard query with one question. AAAA and every other type get an empty answer, so a
 * phone falls back to the IPv4 address. Anything else is dropped.
 */
object DnsAnswer {
    private const val TYPE_A = 1
    private const val CLASS_IN = 1
    /** Seconds a phone may keep the answer: short, so leaving the Wi-Fi forgets it soon. */
    const val TTL = 10

    fun reply(query: ByteArray, length: Int, address: ByteArray): ByteArray? {
        if (length < 12 || length > query.size || address.size != 4) return null
        val flags = u16(query, 2)
        if (flags and 0x8000 != 0) return null            // a reply, not a question
        if ((flags shr 11) and 0xF != 0) return null      // not a standard query
        if (u16(query, 4) != 1) return null               // exactly one question
        // Walk the name: labels of 1..63 bytes, no compression in a question.
        var i = 12
        while (true) {
            if (i >= length) return null
            val n = query[i].toInt() and 0xFF
            if (n == 0) { i++; break }
            if (n > 63) return null
            i += 1 + n
        }
        if (i + 4 > length) return null
        val qtype = u16(query, i)
        val qclass = u16(query, i + 2)
        val questionEnd = i + 4
        val answer = qtype == TYPE_A && qclass == CLASS_IN
        val out = java.io.ByteArrayOutputStream(questionEnd + 16)
        out.write(query, 0, 2)                            // the id
        // QR, the opcode (0), AA, RD as asked; RA 0; no error.
        val replyFlags = 0x8000 or 0x0400 or (flags and 0x0100)
        out.write(replyFlags shr 8); out.write(replyFlags and 0xFF)
        out.write(0); out.write(1)                         // one question
        out.write(0); out.write(if (answer) 1 else 0)      // answers
        out.write(0); out.write(0); out.write(0); out.write(0)
        out.write(query, 12, questionEnd - 12)
        if (answer) {
            out.write(0xC0); out.write(12)                 // the name: a pointer to the question
            out.write(0); out.write(TYPE_A)
            out.write(0); out.write(CLASS_IN)
            out.write(0); out.write(0); out.write(0); out.write(TTL)
            out.write(0); out.write(4)
            out.write(address)
        }
        return out.toByteArray()
    }

    private fun u16(b: ByteArray, at: Int) = ((b[at].toInt() and 0xFF) shl 8) or (b[at + 1].toInt() and 0xFF)
}

/**
 * [DnsAnswer] on a UDP port. The calendar's firewall sends the Wi-Fi's port 53 here while the
 * PamCal Wi-Fi is up (an app cannot listen below 1024). [stop] closes the socket.
 */
class DnsServer(private val address: ByteArray, private val port: Int = PORT) {
    @Volatile private var socket: DatagramSocket? = null

    @Synchronized
    fun start() {
        if (socket != null) return
        val s = DatagramSocket(null as java.net.SocketAddress?)
        s.reuseAddress = true
        s.bind(InetSocketAddress(port))
        socket = s
        Thread({ loop(s) }, "pamcal-dns").apply { isDaemon = true; start() }
    }

    @Synchronized
    fun stop() {
        socket?.close()
        socket = null
    }

    private fun loop(s: DatagramSocket) {
        val buf = ByteArray(512)
        while (!s.isClosed) {
            try {
                val p = DatagramPacket(buf, buf.size)
                s.receive(p)
                val r = DnsAnswer.reply(buf, p.length, address) ?: continue
                s.send(DatagramPacket(r, r.size, p.socketAddress))
            } catch (e: SocketException) {
                if (s.isClosed) return
            } catch (e: Exception) {
                try { Log.w("PamCalDns", "answer failed: $e") } catch (_: Throwable) {}
            }
        }
    }

    companion object {
        /** Where the firewall sends the Wi-Fi's DNS questions. */
        const val PORT = 8053
    }
}
