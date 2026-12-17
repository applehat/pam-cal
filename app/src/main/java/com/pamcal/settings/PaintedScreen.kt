package com.pamcal.settings

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import com.pamcal.ui.Draw
import com.pamcal.ui.Tokens
import com.pamcal.ui.advance
import com.pamcal.ui.baselineIn
import com.pamcal.ui.drawTextCss
import com.pamcal.ui.textPaint

/**
 * Base of the two screens. They draw themselves in real pixels, the way the
 * home screen does, and keep a list of the tap targets they drew. Wider than
 * tall is the wide hang.
 */
abstract class PaintedScreen(context: Context) : View(context) {

    enum class Style { QUIET, CHOSEN, GOLD, GREEN, DANGER }

    /** Painted under everything; null leaves the view see-through (the confirm sheet's scrim). */
    protected open val paperColor: Int? get() = Tokens.Color.PAPER

    private class Hit(val rect: RectF, val repeat: Boolean, val action: () -> Unit)

    private val hits = ArrayList<Hit>()
    private var down: RectF? = null
    private val handler = Handler(Looper.getMainLooper())
    private val paints = HashMap<Pair<Tokens.Type, Int>, Paint>()

    protected open val tall: Boolean get() = height > width

    /** Everything the screen shows. Taps are registered by [pill] and [tap] while it runs. */
    protected abstract fun paintScreen(c: Canvas, w: Int, h: Int)

    final override fun onDraw(c: Canvas) {
        hits.clear()
        written.clear()
        paperColor?.let { c.drawColor(it) }
        paintScreen(c, width, height)
    }

    // ------------------------------------------------------------- drawing

    protected fun paint(type: Tokens.Type, color: Int, size: Float = type.size): Paint =
        if (size == type.size) paints.getOrPut(type to color) { textPaint(context, type, color) } else textPaint(context, type, color, size)

    /** One line of text, its line box starting at [top]. Returns its width. */
    protected fun text(c: Canvas, s: String, x: Float, top: Float, type: Tokens.Type, color: Int, size: Float = type.size): Float {
        val p = paint(type, color, size)
        val lh = if (size == type.size) type.line else type.line * size / type.size
        c.drawTextCss(s, x, p.baselineIn(top, lh), p)
        written.add(s)
        return p.advance(s)
    }

    protected fun width(s: String, type: Tokens.Type, size: Float = type.size): Float = paint(type, 0, size).advance(s)

    protected fun textRight(c: Canvas, s: String, right: Float, top: Float, type: Tokens.Type, color: Int) {
        text(c, s, right - width(s, type), top, type, color)
    }

    /** Text centered on [cx] inside a box [top] to [top] + [boxHeight]. */
    protected fun textCentered(c: Canvas, s: String, cx: Float, top: Float, boxHeight: Float, type: Tokens.Type, color: Int, size: Float = type.size) {
        val p = paint(type, color, size)
        val lh = if (size == type.size) type.line else type.line * size / type.size
        val base = p.baselineIn(top + (boxHeight - lh) / 2f, lh)
        c.drawTextCss(s, cx - p.advance(s) / 2f, base, p)
    }

    /** Greedy wrap at spaces. Never shrinks the text. */
    protected fun wrap(s: String, type: Tokens.Type, maxWidth: Float): List<String> {
        val p = paint(type, 0)
        val lines = ArrayList<String>()
        var line = ""
        for (word in s.split(' ')) {
            val trial = if (line.isEmpty()) word else "$line $word"
            if (line.isNotEmpty() && p.advance(trial) > maxWidth) {
                lines.add(line)
                line = word
            } else line = trial
        }
        if (line.isNotEmpty()) lines.add(line)
        return lines
    }

    /** A pill. [rect] is its box; it is also its tap target. */
    protected fun pill(
        c: Canvas, rect: RectF, label: String, style: Style, type: Tokens.Type = Tokens.Text.OPTION_PILL,
        icon: Draw.Icon? = null, repeat: Boolean = false, corner: Float? = null, action: () -> Unit,
    ) {
        val r = corner ?: (rect.height() / 2f)
        val ink = when (style) {
            Style.QUIET -> Tokens.Color.INK
            Style.DANGER -> Tokens.Color.CLAY
            Style.CHOSEN, Style.GREEN -> Tokens.Color.CREAM
            Style.GOLD -> Tokens.Color.INK
        }
        when (style) {
            Style.QUIET -> Draw.outlinedRound(c, rect, r, Tokens.Color.CELL, Tokens.Color.RULE, Tokens.Size.BUTTON_OUTLINE.toFloat())
            Style.DANGER -> Draw.outlinedRound(c, rect, r, Tokens.Color.CELL, Tokens.Color.DANGER_OUTLINE, Tokens.Size.BUTTON_OUTLINE.toFloat())
            Style.CHOSEN, Style.GREEN -> Draw.outlinedRound(c, rect, r, Tokens.Color.GREEN_2, Tokens.Color.GREEN_2, 0f)
            Style.GOLD -> Draw.outlinedRound(c, rect, r, Tokens.Color.GOLD, Tokens.Color.GOLD, 0f)
        }
        if (down == rect) {
            c.drawRoundRect(rect, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x1F000000 })
        }
        val tw = width(label, type)
        val iw = if (icon != null) Tokens.Size.PILL_ICON + Tokens.Size.PILL_ICON_GAP else 0
        var x = rect.centerX() - (tw + iw) / 2f
        if (icon != null) {
            Draw.icon(c, icon, x, rect.centerY() - Tokens.Size.PILL_ICON / 2f, Tokens.Size.PILL_ICON.toFloat(), ink)
            x += iw
        }
        textCentered(c, label, x + tw / 2f, rect.top, rect.height(), type, ink)
        tap(rect, repeat, action)
    }

    /** A chevron pointing up or down, for the steppers. */
    protected fun chevron(c: Canvas, box: RectF, up: Boolean, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 7f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; this.color = color
        }
        val hw = 22f
        val hh = 11f
        val cx = box.centerX()
        val cy = box.centerY()
        val path = Path()
        if (up) { path.moveTo(cx - hw, cy + hh); path.lineTo(cx, cy - hh); path.lineTo(cx + hw, cy + hh) }
        else { path.moveTo(cx - hw, cy - hh); path.lineTo(cx, cy + hh); path.lineTo(cx + hw, cy - hh) }
        c.drawPath(path, p)
    }

    protected fun tap(rect: RectF, repeat: Boolean = false, action: () -> Unit) {
        hits.add(Hit(RectF(rect), repeat, action))
    }

    /** The tap targets drawn last, for tests. */
    val targets: List<RectF> get() = hits.map { it.rect }

    /** Every line [text] wrote in the last draw, for tests. */
    val written = ArrayList<String>()

    protected fun isDown(r: RectF) = down == r

    protected fun rule(c: Canvas, left: Float, right: Float, y: Float) {
        c.drawRect(left, y, right, y + 2f, Paint().apply { color = Tokens.Color.RULE })
    }

    // --------------------------------------------------------------- touch

    private var repeating: Runnable? = null

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val hit = hits.lastOrNull { it.rect.contains(e.x, e.y) } ?: return true
                down = hit.rect
                invalidate()
                if (hit.repeat) {
                    hit.action()
                    val again = object : Runnable {
                        override fun run() {
                            hit.action()
                            handler.postDelayed(this, REPEAT_MS)
                        }
                    }
                    repeating = again
                    handler.postDelayed(again, REPEAT_AFTER_MS)
                }
            }
            MotionEvent.ACTION_UP -> {
                val rect = down
                stopRepeat()
                down = null
                invalidate()
                if (rect != null && rect.contains(e.x, e.y)) {
                    hits.lastOrNull { it.rect == rect && !it.repeat }?.action?.invoke()
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                stopRepeat()
                down = null
                invalidate()
            }
        }
        return true
    }

    private fun stopRepeat() {
        repeating?.let { handler.removeCallbacks(it) }
        repeating = null
    }

    override fun onDetachedFromWindow() {
        stopRepeat()
        super.onDetachedFromWindow()
    }

    private companion object {
        const val REPEAT_AFTER_MS = 450L
        const val REPEAT_MS = 110L
    }
}
