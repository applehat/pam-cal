package com.pamcal.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import com.pamcal.R
import com.pamcal.core.Format
import com.pamcal.core.Offer
import com.pamcal.core.OfferKind
import com.pamcal.core.Plan
import com.pamcal.core.PlanParser
import com.pamcal.core.Repeat
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * The sheet for writing a plan, over a dark scrim. docs/design.md "Behavior" and the pictures
 * wide-write, tall-write, wide-time, tall-time and wide-days.
 *
 * Everything is drawn on one Canvas, as the month and the panel are, except the words: they are
 * a real EditText, so the frame's own keyboard (LatinIME) types into it. The activity uses
 * adjustNothing, so the sheet places itself above the keyboard from [keyboardHeight].
 *
 * Two modes. Typing: the words in a tall field, offers under them, the keyboard below.
 * More options: the keyboard goes away, the field is one line, and the Time, Days and Repeats
 * rows show. Editing adds Erase at the left of the buttons; Erase asks once before it erases.
 */
class WriteSheet(context: Context) : ViewGroup(context) {

    interface Listener {
        /** Save was tapped with at least one character. [plan] has id 0 when adding. */
        fun onSave(plan: Plan)
        /** Erase was confirmed. [onlyDay] is the day for "Just this day", or null for every time. */
        fun onErase(planId: Long, onlyDay: LocalDate?)
        /** Cancel, or the scrim, was tapped. The words are thrown away. */
        fun onCancel()
        /** Anything typed: keeps the frame from going back to rest. */
        fun onTyping()
    }

    enum class Question { PLAIN, REPEATING }

    var listener: Listener? = null

    /** Minutes after midnight now, for the time a new pick starts at. */
    var nowMinutes: () -> Int = { 12 * 60 }

    /** The keyboard's height in px as last measured, or 0 when it is down or not measured. */
    var keyboardHeight = 0
        set(value) { if (field != value) { field = value; requestLayout(); invalidate() } }

    /** The day on the title. For a run of days, the first day of the run tapped. */
    var day: LocalDate = LocalDate.of(2026, 1, 1)
        private set

    /** The stored plan being edited, or null when adding. */
    var editing: Plan? = null
        private set

    var time: Int? = null
        private set

    /** The last day of a run, counted from [day]. Null for one day. */
    var end: LocalDate? = null
        private set

    var repeat: Repeat = Repeat.NONE
        private set

    var optionsOpen = false
        private set

    var question: Question? = null
        private set

    /** The offers showing under the words. */
    var offers: List<Offer> = emptyList()
        private set
    private var offersText = ""

    val isOpen: Boolean get() = visibility == View.VISIBLE && !closing

    val text: String get() = input.text.toString()

    /** Where the sheet can be tapped, as last drawn. */
    val targets = Targets()
    private val tapper = Tapper(targets)

    private val T = Tokens.Text
    private val S = Tokens.Size
    private val C = Tokens.Color
    private val pills = Pills(context)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val title = textPaint(context, T.SHEET_TITLE, C.INK)
    private val note = textPaint(context, T.OFFER_NOTE, C.INK_2)
    private val label = textPaint(context, T.OPTION_LABEL, C.INK)
    private val caption = textPaint(context, T.OPTION_CAPTION, C.INK_2)
    private val through = textPaint(context, T.THROUGH, C.INK_2)
    private val throughDate = textPaint(context, T.THROUGH_DATE, C.INK)
    private val fieldPaint = textPaint(context, T.SHEET_FIELD, C.INK)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val parseLater = Runnable { parseNow() }

    val input: EditText = LayoutInflater.from(context).inflate(R.layout.write_field, this, false) as EditText

    init {
        visibility = View.GONE
        setWillNotDraw(false)
        isFocusableInTouchMode = true
        input.apply {
            typeface = Faces.get(context, T.SHEET_FIELD.font)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, T.SHEET_FIELD.size)
            setTextColor(C.INK)
            setHintTextColor(C.INK_2)
            hint = Tokens.Words.SHEET_HINT
            includeFontPadding = false
            gravity = android.view.Gravity.TOP or android.view.Gravity.START
            // Chrome's line box: 56 px a line, the text centered in it (half-leading).
            val fm = paint.fontMetricsInt
            setLineSpacing(T.SHEET_FIELD.line - (fm.descent - fm.ascent), 1f)
            setPadding(0, halfLeading().toInt(), 0, 0)
            // One line of words that wraps: no newline key, the keyboard shows Done.
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setHorizontallyScrolling(false)
            maxLines = Int.MAX_VALUE
            imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
            filters = arrayOf(InputFilter { src, start, end, _, _, _ ->
                val s = src.subSequence(start, end)
                if (s.any { it == '\n' || it == '\r' }) s.toString().replace(Regex("[\\r\\n]+"), " ") else null
            }, codePointLimit(MAX_TEXT))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    listener?.onTyping()
                    mainHandler.removeCallbacks(parseLater)
                    mainHandler.postDelayed(parseLater, OFFER_DELAY_MS)
                    invalidate()
                }
            })
            // Tapping the words with More options open brings the keyboard back: the options fold.
            setOnTouchListener { _, e ->
                if (e.actionMasked == MotionEvent.ACTION_UP && optionsOpen) mainHandler.post { fewerOptions() }
                false
            }
        }
        addView(input)
    }

    private fun halfLeading(): Float = (T.SHEET_FIELD.line - (fieldPaint.ascentPx + fieldPaint.descentPx)) / 2f

    // ------------------------------------------------------------ open, close

    /** Opens the sheet to write a new plan on [date], with the keyboard. */
    fun openAdd(date: LocalDate) = open(date, null, "", null, null, Repeat.NONE)

    /**
     * Opens the sheet on a stored plan. [date] is the day it was tapped on; for a run of days
     * pass the first day of that run.
     */
    fun openEdit(plan: Plan, date: LocalDate) {
        val runEnd = plan.end?.let { date.plusDays(ChronoUnit.DAYS.between(plan.start, it)) }
        open(date, plan, plan.text, plan.timeMinutes, runEnd, plan.repeat)
    }

    private fun open(date: LocalDate, plan: Plan?, words: String, t: Int?, e: LocalDate?, r: Repeat) {
        day = date
        editing = plan
        time = t
        end = e
        repeat = r
        question = null
        optionsOpen = false
        input.setText(words)
        input.setSelection(input.length())
        mainHandler.removeCallbacks(parseLater)
        parseNow()
        oneLine(false)
        // In one picture, no fade: on this hardware a frame takes 90 ms or more, so a 150 ms
        // fade was drawn as three uneven steps (docs/display-flash.md).
        closing = false
        input.alpha = 1f
        visibility = View.VISIBLE
        showKeyboard()
        requestLayout()
        invalidate()
    }

    /** Closes the sheet and throws the words away. */
    fun close() {
        mainHandler.removeCallbacks(parseLater)
        editing = null
        question = null
        optionsOpen = false
        offers = emptyList()
        val ask = ++keyboardAsk
        val token = input.windowToken
        if (token == null || !input.hasFocus()) {
            finishClose()
            return
        }
        // The calendar is drawn first, with the keyboard still over it, and the keyboard is sent
        // away once that picture is on the glass ([AfterFrame]). Until then the sheet draws
        // nothing and takes no touch, but stays VISIBLE with its words focused: hiding it, or
        // emptying the words, would make the keyboard redraw itself (shift on or off) before going.
        closing = true
        input.alpha = 0f
        invalidate()
        AfterFrame.run(this) {
            if (ask != keyboardAsk) return@run
            imm().hideSoftInputFromWindow(token, 0)
            finishClose()
        }
    }

    /** True from [close] until the keyboard has been sent away: drawn as closed already. */
    private var closing = false

    private fun finishClose() {
        if (input.hasFocus()) requestFocus()
        closing = false
        input.alpha = 1f
        visibility = View.GONE
        input.setText("")
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean = if (closing) false else super.dispatchTouchEvent(ev)

    /**
     * Does the slow parts of the first open ahead of time, while the calendar is idle: the
     * plan parser's first use, and one drawing of the sheet as it looks while typing and with
     * More options, which builds its text layouts and blurs and caches its shadows
     * ([Draw.shadow] is a software blur, the largest part of the first open). Draws into a
     * [android.graphics.Picture] that is thrown away, so nothing on screen changes. Does
     * nothing while the sheet is open or before it has a size.
     */
    fun warmUp() {
        if (isOpen || width == 0 || height == 0) return
        PlanParser.parse("Lunch with Sue at 3pm every Friday", day, emptySet())
        val wasOpen = optionsOpen
        val wasGeo = geo
        warming = true
        for (options in booleanArrayOf(false, true)) {
            optionsOpen = options
            val picture = android.graphics.Picture()
            draw(picture.beginRecording(width, height))
            picture.endRecording()
        }
        optionsOpen = wasOpen
        geo = wasGeo
        warming = false
        targets.clear()
    }

    /** True while [warmUp] draws: no layout pass is asked for. */
    private var warming = false

    // ------------------------------------------------------------- keyboard

    private fun imm() = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager

    /** Counts keyboard requests, so a late hide never takes away the keyboard of a later open. */
    private var keyboardAsk = 0

    private fun showKeyboard() {
        keyboardAsk++
        input.isCursorVisible = true
        input.requestFocus()
        mainHandler.post { imm().showSoftInput(input, InputMethodManager.SHOW_IMPLICIT) }
    }

    /**
     * Sends the keyboard away once the sheet's new picture (closed, or with More options) is on
     * the glass, not before: the keyboard goes in 10 to 20 ms, the sheet's picture takes 150 ms
     * or more, and in between the old sheet showed alone ([AfterFrame]). The words keep their
     * focus until then, so the keyboard stays put instead of going early by itself.
     */
    private fun hideKeyboard() {
        val ask = ++keyboardAsk
        val token = input.windowToken
        if (token == null) {
            if (input.hasFocus()) requestFocus()
            return
        }
        // The words keep their focus until then, but show no cursor, as the sheet looks without
        // the keyboard; showKeyboard gives it back.
        input.isCursorVisible = false
        AfterFrame.run(this) {
            if (ask != keyboardAsk) return@run
            imm().hideSoftInputFromWindow(token, 0)
            if (input.hasFocus()) requestFocus()
        }
    }

    // --------------------------------------------------------------- offers

    private fun parseNow() {
        val t = text
        val skip = HashSet<OfferKind>()
        if (time != null || end != null) skip.add(OfferKind.TIME)
        if (repeat != Repeat.NONE) skip.add(OfferKind.REPEAT)
        if (end != null || time != null || repeat == Repeat.WEEK || repeat == Repeat.TWO_WEEKS || repeat == Repeat.MONTH) skip.add(OfferKind.DAYS)
        offers = PlanParser.parse(t, day, skip).filter {
            // A run of days repeats never or every year.
            !(it.kind == OfferKind.REPEAT && end != null && it.repeat != Repeat.YEAR)
        }
        offersText = t
        requestLayout()
        invalidate()
    }

    /** Takes an offer: sets the option and, for most offers, takes its words out. */
    fun take(kind: OfferKind) {
        if (text != offersText) parseNow()
        val offer = offers.firstOrNull { it.kind == kind } ?: return
        when (kind) {
            OfferKind.TIME -> time = offer.timeMinutes
            OfferKind.REPEAT -> repeat = offer.repeat ?: Repeat.NONE
            OfferKind.DAYS -> {
                end = offer.through
                time = null
                if (repeat != Repeat.YEAR) repeat = Repeat.NONE
            }
        }
        if (offer.removesWords) {
            input.setText(offer.remaining)
            input.setSelection(input.length())
        }
        mainHandler.removeCallbacks(parseLater)
        parseNow()
    }

    // -------------------------------------------------------------- options

    fun moreOptions() {
        optionsOpen = true
        hideKeyboard()
        oneLine(true)
        requestLayout()
        invalidate()
    }

    fun fewerOptions() {
        optionsOpen = false
        oneLine(false)
        parseNow()
        showKeyboard()
        requestLayout()
        invalidate()
    }

    private fun oneLine(on: Boolean) {
        input.setHorizontallyScrolling(on)
        input.maxLines = if (on) 1 else Int.MAX_VALUE
    }

    private fun setTime(t: Int?) {
        time = t
        if (t != null) {
            // A plan with a time is one day, and repeats any way.
            end = null
        }
        invalidate()
    }

    private fun pickTime() {
        if (time == null) setTime(((nowMinutes() / 60 + 1) % 24) * 60) else invalidate()
    }

    private fun setEnd(e: LocalDate?) {
        end = e
        if (e != null) {
            time = null
            if (repeat != Repeat.YEAR) repeat = Repeat.NONE
        }
        invalidate()
    }

    private fun setRepeat(r: Repeat) {
        repeat = r
        // Only Never and Every year go with a run of days: another repeat makes it one day.
        if (r != Repeat.NONE && r != Repeat.YEAR) end = null
        invalidate()
    }

    private fun askErase() {
        val p = editing ?: return
        hideKeyboard()
        question = if (p.repeat == Repeat.NONE) Question.PLAIN else Question.REPEATING
        invalidate()
    }

    /** The plan as it stands, or null when there are no words yet. */
    fun plan(): Plan? {
        val words = text.trim()
        if (words.isEmpty()) return null
        val p = editing
        val start = p?.start ?: day
        val storedEnd = end?.let { start.plusDays(ChronoUnit.DAYS.between(day, it)) }
        return Plan(p?.id ?: 0L, start, storedEnd, if (storedEnd != null) null else time, words, repeat, p?.position ?: 0)
    }

    private fun save() {
        val p = plan() ?: return
        listener?.onSave(p)
    }

    // --------------------------------------------------------------- layout

    private class Geo(val sheet: RectF, val field: RectF, val chips: List<Chip>, val actionsTop: Float)

    /** One chip under the words: a small green one for what is set, or a butter offer. */
    private class Chip(val id: String, val label: String, val icon: Draw.Icon, val offer: Offer?, val rect: RectF, val note: String?)

    private var geo: Geo? = null

    private val tall get() = height > width

    private fun contentLeft(sheet: RectF) = sheet.left + S.SHEET_PADDING.left
    private fun contentRight(sheet: RectF) = sheet.right - S.SHEET_PADDING.right

    private fun geometry(w: Int, h: Int): Geo {
        val isTall = h > w
        val pad = S.SHEET_PADDING
        val left = (if (isTall) S.TALL_SHEET_LEFT else S.WIDE_SHEET_LEFT).toFloat()
        val sw = (if (isTall) S.TALL_SHEET_WIDTH else S.WIDE_SHEET_WIDTH).toFloat()
        val cw = sw - pad.left - pad.right
        val headH = pad.top + T.SHEET_TITLE.line + S.FIELD_TOP
        val actionsH = S.ACTIONS_TOP + S.PILL_HEIGHT + pad.bottom.toFloat()
        if (optionsOpen) {
            val top = (if (isTall) S.TALL_SHEET_TOP_OPEN else S.WIDE_SHEET_TOP).toFloat()
            val sh = (if (isTall) S.TALL_SHEET_HEIGHT_OPEN else S.WIDE_SHEET_HEIGHT_OPEN).toFloat()
            val sheet = RectF(left, top, left + sw, top + sh)
            val ft = top + headH
            return Geo(sheet, RectF(left + pad.left, ft, left + pad.left + cw, ft + S.FIELD_ONE_LINE_HEIGHT), emptyList(), sheet.bottom - actionsH + S.ACTIONS_TOP)
        }
        // Typing. One row of chips is always kept, so the field does not jump as offers come and go.
        val chips = layoutChips(cw)
        val rows = maxOf(1, chips.map { it.rect.top }.distinct().size)
        val chipsH = S.OFFER_TOP + rows * S.OFFER_CHIP_HEIGHT + (rows - 1) * CHIP_ROW_GAP.toFloat()
        val minField = S.FIELD_OUTLINE * 2 + S.FIELD_PADDING.top + S.FIELD_PADDING.bottom + T.SHEET_FIELD.line
        val needed = headH + minField + chipsH + actionsH
        val natural = (if (isTall) S.TALL_SHEET_HEIGHT else S.WIDE_SHEET_HEIGHT).toFloat()
        var sh = maxOf(natural, needed)
        var top = (if (isTall) S.TALL_SHEET_TOP else S.WIDE_SHEET_TOP).toFloat()
        // Sit fully above the keyboard, KEYBOARD_GAP clear of it: move up first, then shorten the input.
        if (keyboardHeight > 0) {
            val limit = h - keyboardHeight - KEYBOARD_GAP.toFloat()
            val minTop = (if (isTall) S.TALL_SHEET_LEFT else S.WIDE_SHEET_TOP).toFloat()
            if (top + sh > limit) top = maxOf(minTop, limit - sh)
            if (top + sh > limit) sh = maxOf(needed, limit - top)
        }
        val sheet = RectF(left, top, left + sw, top + sh)
        val ft = top + headH
        val fb = sheet.bottom - actionsH - chipsH
        val cl = left + pad.left
        val chipTop = fb + S.OFFER_TOP
        val placed = chips.map { Chip(it.id, it.label, it.icon, it.offer, RectF(it.rect).apply { offset(cl, chipTop) }, it.note) }
        return Geo(sheet, RectF(cl, ft, cl + cw, fb), placed, sheet.bottom - actionsH + S.ACTIONS_TOP)
    }

    /** Lays out the chips in rows from (0, 0), [width] wide: what is set first, then the offers. */
    private fun layoutChips(width: Float): List<Chip> {
        val items = ArrayList<Triple<String, String, Pair<Draw.Icon, Offer?>>>()
        time?.let { items.add(Triple("set:TIME", Format.longTime(it), Draw.Icon.CLOCK to null)) }
        end?.let { items.add(Triple("set:DAYS", Format.throughChip(it), Draw.Icon.CALENDAR to null)) }
        if (repeat != Repeat.NONE) items.add(Triple("set:REPEAT", repeatWord(repeat), Draw.Icon.REPEAT to null))
        for (o in offers) items.add(Triple("offer:${o.kind}", o.label, Draw.Icon.CLOCK to o))
        val single = offers.size == 1
        val out = ArrayList<Chip>()
        var x = 0f
        var y = 0f
        val rowH = S.OFFER_CHIP_HEIGHT.toFloat()
        for ((id, words, iconOffer) in items) {
            val (icon, offer) = iconOffer
            val style = if (offer != null) pills.offer else pills.set
            val cw = minOf(width, style.width(words, left = icon))
            if (x > 0f && x + cw > width) { x = 0f; y += rowH + CHIP_ROW_GAP }
            val ch = style.height
            val r = RectF(x, y + (rowH - ch) / 2f, x + cw, y + (rowH - ch) / 2f + ch)
            // The line beside the chip only when there is one offer and room for it on the row.
            val n = if (offer != null && single) offer.note.takeIf { x + cw + S.OFFER_GAP + note.advance(it) <= width } else null
            out.add(Chip(id, words, icon, offer, r, n))
            x += cw + S.OFFER_GAP + (n?.let { note.advance(it) + S.OFFER_GAP } ?: 0f)
        }
        return out
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(w, h)
        val g = geometry(w, h)
        geo = g
        val r = fieldTextRect(g)
        input.measure(MeasureSpec.makeMeasureSpec(r.width().toInt(), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(r.height().toInt(), MeasureSpec.EXACTLY))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val g = geometry(r - l, b - t)
        geo = g
        val f = fieldTextRect(g)
        input.layout(f.left.toInt(), f.top.toInt(), f.left.toInt() + input.measuredWidth, f.top.toInt() + input.measuredHeight)
    }

    /** The EditText's box: inside the field's 4 px outline and its padding. */
    private fun fieldTextRect(g: Geo): RectF {
        val o = S.FIELD_OUTLINE.toFloat()
        val p = S.FIELD_PADDING
        val top = if (optionsOpen) S.FIELD_ONE_LINE_TOP_PADDING else p.top
        val r = RectF(g.field.left + o + p.left, g.field.top + o + top, g.field.right - o - p.right, g.field.bottom - o - p.bottom)
        if (optionsOpen) r.bottom = r.top + T.SHEET_FIELD.line
        return r
    }

    // ------------------------------------------------------------- drawing

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = question != null

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean = tapper.onTouch(event)

    override fun dispatchDraw(canvas: Canvas) {
        if (closing) return
        targets.clear()
        // Options and chips change without a layout pass: lay the EditText out again if its box moved.
        val g = geometry(width, height)
        if (geo?.field != g.field && !warming) requestLayout()
        geo = g
        canvas.drawColor(C.SCRIM)
        targets.add("scrim", RectF(0f, 0f, width.toFloat(), height.toFloat())) { listener?.onCancel() }
        val sheet = g.sheet
        Draw.shadow(canvas, sheet.left, sheet.top, sheet.width().toInt(), sheet.height().toInt(), S.SHEET_CORNER.toFloat())
        fill.color = C.PAPER
        canvas.drawRoundRect(sheet, S.SHEET_CORNER.toFloat(), S.SHEET_CORNER.toFloat(), fill)
        targets.add("sheet", sheet) {}

        val cl = contentLeft(sheet)
        val cr = contentRight(sheet)
        val titleWords = Tokens.Words.longDate(Format.weekday(day.dayOfWeek), Format.monthName(day.month), day.dayOfMonth)
        canvas.drawTextCss(titleWords, cl, title.baselineIn(sheet.top + S.SHEET_PADDING.top, T.SHEET_TITLE.line), title)

        // The field: white, a 4 px green-2 outline, corner 20. The EditText draws the words.
        Draw.outlinedRound(canvas, g.field, S.FIELD_CORNER.toFloat(), C.FIELD, C.GREEN_2, S.FIELD_OUTLINE.toFloat())
        targets.add("field", g.field) { if (optionsOpen) fewerOptions() else showKeyboard() }

        if (optionsOpen) drawOptions(canvas, cl, g.field.bottom + S.OPTIONS_TOP, cr - cl) else drawChips(canvas, g)
        drawActions(canvas, cl, g.actionsTop, cr)

        super.dispatchDraw(canvas)
        question?.let { drawQuestion(canvas, it) }
    }

    private fun drawChips(canvas: Canvas, g: Geo) {
        for (c in g.chips) {
            val style = if (c.offer != null) pills.offer else pills.set
            val r = style.draw(canvas, c.label, c.rect.left, c.rect.top, c.rect.width(), left = c.icon)
            val offer = c.offer
            if (offer != null) {
                targets.add(c.id, r) { take(offer.kind) }
            } else {
                targets.add(c.id, r) { moreOptions() }
            }
            c.note?.let { n ->
                val line = T.OFFER_NOTE.line
                canvas.drawTextCss(n, c.rect.right + S.OFFER_GAP, note.baselineIn(c.rect.centerY() - line / 2f, line), note)
            }
        }
    }

    /** Erase (when editing), More or Fewer options, then Cancel and Save at the right. */
    private fun drawActions(canvas: Canvas, left: Float, top: Float, right: Float) {
        val q = pills.quiet
        val toggle = if (optionsOpen) Tokens.Words.FEWER_OPTIONS else Tokens.Words.MORE_OPTIONS
        val toggleIconL = if (optionsOpen) Draw.Icon.UP else null
        val toggleIconR = if (optionsOpen) null else Draw.Icon.DOWN
        val saveW = pills.green.width(Tokens.Words.SAVE)
        val cancelW = q.width(Tokens.Words.CANCEL)
        val eraseW = if (editing != null) pills.danger.width(Tokens.Words.ERASE) else 0f
        val toggleW = q.width(toggle, toggleIconL, toggleIconR)
        val count = if (editing != null) 4 else 3
        // The 18 px gaps close up to fit the four buttons of the edit sheet on the tall hang.
        val total = saveW + cancelW + eraseW + toggleW
        val gap = minOf(S.ACTIONS_GAP.toFloat(), maxOf(8f, (right - left - total) / count))
        var x = left
        if (editing != null) {
            val r = pills.danger.draw(canvas, Tokens.Words.ERASE, x, top)
            targets.add("erase", r) { askErase() }
            x = r.right + gap
        }
        val tr = q.draw(canvas, toggle, x, top, left = toggleIconL, right = toggleIconR)
        targets.add(if (optionsOpen) "fewer" else "more", tr) { if (optionsOpen) fewerOptions() else moreOptions() }
        val sx = right - saveW
        val empty = text.isBlank()
        if (empty) canvas.saveLayerAlpha(RectF(sx, top, right, top + S.PILL_HEIGHT), (255 * DISABLED_ALPHA).toInt())
        val sr = pills.green.draw(canvas, Tokens.Words.SAVE, sx, top)
        if (empty) canvas.restore()
        targets.add("save", sr) { save() }
        val cr = q.draw(canvas, Tokens.Words.CANCEL, sx - gap - cancelW, top)
        targets.add("cancel", cr) { listener?.onCancel() }
    }

    // -------------------------------------------------------------- options

    /** The Time, Days and Repeats rows. Wide: label beside the pills. Tall: label above them. */
    private fun drawOptions(canvas: Canvas, left: Float, top: Float, width: Float) {
        val isTall = tall
        val cx = if (isTall) left else left + S.OPTION_LABEL_COLUMN + S.OPTION_LABEL_GAP
        val cw = left + width - cx
        var y = top
        fun row(name: String, content: (Float) -> Float) {
            val labelLine = if (isTall) T.OPTION_LABEL_TALL.line else T.OPTION_LABEL.line
            canvas.drawTextCss(name, left, label.baselineIn(y, labelLine), label)
            val contentTop = if (isTall) y + labelLine + S.OPTION_LABEL_GAP_TALL else y
            val bottom = content(contentTop)
            y = maxOf(bottom, y + labelLine) + S.OPTIONS_ROW_GAP
        }
        row(Tokens.Words.TIME) { t ->
            val t0 = time
            val second = t0?.let { Format.longTime(it) } ?: Tokens.Words.PICK_A_TIME
            var b = seg(canvas, cx, t, cw, listOf(Tokens.Words.NO_TIME, second), if (t0 == null) 0 else 1, listOf("time:none", "time:pick")) {
                if (it == 0) setTime(null) else pickTime()
            }
            if (t0 != null) b = picker(canvas, cx, b + S.PICKER_TOP, cw, t0)
            b
        }
        row(Tokens.Words.DAYS) { t ->
            val e = end
            var b = seg(canvas, cx, t, cw, listOf(Tokens.Words.ONE_DAY, Tokens.Words.MORE_THAN_ONE_DAY), if (e == null) 0 else 1, listOf("days:one", "days:more")) {
                if (it == 0) setEnd(null) else if (end == null) setEnd(day.plusDays(1))
            }
            if (e != null) b = throughRow(canvas, cx, b + S.THROUGH_TOP, e)
            b
        }
        row(Tokens.Words.REPEATS) { t ->
            val all = listOf(Repeat.NONE, Repeat.WEEK, Repeat.TWO_WEEKS, Repeat.MONTH, Repeat.YEAR)
            var b = seg(canvas, cx, t, cw, all.map { repeatWord(it) }, all.indexOf(repeat), all.map { "repeat:${it.wire}" }) {
                setRepeat(all[it])
            }
            Format.repeatCaption(repeat, editing?.start ?: day)?.let { words ->
                val top = b + S.OPTION_CAPTION_TOP
                canvas.drawTextCss(words, cx, caption.baselineIn(top, T.OPTION_CAPTION.line), caption)
                b = top + T.OPTION_CAPTION.line
            }
            b
        }
    }

    /** A row of option pills that wraps, 12 px apart. Returns the y under it. */
    private fun seg(canvas: Canvas, x0: Float, y0: Float, width: Float, words: List<String>, on: Int, ids: List<String>, tap: (Int) -> Unit): Float {
        var x = x0
        var y = y0
        val gap = S.OPTION_PILL_GAP.toFloat()
        words.forEachIndexed { i, w ->
            val style = if (i == on) pills.optionOn else pills.option
            val pw = style.width(w)
            if (x > x0 && x + pw > x0 + width) { x = x0; y += style.height + gap }
            val r = style.draw(canvas, w, x, y)
            targets.add(ids[i], r) { tap(i) }
            x += pw + gap
        }
        return y + S.OPTION_PILL_HEIGHT
    }

    /** Hours 1 to 12, minutes and −5 / +5, AM and PM: three grids that wrap. Returns the y under them. */
    private fun picker(canvas: Canvas, x0: Float, y0: Float, width: Float, minutes: Int): Float {
        val h24 = minutes / 60
        val min = minutes % 60
        val pm = h24 >= 12
        val h12 = if (h24 % 12 == 0) 12 else h24 % 12
        val k = S.PICKER_KEY_HEIGHT.toFloat()
        val gap = S.PICKER_KEY_GAP.toFloat()
        val apCols = if (tall) 2 else 1
        class Group(val cols: Int, val keyW: Float, val keys: List<Triple<String, Boolean, Pair<String, () -> Unit>>>) {
            val rows = (keys.size + cols - 1) / cols
            val w = cols * keyW + (cols - 1) * gap
            val h = rows * k + (rows - 1) * gap
        }
        fun at(hour12: Int, minute: Int, isPm: Boolean) = ((hour12 % 12) + if (isPm) 12 else 0) * 60 + minute
        val hours = Group(S.PICKER_HOUR_COLUMNS, S.PICKER_HOUR_WIDTH.toFloat(), (1..12).map { hr ->
            Triple(hr.toString(), hr == h12, "hour:$hr" to { setTime(at(hr, min, pm)) })
        })
        val minuteKeys = Tokens.Words.PICKER_MINUTES.mapIndexed { i, w ->
            when (i) {
                in 0..3 -> Triple(w, min == i * 15, "min:${i * 15}" to { setTime(at(h12, i * 15, pm)) })
                4 -> Triple(w, false, "min:-5" to { setTime(at(h12, (min + 55) % 60, pm)) })
                else -> Triple(w, false, "min:+5" to { setTime(at(h12, (min + 5) % 60, pm)) })
            }
        }
        val mins = Group(S.PICKER_MINUTE_COLUMNS, S.PICKER_KEY_WIDTH.toFloat(), minuteKeys)
        val ap = Group(apCols, S.PICKER_KEY_WIDTH.toFloat(), listOf(
            Triple(Tokens.Words.AM, !pm, "am" to { setTime(at(h12, min, false)) }),
            Triple(Tokens.Words.PM, pm, "pm" to { setTime(at(h12, min, true)) }),
        ))
        var x = x0
        var y = y0
        var rowH = 0f
        for (g in listOf(hours, mins, ap)) {
            if (x > x0 && x + g.w > x0 + width) { x = x0; y += rowH + S.PICKER_GROUP_GAP_Y; rowH = 0f }
            g.keys.forEachIndexed { i, (w, on, idAction) ->
                val kx = x + (i % g.cols) * (g.keyW + gap)
                val ky = y + (i / g.cols) * (k + gap)
                val r = (if (on) pills.keyOn else pills.key).draw(canvas, w, kx, ky, g.keyW)
                targets.add(idAction.first, r) { idAction.second() }
            }
            x += g.w + S.PICKER_GROUP_GAP_X
            rowH = maxOf(rowH, g.h)
        }
        return y + rowH
    }

    /** "Through", ‹, "Sunday, December 27", ›. One day at a time, from the day after to 31 days out. */
    private fun throughRow(canvas: Canvas, x0: Float, y0: Float, e: LocalDate): Float {
        val b = S.ARROW_BUTTON.toFloat()
        val gap = S.THROUGH_GAP.toFloat()
        var x = x0
        val word = Tokens.Words.THROUGH
        canvas.drawTextCss(word, x, through.baselineIn(y0 + (b - T.THROUGH.line) / 2f, T.THROUGH.line), through)
        x += through.advance(word) + gap
        val prev = RectF(x, y0, x + b, y0 + b)
        round(canvas, prev, Draw.Icon.PREV)
        targets.add("through:prev", prev) { end?.let { if (it > day.plusDays(1)) setEnd(it.minusDays(1)) } }
        x += b + gap
        val words = Tokens.Words.longDate(Format.weekday(e.dayOfWeek), Format.monthName(e.month), e.dayOfMonth)
        val dw = maxOf(S.THROUGH_DATE_MIN_WIDTH.toFloat(), throughDate.advance(words))
        canvas.drawTextCss(words, x + (dw - throughDate.advance(words)) / 2f, throughDate.baselineIn(y0 + (b - T.THROUGH_DATE.line) / 2f, T.THROUGH_DATE.line), throughDate)
        x += dw + gap
        val next = RectF(x, y0, x + b, y0 + b)
        round(canvas, next, Draw.Icon.NEXT)
        targets.add("through:next", next) { end?.let { if (it < day.plusDays(MAX_RUN_DAYS)) setEnd(it.plusDays(1)) } }
        return y0 + b
    }

    private fun round(canvas: Canvas, r: RectF, icon: Draw.Icon) {
        Draw.outlinedRound(canvas, r, r.width() / 2f, C.CELL, C.RULE, S.BUTTON_OUTLINE.toFloat())
        val i = S.ROUND_ICON.toFloat()
        Draw.icon(canvas, icon, r.left + (r.width() - i) / 2f, r.top + (r.height() - i) / 2f, i, C.INK)
    }

    // ------------------------------------------------------------- question

    /**
     * Not in the mock: Erase asks once, on a card of the sheet's own parts over a second scrim.
     * The question in the sheet title's type, then Keep it and the erase choices at the right.
     */
    private fun drawQuestion(canvas: Canvas, q: Question) {
        val w = width.toFloat()
        val h = height.toFloat()
        canvas.drawColor(C.SCRIM)
        targets.add("question-scrim", RectF(0f, 0f, w, h)) { question = null; invalidate() }
        val pad = S.SHEET_PADDING
        val cardW = minOf(QUESTION_WIDTH.toFloat(), w - 2 * S.TALL_SHEET_LEFT)
        val inner = cardW - pad.left - pad.right
        val words = if (q == Question.PLAIN) Tokens.Words.ERASE_PLAIN_QUESTION else Tokens.Words.ERASE_REPEATING_QUESTION
        val block = layoutText(listOf(Run(words, title)), inner, QUESTION_LINE, title)
        val cardH = pad.top + block.height + QUESTION_GAP + S.PILL_HEIGHT + pad.bottom
        val left = (w - cardW) / 2f
        val top = (h - cardH) / 2f
        val card = RectF(left, top, left + cardW, top + cardH)
        Draw.shadow(canvas, left, top, cardW.toInt(), cardH.toInt(), S.SHEET_CORNER.toFloat())
        fill.color = C.PAPER
        canvas.drawRoundRect(card, S.SHEET_CORNER.toFloat(), S.SHEET_CORNER.toFloat(), fill)
        targets.add("question", card) {}
        block.draw(canvas, left + pad.left, top + pad.top)
        val by = top + pad.top + block.height + QUESTION_GAP
        val gap = S.ACTIONS_GAP.toFloat()
        val id = editing?.id ?: return
        val choices: List<Triple<String, String, () -> Unit>> = if (q == Question.PLAIN) {
            listOf(Triple("erase-yes", Tokens.Words.ERASE) { listener?.onErase(id, null) })
        } else {
            listOf(
                Triple("just-this-day", Tokens.Words.JUST_THIS_DAY) { listener?.onErase(id, day) },
                Triple("every-time", Tokens.Words.EVERY_TIME) { listener?.onErase(id, null) },
            )
        }
        var x = card.right - pad.right
        for ((cid, word, action) in choices.reversed()) {
            val cw = pills.danger.width(word)
            x -= cw
            val r = pills.danger.draw(canvas, word, x, by)
            targets.add(cid, r, action)
            x -= gap
        }
        val kw = pills.quiet.width(Tokens.Words.KEEP_IT)
        val r = pills.quiet.draw(canvas, Tokens.Words.KEEP_IT, x - kw, by)
        targets.add("keep", r) { question = null; invalidate() }
    }

    companion object {
        /** docs/design.md: offers come 300 ms after the last key. */
        const val OFFER_DELAY_MS = 300L
        /** docs/architecture.md "Plans": a plan is at most 120 characters, counted in code points as the store counts them. */
        const val MAX_TEXT = 120

        /** Like InputFilter.LengthFilter, but an emoji counts once. Cuts what is typed or pasted to what still fits. */
        fun codePointLimit(max: Int) = InputFilter { src, start, end, dest, dstart, dend ->
            val have = Character.codePointCount(dest, 0, dstart) + Character.codePointCount(dest, dend, dest.length)
            val room = max - have
            val adding = Character.codePointCount(src, start, end)
            when {
                adding <= room -> null
                room <= 0 -> ""
                else -> src.subSequence(start, Character.offsetByCodePoints(src, start, room))
            }
        }
        const val MAX_RUN_DAYS = 31L
        /** The sheet keeps this far above the keyboard, as the mock's wide sheet does (44 px). */
        const val KEYBOARD_GAP = 44
        const val CHIP_ROW_GAP = 12
        /** Save with no words yet, drawn as the mock draws a step not reached. */
        const val DISABLED_ALPHA = Tokens.Size.CONNECT_STEP_OFF_ALPHA
        // The Erase question card.
        const val QUESTION_WIDTH = 1000
        const val QUESTION_LINE = 54f * 1.1f
        const val QUESTION_GAP = 36

        /** The pill words for a repeat: "Every week". */
        fun repeatWord(r: Repeat): String = when (r) {
            Repeat.NONE -> Tokens.Words.NEVER
            Repeat.WEEK -> Tokens.Words.EVERY_WEEK
            Repeat.TWO_WEEKS -> Tokens.Words.EVERY_2_WEEKS
            Repeat.MONTH -> Tokens.Words.EVERY_MONTH
            Repeat.YEAR -> Tokens.Words.EVERY_YEAR
        }
    }
}
