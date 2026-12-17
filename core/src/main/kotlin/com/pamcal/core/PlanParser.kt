package com.pamcal.core

import java.time.DayOfWeek
import java.time.LocalDate

/*
 * PlanParser: finds a time, a repeat or a run of days in the words Pam typed.
 *
 * HOW TO CALL IT
 *   val offers: List<Offer> = PlanParser.parse(text, planDate)
 *   planDate is the day the sheet belongs to. Nothing here reads the clock.
 *
 * WHAT COMES BACK
 *   At most one [Offer] of each [OfferKind], in the order TIME, REPEAT, DAYS, so three at the
 *   very most. An empty list means: offer nothing. Pass `skip` with the kinds that are already
 *   set (a chosen time, a chosen repeat, a chosen run of days) and those are not offered again.
 *   The parser never changes anything. The screen shows `label` as the chip and `note` beside
 *   it, and applies an offer only when she taps it.
 *
 * ONE OFFER
 *   kind          TIME, REPEAT or DAYS.
 *   timeMinutes   for TIME: minutes after midnight (3:00 PM is 900). Null otherwise.
 *   repeat        for REPEAT: the repeat to set. Null otherwise.
 *   through       for DAYS: the last day. Null otherwise. Never earlier than the day after
 *                 planDate and never more than 31 days after it.
 *   matched       the words that caused it, exactly as typed ("at 3pm").
 *   start, end    where `matched` sits in the text: text.substring(start, end) == matched.
 *   removesWords  true when taking the offer takes `matched` out of the words. False for
 *                 "birthday", "anniversary" and "annual": they offer a yearly repeat and the words stay.
 *   remaining     the text after taking this one offer alone: `matched` cut out, stray
 *                 spaces, a dangling "at" and separating commas tidied, her capitals and spelling
 *                 untouched. For an offer that does not remove words it is the text, trimmed.
 *                 The offers are computed from the same text, so when she takes one, call parse
 *                 again on `remaining` for the others: their positions have moved.
 *   label         the chip: "Set the time to 3:00 PM", "Repeat every week", "Through Sunday, December 27".
 *   note          the line beside the chip: "Takes “at 3pm” out of the words." or "The words stay."
 *
 * RULES (docs/design.md "Reading what she typed")
 *   - Hand-written patterns over the typed text, case ignored. No library, no model.
 *   - A bare number is never a time. 'at' plus a number counts only when the number ends the
 *     text or is followed by a comma, a period, or am, pm, o'clock, today, tonight, in the
 *     morning, in the afternoon, in the evening.
 *   - With no AM or PM, 7 through 11 is morning, 12 and 1 through 6 are afternoon.
 *   - When a text holds two of one kind, the leftmost wins.
 *   - It does not move a plan to another day: "tomorrow" and "next Friday" stay words.
 *
 * The cases that pin all of this down are in core/src/test/resources/parser-cases.json.
 */

enum class OfferKind { TIME, REPEAT, DAYS }

data class Offer(
    val kind: OfferKind,
    val timeMinutes: Int? = null,
    val repeat: Repeat? = null,
    val through: LocalDate? = null,
    val matched: String,
    val start: Int,
    val end: Int,
    val removesWords: Boolean,
    val remaining: String,
    val label: String,
    val note: String,
)

object PlanParser {

    fun parse(text: String, planDate: LocalDate, skip: Set<OfferKind> = emptySet()): List<Offer> {
        val out = ArrayList<Offer>(3)
        if (OfferKind.TIME !in skip) findTime(text)?.let { out.add(it) }
        if (OfferKind.REPEAT !in skip) findRepeat(text, planDate)?.let { out.add(it) }
        if (OfferKind.DAYS !in skip) findDays(text, planDate)?.let { out.add(it) }
        return out
    }

    // ---------------------------------------------------------------- times

    private val I = RegexOption.IGNORE_CASE

    /** Group 1: "at " or "@" if present. Group 2: hour. Group 3: minutes if a colon was typed. */
    private val NUMBER = Regex("""(?<![\p{L}\d:.\-/$#@])((?:at\s+|@\s*)?)(\d{1,2})(?::(\d{2}))?(?![\d:])""", I)
    private val NOON = Regex("""(?<![\p{L}\d])((?:at\s+|@\s*)?)(noon|midnight)(?![\p{L}\d])""", I)
    private val MERIDIEM = Regex("""^\s*(a\.m\.?|p\.m\.?|am|pm)(?![\p{L}\d])""", I)
    private val LETTER = Regex("""^([ap])(?![\p{L}\d])""", I)
    private val DAYPART = Regex("""^\s+(tonight|today|in\s+the\s+(?:morning|afternoon|evening))(?![\p{L}\d])""", I)
    private val OCLOCK = Regex("""^\s*o['’]clock(?![\p{L}\d])""", I)
    private val FOLLOWER = Regex("""^\s*(?:$|,|\.(?!\d))""")
    private val END_WORD_BEFORE = Regex("""(?:^|[^\p{L}])(?:until|till|til|thru|through|to)\s*$""", I)

    private fun findTime(text: String): Offer? {
        var best: Triple<Int, Int, Int>? = null // start, end, minutes
        for (m in NUMBER.findAll(text)) {
            val hit = numberTime(text, m) ?: continue
            best = hit
            break
        }
        NOON.findAll(text).firstOrNull { !END_WORD_BEFORE.containsMatchIn(text.substring(0, it.range.first)) }?.let { m ->
            if (best == null || m.range.first < best.first) {
                val minutes = if (m.groupValues[2].equals("noon", true)) 12 * 60 else 0
                best = Triple(m.range.first, m.range.last + 1, minutes)
            }
        }
        val (s, e, minutes) = best ?: return null
        val matched = text.substring(s, e)
        return Offer(
            kind = OfferKind.TIME,
            timeMinutes = minutes,
            matched = matched,
            start = s,
            end = e,
            removesWords = true,
            remaining = cut(text, s, e),
            label = "Set the time to ${Format.longTime(minutes)}",
            note = "Takes “$matched” out of the words.",
        )
    }

    private fun numberTime(text: String, m: MatchResult): Triple<Int, Int, Int>? {
        val start = m.range.first
        // "until 5pm", "to 5pm": an end, and a plan has a start only.
        if (END_WORD_BEFORE.containsMatchIn(text.substring(0, start))) return null

        val hasAt = m.groupValues[1].isNotEmpty()
        val hour = m.groupValues[2].toInt()
        val hasColon = m.groups[3] != null
        val minute = if (hasColon) m.groupValues[3].toInt() else 0
        if (minute > 59) return null
        var end = m.range.last + 1
        val tail = text.substring(end)

        // An explicit am or pm decides it.
        val mer = MERIDIEM.find(tail)
        val letter = if (mer == null) LETTER.find(tail) else null
        val pmWord: Boolean? = when {
            mer != null -> mer.groupValues[1].startsWith("p", true)
            letter != null && (letter.groupValues[1].equals("p", true) || hasAt) -> letter.groupValues[1].equals("p", true)
            else -> null
        }
        if (pmWord != null) {
            if (hour !in 1..12) return null
            end += (mer ?: letter)!!.value.length
            DAYPART.find(text.substring(end))?.let { end += it.value.length }
            return Triple(start, end, (hour % 12 + if (pmWord) 12 else 0) * 60 + minute)
        }

        // Look for the words that may follow with no am or pm.
        var cursor = end
        var oclock = false
        OCLOCK.find(text.substring(cursor))?.let { oclock = true; cursor += it.value.length }
        val part = DAYPART.find(text.substring(cursor))
        val partWord = part?.groupValues?.get(1)?.lowercase()?.replace(Regex("\\s+"), " ")
        if (part != null) cursor += part.value.length

        if (hasColon) {
            // 3:30, at 3:30, 15:30. 24-hour hours are taken as typed.
            if (hour !in 1..23) return null
            if (oclock) return null
            return Triple(start, cursor, resolve(hour, minute, partWord))
        }
        if (hour !in 1..12) return null
        val daypartOk = partWord != null && partWord != "today" // "today" alone needs an "at"
        val ok = when {
            oclock -> hasAt
            hasAt -> partWord != null || FOLLOWER.containsMatchIn(text.substring(end)) 
            else -> daypartOk
        }
        if (!ok) return null
        return Triple(start, cursor, resolve(hour, 0, partWord))
    }

    /** Turns an hour typed with no am or pm into minutes after midnight. */
    private fun resolve(hour: Int, minute: Int, part: String?): Int {
        if (hour >= 13) return hour * 60 + minute
        val pm = when {
            part == null || part == "today" -> hour == 12 || hour in 1..6
            part.endsWith("morning") -> false
            else -> true // tonight, in the afternoon, in the evening
        }
        return (hour % 12 + if (pm) 12 else 0) * 60 + minute
    }

    // -------------------------------------------------------------- repeats

    private const val WD = "monday|mon|tuesday|tues|tue|wednesday|wed|thursday|thurs|thur|thu|friday|fri|saturday|sat|sunday|sun"
    private const val B = """(?<![\p{L}\d])"""
    private const val E = """(?![\p{L}\d])"""

    private val EVERY_OTHER_WEEKDAY = Regex("""${B}every\s+other\s+($WD)$E""", I)
    private val EVERY_WEEKDAY = Regex("""${B}every\s+($WD)$E""", I)
    private val FIXED_REPEATS: List<Pair<Regex, Repeat>> = listOf(
        Regex("""${B}every\s+other\s+week$E""", I) to Repeat.TWO_WEEKS,
        Regex("""${B}every\s+(?:2|two)\s+weeks$E""", I) to Repeat.TWO_WEEKS,
        Regex("""${B}every\s+week$E""", I) to Repeat.WEEK,
        Regex("""${B}weekly$E""", I) to Repeat.WEEK,
        Regex("""${B}every\s+month$E""", I) to Repeat.MONTH,
        Regex("""${B}monthly$E""", I) to Repeat.MONTH,
        Regex("""${B}every\s+year$E""", I) to Repeat.YEAR,
        Regex("""${B}yearly$E""", I) to Repeat.YEAR,
    )
    private val BIRTHDAY = Regex("""${B}(?:birthdays?|anniversar(?:y|ies)|annual(?:ly)?)$E""", I)

    private fun findRepeat(text: String, planDate: LocalDate): Offer? {
        var best: Triple<IntRange, Repeat, Boolean>? = null
        fun consider(range: IntRange, repeat: Repeat, removes: Boolean) {
            if (best == null || range.first < best!!.first.first) best = Triple(range, repeat, removes)
        }
        for ((rx, repeat) in FIXED_REPEATS) rx.find(text)?.let { consider(it.range, repeat, true) }
        EVERY_OTHER_WEEKDAY.findAll(text).firstOrNull { weekday(it.groupValues[1]) == planDate.dayOfWeek }
            ?.let { consider(it.range, Repeat.TWO_WEEKS, true) }
        EVERY_WEEKDAY.findAll(text).firstOrNull { weekday(it.groupValues[1]) == planDate.dayOfWeek }
            ?.let { consider(it.range, Repeat.WEEK, true) }
        if (best == null) BIRTHDAY.find(text)?.let { consider(it.range, Repeat.YEAR, false) }
        val (range, repeat, removes) = best ?: return null
        val s = range.first
        val e = range.last + 1
        val matched = text.substring(s, e)
        return Offer(
            kind = OfferKind.REPEAT,
            repeat = repeat,
            matched = matched,
            start = s,
            end = e,
            removesWords = removes,
            remaining = if (removes) cut(text, s, e) else text.trim(),
            label = Format.repeatChip(repeat)!!,
            note = if (removes) "Takes “$matched” out of the words." else "The words stay.",
        )
    }

    // ----------------------------------------------------------------- days

    private val FOR_DAYS = Regex("""${B}for\s+(\d{1,2}|two|three|four|five|six|seven|eight|nine|ten)\s+days$E""", I)
    private val UNTIL_WEEKDAY = Regex("""${B}(?:until|through|thru|till|til)\s+(?:(?:next|this)\s+)?($WD)$E""", I)
    private val UNTIL_DATE = Regex("""${B}(?:until|through|thru|till|til)\s+(?:the\s+)?(\d{1,2})(?:st|nd|rd|th)$E""", I)
    private val NUMBER_WORDS = listOf("two", "three", "four", "five", "six", "seven", "eight", "nine", "ten")

    private fun findDays(text: String, planDate: LocalDate): Offer? {
        var best: Triple<IntRange, LocalDate, Unit>? = null
        fun consider(range: IntRange, through: LocalDate) {
            if (best == null || range.first < best!!.first.first) best = Triple(range, through, Unit)
        }
        FOR_DAYS.findAll(text).forEach { m ->
            val word = m.groupValues[1].lowercase()
            val n = word.toIntOrNull() ?: (NUMBER_WORDS.indexOf(word) + 2)
            if (n in 2..32) { consider(m.range, planDate.plusDays(n - 1L)); return@forEach }
        }
        UNTIL_WEEKDAY.find(text)?.let { m ->
            val target = weekday(m.groupValues[1])
            val ahead = (target.value - planDate.dayOfWeek.value + 7) % 7
            consider(m.range, planDate.plusDays(if (ahead == 0) 7L else ahead.toLong()))
        }
        UNTIL_DATE.findAll(text).forEach { m ->
            val d = m.groupValues[1].toInt()
            if (d > planDate.dayOfMonth && d <= planDate.lengthOfMonth()) {
                consider(m.range, planDate.withDayOfMonth(d))
                return@forEach
            }
        }
        val (range, through, _) = best ?: return null
        val s = range.first
        val e = range.last + 1
        val matched = text.substring(s, e)
        return Offer(
            kind = OfferKind.DAYS,
            through = through,
            matched = matched,
            start = s,
            end = e,
            removesWords = true,
            remaining = cut(text, s, e),
            label = Format.throughChip(through),
            note = "Takes “$matched” out of the words.",
        )
    }

    // -------------------------------------------------------------- helpers

    private fun weekday(word: String): DayOfWeek = when (word.lowercase().take(3)) {
        "mon" -> DayOfWeek.MONDAY
        "tue" -> DayOfWeek.TUESDAY
        "wed" -> DayOfWeek.WEDNESDAY
        "thu" -> DayOfWeek.THURSDAY
        "fri" -> DayOfWeek.FRIDAY
        "sat" -> DayOfWeek.SATURDAY
        else -> DayOfWeek.SUNDAY
    }

    /** Cuts text[start, end) out and tidies the seam: spaces, a dangling "at", loose commas. */
    internal fun cut(text: String, start: Int, end: Int): String {
        val before = text.substring(0, start).trimEnd()
        val after = text.substring(end).trimStart()
        var s = when {
            before.isEmpty() -> after
            after.isEmpty() -> before
            after[0] in ",.;:!?)" -> before + after
            else -> "$before $after"
        }
        s = s.replace(Regex("""\s{2,}"""), " ")
        s = s.replace(Regex("""(?i)(?:^|\s)(?:at|@)\s*$"""), "")
        s = s.replace(Regex("""(?i)\s(?:at|@)(?=\s*[,;.!?])"""), "")
        return s.trim { it.isWhitespace() || it in ",;:-–—" }
    }
}
