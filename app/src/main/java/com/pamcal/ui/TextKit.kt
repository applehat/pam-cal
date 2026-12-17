package com.pamcal.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface

/*
 * Text on the frame, laid out the way the mock's browser lays it out.
 *
 * The design mocks were drawn in Chrome. To get the same line
 * breaks and the same line positions this file copies the three CSS rules
 * that matter, in real pixels:
 *
 * 1. A line of line-height L with a font of ascent A and descent D puts its
 *    baseline at top + (L - (A + D)) / 2 + A ("half-leading").
 * 2. When a line mixes sizes (a smaller time before a plan), each piece is
 *    placed by rule 1 on the shared baseline and the line grows to hold them
 *    all, together with the block's own font (the "strut").
 * 3. Lines break greedily at spaces. A space at the end of a line hangs and
 *    takes no room. A word wider than the whole line breaks between letters.
 *
 * Widths come from Paint.getRunAdvance, which is fractional. Paint.measureText
 * on API 27 rounds up to a whole pixel and would move line breaks.
 */

/** Fonts from res/font, loaded once. */
object Faces {
    private val cache = HashMap<Int, Typeface>()

    fun get(context: Context, fontRes: Int): Typeface =
        synchronized(cache) { cache.getOrPut(fontRes) { context.resources.getFont(fontRes) } }
}

/** A Paint for one text style, sizes in px. */
fun textPaint(context: Context, type: Tokens.Type, color: Int, size: Float = type.size): Paint =
    Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
        typeface = Faces.get(context, type.font)
        textSize = size
        letterSpacing = type.tracking
        this.color = color
    }

/** Fractional advance of [text], the same number Chrome lays out with. */
fun Paint.advance(text: String): Float =
    if (text.isEmpty()) 0f else getRunAdvance(text, 0, text.length, 0, text.length, false, text.length)

/** Font ascent above the baseline, positive, rounded to a whole pixel as Chrome rounds it. */
val Paint.ascentPx: Float get() = Math.round(-fontMetrics.ascent).toFloat()

/** Font descent, rounded the same way. */
val Paint.descentPx: Float get() = Math.round(fontMetrics.descent).toFloat()

/** Baseline of a line box [lineTop]..[lineTop]+[lineHeight] holding text in [paint] (rule 1). */
fun Paint.baselineIn(lineTop: Float, lineHeight: Float): Float =
    lineTop + (lineHeight - (ascentPx + descentPx)) / 2f + ascentPx

/**
 * Draws [text] with its left edge at [x]. Android spreads letter spacing half
 * before and half after each letter; Chrome puts it all after. This moves the
 * text so the first letter starts where Chrome starts it. The baseline snaps
 * to a whole pixel, as Chrome snaps it.
 */
fun Canvas.drawTextCss(text: String, x: Float, baseline: Float, paint: Paint) {
    val shift = paint.letterSpacing * paint.textSize / 2f
    drawText(text, x - shift, Math.round(baseline).toFloat(), paint)
}

/** One styled stretch of text. [nowrap] keeps its spaces from breaking. */
class Run(val text: String, val paint: Paint, val nowrap: Boolean = false)

/** A piece of a laid out line: [text] drawn in [paint] at [x] from the line's left edge. */
class Piece(val text: String, val paint: Paint, val x: Float, val width: Float)

/** One laid out line. [top] and [baseline] are from the top of the block. */
class Line(val pieces: List<Piece>, val width: Float, val top: Float, val height: Float, val baseline: Float)

class TextBlock(val lines: List<Line>, val height: Float, val clamped: Boolean) {
    fun draw(canvas: Canvas, left: Float, top: Float) {
        for (line in lines) for (p in line.pieces) {
            canvas.drawTextCss(p.text, left + p.x, top + line.baseline, p.paint)
        }
    }
}

const val ELLIPSIS = "…"

/**
 * Lays out [runs] in [width] px, [lineHeight] px a line, with [strut] as the
 * block's own font. [lead] px of the first line are already taken (by a time
 * drawn separately, in [leadPaint], which then counts in the first line's
 * height by rule 2). At most [maxLines]; past that the last line ends in an
 * ellipsis, the way -webkit-line-clamp does it.
 */
fun layoutText(
    runs: List<Run>,
    width: Float,
    lineHeight: Float,
    strut: Paint,
    lead: Float = 0f,
    leadPaint: Paint? = null,
    maxLines: Int = Int.MAX_VALUE,
): TextBlock {
    val words = splitWords(runs)
    // Greedy fill. Each line is a list of (space fragments before, word).
    val rows = ArrayList<MutableList<Pair<List<Frag>, Word>>>()
    var row = ArrayList<Pair<List<Frag>, Word>>()
    var x = lead
    val eps = 0.01f
    for (w in words) {
        val spaceW = w.spaces.sumOf { it.width.toDouble() }.toFloat()
        val isFirstOnLine = row.isEmpty()
        val needed = if (isFirstOnLine) w.width else spaceW + w.width
        if (x + needed <= width + eps) {
            row.add((if (isFirstOnLine) emptyList<Frag>() else w.spaces) to w)
            x += needed
            continue
        }
        if (!isFirstOnLine || x > 0f) {
            // Start a new line (a lead with nothing after it still makes a line).
            rows.add(row)
            row = ArrayList()
            x = 0f
        }
        if (w.width <= width + eps) {
            row.add(emptyList<Frag>() to w)
            x = w.width
        } else {
            // One word wider than the box: break it between letters.
            for (piece in breakWord(w, width)) {
                if (row.isNotEmpty()) { rows.add(row); row = ArrayList() }
                row.add(emptyList<Frag>() to piece)
                x = piece.width
            }
        }
    }
    if (row.isNotEmpty() || rows.isEmpty()) rows.add(row)

    val clamped = rows.size > maxLines
    val kept = if (clamped) rows.subList(0, maxLines) else rows
    val lines = ArrayList<Line>()
    var top = 0f
    kept.forEachIndexed { i, r ->
        var px = if (i == 0) lead else 0f
        val pieces = ArrayList<Piece>()
        for ((spaces, word) in r) {
            for (f in spaces + word.frags) {
                pieces.add(Piece(f.text, f.paint, px, f.width))
                px += f.width
            }
        }
        var lineWidth = px
        if (clamped && i == kept.lastIndex) {
            lineWidth = addEllipsis(pieces, width, strut)
        }
        // Rule 2: the strut and every piece share one baseline.
        var above = strut.halfLeadingAbove(lineHeight)
        var below = lineHeight - above
        val paints = pieces.map { it.paint } + listOfNotNull(if (i == 0 && lead > 0f) leadPaint else null)
        for (paint in paints) {
            val a = paint.halfLeadingAbove(lineHeight)
            above = maxOf(above, a)
            below = maxOf(below, lineHeight - a)
        }
        lines.add(Line(pieces, lineWidth, top, above + below, top + above))
        top += above + below
    }
    return TextBlock(lines, top, clamped)
}

/** Space above the baseline a line of [lineHeight] gives this font (rule 1). */
private fun Paint.halfLeadingAbove(lineHeight: Float): Float =
    (lineHeight - (ascentPx + descentPx)) / 2f + ascentPx

/** Trims the line until "…" fits after it. Returns the new line width. */
private fun addEllipsis(pieces: MutableList<Piece>, width: Float, strut: Paint): Float {
    val ellW = strut.advance(ELLIPSIS)
    fun end() = pieces.lastOrNull()?.let { it.x + it.width } ?: 0f
    fun trimTrailingSpaces() {
        while (pieces.isNotEmpty()) {
            val last = pieces.last()
            val t = last.text.trimEnd()
            if (t.isEmpty()) { pieces.removeAt(pieces.lastIndex); continue }
            if (t != last.text) pieces[pieces.lastIndex] = Piece(t, last.paint, last.x, last.paint.advance(t))
            break
        }
    }
    trimTrailingSpaces()
    while (pieces.isNotEmpty() && end() + ellW > width) {
        val last = pieces.last()
        val t = last.text.dropLast(1)
        if (t.isEmpty()) pieces.removeAt(pieces.lastIndex)
        else pieces[pieces.lastIndex] = Piece(t, last.paint, last.x, last.paint.advance(t))
        trimTrailingSpaces()
    }
    val x = end()
    pieces.add(Piece(ELLIPSIS, strut, x, ellW))
    return x + ellW
}

/** One line, no wrapping; cut with "…" when too wide (white-space: nowrap; text-overflow: ellipsis). */
fun ellipsizeLine(text: String, paint: Paint, width: Float): String {
    if (paint.advance(text) <= width) return text
    var t = text
    val ellW = paint.advance(ELLIPSIS)
    while (t.isNotEmpty() && paint.advance(t) + ellW > width) t = t.dropLast(1)
    return t + ELLIPSIS
}

private class Frag(val text: String, val paint: Paint) {
    val width = paint.advance(text)
}

private class Word(val spaces: List<Frag>, val frags: List<Frag>) {
    val width = frags.sumOf { it.width.toDouble() }.toFloat()
}

/** Splits runs into words, each with the spaces before it. Words may cross runs. */
private fun splitWords(runs: List<Run>): List<Word> {
    val words = ArrayList<Word>()
    var spaces = ArrayList<Frag>()
    var frags = ArrayList<Frag>()
    fun flushWord() {
        if (frags.isNotEmpty()) { words.add(Word(spaces, frags)); spaces = ArrayList(); frags = ArrayList() }
    }
    for (run in runs) {
        if (run.nowrap) {
            if (run.text.isNotEmpty()) frags.add(Frag(run.text, run.paint))
            continue
        }
        var i = 0
        val s = run.text
        while (i < s.length) {
            val isSpace = s[i] == ' '
            var j = i
            while (j < s.length && (s[j] == ' ') == isSpace) j++
            val part = s.substring(i, j)
            if (isSpace) { flushWord(); spaces.add(Frag(part, run.paint)) } else frags.add(Frag(part, run.paint))
            i = j
        }
    }
    flushWord()
    return words
}

/** overflow-wrap: break-word, for a word wider than the line. */
private fun breakWord(w: Word, width: Float): List<Word> {
    val out = ArrayList<Word>()
    var cur = ArrayList<Frag>()
    var curW = 0f
    for (f in w.frags) {
        var start = 0
        for (end in 1..f.text.length) {
            val piece = f.text.substring(start, end)
            val pw = f.paint.advance(piece)
            if (curW + pw > width && (cur.isNotEmpty() || end - start > 1)) {
                val before = f.text.substring(start, end - 1)
                if (before.isNotEmpty()) cur.add(Frag(before, f.paint))
                out.add(Word(emptyList(), cur))
                cur = ArrayList(); curW = 0f; start = end - 1
            }
        }
        val rest = f.text.substring(start)
        if (rest.isNotEmpty()) { cur.add(Frag(rest, f.paint)); curW += f.paint.advance(rest) }
    }
    if (cur.isNotEmpty()) out.add(Word(emptyList(), cur))
    return out
}
