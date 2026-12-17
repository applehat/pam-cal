package com.pamcal.net

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets

/*
 * HTTP/1.1, the small part the phone page needs: one request per connection, a body only with
 * Content-Length, and the connection closed after every reply. No library.
 */

/** One request. [path] is still percent-encoded; [query] is decoded. */
class HttpRequest(
    val method: String,
    val path: String,
    val query: Map<String, String>,
    val headers: Map<String, String>,
    val body: ByteArray,
) {
    val bodyText: String get() = String(body, StandardCharsets.UTF_8)
}

class HttpResponse(
    val status: Int,
    val contentType: String?,
    val body: ByteArray,
    val headers: Map<String, String> = emptyMap(),
) {
    fun writeTo(out: OutputStream, headOnly: Boolean = false) {
        val sb = StringBuilder()
        sb.append("HTTP/1.1 ").append(status).append(' ').append(reason(status)).append("\r\n")
        if (contentType != null) sb.append("Content-Type: ").append(contentType).append("\r\n")
        sb.append("Content-Length: ").append(body.size).append("\r\n")
        for ((k, v) in headers) sb.append(k).append(": ").append(v).append("\r\n")
        sb.append("Connection: close\r\n\r\n")
        out.write(sb.toString().toByteArray(StandardCharsets.ISO_8859_1))
        if (!headOnly) out.write(body)
        out.flush()
    }

    companion object {
        const val JSON = "application/json; charset=utf-8"
        const val TEXT = "text/plain; charset=utf-8"

        fun json(status: Int, value: Any?, headers: Map<String, String> = emptyMap()) =
            HttpResponse(status, JSON, Json.write(value).toByteArray(StandardCharsets.UTF_8), mapOf("Cache-Control" to "no-store") + headers)

        fun error(status: Int, code: String, message: String, headers: Map<String, String> = emptyMap()) =
            json(status, linkedMapOf("error" to code, "message" to message), headers)

        fun text(status: Int, text: String, headers: Map<String, String> = emptyMap()) =
            HttpResponse(status, TEXT, text.toByteArray(StandardCharsets.UTF_8), headers)

        fun reason(status: Int) = when (status) {
            200 -> "OK"
            201 -> "Created"
            302 -> "Found"
            400 -> "Bad Request"
            403 -> "Forbidden"
            404 -> "Not Found"
            405 -> "Method Not Allowed"
            408 -> "Request Timeout"
            413 -> "Payload Too Large"
            431 -> "Request Header Fields Too Large"
            500 -> "Internal Server Error"
            503 -> "Service Unavailable"
            else -> "Status"
        }
    }
}

/** A request that cannot be answered normally. The server replies [response] and hangs up. */
class HttpProblem(val response: HttpResponse) : Exception(response.status.toString())

object HttpParser {
    /** Request line and headers together. */
    const val MAX_HEAD = 8 * 1024
    /** API.md: bodies are at most 8 KiB. */
    const val MAX_BODY = 8 * 1024

    private val METHOD = Regex("[A-Z]{1,10}")

    /**
     * Reads one request. Throws [HttpProblem] for one that is malformed or too big, and
     * java.io.IOException (including SocketTimeoutException) when the connection fails or stalls.
     * Returns null when the client closed the connection before sending anything.
     */
    fun read(input: InputStream): HttpRequest? {
        val head = readHead(input) ?: return null
        val lines = head.split("\r\n")
        val parts = lines[0].split(' ')
        if (parts.size != 3 || !METHOD.matches(parts[0]) || !parts[2].startsWith("HTTP/1.")) throw bad("That request was not understood.")
        val method = parts[0]
        val target = parts[1]
        if (!target.startsWith("/")) throw bad("That request was not understood.")

        val headers = LinkedHashMap<String, String>()
        for (line in lines.drop(1)) {
            if (line.isEmpty()) continue
            val colon = line.indexOf(':')
            if (colon <= 0) throw bad("That request was not understood.")
            headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
        }

        if (headers["transfer-encoding"] != null) throw bad("Send the body with a Content-Length.")
        val lengthText = headers["content-length"]
        val length = if (lengthText == null) 0L else lengthText.toLongOrNull()?.takeIf { it >= 0 } ?: throw bad("Content-Length is not a number.")
        if (length > MAX_BODY) throw HttpProblem(HttpResponse.error(413, "too_large", "That is too much to send."))
        val body = readExactly(input, length.toInt())

        val q = target.indexOf('?')
        val path = if (q < 0) target else target.substring(0, q)
        val query = if (q < 0) emptyMap() else parseQuery(target.substring(q + 1))
        return HttpRequest(method, path, query, headers, body)
    }

    /** Reads up to and including the blank line, as Latin-1, without it. */
    private fun readHead(input: InputStream): String? {
        val buf = ByteArrayOutputStream(512)
        var last4 = 0
        while (true) {
            val b = input.read()
            if (b < 0) {
                if (buf.size() == 0) return null
                throw java.io.EOFException("Connection closed in the middle of a request")
            }
            buf.write(b)
            last4 = (last4 shl 8) or b
            if (last4 == 0x0D0A0D0A) break
            if (buf.size() > MAX_HEAD) throw HttpProblem(HttpResponse.error(431, "bad_request", "That request is too long."))
        }
        val bytes = buf.toByteArray()
        return String(bytes, 0, bytes.size - 4, StandardCharsets.ISO_8859_1)
    }

    private fun readExactly(input: InputStream, n: Int): ByteArray {
        val out = ByteArray(n)
        var got = 0
        while (got < n) {
            val r = input.read(out, got, n - got)
            if (r < 0) throw java.io.EOFException("Body ended early")
            got += r
        }
        return out
    }

    /** a=1&b=two+words&c=%E2%80%9C. Later keys win. A bad escape is a 400. */
    fun parseQuery(q: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        if (q.isEmpty()) return out
        for (pair in q.split('&')) {
            if (pair.isEmpty()) continue
            val eq = pair.indexOf('=')
            val k = if (eq < 0) pair else pair.substring(0, eq)
            val v = if (eq < 0) "" else pair.substring(eq + 1)
            out[decode(k, plusIsSpace = true)] = decode(v, plusIsSpace = true)
        }
        return out
    }

    /** Percent-decodes as UTF-8. Throws [HttpProblem] 400 for a broken escape or bad UTF-8. */
    fun decode(s: String, plusIsSpace: Boolean): String {
        if (s.indexOf('%') < 0 && !(plusIsSpace && s.indexOf('+') >= 0)) return s
        val out = ByteArrayOutputStream(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c == '%' -> {
                    val hex = s.substring(i + 1, minOf(i + 3, s.length))
                    val v = if (hex.length == 2) hex.toIntOrNull(16) else null
                    if (v == null) throw bad("That address has a broken % code.")
                    out.write(v)
                    i += 3
                }
                c == '+' && plusIsSpace -> { out.write(' '.code); i++ }
                else -> {
                    out.write(c.toString().toByteArray(StandardCharsets.UTF_8))
                    i++
                }
            }
        }
        val decoder = StandardCharsets.UTF_8.newDecoder()
        return try {
            decoder.decode(java.nio.ByteBuffer.wrap(out.toByteArray())).toString()
        } catch (e: java.nio.charset.CharacterCodingException) {
            throw bad("That address is not readable text.")
        }
    }

    private fun bad(message: String) = HttpProblem(HttpResponse.error(400, "bad_request", message))
}
