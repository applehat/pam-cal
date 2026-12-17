package com.pamcal.settings

import android.content.Context
import android.graphics.Canvas
import android.graphics.RectF
import com.pamcal.ui.Draw
import com.pamcal.ui.Tokens
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/**
 * The set-the-date screen. Six parts, each with a big up button, the value,
 * and a big down button, then one Set button. The parts are the whole screen,
 * so nothing else can be tapped by mistake. Holding an arrow keeps stepping.
 */
class SetDateView(context: Context) : PaintedScreen(context) {

    var year = 2026
    var month = 12
    var day = 15
    /** 1 to 12. */
    var hour12 = 12
    var minute = 0
    var pm = false

    /** True when the screen opened because the clock looks wrong: the first line says why. */
    var clockLooksWrong = true
    /** Shown in clay under the buttons when the frame would not take the date. */
    var message: String? = null

    var onSet: () -> Unit = {}
    var onCancel: () -> Unit = {}

    fun load(now: LocalDateTime) {
        year = now.year; month = now.monthValue; day = now.dayOfMonth
        pm = now.hour >= 12
        hour12 = (now.hour % 12).let { if (it == 0) 12 else it }
        minute = now.minute
        invalidate()
    }

    fun chosen(): LocalDateTime {
        val h24 = (hour12 % 12) + if (pm) 12 else 0
        return LocalDateTime.of(year, month, day.coerceAtMost(YearMonth.of(year, month).lengthOfMonth()), h24, minute)
    }

    private fun clampDay() {
        day = day.coerceIn(1, YearMonth.of(year, month).lengthOfMonth())
    }

    private val T = Tokens.Text
    private val C = Tokens.Color

    private class Part(val label: String, val width: Float)

    override fun paintScreen(c: Canvas, w: Int, h: Int) {
        val pad = 64f
        val right = w - pad
        val top = if (tall) 64f else 40f
        text(c, Words.SET_TITLE, pad, top, T.CONNECT_TITLE, C.INK)
        val lines = wrap(if (clockLooksWrong) Words.WHY_WRONG else Words.WHY_PLAIN, T.CONNECT_LEAD, right - pad)
        var y = top + 76f + 20f
        for (l in lines) {
            text(c, l, pad, y, T.CONNECT_LEAD, if (clockLooksWrong) C.INK else C.INK_2)
            y += T.CONNECT_LEAD.line
        }

        val gap = 26f
        val btnH = 120f
        val valueH = 170f
        val labelH = 44f
        val blockH = labelH + btnH + valueH + btnH + 2 * 10f

        val monthName = Tokens.Words.MONTHS[month - 1]
        val values = listOf(
            Triple(Words.MONTH, monthName, { d: Int -> month = wrapTo(month + d, 12); clampDay() }),
            Triple(Words.DAY, day.toString(), { d: Int -> day = wrapTo(day + d, YearMonth.of(year, month).lengthOfMonth()) }),
            Triple(Words.YEAR, year.toString(), { d: Int -> year = (year + d).coerceIn(2020, 2099); clampDay() }),
            Triple(Words.HOUR, hour12.toString(), { d: Int -> hour12 = wrapTo(hour12 + d, 12) }),
            Triple(Words.MINUTE, minute.toString().padStart(2, '0'), { d: Int -> minute = (minute + d + 60) % 60 }),
        )
        // Tall fits a card 1016 px wide (the pop-over): 64 + three columns and two 28 px gaps + 64.
        val widths = if (tall) listOf(380f, 190f, 262f, 276f, 276f) else listOf(390f, 220f, 280f, 220f, 220f)
        val ampmW = if (tall) 280f else 250f

        if (tall) {
            val blockTop = y + 56f
            row(c, pad, blockTop, blockH, btnH, valueH, gap, values.take(3), widths.take(3))
            row(c, pad, blockTop + blockH + 56f, blockH, btnH, valueH, gap, values.drop(3), widths.drop(3), ampm = ampmW)
            y = blockTop + 2 * blockH + 56f
        } else {
            val blockTop = y + 34f
            row(c, pad, blockTop, blockH, btnH, valueH, gap, values, widths, ampm = ampmW)
            y = blockTop + blockH
        }

        // What she picked, in full, so a slip shows at once
        val chosen = chosen()
        val date = LocalDate.of(chosen.year, chosen.monthValue, chosen.dayOfMonth)
        val wd = Tokens.Words.WEEKDAYS[date.dayOfWeek.value % 7]
        val dayPart = "$wd, ${monthName} ${chosen.dayOfMonth}, ${chosen.year},"
        val timePart = "${hour12}:${minute.toString().padStart(2, '0')} ${if (pm) "PM" else "AM"}"
        val sentence = "$dayPart $timePart"
        val previewY = if (tall) y + 56f else y + 40f
        // Too wide for the card (a long month, tall): the time goes on a second line.
        if (width(sentence, T.PANEL_WEEKDAY) <= right - pad) textCentered(c, sentence, w / 2f, previewY, 56f, T.PANEL_WEEKDAY, C.INK)
        else {
            textCentered(c, dayPart, w / 2f, previewY, 56f, T.PANEL_WEEKDAY, C.INK)
            textCentered(c, timePart, w / 2f, previewY + 64f, 56f, T.PANEL_WEEKDAY, C.INK)
        }

        // Buttons along the bottom
        val bh = Tokens.Size.MAIN_BUTTON_HEIGHT.toFloat()
        val by = h - (if (tall) 64f else 40f) - bh
        message?.let { textCentered(c, it, w / 2f, by - 66f, 44f, T.CONNECT_STEP_TEXT, C.CLAY) }
        val setW = 300f
        pill(c, RectF(right - setW, by, right, by + bh), Words.SET, Style.GOLD, T.MAIN_BUTTON, action = { onSet() })
        val cw = 220f
        pill(c, RectF(pad, by, pad + cw, by + bh), Tokens.Words.CANCEL, Style.QUIET, T.BUTTON, action = { onCancel() })
    }

    private fun wrapTo(v: Int, max: Int): Int = when {
        v < 1 -> max
        v > max -> 1
        else -> v
    }

    private fun row(
        c: Canvas, left: Float, top: Float, blockH: Float, btnH: Float, valueH: Float, gap: Float,
        parts: List<Triple<String, String, (Int) -> Unit>>, widths: List<Float>, ampm: Float? = null,
    ) {
        var x = left
        val labelH = 44f
        parts.forEachIndexed { i, (label, value, step) ->
            val cw = widths[i]
            part(c, x, top, cw, labelH, btnH, valueH, label, value, step)
            x += cw + gap
        }
        if (ampm != null) {
            text(c, Words.AM_PM, x + 6f, top, T.OPTION_LABEL_TALL, C.INK)
            val t0 = top + labelH + 10f
            val total = 2 * btnH + valueH + 20f
            val half = (total - 10f) / 2f
            pill(c, RectF(x, t0, x + ampm, t0 + half), "AM", if (!pm) Style.CHOSEN else Style.QUIET, T.MAIN_BUTTON, corner = 28f, action = { pm = false; invalidate() })
            pill(c, RectF(x, t0 + half + 10f, x + ampm, t0 + total), "PM", if (pm) Style.CHOSEN else Style.QUIET, T.MAIN_BUTTON, corner = 28f, action = { pm = true; invalidate() })
        }
    }

    private fun part(c: Canvas, x: Float, top: Float, cw: Float, labelH: Float, btnH: Float, valueH: Float, label: String, value: String, step: (Int) -> Unit) {
        text(c, label, x + 6f, top, T.OPTION_LABEL_TALL, C.INK)
        val up = RectF(x, top + labelH + 10f, x + cw, top + labelH + 10f + btnH)
        val box = RectF(x, up.bottom + 10f, x + cw, up.bottom + 10f + valueH)
        val down = RectF(x, box.bottom + 10f, x + cw, box.bottom + 10f + btnH)
        stepButton(c, up, true) { step(1); invalidate() }
        Draw.outlinedRound(c, box, Tokens.Size.FIELD_CORNER.toFloat(), C.FIELD, C.RULE, Tokens.Size.FIELD_OUTLINE.toFloat())
        textCentered(c, value, box.centerX(), box.top, box.height(), T.CONNECT_TITLE, C.INK, 68f)
        stepButton(c, down, false) { step(-1); invalidate() }
    }

    private fun stepButton(c: Canvas, r: RectF, up: Boolean, action: () -> Unit) {
        Draw.outlinedRound(c, r, 28f, C.CELL, C.RULE, Tokens.Size.BUTTON_OUTLINE.toFloat())
        chevron(c, r, up, C.GREEN_2)
        if (isDown(r)) c.drawRoundRect(r, 28f, 28f, android.graphics.Paint().apply { color = 0x1F000000 })
        tap(r, repeat = true, action = action)
    }
}
