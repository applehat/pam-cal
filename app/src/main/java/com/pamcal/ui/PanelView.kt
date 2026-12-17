package com.pamcal.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import com.pamcal.core.ComingUp
import com.pamcal.core.DayItems
import com.pamcal.core.Format
import com.pamcal.core.UpcomingDay
import java.time.LocalDate

/**
 * The green panel. At rest: logo and wordmark, Today, the big date, today's
 * plans, Coming up, and the "Use my phone" and Settings buttons. Wide it is
 * one column; tall it is Today beside Coming up with the buttons and logo
 * along the bottom. With a day open ([day] set): the "Today" pill, that
 * day's big date, a card per plan, and "Write a plan". Sizes from Tokens
 * (docs/design.md "Layout").
 */
class PanelView(context: Context) : View(context) {

    /** What a tap on the panel asks for. */
    interface Listener {
        fun onPhone()
        fun onSettings()
        /** The "Today" pill: back to rest. */
        fun onToday()
        fun onWrite()
        fun onPlan(planId: Long)
    }

    /** One plan on the open day: its words and the sage line under them ("3:00 PM · Every week"). */
    data class Card(val planId: Long, val text: String, val caption: String?)

    var listener: Listener? = null

    var today: LocalDate? = null
        set(value) { field = value; invalidate() }
    var todayItems: DayItems? = null
        set(value) { field = value; invalidate() }
    var comingUp: List<UpcomingDay> = emptyList()
        set(value) { field = value; invalidate() }

    /** The open day, or null at rest. */
    var day: LocalDate? = null
        set(value) { if (field != value) cardScroll = 0f; field = value; invalidate() }
    var dayHoliday: String? = null
        set(value) { field = value; invalidate() }
    var cards: List<Card> = emptyList()
        set(value) { field = value; invalidate() }

    var tall: Boolean = false
        set(value) { if (field != value) { field = value; invalidate() } }

    /** Where the panel can be tapped, as last drawn. */
    val targets = Targets()
    private val tapper = Tapper(targets)
    private var pills = Pills(context)

    // Cards that do not fit scroll with a finger. Not in the mock, where they are cut off.
    private var cardScroll = 0f
    private var cardArea = RectF()
    private var cardContentH = 0f
    private var dragY = Float.NaN
    private var dragging = false

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragging = false
                dragY = if (day != null && cardArea.contains(event.x, event.y) && cardContentH > cardArea.height()) event.y else Float.NaN
            }
            MotionEvent.ACTION_MOVE -> if (!dragY.isNaN()) {
                if (!dragging && kotlin.math.abs(event.y - dragY) > Tapper.SLOP) {
                    dragging = true
                    dragY = event.y
                }
                if (dragging) {
                    val max = cardContentH - cardArea.height()
                    cardScroll = (cardScroll - (event.y - dragY)).coerceIn(0f, max)
                    dragY = event.y
                    invalidate()
                }
            }
        }
        return tapper.onTouch(event)
    }

    private val T = Tokens.Text
    private val S = Tokens.Size
    private val C = Tokens.Color
    private val label = textPaint(context, T.PANEL_LABEL, C.GOLD)
    private val bigDate = textPaint(context, T.BIG_DATE, C.GOLD)
    private val weekday = textPaint(context, T.PANEL_WEEKDAY, C.CREAM)
    private val monthYear = textPaint(context, T.PANEL_MONTH_YEAR, C.SAGE)
    private val todayPlan = textPaint(context, T.TODAY_PLAN, C.CREAM)
    private val todayTime = textPaint(context, T.TODAY_PLAN_TIME, C.GOLD)
    private val empty = textPaint(context, T.EMPTY_LINE, C.SAGE)
    private val holiday = textPaint(context, T.PANEL_HOLIDAY, C.GOLD)
    private val upWeekday = textPaint(context, T.COMING_UP_WEEKDAY, C.GOLD)
    private val upDate = textPaint(context, T.COMING_UP_DATE, C.CREAM)
    private val upText = textPaint(context, T.COMING_UP_TEXT, C.CREAM)
    /** Mock: a time in Coming up is gold, 0.8 of the text size. */
    private val upTime = textPaint(context, T.TIME_IN_BOX, C.GOLD, T.COMING_UP_TEXT.size * 0.8f)
    private val upDot = textPaint(context, T.COMING_UP_DOT, C.GOLD)
    private val button = textPaint(context, T.BUTTON, C.CREAM)
    private val cardText = textPaint(context, T.DAY_ROW, C.CREAM)
    private val cardCaption = textPaint(context, T.DAY_ROW_CAPTION, C.SAGE)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    // Looks: the birthday's smaller big date, the "Today is" title, the countdown card.
    /** Mock ".th-bday .datebig .n { font-size: 150px }", line 0.86. */
    private val bigDateParty = textPaint(context, Tokens.Type(T.BIG_DATE.font, PARTY_BIG_DATE, PARTY_BIG_DATE * 0.86f, T.BIG_DATE.tracking), C.GOLD)
    /** Mock ".btitle": Fraunces 700 60 / 60, gold, 8 px above and 4 below. The nearest cut face is the 54 px one. */
    private val titleType = Tokens.Type(Tokens.Font.SHEET_TITLE, 60f, 60f)
    private val title = textPaint(context, titleType, C.GOLD)
    /** Mock ".countdown b": Fraunces 700 84 / 84, ink. The nearest cut face is the 76 px one. */
    private val countNumberType = Tokens.Type(Tokens.Font.CONNECT_TITLE, 84f, 84f)
    private val countNumber = textPaint(context, countNumberType, C.INK)
    /** Mock ".countdown span": Figtree 700 28 / 32, ink. */
    private val countTextType = Tokens.Type(Tokens.Font.TEXT_700, 28f, 32f)
    private val countText = textPaint(context, countTextType, C.INK)

    /** Today's look. Set by [HomeLayout]. */
    var look: ScreenLook = ScreenLook.PLAIN
        set(value) {
            if (field === value) return
            field = value
            recolor(value.theme.palette)
            dotShader = null
            invalidate()
        }

    private var palette = Palette()

    private fun recolor(p: Palette) {
        if (p == palette) return
        palette = p
        for (paint in listOf(label, bigDate, bigDateParty, title, todayTime, holiday, upWeekday, upTime, upDot)) paint.color = p.gold
        for (paint in listOf(monthYear, empty, cardCaption)) paint.color = p.sage
        pills = Pills(context, p)
    }

    /** Where the logo was last drawn, in this view's pixels: the birthday's hat sits on it. */
    var logoRect: RectF? = null
        private set

    /** Where words and buttons were drawn, as last drawn. The birthday's confetti keeps off them. */
    val inked = ArrayList<RectF>()

    /** Called after each draw. */
    var onDrawn: (() -> Unit)? = null

    private fun ink(block: TextBlock, x: Float, y: Float) {
        for (l in block.lines) if (l.width > 0f) inked.add(RectF(x, y + l.top, x + l.width, y + l.top + l.height))
    }

    // ------------------------------------------------------- the background

    private var dotShader: android.graphics.Shader? = null

    /** The panel's color, or the birthday's gradient, and the dots of snow or of New Year's sparkle. */
    private fun drawBackground(canvas: Canvas) {
        val theme = look.theme
        val g = theme.gradient
        if (g == null) canvas.drawColor(palette.panel) else {
            // CSS linear-gradient(angle): the line runs through the middle, |w·sin| + |h·cos| long.
            val a = Math.toRadians(g.angle.toDouble())
            val dx = Math.sin(a).toFloat()
            val dy = -Math.cos(a).toFloat()
            val len = Math.abs(width * dx) + Math.abs(height * dy)
            val cx = width / 2f
            val cy = height / 2f
            fill.shader = android.graphics.LinearGradient(
                cx - dx * len / 2, cy - dy * len / 2, cx + dx * len / 2, cy + dy * len / 2,
                g.colors, g.stops, android.graphics.Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fill)
            fill.shader = null
        }
        for (d in theme.dots) {
            fill.color = d.color
            // Each tile of the CSS background has its dot in the middle; tiles repeat every way.
            val ox = ((d.offsetX + d.tileW / 2) % d.tileW + d.tileW) % d.tileW
            val oy = ((d.offsetY + d.tileH / 2) % d.tileH + d.tileH) % d.tileH
            var y = oy - d.tileH
            while (y < height + d.tileH) {
                var x = ox - d.tileW
                while (x < width + d.tileW) { canvas.drawCircle(x, y, d.radius, fill); x += d.tileW }
                y += d.tileH
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        drawContent(canvas)
        onDrawn?.invoke()
    }

    private fun drawContent(canvas: Canvas) {
        drawBackground(canvas)
        inked.clear()
        logoRect = null
        targets.clear()
        val open = day
        if (open != null) {
            if (tall) drawTallDay(canvas, open) else drawWideDay(canvas, open)
            return
        }
        val day = today ?: return
        if (tall) drawTall(canvas, day) else drawWide(canvas, day)
    }

    // ------------------------------------------------------------- a day open

    /** Wide: "Today" pill, gap 32, big date, gap 32, the cards, gap 24, "Write a plan" at the foot. */
    private fun drawWideDay(canvas: Canvas, open: LocalDate) {
        val pad = S.WIDE_PANEL_PADDING
        val left = pad.left.toFloat()
        val right = (width - pad.right).toFloat()
        var y = pad.top.toFloat()
        y = todayPill(canvas, left, y) + S.GAP_L
        y = drawBigDate(canvas, open, left, y, right) + S.GAP_L
        val footTop = height - pad.bottom - S.MAIN_BUTTON_HEIGHT.toFloat()
        drawCards(canvas, left, y, right - left, footTop - S.GAP_M)
        writeButton(canvas, left, footTop, right)
    }

    /** Tall: the "Today" pill and big date on the left, the cards on the right, "Write a plan" across the foot. */
    private fun drawTallDay(canvas: Canvas, open: LocalDate) {
        val pad = S.TALL_PANEL_PADDING
        val left = pad.left.toFloat()
        val right = (width - pad.right).toFloat()
        val top = pad.top.toFloat()
        val footTop = height - pad.bottom - S.MAIN_BUTTON_HEIGHT.toFloat()
        val colsBottom = footTop - S.GAP_M
        val y = todayPill(canvas, left, top) + S.GAP_L
        drawBigDate(canvas, open, left, y, left + S.TALL_PANEL_LEFT_COLUMN)
        val lineX = left + S.TALL_PANEL_LEFT_COLUMN + S.TALL_PANEL_COLUMN_GAP
        fill.color = palette.panelLine
        canvas.drawRect(lineX, top, lineX + S.PANEL_LINE, colsBottom, fill)
        val rl = lineX + S.PANEL_LINE + S.TALL_PANEL_COLUMN_GAP
        drawCards(canvas, rl, top, right - rl, colsBottom)
        writeButton(canvas, left, footTop, right)
    }

    /** Ghost pill "‹ Today". Returns the y under it. */
    private fun todayPill(canvas: Canvas, x: Float, y: Float): Float {
        val r = pills.ghost.draw(canvas, Tokens.Words.TODAY, x, y, left = Draw.Icon.PREV)
        targets.add("today", r) { listener?.onToday() }
        inked.add(RectF(r))
        return r.bottom
    }

    /** Gold "+ Write a plan", 96 tall, the panel's full width. */
    private fun writeButton(canvas: Canvas, left: Float, top: Float, right: Float) {
        val r = pills.gold.draw(canvas, Tokens.Words.WRITE_A_PLAN, left, top, right - left, left = Draw.Icon.PLUS)
        targets.add("write", r) { listener?.onWrite() }
        inked.add(RectF(r))
    }

    /**
     * The day's holiday in gold, then a card per plan: the words at 38/46, the caption in sage
     * under them, a pencil at the right. Cards that do not fit are cut off at [bottom] and scroll.
     */
    private fun drawCards(canvas: Canvas, x: Float, top: Float, w: Float, bottom: Float) {
        cardArea = RectF(x, top, x + w, bottom)
        canvas.save()
        canvas.clipRect(cardArea)
        var y = top - cardScroll
        dayHoliday?.let { h ->
            val b = layoutText(listOf(Run(h, holiday)), w, T.PANEL_HOLIDAY.line, holiday)
            b.draw(canvas, x, y)
            y += b.height + S.PANEL_HOLIDAY_BOTTOM
        }
        if (cards.isEmpty()) {
            val b = layoutText(listOf(Run(Tokens.Words.NOTHING_ON_DAY, empty)), w, T.EMPTY_LINE.line, empty)
            b.draw(canvas, x, y)
            y += b.height
        }
        val pad = S.ROW_CARD_PADDING
        val icon = S.ROW_CARD_ICON_COLUMN.toFloat()
        val textW = w - pad.left - pad.right - S.ROW_CARD_GAP - icon
        cards.forEachIndexed { i, card ->
            if (i > 0) y += S.ROW_CARD_GAP
            val words = layoutText(listOf(Run(card.text, cardText)), textW, T.DAY_ROW.line, cardText)
            val cap = card.caption?.let { layoutText(listOf(Run(it, cardCaption)), textW, T.DAY_ROW_CAPTION.line, cardCaption) }
            val inner = words.height + (cap?.let { S.ROW_CARD_CAPTION_TOP + it.height } ?: 0f)
            val h = pad.top + inner + pad.bottom
            val r = RectF(x, y, x + w, y + h)
            fill.color = C.ROW_CARD
            canvas.drawRoundRect(r, S.ROW_CARD_CORNER.toFloat(), S.ROW_CARD_CORNER.toFloat(), fill)
            words.draw(canvas, x + pad.left, y + pad.top)
            cap?.draw(canvas, x + pad.left, y + pad.top + words.height + S.ROW_CARD_CAPTION_TOP)
            inked.add(RectF(r))
            // The birthday's built-in lines cannot be opened: no pencil, nothing to tap.
            if (!Birthday.isBuiltIn(card.planId)) {
                // The pencil sits at the start of its 44 px column, centered on the card's height.
                val ix = x + w - pad.right - icon
                Draw.icon(canvas, Draw.Icon.PENCIL, ix, y + (h - S.ROW_CARD_ICON) / 2f, S.ROW_CARD_ICON.toFloat(), palette.sage)
                val visible = RectF(r)
                if (visible.intersect(cardArea)) targets.add("plan:${card.planId}", visible) { listener?.onPlan(card.planId) }
            }
            y += h
        }
        cardContentH = y + cardScroll - top
        canvas.restore()
    }

    // ------------------------------------------------------------------ wide

    private fun drawWide(canvas: Canvas, day: LocalDate) {
        val pad = S.WIDE_PANEL_PADDING
        val left = pad.left.toFloat()
        val right = (width - pad.right).toFloat()
        val w = right - left
        var y = pad.top.toFloat()

        // Logo and wordmark side by side, centered on each other.
        val logo = Draw.logo(context, S.WIDE_LOGO)
        canvas.drawBitmap(logo, left, y, null)
        logoRect = RectF(left, y, left + S.WIDE_LOGO, y + S.WIDE_LOGO)
        val mark = Draw.wordmark(context, S.WIDE_WORDMARK_HEIGHT)
        val markX = left + S.WIDE_LOGO + S.BRAND_GAP
        val markY = y + (S.WIDE_LOGO - S.WIDE_WORDMARK_HEIGHT) / 2f
        canvas.drawBitmap(mark, markX, markY, null)
        inked.add(RectF(left, y, markX + mark.width, y + S.WIDE_LOGO))
        y += S.WIDE_LOGO + S.GAP_M

        y = drawToday(canvas, left, y, w) + S.GAP_S
        y = drawBigDate(canvas, day, left, y, right) + S.GAP_M
        y = drawTodayLines(canvas, left, y, w, Float.MAX_VALUE) + S.GAP_L

        fill.color = palette.panelLine
        val lineY = Math.round(y).toFloat()
        canvas.drawRect(left, lineY, right, lineY + S.PANEL_LINE, fill)
        y += S.PANEL_LINE + S.GAP_M

        look.countdown?.let { y = drawCountdown(canvas, it, left, y, w) + S.GAP_M }
        y = drawLabel(canvas, Tokens.Words.COMING_UP_LABEL, left, y)
        val footTop = height - pad.bottom - S.PILL_HEIGHT.toFloat()
        drawComingUp(canvas, left, y, w, footTop - S.GAP_M)

        // Footer: "Use my phone" takes the width the round Settings button leaves.
        val roundX = right - S.TAP_MIN
        ghostPill(canvas, left, footTop, roundX - S.FOOTER_GAP, S.FOOTER_PILL_PADDING.toFloat(), centered = true)
        ghostRound(canvas, roundX, footTop)
    }

    // ------------------------------------------------------------------ tall

    private fun drawTall(canvas: Canvas, day: LocalDate) {
        val pad = S.TALL_PANEL_PADDING
        val left = pad.left.toFloat()
        val right = (width - pad.right).toFloat()
        val top = pad.top.toFloat()
        // The footer row is as tall as its tallest item, the 108 px logo; the rest are centered in it.
        val footH = maxOf(S.PILL_HEIGHT, S.TALL_LOGO, S.TALL_WORDMARK_HEIGHT).toFloat()
        val footRowTop = height - pad.bottom - footH
        val footTop = footRowTop + (footH - S.PILL_HEIGHT) / 2f
        val colsBottom = footRowTop - S.GAP_M

        // Left column: Today.
        val leftW = S.TALL_PANEL_LEFT_COLUMN.toFloat()
        var y = drawToday(canvas, left, top, leftW) + S.GAP_S
        y = drawBigDate(canvas, day, left, y, left + leftW) + S.GAP_M
        canvas.save()
        canvas.clipRect(left, y, left + leftW, colsBottom)
        drawTodayLines(canvas, left, y, leftW, colsBottom)
        canvas.restore()

        // The line between the columns, then Coming up.
        val lineX = left + leftW + S.TALL_PANEL_COLUMN_GAP
        fill.color = palette.panelLine
        canvas.drawRect(lineX, top, lineX + S.PANEL_LINE, colsBottom, fill)
        val rl = lineX + S.PANEL_LINE + S.TALL_PANEL_COLUMN_GAP
        // The countdown heads the Coming up column, as it heads Coming up on the wide hang.
        val countBottom = look.countdown?.let { drawCountdown(canvas, it, rl, top, right - rl) + S.GAP_M } ?: top
        val upTop = drawLabel(canvas, Tokens.Words.COMING_UP_LABEL, rl, countBottom)
        drawComingUp(canvas, rl, upTop, right - rl, colsBottom)

        // Footer: phone pill, Settings, and the logo pushed right.
        val pillRight = ghostPill(canvas, left, footTop, null, S.PILL_PADDING.toFloat(), centered = false)
        ghostRound(canvas, pillRight + S.FOOTER_GAP, footTop)
        val mark = Draw.wordmark(context, S.TALL_WORDMARK_HEIGHT)
        val markX = right - mark.width
        val footMid = footTop + S.PILL_HEIGHT / 2f
        canvas.drawBitmap(mark, markX, footMid - S.TALL_WORDMARK_HEIGHT / 2f, null)
        val logo = Draw.logo(context, S.TALL_LOGO)
        val logoX = markX - S.BRAND_GAP - S.TALL_LOGO
        canvas.drawBitmap(logo, logoX, footMid - S.TALL_LOGO / 2f, null)
        logoRect = RectF(logoX, footMid - S.TALL_LOGO / 2f, logoX + S.TALL_LOGO, footMid + S.TALL_LOGO / 2f)
        inked.add(RectF(logoX, footMid - S.TALL_LOGO / 2f, right, footMid + S.TALL_LOGO / 2f))
    }

    /**
     * "Today", or on a day with a title (the birthday, Mother's and Father's Day) "Today is" over
     * the title: Fraunces 60 in gold, 8 px above and 4 below (mock ".btitle"). Returns the y under it.
     */
    private fun drawToday(canvas: Canvas, x: Float, y: Float, w: Float): Float {
        val name = look.theme.title ?: return drawLabel(canvas, Tokens.Words.TODAY_LABEL, x, y)
        var ty = drawLabel(canvas, Birthday.TODAY_IS, x, y) + TITLE_TOP
        val b = layoutText(listOf(Run(name, title)), w, titleType.line, title)
        b.draw(canvas, x, ty)
        ink(b, x, ty)
        ty += b.height + TITLE_BOTTOM
        return ty
    }

    /**
     * The birthday countdown, mock ".countdown": a gold card, the number in Fraunces 84 and
     * "days until" over "Cameron’s birthday" beside it. Returns the y under it.
     */
    private fun drawCountdown(canvas: Canvas, days: Int, x: Float, y: Float, w: Float): Float {
        val n = days.toString()
        val lines = Birthday.countdownLines(days)
        val inner = maxOf(countNumberType.line, countTextType.line * lines.size)
        val h = COUNTDOWN_PAD_Y * 2 + inner
        val r = RectF(x, y, x + w, y + h)
        fill.color = palette.gold
        canvas.drawRoundRect(r, COUNTDOWN_CORNER, COUNTDOWN_CORNER, fill)
        val nx = x + COUNTDOWN_PAD_X
        val top = y + COUNTDOWN_PAD_Y
        canvas.drawTextCss(n, nx, countNumber.baselineIn(top + (inner - countNumberType.line) / 2f, countNumberType.line), countNumber)
        val tx = nx + countNumber.advance(n) + COUNTDOWN_GAP
        var ty = top + (inner - countTextType.line * lines.size) / 2f
        for (l in lines) {
            canvas.drawTextCss(l, tx, countText.baselineIn(ty, countTextType.line), countText)
            ty += countTextType.line
        }
        inked.add(r)
        return y + h
    }

    // ---------------------------------------------------------------- pieces

    /** A gold capitals label. Returns the y under it. */
    private fun drawLabel(canvas: Canvas, text: String, x: Float, y: Float): Float {
        val line = T.PANEL_LABEL.line
        val t = text.uppercase()
        canvas.drawTextCss(t, x, label.baselineIn(y, line), label)
        inked.add(RectF(x, y, x + label.advance(t), y + line))
        return y + line
    }

    /**
     * "15" with "Tuesday" and "December 2026" beside it, centered on it, kept inside [right].
     * Not the mock, which lets long ones run past the panel's margin ("20 Friday November 2026",
     * "28 Wednesday"): when "November 2026" does not fit beside the number it breaks onto two
     * lines, "November" over "2026", which still fits the number's height; when the weekday or
     * the month alone does not fit, the weekday and the date line go under the number instead.
     * No text gets smaller. Returns the y under it.
     */
    private fun drawBigDate(canvas: Canvas, day: LocalDate, x: Float, y: Float, right: Float): Float {
        val party = look.theme.party
        val big = if (party) bigDateParty else bigDate
        val n = day.dayOfMonth.toString()
        val nLine = if (party) PARTY_BIG_DATE * 0.86f else T.BIG_DATE.line
        canvas.drawTextCss(n, x, big.baselineIn(y, nLine), big)
        inked.add(RectF(x, y, x + big.advance(n), y + nLine))
        val rx = x + big.advance(n) + S.BIG_DATE_GAP
        val wd = Tokens.Words.WEEKDAYS[day.dayOfWeek.value % 7]
        val month = Tokens.Words.MONTHS[day.monthValue - 1]
        val my = "$month ${day.year}"
        val wdLine = T.PANEL_WEEKDAY.line
        val myLine = T.PANEL_MONTH_YEAR.line
        val fits = { p: Paint, s: String, from: Float -> from + p.advance(s) <= right + 0.5f }
        if (fits(weekday, wd, rx) && fits(monthYear, month, rx)) {
            val dateLines = if (fits(monthYear, my, rx)) listOf(my) else listOf(month, day.year.toString())
            val rightH = wdLine + S.PANEL_MONTH_YEAR_TOP + myLine * dateLines.size
            val h = maxOf(nLine, rightH)
            var ry = y + (h - rightH) / 2f
            canvas.drawTextCss(wd, rx, weekday.baselineIn(ry, wdLine), weekday)
            ry += wdLine + S.PANEL_MONTH_YEAR_TOP
            for (l in dateLines) {
                canvas.drawTextCss(l, rx, monthYear.baselineIn(ry, myLine), monthYear)
                ry += myLine
            }
            inked.add(RectF(rx, y + (h - rightH) / 2f, right, ry))
            return y + h
        }
        // Under the number: the weekday, then the date line.
        var ry = y + nLine
        canvas.drawTextCss(wd, x, weekday.baselineIn(ry, wdLine), weekday)
        ry += wdLine + S.PANEL_MONTH_YEAR_TOP
        canvas.drawTextCss(my, x, monthYear.baselineIn(ry, myLine), monthYear)
        ry += myLine
        inked.add(RectF(x, y + nLine, right, ry))
        return ry
    }

    /**
     * Today's holiday, then each plan on its own line with its time above it
     * in gold, a dotted line between them. Multi-day plans come first, as
     * plain lines. Returns the y under the last line.
     */
    private fun drawTodayLines(canvas: Canvas, x: Float, top: Float, w: Float, bottom: Float): Float {
        var y = top
        val items = todayItems
        items?.holiday?.let { h ->
            val b = layoutText(listOf(Run(h, holiday)), w, T.PANEL_HOLIDAY.line, holiday)
            b.draw(canvas, x, y); ink(b, x, y)
            y += b.height + S.PANEL_HOLIDAY_BOTTOM
        }
        val lines: List<Pair<Int?, String>> =
            (items?.ribbons.orEmpty().map { null to it.text }) + (items?.plans.orEmpty().map { it.timeMinutes to it.text })
        if (lines.isEmpty()) {
            val b = layoutText(listOf(Run(Tokens.Words.NOTHING_TODAY, empty)), w, T.EMPTY_LINE.line, empty)
            b.draw(canvas, x, y); ink(b, x, y)
            return y + b.height
        }
        lines.forEachIndexed { i, (time, text) ->
            if (y >= bottom) return y
            if (i > 0) {
                y += S.TODAY_DIVIDER_GAP
                Draw.dottedRow(canvas, x, x + w, y, S.TODAY_DIVIDER.toFloat(), palette.panelLine)
                y += S.TODAY_DIVIDER + S.TODAY_DIVIDER_GAP
            }
            if (time != null) {
                val tl = T.TODAY_PLAN_TIME.line
                canvas.drawTextCss(Format.longTime(time), x, todayTime.baselineIn(y, tl), todayTime)
                inked.add(RectF(x, y, x + todayTime.advance(Format.longTime(time)), y + tl))
                y += tl
            }
            val b = layoutText(listOf(Run(text, todayPlan)), w, T.TODAY_PLAN.line, todayPlan)
            b.draw(canvas, x, y); ink(b, x, y)
            y += b.height
        }
        return y
    }

    /**
     * One row per day: weekday and date on the left, that day's plans joined
     * by a gold dot, two lines at most. Rows that do not fit whole are left out.
     */
    private fun drawComingUp(canvas: Canvas, x: Float, top: Float, w: Float, bottom: Float) {
        if (comingUp.isEmpty()) {
            val b = layoutText(listOf(Run(Tokens.Words.NOTHING_AHEAD, empty)), w, T.EMPTY_LINE.line, empty)
            b.draw(canvas, x, top + S.COMING_UP_EMPTY_TOP); ink(b, x, top + S.COMING_UP_EMPTY_TOP)
            return
        }
        val dateCol = S.COMING_UP_DATE_COLUMN.toFloat()
        val textX = x + dateCol + S.COMING_UP_COLUMN_GAP
        val textW = w - dateCol - S.COMING_UP_COLUMN_GAP
        val plainChipH = T.COMING_UP_WEEKDAY.line + S.COMING_UP_DATE_TOP + T.COMING_UP_DATE.line
        var y = top
        comingUp.forEachIndexed { i, up ->
            // A day outside today's month names its month on a third line, under the day number
            // (FRI / 8 / JAN): "FRI · JAN" does not fit the 92 px column, and type never shrinks.
            val month = today?.let { ComingUp.monthLabel(up.date, it) }
            val chipH = plainChipH + (if (month == null) 0f else S.COMING_UP_DATE_TOP + T.COMING_UP_WEEKDAY.line)
            val runs = ArrayList<Run>()
            up.plans.forEachIndexed { k, p ->
                if (k > 0) runs.add(Run(Tokens.Words.COMING_UP_DOT, upDot))
                p.timeMinutes?.let { runs.add(Run(Format.shortTime(it), upTime, nowrap = true)); runs.add(Run(" ", upText)) }
                runs.add(Run(p.text, upText))
            }
            val block = layoutText(runs, textW, T.COMING_UP_TEXT.line, upText, maxLines = T.COMING_UP_MAX_LINES)
            val border = if (i > 0) S.PANEL_LINE.toFloat() else 0f
            val inner = maxOf(chipH, block.height)
            val rowH = border + S.COMING_UP_ROW_PADDING * 2 + inner
            // Leave out a row that does not fit whole (the mock allows 1 px).
            if (y + rowH > bottom + 1f) return
            if (i > 0) Draw.dottedRow(canvas, x, x + w, y, S.PANEL_LINE.toFloat(), palette.panelLine)
            val ct = y + border + S.COMING_UP_ROW_PADDING
            // Weekday and date, centered in the 92 px column.
            val chipTop = ct + (inner - chipH) / 2f
            val cx = x + dateCol / 2f
            val wd = Tokens.Words.WEEKDAYS[up.date.dayOfWeek.value % 7].take(Tokens.Words.WEEKDAY_SHORT_LENGTH).uppercase()
            canvas.drawTextCss(wd, cx - upWeekday.advance(wd) / 2f, upWeekday.baselineIn(chipTop, T.COMING_UP_WEEKDAY.line), upWeekday)
            val n = up.date.dayOfMonth.toString()
            val nTop = chipTop + T.COMING_UP_WEEKDAY.line + S.COMING_UP_DATE_TOP
            canvas.drawTextCss(n, cx - upDate.advance(n) / 2f, upDate.baselineIn(nTop, T.COMING_UP_DATE.line), upDate)
            if (month != null) {
                val mTop = nTop + T.COMING_UP_DATE.line + S.COMING_UP_DATE_TOP
                canvas.drawTextCss(month, cx - upWeekday.advance(month) / 2f, upWeekday.baselineIn(mTop, T.COMING_UP_WEEKDAY.line), upWeekday)
            }
            block.draw(canvas, textX, ct + (inner - block.height) / 2f); ink(block, textX, ct + (inner - block.height) / 2f)
            inked.add(RectF(x, chipTop, x + dateCol, chipTop + chipH))
            y += rowH
        }
    }

    /** Ghost pill "Use my phone". With [right] it is that wide and its content centered. Returns its right edge. */
    private fun ghostPill(canvas: Canvas, x: Float, y: Float, right: Float?, padding: Float, centered: Boolean): Float {
        val text = Tokens.Words.USE_MY_PHONE
        val icon = S.PILL_ICON.toFloat()
        val content = icon + S.PILL_ICON_GAP + button.advance(text)
        val outline = S.BUTTON_OUTLINE.toFloat()
        val r = right ?: (x + (outline + padding) * 2 + content)
        val h = S.PILL_HEIGHT.toFloat()
        Draw.outlinedRound(canvas, RectF(x, y, r, y + h), h / 2f, null, palette.panelLine, outline)
        val cx = if (centered) x + (r - x - content) / 2f else x + outline + padding
        Draw.icon(canvas, Draw.Icon.PHONE, cx, y + (h - icon) / 2f, icon, C.CREAM)
        canvas.drawTextCss(text, cx + icon + S.PILL_ICON_GAP, button.baselineIn(y + (h - T.BUTTON.line) / 2f, T.BUTTON.line), button)
        targets.add("phone", RectF(x, y, r, y + h)) { listener?.onPhone() }
        inked.add(RectF(x, y, r, y + h))
        return r
    }

    /** Ghost round Settings button. */
    private fun ghostRound(canvas: Canvas, x: Float, y: Float) {
        val b = S.TAP_MIN.toFloat()
        Draw.outlinedRound(canvas, RectF(x, y, x + b, y + b), b / 2f, null, palette.panelLine, S.BUTTON_OUTLINE.toFloat())
        val i = S.ROUND_ICON.toFloat()
        Draw.icon(canvas, Draw.Icon.GEAR, x + (b - i) / 2f, y + (b - i) / 2f, i, C.CREAM)
        targets.add("settings", RectF(x, y, x + b, y + b)) { listener?.onSettings() }
        inked.add(RectF(x, y, x + b, y + b))
    }

    companion object {
        /** Mock: the birthday's big date is 150 px, not 168. */
        const val PARTY_BIG_DATE = 150f
        /** Mock ".btitle": margin 8 px above, 4 below. */
        const val TITLE_TOP = 8f
        const val TITLE_BOTTOM = 4f
        /** Mock ".countdown": padding 12 / 22, gap 18, corner 22. */
        const val COUNTDOWN_PAD_Y = 12f
        const val COUNTDOWN_PAD_X = 22f
        const val COUNTDOWN_GAP = 18f
        const val COUNTDOWN_CORNER = 22f
    }
}
