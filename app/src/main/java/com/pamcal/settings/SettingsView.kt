package com.pamcal.settings

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.pamcal.Hang
import com.pamcal.core.ComingUp
import com.pamcal.core.Format
import com.pamcal.core.ScreenRest
import com.pamcal.ui.Draw
import com.pamcal.ui.Tokens
import java.time.DayOfWeek

/**
 * The Settings screen, in both hangs. Cream paper, Fraunces title, Figtree
 * option pills like the write sheet's. Wide puts each label beside its pills;
 * tall puts the label above them. Real pixels, text never shrinks, every tap
 * target at least 88 px.
 *
 * The rows are taller than the glass, so the screen scrolls ([SettingsScroll]); the title and
 * "Back to the calendar" stay at the top while it does. [setViewport] tells it the size of the
 * glass, which decides wide or tall; its own height is the height of all the rows.
 */
class SettingsView(context: Context) : PaintedScreen(context) {

    var weekStart: DayOfWeek = DayOfWeek.SUNDAY
    var showHolidays: Boolean = true
    var seasonalLooks: Boolean = true
    /** How far ahead Coming up looks. */
    var comingUp: ComingUp.Span = ComingUp.Span.DEFAULT
    /** The "How it hangs" choice. The layout itself follows the view's own size. */
    var hang: Hang = Hang.AUTOMATIC
    var brightness: Int = 3
    var startupSong: Boolean = true
    /** Music stream volume, 1 to 5 (sound/Volume). */
    var volume: Int = 3
    var dateLine: String = ""
    var clockLooksWrong: Boolean = false
    var version: String = ""
    /** At night, Night is from, When left alone. */
    var rest: ScreenRest.RestSettings = ScreenRest.RestSettings.DEFAULT

    /** False when nothing on the frame can open Android's Settings: the whole row is left out. */
    var showAndroidSettings: Boolean = true
    /** A plain line that replaces the note when Android settings could not be opened. */
    var androidSettingsNote: String? = null
    var onAndroidSettings: () -> Unit = {}

    var onBack: () -> Unit = {}
    var onSetDate: () -> Unit = {}
    var onWeekStart: (DayOfWeek) -> Unit = {}
    var onHolidays: (Boolean) -> Unit = {}
    var onSeasonalLooks: (Boolean) -> Unit = {}
    var onComingUp: (ComingUp.Span) -> Unit = {}
    var onHang: (Hang) -> Unit = {}
    var onBrightness: (Int) -> Unit = {}
    var onStartupSong: (Boolean) -> Unit = {}
    var onVolume: (Int) -> Unit = {}
    var onAtNight: (ScreenRest.AtNight) -> Unit = {}
    var onNightStart: (Int) -> Unit = {}
    var onNightEnd: (Int) -> Unit = {}
    var onLeftAlone: (ScreenRest.LeftAlone) -> Unit = {}
    var onRestart: () -> Unit = {}
    var onTurnOff: () -> Unit = {}

    /** The rows, top to bottom. "Night is from" shows only when the screen rests at night. */
    enum class Row { DATE, WEEK, HOLIDAYS, COMING_UP, HANG, BRIGHTNESS, AT_NIGHT, NIGHT_FROM, LEFT_ALONE, SONG, ANDROID, RESTART, TURN_OFF }

    private val T = Tokens.Text
    private val C = Tokens.Color

    // ------------------------------------------------------------ the glass

    private var viewW = 0
    private var viewH = 0

    /** The size of the glass the screen scrolls in. */
    fun setViewport(w: Int, h: Int) {
        if (w == viewW && h == viewH) return
        viewW = w
        viewH = h
    }

    override val tall: Boolean get() = if (viewW > 0 && viewH > 0) viewH > viewW else height > width

    /** How far the screen is scrolled: the title and the back button are drawn this far down. */
    var scrollTop: Float = 0f
        set(value) { if (field != value) { field = value; invalidate() } }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) MeasureSpec.getSize(heightMeasureSpec)
        else maxOf(viewH, contentHeight().toInt())
        setMeasuredDimension(w, h)
    }

    // --------------------------------------------------------------- layout

    private val pad = 64f
    private val labelW = 410f
    private val headerH get() = if (tall) 190f else 136f
    private val first get() = if (tall) 215f else 160f
    private val moreGap get() = if (tall) 44f else 36f

    /** The rows shown now. */
    fun rows(): List<Row> = Row.values().filter {
        when (it) {
            Row.NIGHT_FROM -> rest.atNight != ScreenRest.AtNight.STAY_ON
            Row.ANDROID -> showAndroidSettings
            else -> true
        }
    }

    private fun rowHeight(r: Row): Float {
        if (!tall) return 114f
        return when (r) {
            Row.DATE -> 270f
            Row.SONG -> 300f
            Row.ANDROID -> 250f
            Row.LEFT_ALONE -> if (fitsOneLine(leftAloneLabels())) 190f else 300f
            Row.RESTART, Row.TURN_OFF -> 190f
            else -> 190f
        }
    }

    private val moreRow: Row? get() = rows().firstOrNull { it == Row.ANDROID || it == Row.RESTART }

    /** Where [r] starts, from the top of the screen (not of the glass). Null when it is not shown. */
    fun rowTop(r: Row): Float? {
        var y = first
        for (row in rows()) {
            if (row == moreRow) y += moreGap
            if (row == r) return y
            y += rowHeight(row)
        }
        return null
    }

    private fun rowsBottom(): Float {
        val last = rows().last()
        return rowTop(last)!! + rowHeight(last)
    }

    /** All the rows and the version line under them. */
    fun contentHeight(): Float = rowsBottom() + 40f + T.CONNECT_KEY.line + 40f

    private fun leftAloneLabels() = listOf(Words.STAY_BRIGHT, Words.DIM_AFTER_15, Words.DIM_AFTER_60)

    private fun choiceWidth(label: String) = pillWidth(label, T.OPTION_PILL, Tokens.Size.OPTION_PILL_PADDING.toFloat(), min = 150f)

    private fun fitsOneLine(labels: List<String>): Boolean {
        val w = if (viewW > 0) viewW.toFloat() else width.toFloat()
        val room = w - 2 * pad - (if (tall) 0f else labelW)
        return labels.sumOf { choiceWidth(it).toDouble() } + Tokens.Size.OPTION_PILL_GAP * (labels.size - 1) <= room
    }

    // -------------------------------------------------------------- drawing

    override fun paintScreen(c: Canvas, w: Int, h: Int) {
        val right = w - pad

        fun label(s: String, y: Float, rh: Float) {
            if (tall) text(c, s, pad, y, T.OPTION_LABEL_TALL, C.INK)
            else text(c, s, pad, y + (rh - 88f) / 2f, T.OPTION_LABEL, C.INK)
        }

        /** Where the pills of a row start: (x, top). */
        fun pillsAt(y: Float, rh: Float): Pair<Float, Float> =
            if (tall) Pair(pad, y + 36f + 18f) else Pair(pad + labelW, y + (rh - Tokens.Size.PILL_HEIGHT) / 2f)

        fun rowRule(y: Float, rh: Float) = rule(c, pad, right, y + rh - (if (tall) 24f else 1f))

        for (row in rows()) {
            val y = rowTop(row)!!
            val rh = rowHeight(row)
            if (row == moreRow) {
                val ry = y - 22f
                c.drawRect(pad, ry, right, ry + 4f, Paint().apply { color = C.INK_FAINT })
                label(Words.MORE, y, rh)
            }
            val (x, py) = pillsAt(y, rh)
            when (row) {
                Row.DATE -> {
                    label(Words.DATE_AND_TIME, y, rh)
                    val pw = pillWidth(Words.SET_THE_DATE, T.BUTTON, Tokens.Size.PILL_PADDING.toFloat())
                    pill(c, RectF(x, py, x + pw, py + 88f), Words.SET_THE_DATE, if (clockLooksWrong) Style.GOLD else Style.QUIET, T.BUTTON, action = { onSetDate() })
                    val cx = if (tall) x else x + pw + 32f
                    val cy = if (tall) py + 88f + 14f else py + (88f - 36f) / 2f - (if (clockLooksWrong) 20f else 0f)
                    text(c, dateLine, cx, cy, T.PANEL_MONTH_YEAR, C.INK_2)
                    if (clockLooksWrong) text(c, Words.CLOCK_LOOKS_WRONG, cx, cy + 40f, T.PANEL_MONTH_YEAR, C.CLAY)
                }
                Row.WEEK -> {
                    label(Words.WEEK_STARTS_ON, y, rh)
                    choices(c, Pair(x, py), listOf(
                        Triple("Sunday", weekStart == DayOfWeek.SUNDAY) { onWeekStart(DayOfWeek.SUNDAY) },
                        Triple("Monday", weekStart == DayOfWeek.MONDAY) { onWeekStart(DayOfWeek.MONDAY) },
                        Triple("Saturday", weekStart == DayOfWeek.SATURDAY) { onWeekStart(DayOfWeek.SATURDAY) },
                    ))
                }
                Row.HOLIDAYS -> {
                    // Printed holidays, and beside them Seasonal looks: both are On / Off, so they share
                    // a row. Wide puts the second label and its pills after the first pair, tall puts
                    // it in the right half.
                    label(Words.HOLIDAYS, y, rh)
                    val holidaysEnd = choices(c, Pair(x, py), listOf(
                        Triple(Words.ON, showHolidays) { onHolidays(true) },
                        Triple(Words.OFF, !showHolidays) { onHolidays(false) },
                    ))
                    val looks = listOf(
                        Triple(Words.ON, seasonalLooks) { onSeasonalLooks(true) },
                        Triple(Words.OFF, !seasonalLooks) { onSeasonalLooks(false) },
                    )
                    if (tall) {
                        val half = pad + (right - pad) / 2f + 16f
                        text(c, Words.SEASONAL_LOOKS, half, y, T.OPTION_LABEL_TALL, C.INK)
                        choices(c, Pair(half, py), looks)
                    } else {
                        val lx = holidaysEnd + 96f
                        text(c, Words.SEASONAL_LOOKS, lx, y + (rh - 88f) / 2f, T.OPTION_LABEL, C.INK)
                        choices(c, Pair(lx + width(Words.SEASONAL_LOOKS, T.OPTION_LABEL) + 40f, py), looks)
                    }
                }
                Row.COMING_UP -> {
                    label(Words.COMING_UP_SHOWS, y, rh)
                    choices(c, Pair(x, py), listOf(
                        Triple(Words.ONE_WEEK, comingUp == ComingUp.Span.WEEK) { onComingUp(ComingUp.Span.WEEK) },
                        Triple(Words.TWO_WEEKS, comingUp == ComingUp.Span.TWO_WEEKS) { onComingUp(ComingUp.Span.TWO_WEEKS) },
                        Triple(Words.ONE_MONTH, comingUp == ComingUp.Span.MONTH) { onComingUp(ComingUp.Span.MONTH) },
                        Triple(Words.THREE_MONTHS, comingUp == ComingUp.Span.THREE_MONTHS) { onComingUp(ComingUp.Span.THREE_MONTHS) },
                    ))
                }
                Row.HANG -> {
                    label(Words.HANGS, y, rh)
                    choices(c, Pair(x, py), listOf(
                        Triple(Words.AUTOMATIC, hang == Hang.AUTOMATIC) { onHang(Hang.AUTOMATIC) },
                        Triple(Words.WIDE, hang == Hang.WIDE) { onHang(Hang.WIDE) },
                        Triple(Words.TALL, hang == Hang.TALL) { onHang(Hang.TALL) },
                    ))
                }
                Row.BRIGHTNESS -> {
                    label(Words.BRIGHTNESS, y, rh)
                    stepper(c, x, py, Words.DIMMER, brightness, Words.BRIGHTER, { onBrightness((brightness - 1).coerceAtLeast(1)) }, { onBrightness((brightness + 1).coerceAtMost(5)) })
                }
                Row.AT_NIGHT -> {
                    label(Words.AT_NIGHT, y, rh)
                    choices(c, Pair(x, py), listOf(
                        Triple(Words.STAY_ON, rest.atNight == ScreenRest.AtNight.STAY_ON) { onAtNight(ScreenRest.AtNight.STAY_ON) },
                        Triple(Words.DIM, rest.atNight == ScreenRest.AtNight.DIM) { onAtNight(ScreenRest.AtNight.DIM) },
                        Triple(Words.SCREEN_OFF, rest.atNight == ScreenRest.AtNight.OFF) { onAtNight(ScreenRest.AtNight.OFF) },
                    ))
                }
                Row.NIGHT_FROM -> {
                    label(Words.NIGHT_IS_FROM, y, rh)
                    val end = timeStepper(c, x, py, rest.nightStart, { onNightStart(ScreenRest.step(rest.nightStart, -1)) }, { onNightStart(ScreenRest.step(rest.nightStart, 1)) })
                    val tw = width(Words.TO, T.BUTTON)
                    textCentered(c, Words.TO, end + 28f + tw / 2f, py, 88f, T.BUTTON, C.INK_2)
                    timeStepper(c, end + 56f + tw, py, rest.nightEnd, { onNightEnd(ScreenRest.step(rest.nightEnd, -1)) }, { onNightEnd(ScreenRest.step(rest.nightEnd, 1)) })
                }
                Row.LEFT_ALONE -> {
                    label(Words.LEFT_ALONE, y, rh)
                    val items = listOf(
                        Triple(Words.STAY_BRIGHT, rest.leftAlone == ScreenRest.LeftAlone.STAY_BRIGHT) { onLeftAlone(ScreenRest.LeftAlone.STAY_BRIGHT) },
                        Triple(Words.DIM_AFTER_15, rest.leftAlone == ScreenRest.LeftAlone.DIM_15) { onLeftAlone(ScreenRest.LeftAlone.DIM_15) },
                        Triple(Words.DIM_AFTER_60, rest.leftAlone == ScreenRest.LeftAlone.DIM_60) { onLeftAlone(ScreenRest.LeftAlone.DIM_60) },
                    )
                    if (fitsOneLine(leftAloneLabels())) choices(c, Pair(x, py), items)
                    else {
                        choices(c, Pair(x, py), items.take(1))
                        choices(c, Pair(x, py + 88f + 16f), items.drop(1))
                    }
                }
                Row.SONG -> {
                    // On or Off, then Quieter, five steps, Louder for the music stream it plays on.
                    // Wide: all on one line. Tall: the volume pair on a second line under On and Off.
                    label(Words.STARTUP_SONG, y, rh)
                    val end = choices(c, Pair(x, py), listOf(
                        Triple(Words.ON, startupSong) { onStartupSong(true) },
                        Triple(Words.OFF, !startupSong) { onStartupSong(false) },
                    ))
                    val vx = if (tall) x else end + 56f
                    val vy = if (tall) py + 88f + 16f else py
                    stepper(c, vx, vy, Words.QUIETER, volume, Words.LOUDER, { onVolume((volume - 1).coerceAtLeast(1)) }, { onVolume((volume + 1).coerceAtMost(5)) })
                }
                Row.ANDROID -> {
                    val note = androidSettingsNote ?: Words.ANDROID_SETTINGS_NOTE
                    actionRow(c, x, py, right, Words.ANDROID_SETTINGS, note, if (androidSettingsNote != null) C.CLAY else C.INK_2) { onAndroidSettings() }
                }
                Row.RESTART -> {
                    // Tall: no label, so the pill starts at the row's top.
                    actionRow(c, x, if (tall && row != moreRow) y else py, right, Words.RESTART, Words.RESTART_NOTE, C.INK_2) { onRestart() }
                }
                Row.TURN_OFF -> {
                    actionRow(c, x, if (tall && row != moreRow) y else py, right, Words.TURN_OFF, Words.TURN_OFF_NOTE, C.INK_2) { onTurnOff() }
                }
            }
            val next = rows().getOrNull(rows().indexOf(row) + 1)
            if (next != null && next != moreRow) rowRule(y, rh)
        }

        // Version, small, under everything
        text(c, Words.version(version), pad, maxOf(rowsBottom() + 40f, h - 40f - T.CONNECT_KEY.line), T.CONNECT_KEY, C.INK_2)

        // The title and the way back stay at the top of the glass while the rows scroll under them.
        val top = scrollTop
        c.drawRect(0f, top, w.toFloat(), top + headerH, Paint().apply { color = C.PAPER })
        if (top > 0f) rule(c, 0f, w.toFloat(), top + headerH - 2f)
        tap(RectF(0f, top, w.toFloat(), top + headerH)) {}
        val titleTop = top + (if (tall) 64f else 40f)
        text(c, Words.SETTINGS, pad, titleTop, T.CONNECT_TITLE, C.INK)
        val back = pillWidth(Words.BACK, T.BUTTON, Tokens.Size.PILL_PADDING.toFloat(), icon = true)
        pill(c, RectF(right - back, titleTop - 6, right, titleTop - 6 + Tokens.Size.PILL_HEIGHT), Words.BACK, Style.GREEN, T.BUTTON, Draw.Icon.PREV, action = { onBack() })
    }

    /** One quiet pill with a plain note beside it (wide) or under it (tall). Android settings, Restart, Turn off. */
    private fun actionRow(c: Canvas, x: Float, y: Float, right: Float, label: String, note: String, noteColor: Int, action: () -> Unit) {
        val pw = pillWidth(label, T.OPTION_PILL, 28f)
        pill(c, RectF(x, y, x + pw, y + 88f), label, Style.QUIET, T.OPTION_PILL, action = action)
        val lines = wrap(note, T.PANEL_MONTH_YEAR, if (tall) right - pad else right - (x + pw + 32f))
        val lh = T.PANEL_MONTH_YEAR.line
        var ty = if (tall) y + 88f + 14f else y + (88f - lh * lines.size) / 2f
        val tx = if (tall) x else x + pw + 32f
        for (l in lines) { text(c, l, tx, ty, T.PANEL_MONTH_YEAR, noteColor); ty += lh }
    }

    /** A row of option pills. Returns the right edge of the last one. */
    private fun choices(c: Canvas, at: Pair<Float, Float>, items: List<Triple<String, Boolean, () -> Unit>>): Float {
        var end = at.first
        var x = at.first
        val y = at.second
        for ((label, chosen, action) in items) {
            val pw = choiceWidth(label)
            pill(c, RectF(x, y, x + pw, y + 88f), label, if (chosen) Style.CHOSEN else Style.QUIET, T.OPTION_PILL, action = action)
            end = x + pw
            x += pw + Tokens.Size.OPTION_PILL_GAP
        }
        return end
    }

    /** A less pill, five steps of which [level] are lit, a more pill. Brightness and the song's volume. */
    private fun stepper(c: Canvas, x: Float, y: Float, less: String, level: Int, more: String, onLess: () -> Unit, onMore: () -> Unit) {
        val lw = pillWidth(less, T.OPTION_PILL, 28f)
        pill(c, RectF(x, y, x + lw, y + 88f), less, Style.QUIET, T.OPTION_PILL, repeat = false, action = onLess)
        var sx = x + lw + 28f
        val seg = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 1..5) {
            seg.color = if (i <= level) C.GREEN_2 else C.RULE
            c.drawRoundRect(RectF(sx, y + 30f, sx + 44f, y + 58f), 9f, 9f, seg)
            sx += 44f + 10f
        }
        sx += 18f
        val mw = pillWidth(more, T.OPTION_PILL, 28f)
        pill(c, RectF(sx, y, sx + mw, y + 88f), more, Style.QUIET, T.OPTION_PILL, action = onMore)
    }

    /** A round minus, the time written out, a round plus: half an hour a step. Returns the right edge. */
    private fun timeStepper(c: Canvas, x: Float, y: Float, minutes: Int, onEarlier: () -> Unit, onLater: () -> Unit): Float {
        pill(c, RectF(x, y, x + 88f, y + 88f), Words.EARLIER, Style.QUIET, T.SHEET_FIELD, repeat = false, action = onEarlier)
        val slot = width("12:30 AM", T.BUTTON) + 36f
        textCentered(c, Format.longTime(minutes), x + 88f + slot / 2f, y, 88f, T.BUTTON, C.INK)
        val px = x + 88f + slot
        pill(c, RectF(px, y, px + 88f, y + 88f), Words.LATER, Style.QUIET, T.SHEET_FIELD, repeat = false, action = onLater)
        return px + 88f
    }

    private fun pillWidth(label: String, type: Tokens.Type, pad: Float, icon: Boolean = false, min: Float = 120f): Float {
        val extra = if (icon) Tokens.Size.PILL_ICON + Tokens.Size.PILL_ICON_GAP else 0
        return maxOf(min, width(label, type) + extra + pad * 2)
    }
}
