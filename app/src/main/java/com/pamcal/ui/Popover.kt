package com.pamcal.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider

/**
 * A blocking pop-over in the calendar's own window: the write sheet's dark scrim over the whole
 * glass, and on it one paper card with the sheet's corner radius, holding [content]. Taps on the
 * scrim do nothing; nothing under it can be touched while it is up.
 *
 * Why it is a view and not a screen of its own: on this frame every switch between two windows
 * (one activity's surface destroyed, another's shown) flashed the glass black, below Android,
 * where no recording sees it. A view in the one window never does (docs/display-flash.md).
 *
 * It appears and leaves in one picture: [show] and [hide] only change its visibility, with no
 * fade. The card is [MARGIN] px in from every edge of the glass, wide or tall. No drop shadow:
 * the card nearly fills the glass, and a blurred shadow that size costs a long first draw here.
 */
@SuppressLint("ViewConstructor")
class Popover(context: Context, val content: View) : ViewGroup(context) {

    /** Called before any touch reaches the card: Settings counts its two idle minutes from here. */
    var onTouched: (() -> Unit)? = null

    private val scrim = Paint().apply { color = Tokens.Color.SCRIM }
    private val paper = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Tokens.Color.PAPER }
    private val corner = Tokens.Size.SHEET_CORNER.toFloat()

    /** Where the card is, in this view. */
    val card = RectF()
    private val clip = Path()

    init {
        visibility = View.GONE
        setWillNotDraw(false)
        addView(content)
        // On the glass the card's round corners clip the content (antialiased, by the GPU).
        content.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, corner)
            }
        }
        content.clipToOutline = true
    }

    val isOpen: Boolean get() = visibility == View.VISIBLE

    fun show() {
        if (isOpen) return
        visibility = View.VISIBLE
    }

    fun hide() {
        if (!isOpen) return
        visibility = View.GONE
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(w, h)
        cardFor(w, h, card)
        content.measure(
            MeasureSpec.makeMeasureSpec(card.width().toInt(), MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(card.height().toInt(), MeasureSpec.EXACTLY),
        )
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        cardFor(r - l, b - t, card)
        content.layout(card.left.toInt(), card.top.toInt(), card.right.toInt(), card.bottom.toInt())
        clip.reset()
        clip.addRoundRect(card, corner, corner, Path.Direction.CW)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(scrim.color)
        canvas.drawRoundRect(card, corner, corner, paper)
    }

    override fun dispatchDraw(canvas: Canvas) {
        // The outline clip is the GPU's; a software canvas (the desktop screenshots) clips by path.
        if (canvas.isHardwareAccelerated) {
            super.dispatchDraw(canvas)
            return
        }
        canvas.save()
        canvas.clipPath(clip)
        super.dispatchDraw(canvas)
        canvas.restore()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        onTouched?.invoke()
        super.dispatchTouchEvent(ev)
        return true
    }

    /** The scrim: every touch off the card stops here and does nothing. */
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean = true

    companion object {
        /** From each edge of the glass to the card, wide and tall. */
        const val MARGIN = 32

        fun cardFor(w: Int, h: Int, out: RectF = RectF()): RectF {
            out.set(MARGIN.toFloat(), MARGIN.toFloat(), (w - MARGIN).toFloat(), (h - MARGIN).toFloat())
            return out
        }
    }
}
