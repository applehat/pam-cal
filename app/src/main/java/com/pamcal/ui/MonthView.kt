package com.pamcal.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import com.pamcal.core.CellFit
import com.pamcal.core.CellLayout
import com.pamcal.core.CellMetrics
import com.pamcal.core.DayCell
import com.pamcal.core.Format
import com.pamcal.core.MonthModel
import com.pamcal.core.TextMeasurer
import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * The month, drawn on one Canvas from a [MonthModel]: header, weekday row,
 * grid, and every box. All sizes are device pixels from Tokens (docs/design.md "Layout").
 */
class MonthView(context: Context) : View(context) {

    /** What a tap or a swipe on the month asks for. */
    interface Listener {
        fun onDay(date: LocalDate)
        /** -1 for the month before, +1 for the month after. */
        fun onMonth(step: Int)
        fun onBackToToday()
    }

    var listener: Listener? = null

    var model: MonthModel? = null
        set(value) { field = value; invalidate() }

    /** The open day: a 5 px green-2 outline inside its box. */
    var selected: LocalDate? = null
        set(value) { field = value; invalidate() }

    /** True when the month on screen is not the current one: "Back to today" shows left of the arrows. */
    var offMonth: Boolean = false
        set(value) { field = value; invalidate() }

    /** Where the month can be tapped, as last drawn. */
    val targets = Targets()
    private val tapper = Tapper(targets) { dir -> listener?.onMonth(if (dir < 0) 1 else -1) }
    private var pills = Pills(context)

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean = tapper.onTouch(event)

    /** Tall hang: month over the panel. Set by [HomeLayout]. */
    var tall: Boolean = false
        set(value) { if (field != value) { field = value; styles = Styles(context, value, look.theme.palette); invalidate() } }

    private var styles = Styles(context, false, Palette())

    /** Today's look: colors, the ornament in the header, the birthday's boxes. Set by [HomeLayout]. */
    var look: ScreenLook = ScreenLook.PLAIN
        set(value) {
            if (field === value) return
            if (field.theme.palette != value.theme.palette) {
                styles = Styles(context, tall, value.theme.palette)
                pills = Pills(context, value.theme.palette)
            }
            field = value
            invalidate()
        }

    /**
     * Where words and buttons were drawn, as last drawn, in this view's pixels. The birthday's
     * confetti keeps off them (see [DecoView]).
     */
    val inked = ArrayList<RectF>()

    /** Called after each draw. */
    var onDrawn: (() -> Unit)? = null

    /** Every paint and number that depends on the hang. */
    private class Styles(context: Context, tall: Boolean, val palette: Palette) {
        val T = Tokens.Text
        val S = Tokens.Size
        val C = Tokens.Color
        val padding = if (tall) S.TALL_MONTH_PADDING else S.WIDE_MONTH_PADDING
        val box = if (tall) S.TALL_BOX_PADDING else S.WIDE_BOX_PADDING
        val monthName = textPaint(context, if (tall) T.MONTH_NAME_TALL else T.MONTH_NAME, C.INK)
        val year = textPaint(context, T.YEAR, C.INK_2)
        val weekday = textPaint(context, T.WEEKDAY_HEADER, C.INK_2)
        val date = textPaint(context, T.DATE, C.INK).lnum()
        val datePast = textPaint(context, T.DATE_PAST, C.INK_2).lnum()
        val dateOther = textPaint(context, T.DATE_OTHER_MONTH, C.INK_FAINT).lnum()
        val dateToday = textPaint(context, T.DATE_TODAY, C.INK).lnum()
        val planType = if (tall) T.PLAN_TALL else T.PLAN
        val plan = textPaint(context, planType, C.INK)
        val planPast = textPaint(context, planType, C.PAST_PLAN)
        val time = textPaint(context, if (tall) T.TIME_IN_BOX_TALL else T.TIME_IN_BOX, palette.panel2)
        val holidayType = if (tall) T.HOLIDAY_TALL else T.HOLIDAY
        val holiday = textPaint(context, holidayType, palette.clay)
        val ribbonType = if (tall) T.RIBBON_TALL else T.RIBBON
        val ribbon = textPaint(context, ribbonType, C.INK)
        val more = textPaint(context, T.MORE, palette.panel2)
        val monthNameLine = (if (tall) T.MONTH_NAME_TALL else T.MONTH_NAME).line
        val ribbonInset = if (tall) S.RIBBON_TEXT_INSET_TALL else S.RIBBON_TEXT_INSET
        /** Holiday: wide is one line cut with an ellipsis; tall wraps and has 2 px under it (mock). */
        val holidayBottom = if (tall) 2f else 0f
        val shortWeekdays = tall

        /**
         * A box's text width is fractional (wide: 1338 / 7 - 24 = 167.14 px), and the mock
         * breaks lines against that exact width. TextMeasurer takes whole pixels, so the box
         * passes floor(width) and this turns it back into the exact width. Set by drawGrid.
         */
        var exactTextWidth = 0f

        private fun exact(widthPx: Int): Float =
            if (widthPx == floor(exactTextWidth).toInt()) exactTextWidth else widthPx.toFloat()

        /** Counts lines with the same layout the box draws with, so fitting and drawing agree. */
        val measurer = TextMeasurer { text, widthPx, leadPx ->
            layoutPlan(text, widthPx, leadPx, plan, maxLines = Int.MAX_VALUE).lines.size
        }

        /** The time that leads a plan, with the space after it, rounded up to a whole pixel. */
        fun timeLeadPx(timeMinutes: Int): Int =
            ceil(time.advance(Format.shortTime(timeMinutes)) + plan.advance(" ")).toInt()

        fun layoutPlan(text: String, widthPx: Int, leadPx: Int, paint: Paint, maxLines: Int): TextBlock =
            layoutText(listOf(Run(text, paint)), exact(widthPx), planType.line, paint,
                lead = leadPx.toFloat(), leadPaint = time, maxLines = maxLines)

        // The birthday's box (mock ".cell.bday"): its plans in Figtree 800, its title, the arrows either side.
        val planBold = textPaint(context, Tokens.Type(Tokens.Font.TEXT_800, planType.size, planType.line), C.INK)
        val planBoldPast = textPaint(context, Tokens.Type(Tokens.Font.TEXT_800, planType.size, planType.line), C.PAST_PLAN)
        val boldMeasurer = TextMeasurer { text, widthPx, leadPx ->
            layoutPlan(text, widthPx, leadPx, planBold, maxLines = Int.MAX_VALUE).lines.size
        }
        /** Mock: Fraunces 700 27 / 28, #7a1f6b, 4 px under it. The nearest cut face is the 30 px optical size. */
        val boxTitleType = Tokens.Type(Tokens.Font.DATE_TODAY, 27f, 28f)
        val boxTitle = textPaint(context, boxTitleType, BIRTHDAY_INK)
        /** Mock: Figtree 800 24 / 30, #e2336b, tracking 0.02em. */
        val arrowType = Tokens.Type(Tokens.Font.TEXT_800, 24f, 30f, tracking = 0.02f)
        val arrow = textPaint(context, arrowType, BIRTHDAY_PINK)

        private fun Paint.lnum() = apply { fontFeatureSettings = "lnum" }
    }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        val st = styles
        canvas.drawColor(Tokens.Color.PAPER)
        targets.clear()
        inked.clear()
        val m = model ?: return
        val left = st.padding.left.toFloat()
        val top = st.padding.top.toFloat()
        val right = (width - st.padding.right).toFloat()
        val bottom = (height - st.padding.bottom).toFloat()

        drawHeader(canvas, m, left, top, right)
        val dowTop = top + Tokens.Size.HEADER_HEIGHT
        drawWeekdays(canvas, m, left, dowTop, right)
        drawGrid(canvas, m, left, dowTop + Tokens.Size.WEEKDAY_ROW_HEIGHT, right, bottom)
        onDrawn?.invoke()
    }

    private fun drawHeader(canvas: Canvas, m: MonthModel, left: Float, top: Float, right: Float) {
        val st = styles
        val h = Tokens.Size.HEADER_HEIGHT.toFloat()
        // Under lights or bunting the mock lowers the row's items (".mhead { margin-top: 18px; height: 106px }").
        val drop = if (look.theme.edge != null) Theme.EDGE_HEADER_DROP else 0f
        val name = Tokens.Words.MONTHS[m.month - 1]
        // Items are centered in the 124 px row (flex, align-items: center).
        val nameTop = top + drop + (h - st.monthNameLine) / 2f
        canvas.drawTextCss(name, left, st.monthName.baselineIn(nameTop, st.monthNameLine), st.monthName)
        val yearX = left + st.monthName.advance(name) + Tokens.Size.HEADER_GAP
        // The year has 22 px above it inside its centered box (mock).
        val yearBox = Tokens.Size.YEAR_TOP_OFFSET + Tokens.Text.YEAR.line
        val yearTop = top + drop + (h - yearBox) / 2f + Tokens.Size.YEAR_TOP_OFFSET
        val year = m.year.toString()
        canvas.drawTextCss(year, yearX, st.year.baselineIn(yearTop, Tokens.Text.YEAR.line), st.year)
        val yearRight = yearX + st.year.advance(year)
        inked.add(RectF(left, nameTop, yearRight, yearTop + Tokens.Text.YEAR.line))

        val b = Tokens.Size.ARROW_BUTTON.toFloat()
        val by = top + drop + (h - b) / 2f
        val nextX = right - b
        val prevX = nextX - Tokens.Size.ARROW_GAP - b
        roundButton(canvas, prevX, by, Draw.Icon.PREV)
        roundButton(canvas, nextX, by, Draw.Icon.NEXT)
        targets.add("prev", RectF(prevX, by, prevX + b, by + b)) { listener?.onMonth(-1) }
        targets.add("next", RectF(nextX, by, nextX + b, by + b)) { listener?.onMonth(1) }
        inked.add(RectF(prevX, by, nextX + b, by + b))
        var controlsLeft = prevX
        if (offMonth) {
            // A quiet pill left of the arrows, the header's 24 px gap between them.
            val word = Tokens.Words.BACK_TO_TODAY
            val pw = pills.quiet.width(word)
            val px = prevX - Tokens.Size.HEADER_GAP - pw
            val py = top + drop + (h - pills.quiet.height) / 2f
            val r = pills.quiet.draw(canvas, word, px, py)
            targets.add("back", r) { listener?.onBackToToday() }
            inked.add(RectF(r))
            controlsLeft = px
        }
        look.theme.ornament?.let { drawOrnament(canvas, it, yearRight + Tokens.Size.HEADER_GAP, controlsLeft - Tokens.Size.HEADER_GAP, top) }
    }

    /**
     * The season's ornament in the header's empty gap: its 480 × 110 box ends 24 px left of the
     * arrows (of "Back to today" when that shows), 4 px below the padding, as the mock places it.
     * When the month name and year leave less room, whole shapes give way from the left; with
     * fewer than two left it hides. It stays when the month on screen is not the current one.
     */
    private fun drawOrnament(canvas: Canvas, o: Ornaments.Ornament, roomLeft: Float, roomRight: Float, top: Float) {
        val pieces = Ornaments.fit(o, roomLeft, roomRight) ?: return
        val boxLeft = roomRight - Ornaments.WIDTH
        val boxTop = top + Ornaments.TOP_BELOW_PADDING
        canvas.save()
        canvas.translate(boxLeft, boxTop)
        canvas.clipRect(0f, 0f, Ornaments.WIDTH, Ornaments.HEIGHT)
        pieces.forEach { it.draw(canvas) }
        canvas.restore()
        ornamentPieces = pieces.size
    }

    /** How many of the ornament's shapes were drawn last time, for tests. */
    var ornamentPieces = 0
        private set

    /** Quiet round: cell fill, 3 px rule outline, ink icon. */
    private fun roundButton(canvas: Canvas, x: Float, y: Float, icon: Draw.Icon) {
        val b = Tokens.Size.ARROW_BUTTON.toFloat()
        Draw.outlinedRound(canvas, RectF(x, y, x + b, y + b), b / 2f, Tokens.Color.CELL, look.theme.palette.rule, Tokens.Size.BUTTON_OUTLINE.toFloat())
        val i = Tokens.Size.ROUND_ICON.toFloat()
        Draw.icon(canvas, icon, x + (b - i) / 2f, y + (b - i) / 2f, i, Tokens.Color.INK)
    }

    private fun drawWeekdays(canvas: Canvas, m: MonthModel, left: Float, top: Float, right: Float) {
        val st = styles
        val colW = (right - left) / 7f
        val lineTop = top + Tokens.Size.WEEKDAY_TOP
        val line = Tokens.Text.WEEKDAY_HEADER.line
        m.columns.forEachIndexed { i, dow ->
            val full = Tokens.Words.WEEKDAYS[dow.value % 7]
            val word = if (st.shortWeekdays) full.take(Tokens.Words.WEEKDAY_SHORT_LENGTH) else full
            val wx = left + i * colW + Tokens.Size.WEEKDAY_INSET
            canvas.drawTextCss(word.uppercase(), wx, st.weekday.baselineIn(lineTop, line), st.weekday)
            inked.add(RectF(wx, lineTop, wx + st.weekday.advance(word.uppercase()), lineTop + line))
        }
    }

    private fun drawGrid(canvas: Canvas, m: MonthModel, left: Float, top: Float, right: Float, bottom: Float) {
        val st = styles
        val line = Tokens.Size.GRID_LINE.toFloat()
        val r = Tokens.Size.GRID_CORNER.toFloat()
        // The grid's own border is on the top and left; each box draws its right and bottom.
        val outer = Path().apply { addRoundRect(RectF(left, top, right, bottom), r, r, Path.Direction.CW) }
        val inner = Path().apply {
            addRoundRect(
                RectF(left + line, top + line, right, bottom),
                floatArrayOf(r - line, r - line, r, r - line, r, r, r - line, r),
                Path.Direction.CW,
            )
        }
        fill.color = Tokens.Color.CELL
        canvas.drawPath(outer, fill)
        fill.color = look.theme.palette.rule
        canvas.drawPath(Path(outer).apply { op(inner, Path.Op.DIFFERENCE) }, fill)

        canvas.save()
        canvas.clipPath(inner)
        val gx = left + line
        val gy = top + line
        val colW = (right - gx) / 7f
        val rowH = (bottom - gy) / m.rows
        st.exactTextWidth = colW - line - st.box.left - st.box.right
        val ribbonTexts = ArrayList<() -> Unit>()
        m.days.forEachIndexed { i, day ->
            val c = i % 7
            val rw = i / 7
            drawBox(canvas, day, c, gx + c * colW, gy + rw * rowH, colW, rowH, ribbonTexts)
        }
        // Ribbon words run on into the next boxes, over them (the mock's z-index: 1).
        ribbonTexts.forEach { it() }
        // The open day's outline goes over everything in its box, ribbon words included.
        m.days.forEachIndexed { i, day ->
            if (day.inMonth && day.date == selected) {
                val x0 = (gx + (i % 7) * colW).roundToInt().toFloat()
                val x1 = (gx + (i % 7 + 1) * colW).roundToInt().toFloat()
                val y0 = (gy + (i / 7) * rowH).roundToInt().toFloat()
                val y1 = (gy + (i / 7 + 1) * rowH).roundToInt().toFloat()
                // Inside the box's padding edge: its own right and bottom lines stay outside it.
                Draw.outlinedRound(
                    canvas, RectF(x0, y0, x1 - line, y1 - line), Tokens.Size.SELECTED_CORNER.toFloat(),
                    null, look.theme.palette.panel2, Tokens.Size.SELECTED_OUTLINE.toFloat(),
                )
            }
        }
        canvas.restore()
        // Every day of the month can be tapped; the faint days of the months around it cannot.
        m.days.forEachIndexed { i, day ->
            if (!day.inMonth) return@forEachIndexed
            val r = RectF(gx + (i % 7) * colW, gy + (i / 7) * rowH, gx + (i % 7 + 1) * colW, gy + (i / 7 + 1) * rowH)
            targets.add("day:${day.date}", r) { listener?.onDay(day.date) }
        }
    }

    private fun drawBox(
        canvas: Canvas, day: DayCell, col: Int, fx: Float, fy: Float, colW: Float, rowH: Float,
        ribbonTexts: MutableList<() -> Unit>,
    ) {
        val st = styles
        val S = Tokens.Size
        val line = S.GRID_LINE.toFloat()
        // Edges snap to whole pixels the way Chrome paints a fractional box.
        val x0 = fx.roundToInt().toFloat()
        val x1 = (fx + colW).roundToInt().toFloat()
        val y0 = fy.roundToInt().toFloat()
        val y1 = (fy + rowH).roundToInt().toFloat()
        // The birthday's own box, in the countdown and on the day: gold stripes (mock ".cell.bday").
        val bday = look.birthdayDate
        val isBirthdayBox = day.inMonth && day.date == bday
        val bg = when {
            !day.inMonth -> Tokens.Color.PAPER_DIM
            day.isToday -> look.theme.palette.butter
            else -> null
        }
        if (isBirthdayBox) drawStripes(canvas, x0, y0, x1 - line, y1 - line, x1, y1)
        else if (bg != null) { fill.color = bg; canvas.drawRect(x0, y0, x1, y1, fill) }
        fill.color = look.theme.palette.rule
        canvas.drawRect(x1 - line, y0, x1, y1, fill)
        canvas.drawRect(x0, y1 - line, x1, y1, fill)

        canvas.save()
        canvas.clipRect(x0, y0, x1 - line, y1 - line)
        val cl = fx + st.box.left
        val contentW = colW - line - st.box.left - st.box.right
        val ct = fy + st.box.top
        val cb = fy + rowH - line - st.box.bottom
        val dateRow = S.DATE_ROW.toFloat()
        val dateLine = Tokens.Text.DATE.line

        // Date row
        val numTop = if (day.isToday) ct + S.SUN_DATE_TOP else ct
        if (day.isToday) {
            drawSun(canvas, cl + S.SUN_DATE_LEFT + S.SUN_DISC / 2f, numTop + S.SUN_DISC / 2f)
            val n = day.date.dayOfMonth.toString()
            val tl = Tokens.Text.DATE_TODAY.line
            val cx = cl + S.SUN_DATE_LEFT + S.SUN_DISC / 2f
            canvas.drawTextCss(n, cx - st.dateToday.advance(n) / 2f, st.dateToday.baselineIn(numTop + (S.SUN_DISC - tl) / 2f, tl), st.dateToday)
        } else {
            val p = when { !day.inMonth -> st.dateOther; day.isPast -> st.datePast; else -> st.date }
            canvas.drawTextCss(day.date.dayOfMonth.toString(), cl, p.baselineIn(numTop + (dateRow - dateLine) / 2f, dateLine), p)
        }
        val under = numTop + dateRow + (if (day.isToday) S.SUN_DATE_BOTTOM else 0)
        if (!day.inMonth) { canvas.restore(); inked.add(RectF(x0, y0, x1, under)); return }

        // Holiday, measured here: CellFit takes its whole height (it wraps on the tall hang).
        // "Cameron's Birthday" wraps on the wide hang too rather than be cut; in the birthday's
        // striped box its title takes the place of the printed day. A tall box is too narrow for
        // the title at its size ("Cameron’s" alone would break), so there the printed day stays.
        val wInt = floor(contentW).toInt()
        val printed = day.holiday?.takeUnless { isBirthdayBox && !tall && it == Birthday.PRINTED_BIRTHDAY }
        val holidayLines: List<String> = printed?.let { h ->
            if (!tall && h != Birthday.PRINTED_BIRTHDAY) listOf(ellipsizeLine(h, st.holiday, contentW))
            else layoutText(listOf(Run(h, st.holiday)), contentW, st.holidayType.line, st.holiday).lines
                .map { l -> l.pieces.joinToString("") { it.text }.trim() }
        } ?: emptyList()
        val holidayH = if (holidayLines.isEmpty()) 0f else holidayLines.size * st.holidayType.line + st.holidayBottom

        // The birthday's title in its box, and the arrows in the boxes either side.
        val boxTitle = if (isBirthdayBox && !tall) layoutText(listOf(Run(Birthday.BOX_TITLE, st.boxTitle)), contentW, st.boxTitleType.line, st.boxTitle) else null
        val arrow = when {
            bday == null -> null
            day.date == bday.minusDays(1) -> Birthday.ARROW_BEFORE
            day.date == bday.plusDays(1) -> Birthday.ARROW_AFTER
            else -> null
        }?.let { layoutText(listOf(Run(it, st.arrow)), contentW, st.arrowType.line, st.arrow) }
        val extraH = (boxTitle?.let { it.height + BOX_TITLE_BOTTOM } ?: 0f) + (arrow?.height ?: 0f)

        val ribbonPx = S.RIBBON_GAP_TOP + S.RIBBON_HEIGHT + S.RIBBON_GAP_BOTTOM
        val planLine = st.planType.line.toInt()
        val metrics = CellMetrics(
            planLinePx = planLine,
            planGapPx = S.PLAN_DIVIDER_GAP * 2 + S.PLAN_DIVIDER,
            morePx = S.MORE_GAP + Tokens.Text.MORE.line.toInt(),
            ribbonPx = ribbonPx,
            holidayLinePx = ceil(holidayH).toInt(),
            maxRibbons = S.RIBBONS_PER_BOX,
        )
        val measurer = if (isBirthdayBox) st.boldMeasurer else st.measurer
        val fit = fitWithBuiltIns(day, wInt, floor(cb - under - extraH).toInt(), metrics, measurer, st::timeLeadPx)

        // Ribbons: edge to edge, round on the first and last day.
        var y = under
        for (part in fit.ribbons) {
            // Boxes snap to whole pixels, as Chrome paints them.
            val rt = Math.round(y + S.RIBBON_GAP_TOP).toFloat()
            val rl = if (part.isStart) cl else x0
            val rr = if (part.isEnd) cl + contentW else x1 - line
            val rad = S.RIBBON_END_RADIUS.toFloat()
            val radii = floatArrayOf(
                if (part.isStart) rad else 0f, if (part.isStart) rad else 0f,
                if (part.isEnd) rad else 0f, if (part.isEnd) rad else 0f,
                if (part.isEnd) rad else 0f, if (part.isEnd) rad else 0f,
                if (part.isStart) rad else 0f, if (part.isStart) rad else 0f,
            )
            fill.color = look.theme.palette.ribbon
            canvas.drawPath(Path().apply { addRoundRect(RectF(rl, rt, rr, rt + S.RIBBON_HEIGHT), radii, Path.Direction.CW) }, fill)
            if (part.showsText) {
                val tx = if (part.isStart) cl + S.RIBBON_TEXT_INSET_FIRST else fx + st.ribbonInset
                val base = st.ribbon.baselineIn(rt, st.ribbonType.line)
                val text = part.text
                ribbonTexts.add { canvas.drawTextCss(text, tx, base, st.ribbon) }
            }
            y += ribbonPx
        }

        // Holiday
        for (h in holidayLines) {
            canvas.drawTextCss(h, cl, st.holiday.baselineIn(y, st.holidayType.line), st.holiday)
            y += st.holidayType.line
        }
        y += st.holidayBottom * (if (holidayLines.isEmpty()) 0 else 1)

        boxTitle?.let { it.draw(canvas, cl, y); y += it.height + BOX_TITLE_BOTTOM }
        arrow?.let { it.draw(canvas, cl, y); y += it.height }

        // Plans
        val planPaint = when {
            isBirthdayBox && day.isPast -> st.planBoldPast
            isBirthdayBox -> st.planBold
            day.isPast -> st.planPast
            else -> st.plan
        }
        fit.plans.forEachIndexed { i, fp ->
            if (i > 0) {
                y += S.PLAN_DIVIDER_GAP
                Draw.dottedRow(canvas, cl, cl + contentW, y, S.PLAN_DIVIDER.toFloat(), Tokens.Color.PLAN_DIVIDER)
                y += S.PLAN_DIVIDER + S.PLAN_DIVIDER_GAP
            }
            val time = fp.plan.timeMinutes
            val lead = time?.let { st.timeLeadPx(it) } ?: 0
            val block = st.layoutPlan(fp.plan.text, wInt, lead, planPaint, fp.maxLines)
            if (time != null && block.lines.isNotEmpty()) {
                canvas.drawTextCss(Format.shortTime(time), cl, y + block.lines[0].baseline, st.time)
            }
            block.draw(canvas, cl, y)
            y += block.height
        }
        if (fit.hiddenCount > 0) {
            y += S.MORE_GAP
            canvas.drawTextCss(Tokens.Words.more(fit.hiddenCount), cl, st.more.baselineIn(y, Tokens.Text.MORE.line), st.more)
            y += Tokens.Text.MORE.line
        }
        canvas.restore()
        inked.add(RectF(x0, y0, x1, minOf(y, y1)))
    }

    /**
     * CellFit, with the birthday's built-in lines (ids below zero) first but never in the way:
     * when her own plans do not all fit beside them, the built-in lines are left out of the box,
     * and they are never counted in "+N more".
     */
    private fun fitWithBuiltIns(
        day: DayCell, w: Int, h: Int, metrics: CellMetrics, measurer: TextMeasurer, lead: (Int) -> Int,
    ): CellLayout {
        val builtIns = day.plans.count { Birthday.isBuiltIn(it.planId) }
        if (builtIns == 0) return CellFit.fit(day, w, h, metrics, measurer, lead)
        val own = day.plans.filterNot { Birthday.isBuiltIn(it.planId) }
        val all = CellFit.fit(day, w, h, metrics, measurer, lead)
        val ownShown = all.plans.count { !Birthday.isBuiltIn(it.plan.planId) }
        if (ownShown < own.size) return CellFit.fit(day.copy(plans = own), w, h, metrics, measurer, lead)
        val builtInsHidden = builtIns - all.plans.count { Birthday.isBuiltIn(it.plan.planId) }
        return all.copy(hiddenCount = all.hiddenCount - builtInsHidden)
    }

    /**
     * The mock's "repeating-linear-gradient(135deg, #ffc704 0 22px, #ffd84a 22px 44px)": laid
     * out on the box inside its lines ([l]..[r], [t]..[b]) and tiled under them to [x1], [y1].
     */
    private fun drawStripes(canvas: Canvas, l: Float, t: Float, r: Float, b: Float, x1: Float, y1: Float) {
        val w = r - l
        val h = b - t
        val k = Math.sqrt(0.5).toFloat()
        // 135deg points down and right; the gradient line is (w + h)·√½ long, through the middle.
        val len = (w + h) * k
        val sx = l + w / 2 - k * len / 2
        val sy = t + h / 2 - k * len / 2
        val period = 44f
        val shader = android.graphics.LinearGradient(
            sx, sy, sx + k * period, sy + k * period,
            intArrayOf(Tokens.Color.GOLD, Tokens.Color.GOLD, STRIPE_LIGHT, STRIPE_LIGHT),
            floatArrayOf(0f, 0.5f, 0.5f, 1f), android.graphics.Shader.TileMode.REPEAT,
        )
        val p = Paint().apply { this.shader = shader }
        canvas.drawRect(l, t, x1, y1, p)
    }

    /** Today's sun, in code: a gold disc and twelve round-ended rays in an 80 px square. */
    private fun drawSun(canvas: Canvas, cx: Float, cy: Float) {
        val S = Tokens.Size
        fill.color = look.theme.palette.sun
        canvas.drawCircle(cx, cy, S.SUN_DISC / 2f, fill)
        val half = S.SUN_BOX / 2f
        val w = S.SUN_RAY_WIDTH / 2f
        val ray = RectF(cx - w, cy - half + S.SUN_RAY_INSET, cx + w, cy - half + S.SUN_RAY_INSET + S.SUN_RAY_LENGTH)
        for (i in 0 until S.SUN_RAYS) {
            canvas.save()
            canvas.rotate(i * 360f / S.SUN_RAYS, cx, cy)
            canvas.drawRoundRect(ray, w, w, fill)
            canvas.restore()
        }
    }

    companion object {
        /** Mock: the birthday box's title, #7a1f6b. */
        val BIRTHDAY_INK = 0xFF7A1F6B.toInt()
        /** Mock: the arrows either side of the birthday, #e2336b. */
        val BIRTHDAY_PINK = 0xFFE2336B.toInt()
        /** Mock: the lighter of the birthday box's two golds. */
        val STRIPE_LIGHT = 0xFFFFD84A.toInt()
        /** Mock: space under the birthday box's title. */
        const val BOX_TITLE_BOTTOM = 4f
    }
}
