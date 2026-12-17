package com.pamcal.settings

import android.content.Context
import android.graphics.Canvas
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import com.pamcal.ui.Draw
import com.pamcal.ui.Tokens
import com.pamcal.ui.advance
import com.pamcal.ui.baselineIn
import com.pamcal.ui.drawTextCss
import com.pamcal.ui.textPaint

/** The gold "Back to the calendar" pill that floats over Android's Settings. Same look as the main button elsewhere. */
class BackPillView(context: Context) : View(context) {
    var onTap: () -> Unit = {}
    private var pressed = false
    private val type = Tokens.Text.MAIN_BUTTON
    private val paint = textPaint(context, type, Tokens.Color.INK)
    private val textWidth = paint.advance(Words.BACK)
    private val pillWidth = Math.round(textWidth + Tokens.Size.PILL_ICON + Tokens.Size.PILL_ICON_GAP + 2 * Tokens.Size.SAVE_PADDING)
    private val pillHeight = Tokens.Size.MAIN_BUTTON_HEIGHT

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) = setMeasuredDimension(pillWidth, pillHeight)

    override fun onDraw(c: Canvas) {
        val r = RectF(0f, 0f, width.toFloat(), height.toFloat())
        Draw.outlinedRound(c, r, height / 2f, Tokens.Color.GOLD, Tokens.Color.GOLD, 0f)
        if (pressed) c.drawRoundRect(r, height / 2f, height / 2f, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = 0x1F000000 })
        var x = Tokens.Size.SAVE_PADDING.toFloat()
        Draw.icon(c, Draw.Icon.PREV, x, (height - Tokens.Size.PILL_ICON) / 2f, Tokens.Size.PILL_ICON.toFloat(), Tokens.Color.INK)
        x += Tokens.Size.PILL_ICON + Tokens.Size.PILL_ICON_GAP
        c.drawTextCss(Words.BACK, x, paint.baselineIn((height - type.line) / 2f, type.line), paint)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { pressed = true; invalidate() }
            MotionEvent.ACTION_UP -> {
                pressed = false; invalidate()
                if (e.x in 0f..width.toFloat() && e.y in 0f..height.toFloat()) onTap()
            }
            MotionEvent.ACTION_CANCEL -> { pressed = false; invalidate() }
        }
        return true
    }
}
