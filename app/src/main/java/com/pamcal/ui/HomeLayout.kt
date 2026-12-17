package com.pamcal.ui

import android.content.Context
import android.view.MotionEvent
import android.view.ViewGroup

/**
 * The home screen: the month and the green panel, with the write sheet over
 * both when it is open. One code path for both hangs. Wider than tall is the
 * wide hang, month 1420 beside a 500 panel; otherwise the tall hang, month
 * 1180 over a 740 panel. Real pixels.
 */
class HomeLayout(context: Context) : ViewGroup(context) {

    val month = MonthView(context)
    val panel = PanelView(context)
    val sheet = WriteSheet(context)
    /** Lights, bunting, and the birthday's confetti and hat, over the month and the panel and under the sheet. */
    val deco = DecoView(context, month, panel)

    /** Today's look, for the month, the panel and the decorations. */
    var look: ScreenLook = ScreenLook.PLAIN
        set(value) { field = value; month.look = value; panel.look = value; deco.look = value }

    /** Called before any touch reaches the screen: it keeps the frame from going back to rest. */
    var onTouched: (() -> Unit)? = null

    init {
        addView(month)
        addView(panel)
        addView(deco)
        // The confetti keeps off words, so it is drawn again whenever the words are.
        month.onDrawn = { if (look.theme.party) deco.invalidate() }
        panel.onDrawn = { if (look.theme.party) deco.invalidate() }
        addView(sheet)
        // Takes focus from the words when the keyboard goes away.
        isFocusableInTouchMode = true
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        onTouched?.invoke()
        return super.dispatchTouchEvent(ev)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(w, h)
        val tall = isTall(w, h)
        month.tall = tall
        panel.tall = tall
        if (tall) {
            val monthH = h * Tokens.Size.TALL_MONTH_HEIGHT / Tokens.Size.TALL_HEIGHT
            month.measure(exactly(w), exactly(monthH))
            panel.measure(exactly(w), exactly(h - monthH))
        } else {
            val monthW = w * Tokens.Size.WIDE_MONTH_WIDTH / Tokens.Size.WIDE_WIDTH
            month.measure(exactly(monthW), exactly(h))
            panel.measure(exactly(w - monthW), exactly(h))
        }
        deco.measure(exactly(w), exactly(h))
        sheet.measure(exactly(w), exactly(h))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val w = r - l
        val h = b - t
        if (isTall(w, h)) {
            month.layout(0, 0, w, month.measuredHeight)
            panel.layout(0, month.measuredHeight, w, h)
        } else {
            month.layout(0, 0, month.measuredWidth, h)
            panel.layout(month.measuredWidth, 0, w, h)
        }
        deco.layout(0, 0, w, h)
        sheet.layout(0, 0, w, h)
    }

    private fun exactly(px: Int) = MeasureSpec.makeMeasureSpec(px, MeasureSpec.EXACTLY)

    companion object {
        fun isTall(width: Int, height: Int) = height > width
    }
}
