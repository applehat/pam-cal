package com.pamcal.welcome

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import com.pamcal.core.Format
import com.pamcal.settings.PaintedScreen
import com.pamcal.ui.Draw
import com.pamcal.ui.Ornaments
import com.pamcal.ui.ScreenLook
import com.pamcal.ui.Tokens
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * The welcome after each boot (docs/design.md "Screens"). Like the home screen it is two parts: the
 * panel, in the look of the day the frame believes it is, with Pam, the wordmark and the greeting;
 * and the paper, with the question, the date and time written out, and two big buttons. Wide puts
 * the panel on the left, tall puts it on top. Real pixels; text never shrinks.
 *
 * When the clock plainly looks wrong ([lostTrack]) there is no "Yes" and no time: it says the calendar lost track
 * of the time, and fixing it is the main button.
 */
class WelcomeView(context: Context) : PaintedScreen(context) {

    var look: ScreenLook = ScreenLook.PLAIN
    var today: LocalDate = LocalDate.of(2026, 12, 16)
    /** Minutes after midnight, as the frame's clock reads. */
    var minutes: Int = 0
    var lostTrack: Boolean = false
    /** When the clock was last trusted, for the lost-track words; null if never. */
    var lastKnown: LocalDateTime? = null

    var onYes: () -> Unit = {}
    var onFix: () -> Unit = {}

    override val paperColor: Int? get() = Tokens.Color.PAPER

    private val T = Tokens.Text
    private val C = Tokens.Color
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    /** The date in full: "Wednesday, December 16, 2026". */
    fun dateLine(): String =
        "${Tokens.Words.WEEKDAYS[today.dayOfWeek.value % 7]}, ${Tokens.Words.MONTHS[today.monthValue - 1]} ${today.dayOfMonth}, ${today.year}"

    fun timeLine(): String = Format.longTime(minutes)

    /** "Wednesday, December 16 at 5:41 PM", or null when nothing was ever saved. */
    fun lastKnownLine(): String? = lastKnown?.let { t ->
        // "at 5:41 PM" is kept on one line (no-break spaces), so "at" never ends a line by itself.
        val time = "at ${Format.longTime(t.hour * 60 + t.minute)}".replace(" ", "\u00A0")
        "${Tokens.Words.WEEKDAYS[t.dayOfWeek.value % 7]}, ${Tokens.Words.MONTHS[t.monthValue - 1]} ${t.dayOfMonth} $time"
    }

    override fun paintScreen(c: Canvas, w: Int, h: Int) {
        val panel = if (tall) RectF(0f, 0f, w.toFloat(), PANEL_TALL) else RectF(0f, 0f, PANEL_WIDE, h.toFloat())
        val paper = if (tall) RectF(0f, PANEL_TALL, w.toFloat(), h.toFloat()) else RectF(PANEL_WIDE, 0f, w.toFloat(), h.toFloat())
        drawPanel(c, panel)
        drawPaper(c, paper)
    }

    // ---------------------------------------------------------------- panel

    private fun drawPanel(c: Canvas, r: RectF) {
        val theme = look.theme
        val pal = theme.palette
        c.save()
        c.clipRect(r)
        val g = theme.gradient
        if (g == null) {
            fill.color = pal.panel
            c.drawRect(r, fill)
        } else {
            val a = Math.toRadians(g.angle.toDouble())
            val dx = Math.sin(a).toFloat()
            val dy = -Math.cos(a).toFloat()
            val len = Math.abs(r.width() * dx) + Math.abs(r.height() * dy)
            fill.shader = LinearGradient(
                r.centerX() - dx * len / 2, r.centerY() - dy * len / 2, r.centerX() + dx * len / 2, r.centerY() + dy * len / 2,
                g.colors, g.stops, Shader.TileMode.CLAMP,
            )
            c.drawRect(r, fill)
            fill.shader = null
        }
        for (d in theme.dots) {
            fill.color = d.color
            val ox = ((d.offsetX + d.tileW / 2) % d.tileW + d.tileW) % d.tileW
            val oy = ((d.offsetY + d.tileH / 2) % d.tileH + d.tileH) % d.tileH
            var y = r.top + oy - d.tileH
            while (y < r.bottom + d.tileH) {
                var x = r.left + ox - d.tileW
                while (x < r.right + d.tileW) { c.drawCircle(x, y, d.radius, fill); x += d.tileW }
                y += d.tileH
            }
        }

        // Pam and the wordmark, then the greeting, the block centered in the panel.
        val logoSize = if (tall) 300 else 340
        val markH = if (tall) 120 else 130
        val logo = Draw.logo(context, logoSize)
        val mark = Draw.wordmark(context, markH)
        val headline = T.CONNECT_TITLE
        val sub = T.CONNECT_LEAD
        val maxW = r.width() - 2 * 64f
        val headLines = wrap(Words.WELCOME, headline, maxW)
        val blockH = logoSize + 24f + markH + 44f + headLines.size * headline.line + 20f + sub.line
        var y = r.top + (r.height() - blockH) / 2f
        c.drawBitmap(logo, r.centerX() - logoSize / 2f, y, null)
        y += logoSize + 24f
        c.drawBitmap(mark, r.centerX() - mark.width / 2f, y, null)
        y += markH + 44f
        for (l in headLines) {
            text(c, l, r.centerX() - width(l, headline) / 2f, y, headline, C.CREAM)
            y += headline.line
        }
        y += 20f
        text(c, Words.WIFI_FREE, r.centerX() - width(Words.WIFI_FREE, sub) / 2f, y, sub, pal.sage)
        c.restore()
    }

    // ---------------------------------------------------------------- paper

    private fun drawPaper(c: Canvas, r: RectF) {
        val pad = 72f
        val left = r.left + pad
        val right = r.right - pad
        val maxW = right - left

        // The season's ornament, as it sits in the month header, at the top right of the paper.
        look.theme.ornament?.let { o ->
            val pieces = Ornaments.fit(o, left, right) ?: return@let
            c.save()
            c.translate(right - Ornaments.WIDTH, r.top + 36f)
            c.clipRect(0f, 0f, Ornaments.WIDTH, Ornaments.HEIGHT)
            pieces.forEach { it.draw(c) }
            c.restore()
        }

        val ask = if (lostTrack) T.SHEET_TITLE else T.CONNECT_TITLE
        val askLines = wrap(if (lostTrack) Words.LOST_TRACK else Words.STILL_RIGHT, ask, maxW)
        val dateType = T.SHEET_FIELD
        val time = T.BIG_DATE
        val timeSize = 120f
        val timeLine = time.line * timeSize / time.size
        // Lost track: no date or time is shown as if it were now (the clock is known to be wrong),
        // only when the calendar last knew the time, and the one button that fixes it.
        val note = if (lostTrack) lastKnownLine()?.let { Words.lastRight(it) } ?: Words.LOST_TRACK_NOTE else null
        val noteType = T.SHEET_FIELD
        val noteLines = note?.let { wrap(it, noteType, maxW) } ?: emptyList()
        val buttonH = Tokens.Size.MAIN_BUTTON_HEIGHT.toFloat()

        val blockH = askLines.size * ask.line + 40f +
            (if (lostTrack) noteLines.size * noteType.line else dateType.line + 16f + timeLine) + 56f + buttonH
        var y = r.top + maxOf(170f, (r.height() - blockH) / 2f)

        val askColor = if (lostTrack) look.theme.palette.clay else C.INK
        for (l in askLines) { text(c, l, left, y, ask, askColor); y += ask.line }
        y += 40f
        if (lostTrack) {
            for (l in noteLines) { text(c, l, left, y, noteType, C.INK_2); y += noteType.line }
        } else {
            text(c, dateLine(), left, y, dateType, C.INK)
            y += dateType.line + 16f
            text(c, timeLine(), left, y, time, C.INK, timeSize)
            y += timeLine
        }
        y += 56f

        val type = T.MAIN_BUTTON
        val padX = 48f
        val fixW = width(Words.FIX, type) + 2 * padX
        if (lostTrack) {
            pill(c, RectF(left, y, left + fixW, y + buttonH), Words.FIX, Style.GOLD, type, action = { onFix() })
        } else {
            val yesW = width(Words.YES, type) + 2 * padX
            pill(c, RectF(left, y, left + yesW, y + buttonH), Words.YES, Style.GOLD, type, action = { onYes() })
            val fx = left + yesW + 28f
            pill(c, RectF(fx, y, fx + fixW, y + buttonH), Words.FIX, Style.QUIET, type, action = { onFix() })
        }
    }

    companion object {
        /** Wide: the panel's width. Tall: its height. */
        const val PANEL_WIDE = 760f
        const val PANEL_TALL = 860f
    }
}
