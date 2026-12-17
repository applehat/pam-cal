package com.pamcal.net

import com.pamcal.AppClock
import com.pamcal.core.Format
import com.pamcal.core.OfferKind
import com.pamcal.core.Plan
import com.pamcal.core.PlanParser
import com.pamcal.core.Recurrence
import com.pamcal.core.Repeat
import com.pamcal.data.PlanStore
import java.time.DateTimeException
import java.time.LocalDate
import java.time.ZoneId
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** Runs a block where the store and the clock are safe to touch, and waits for its answer. */
interface StoreThread {
    fun <T> call(block: () -> T): T

    /** Runs the block on the calling thread. For tests. */
    object Direct : StoreThread {
        override fun <T> call(block: () -> T): T = block()
    }
}

/** The phone page's files: bytes for a path under assets/phone/ such as "fonts/Figtree[wght].ttf", or null. */
fun interface PageFiles {
    fun read(path: String): ByteArray?
}

/**
 * Every call in tools/phone-dev/API.md, and the page's files. Pure: no sockets, no Android, so
 * the desktop tests drive it with a fake store. The frame wires it to App's store and clock,
 * with [thread] posting to the main thread, where the store's listeners redraw the month.
 */
class PhoneApi(
    private val store: PlanStore,
    private val clock: AppClock,
    private val showHolidays: () -> Boolean,
    private val files: PageFiles,
    private val thread: StoreThread = StoreThread.Direct,
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val frameZone: () -> String = { java.util.TimeZone.getDefault().id },
) {

    fun handle(req: HttpRequest): HttpResponse =
        try {
            if (req.path == "/api" || req.path.startsWith("/api/")) api(req) else file(req)
        } catch (p: HttpProblem) {
            p.response
        } catch (e: IllegalArgumentException) {
            // The store refused a plan our own checks let through.
            HttpResponse.error(400, "bad_request", "PamCal could not keep that plan.")
        } catch (e: Exception) {
            if (e.javaClass.name.contains("SQLite")) {
                HttpResponse.error(503, "unavailable", "PamCal could not open its list of plans.")
            } else {
                HttpResponse.error(500, "server_error", "PamCal ran into a problem.")
            }
        }

    // ------------------------------------------------------------------ files

    private fun file(req: HttpRequest): HttpResponse {
        if (req.method != "GET" && req.method != "HEAD") return HttpResponse.text(405, "Use GET.", mapOf("Allow" to "GET, HEAD"))
        val rel = safePath(req.path) ?: return HttpResponse.text(404, "Not found")
        val bytes = files.read(rel) ?: return HttpResponse.text(404, "Not found")
        return HttpResponse(200, contentType(rel), bytes, mapOf("Cache-Control" to "no-cache"))
    }

    companion object {
        /** The path under assets/phone/ for an encoded URL path, or null for one that is not a plain file name there. */
        fun safePath(encoded: String): String? {
            val decoded = try {
                HttpParser.decode(encoded, plusIsSpace = false)
            } catch (p: HttpProblem) {
                return null
            }
            val rel = if (decoded == "/") "index.html" else decoded.removePrefix("/")
            if (rel.isEmpty() || rel.contains('\\') || rel.contains('\u0000') || rel.startsWith("/")) return null
            val parts = rel.split('/')
            if (parts.any { it.isEmpty() || it == "." || it == ".." }) return null
            return rel
        }

        fun contentType(path: String): String = when (path.substringAfterLast('.', "").lowercase()) {
            "html" -> "text/html; charset=utf-8"
            "css" -> "text/css; charset=utf-8"
            "js" -> "application/javascript; charset=utf-8"
            "png" -> "image/png"
            "ttf" -> "font/ttf"
            "txt" -> "text/plain; charset=utf-8"
            else -> "application/octet-stream"
        }

        private val DATE = Regex("\\d{4}-\\d{2}-\\d{2}")
        private val FIRST = LocalDate.of(2000, 1, 1)
        private val LAST = LocalDate.of(2099, 12, 31)
        private val EVERYTHING = LocalDate.of(1900, 1, 1)..LocalDate.of(2200, 12, 31)
        private const val MAX_TEXT = 120
        private const val MAX_OFFER_TEXT = 400
        private const val CLOCK_SLACK_MS = 120_000L

        /** A real YYYY-MM-DD day, or null. */
        fun parseDate(s: String?): LocalDate? {
            if (s == null || !DATE.matches(s)) return null
            return try {
                LocalDate.parse(s)
            } catch (e: DateTimeException) {
                null
            }
        }
    }

    // ------------------------------------------------------------------- api

    private val idPath = Regex("/api/plans/(\\d{1,18})")

    private fun api(req: HttpRequest): HttpResponse {
        val p = req.path
        return when {
            p == "/api/month" -> only(req, "GET") { month(req) }
            p == "/api/offers" -> only(req, "GET") { offers(req) }
            p == "/api/time" -> only(req, "POST") { time(req) }
            // The open page checks in about once a minute so the calendar keeps its Wi-Fi up.
            p == "/api/ping" -> only(req, "GET") { HttpResponse.json(200, linkedMapOf("ok" to true)) }
            p == "/api/plans" -> only(req, "POST") { add(req) }
            idPath.matches(p) -> {
                val id = idPath.matchEntire(p)!!.groupValues[1].toLong()
                when (req.method) {
                    "PUT" -> edit(req, id)
                    "DELETE" -> erase(req, id)
                    else -> notAllowed("PUT, DELETE")
                }
            }
            else -> HttpResponse.error(404, "not_found", "There is no such call.")
        }
    }

    private inline fun only(req: HttpRequest, method: String, go: () -> HttpResponse): HttpResponse =
        if (req.method == method) go() else notAllowed(method)

    private fun notAllowed(allow: String) =
        HttpResponse.error(405, "method_not_allowed", "Use $allow.", mapOf("Allow" to allow))

    private fun bad(message: String): Nothing = throw HttpProblem(HttpResponse.error(400, "bad_request", message))

    private fun notFound(message: String = "That plan is not on the calendar any more."): Nothing =
        throw HttpProblem(HttpResponse.error(404, "not_found", message))

    // GET /api/month?y=2026&m=12
    private fun month(req: HttpRequest): HttpResponse {
        val ys = req.query["y"]
        val ms = req.query["m"]
        if (ys == null || ms == null || !Regex("\\d{4}").matches(ys) || !Regex("\\d{1,2}").matches(ms)) {
            bad("Give y as a year from 2000 to 2099 and m as 1 to 12.")
        }
        val y = ys.toInt()
        val m = ms.toInt()
        if (y !in 2000..2099 || m !in 1..12) bad("Give y as a year from 2000 to 2099 and m as 1 to 12.")
        val ym = YearMonth.of(y, m)
        val range = ym.atDay(1)..ym.atEndOfMonth()
        val (plans, skips, today, holidays) = thread.call {
            Quad(store.plansFor(range), store.skipsFor(range), clock.today(), showHolidays())
        }
        val byId = plans.associateBy { it.id }
        val days = ArrayList<Any>()
        var d = range.start
        while (d <= range.endInclusive) {
            val items = Recurrence.itemsOn(d, plans, skips, holidays)
            val list = ArrayList<Any>()
            for (r in items.ribbons) byId[r.planId]?.let { list.add(item(it)) }
            for (dp in items.plans) byId[dp.planId]?.let { list.add(item(it)) }
            days.add(linkedMapOf("date" to d.toString(), "holiday" to items.holiday, "items" to list))
            d = d.plusDays(1)
        }
        return HttpResponse.json(200, linkedMapOf("y" to y, "m" to m, "today" to today.toString(), "days" to days))
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    // GET /api/offers?date=...&text=...
    private fun offers(req: HttpRequest): HttpResponse {
        val date = parseDate(req.query["date"]) ?: bad("date must be YYYY-MM-DD.")
        val text = req.query["text"] ?: bad("text is missing.")
        if (text.length > MAX_OFFER_TEXT) bad("text is too long.")
        val out = PlanParser.parse(text, date).map { o ->
            val set: Map<String, Any> = when (o.kind) {
                OfferKind.TIME -> mapOf("time" to o.timeMinutes!!)
                OfferKind.REPEAT -> mapOf("repeat" to o.repeat!!.wire)
                OfferKind.DAYS -> mapOf("endDate" to o.through!!.toString())
            }
            val chip = when (o.kind) {
                OfferKind.TIME -> Format.longTime(o.timeMinutes!!)
                OfferKind.REPEAT -> o.label.removePrefix("Repeat ").replaceFirstChar { it.uppercaseChar() }
                OfferKind.DAYS -> o.label
            }
            linkedMapOf(
                "kind" to o.kind.name.lowercase(),
                "label" to o.label,
                "chip" to chip,
                "note" to o.note,
                "set" to set,
                "textAfter" to if (o.removesWords) o.remaining else text,
            )
        }
        return HttpResponse.json(200, linkedMapOf("offers" to out))
    }

    // POST /api/time {epochMs, zone}
    private fun time(req: HttpRequest): HttpResponse {
        val b = body(req)
        val n = b["epochMs"] as? JsonNumber ?: bad("epochMs must be milliseconds since 1970.")
        val epoch = n.toDouble()
        if (!epoch.isFinite() || epoch < 1.5e12 || epoch > 4.1e12) bad("epochMs must be milliseconds since 1970.")
        val zone = when (val z = b["zone"]) {
            null, JsonNull -> null
            is String -> try {
                ZoneId.of(z).id
            } catch (e: DateTimeException) {
                bad("zone is not a time zone PamCal knows.")
            }
            else -> bad("zone is not a time zone PamCal knows.")
        }
        val ms = epoch.toLong()
        val (changed, today) = thread.call {
            val off = Math.abs(ms - nowMs()) > CLOCK_SLACK_MS
            val changed = if (off) {
                clock.setTime(ms, zone)
            } else {
                if (zone != null && zone != frameZone()) clock.setTime(nowMs(), zone)
                false
            }
            changed to clock.today()
        }
        return HttpResponse.json(200, linkedMapOf("ok" to true, "changed" to changed, "today" to today.toString()))
    }

    // POST /api/plans
    private fun add(req: HttpRequest): HttpResponse {
        val b = body(req)
        val date = parseDate(b["date"] as? String)?.takeIf { it in FIRST..LAST } ?: bad("date must be YYYY-MM-DD, from 2000 to 2099.")
        val f = fields(b, date)
        val stored = thread.call {
            store.add(Plan(0, date, f.end, f.time, f.text, f.repeat, 0))
        }
        return HttpResponse.json(201, item(stored))
    }

    // PUT /api/plans/{id}
    private fun edit(req: HttpRequest, id: Long): HttpResponse {
        val b = body(req)
        val result = thread.call {
            val plan = find(id) ?: return@call null
            val f = fields(b, plan.start)
            val changed = plan.copy(text = f.text, timeMinutes = f.time, end = f.end, repeat = f.repeat)
            store.edit(changed)
            changed
        } ?: notFound()
        return HttpResponse.json(200, item(result))
    }

    // DELETE /api/plans/{id}[?date=]
    private fun erase(req: HttpRequest, id: Long): HttpResponse {
        val dateText = req.query["date"]
        val date = if (dateText == null) null else parseDate(dateText) ?: bad("date must be YYYY-MM-DD.")
        val found = thread.call {
            val plan = find(id) ?: return@call false
            if (date != null && plan.repeat != Repeat.NONE) {
                val skips = store.skipsFor(date..date)
                if (Recurrence.occurrenceOn(plan, date, skips) == null) notFound("That plan is not on that day.")
                store.erase(id, date)
            } else {
                store.erase(id, null)
            }
            true
        }
        if (!found) notFound()
        return HttpResponse.json(200, linkedMapOf("ok" to true))
    }

    private fun find(id: Long): Plan? = store.plansFor(EVERYTHING).firstOrNull { it.id == id }

    private fun body(req: HttpRequest): Map<String, Any> {
        val v = try {
            Json.parse(req.bodyText)
        } catch (e: JsonException) {
            bad("PamCal could not read what was sent.")
        }
        @Suppress("UNCHECKED_CAST")
        return v as? Map<String, Any> ?: bad("PamCal could not read what was sent.")
    }

    private class Fields(val text: String, val time: Int?, val end: LocalDate?, val repeat: Repeat)

    /** The rules in API.md "Rules the server enforces on a plan". [start] is the plan's first day. */
    private fun fields(b: Map<String, Any>, start: LocalDate): Fields {
        val raw = b["text"] as? String ?: bad("Write something first.")
        val text = raw.trim()
        if (text.isEmpty()) bad("Write something first.")
        if (text.contains('\n') || text.contains('\r')) bad("A plan is one line.")
        if (text.codePointCount(0, text.length) > MAX_TEXT) bad("A plan can be 120 letters at most.")

        val time: Int? = when (val t = b["time"]) {
            null, JsonNull -> null
            is JsonNumber -> if (t.isInteger && t.toLong() in 0..1439) t.toLong().toInt() else bad("That time is not right.")
            else -> bad("That time is not right.")
        }
        val repeat = when (val r = b["repeat"]) {
            null, JsonNull -> Repeat.NONE
            is String -> Repeat.entries.firstOrNull { it.wire == r } ?: bad("That repeat is not one PamCal knows.")
            else -> bad("That repeat is not one PamCal knows.")
        }
        val end: LocalDate? = when (val e = b["endDate"]) {
            null, JsonNull -> null
            is String -> parseDate(e) ?: bad("That end day is not right.")
            else -> bad("That end day is not right.")
        }
        if (end != null) {
            val n = ChronoUnit.DAYS.between(start, end)
            if (n < 1 || n > 31) bad("A plan can run up to 31 days after its first day.")
            if (time != null) bad("A plan of more than one day has no time.")
            if (repeat != Repeat.NONE && repeat != Repeat.YEAR) bad("A plan of more than one day can only repeat every year.")
        }
        return Fields(text, time, end, repeat)
    }

    private fun item(p: Plan): Map<String, Any?> = linkedMapOf(
        "id" to p.id,
        "text" to p.text,
        "time" to p.timeMinutes,
        "startDate" to p.start.toString(),
        "endDate" to p.end?.toString(),
        "repeat" to p.repeat.wire,
    )
}
