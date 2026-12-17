package com.pamcal.net

/*
 * A small JSON reader and writer for the phone calls. org.json is on the frame, but its
 * desktop stubs throw in plain unit tests, and the calls need to tell 900 from 900.5 and
 * a missing field from a null one. Objects keep their key order.
 */

/** A JSON number as typed. [isInteger] is true only for a plain integer literal that fits a Long. */
class JsonNumber(val text: String) {
    val isInteger: Boolean = INTEGER.matches(text) && text.toLongOrNull() != null
    fun toLong(): Long = text.toLong()
    fun toDouble(): Double = text.toDouble()
    override fun toString() = text
    override fun equals(other: Any?) = other is JsonNumber && other.toDouble() == toDouble()
    override fun hashCode() = toDouble().hashCode()

    private companion object {
        val INTEGER = Regex("-?(0|[1-9][0-9]*)")
    }
}

/** The JSON null. Kotlin null is used for "not present". */
object JsonNull {
    override fun toString() = "null"
}

class JsonException(message: String) : Exception(message)

object Json {

    /**
     * Parses one JSON value. Objects become LinkedHashMap<String, Any>, arrays List<Any>,
     * numbers [JsonNumber], strings String, true/false Boolean, null [JsonNull].
     */
    fun parse(text: String): Any {
        val r = Reader(text)
        r.ws()
        val v = r.value(0)
        r.ws()
        if (r.i != text.length) throw JsonException("Extra text after the value")
        return v
    }

    fun write(value: Any?): String = StringBuilder().also { write(it, value) }.toString()

    private fun write(sb: StringBuilder, v: Any?) {
        when (v) {
            null, JsonNull -> sb.append("null")
            is String -> string(sb, v)
            is Boolean -> sb.append(v)
            is Int, is Long -> sb.append(v)
            is JsonNumber -> sb.append(v.text)
            is Number -> sb.append(v)
            is Map<*, *> -> {
                sb.append('{')
                var first = true
                for ((k, x) in v) {
                    if (!first) sb.append(',')
                    first = false
                    string(sb, k.toString())
                    sb.append(':')
                    write(sb, x)
                }
                sb.append('}')
            }
            is Iterable<*> -> {
                sb.append('[')
                var first = true
                for (x in v) {
                    if (!first) sb.append(',')
                    first = false
                    write(sb, x)
                }
                sb.append(']')
            }
            else -> string(sb, v.toString())
        }
    }

    private fun string(sb: StringBuilder, s: String) {
        sb.append('"')
        for (c in s) {
            when {
                c == '"' -> sb.append("\\\"")
                c == '\\' -> sb.append("\\\\")
                c == '\n' -> sb.append("\\n")
                c == '\r' -> sb.append("\\r")
                c == '\t' -> sb.append("\\t")
                c < ' ' || c == ' ' || c == ' ' -> sb.append("\\u").append(String.format("%04x", c.code))
                else -> sb.append(c)
            }
        }
        sb.append('"')
    }

    private class Reader(val s: String) {
        var i = 0

        fun ws() {
            while (i < s.length && (s[i] == ' ' || s[i] == '\t' || s[i] == '\n' || s[i] == '\r')) i++
        }

        fun fail(what: String): Nothing = throw JsonException("$what at $i")

        fun value(depth: Int): Any {
            if (depth > 32) fail("Too deep")
            if (i >= s.length) fail("Unexpected end")
            return when (s[i]) {
                '{' -> obj(depth)
                '[' -> arr(depth)
                '"' -> str()
                't' -> word("true", true)
                'f' -> word("false", false)
                'n' -> word("null", JsonNull)
                else -> num()
            }
        }

        fun word(w: String, v: Any): Any {
            if (!s.startsWith(w, i)) fail("Unknown word")
            i += w.length
            return v
        }

        fun num(): JsonNumber {
            val m = NUMBER.matchAt(s, i) ?: fail("Not a value")
            i += m.value.length
            return JsonNumber(m.value)
        }

        fun obj(depth: Int): Map<String, Any> {
            val out = LinkedHashMap<String, Any>()
            i++
            ws()
            if (i < s.length && s[i] == '}') { i++; return out }
            while (true) {
                ws()
                if (i >= s.length || s[i] != '"') fail("Expected a name")
                val k = str()
                ws()
                if (i >= s.length || s[i] != ':') fail("Expected :")
                i++
                ws()
                out[k] = value(depth + 1)
                ws()
                if (i >= s.length) fail("Unexpected end")
                when (s[i]) {
                    ',' -> i++
                    '}' -> { i++; return out }
                    else -> fail("Expected , or }")
                }
            }
        }

        fun arr(depth: Int): List<Any> {
            val out = ArrayList<Any>()
            i++
            ws()
            if (i < s.length && s[i] == ']') { i++; return out }
            while (true) {
                ws()
                out.add(value(depth + 1))
                ws()
                if (i >= s.length) fail("Unexpected end")
                when (s[i]) {
                    ',' -> i++
                    ']' -> { i++; return out }
                    else -> fail("Expected , or ]")
                }
            }
        }

        fun str(): String {
            i++
            val sb = StringBuilder()
            while (true) {
                if (i >= s.length) fail("Unclosed string")
                val c = s[i++]
                when {
                    c == '"' -> return sb.toString()
                    c == '\\' -> {
                        if (i >= s.length) fail("Unclosed string")
                        when (val e = s[i++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (i + 4 > s.length) fail("Bad escape")
                                val code = s.substring(i, i + 4).toIntOrNull(16) ?: fail("Bad escape")
                                sb.append(code.toChar())
                                i += 4
                            }
                            else -> fail("Bad escape \\$e")
                        }
                    }
                    c < ' ' -> fail("Control character in string")
                    else -> sb.append(c)
                }
            }
        }

        private companion object {
            val NUMBER = Regex("-?(0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?")
        }
    }
}
