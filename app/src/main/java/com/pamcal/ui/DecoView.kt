package com.pamcal.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View

/**
 * What a look puts over the whole home screen, above the month and the panel and below the
 * write sheet (the mock's ".deco", z-index 2 under the sheet's 5): Christmas lights and bunting
 * along the top, and on the birthday the confetti and the hat on the logo. It takes no touches.
 *
 * The confetti is the mock's, bit for bit, except that it never sits on words or buttons: a bit
 * that would cover anything the month or the panel drew as text is left out (see
 * [MonthView.inked], [PanelView.inked]). It does not move.
 */
class DecoView(context: Context, private val month: MonthView, private val panel: PanelView) : View(context) {

    var look: ScreenLook = ScreenLook.PLAIN
        set(value) { if (field !== value) { field = value; invalidate() } }

    /** Bits of confetti drawn last time, and those kept off words, for tests. */
    var confettiShown = 0
        private set
    var confettiLeftOut = 0
        private set

    private val bitPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        isClickable = false
        isFocusable = false
    }

    override fun onDraw(canvas: Canvas) {
        val theme = look.theme
        when (val e = theme.edge) {
            is Edge.Lights -> Ornaments.lights(canvas, month.width.toFloat())
            is Edge.Bunting -> Ornaments.bunting(canvas, e.colors, if (e.fullWidth) width.toFloat() else month.width.toFloat())
            null -> {}
        }
        confettiShown = 0
        confettiLeftOut = 0
        if (!theme.party) return
        drawConfetti(canvas)
        panel.logoRect?.let { r ->
            Ornaments.partyHat(canvas, RectF(r).apply { offset(panel.left.toFloat(), panel.top.toFloat()) })
        }
    }

    private fun drawConfetti(canvas: Canvas) {
        val words = ArrayList<RectF>()
        for ((v, rects) in listOf(month to month.inked, panel to panel.inked)) {
            for (r in rects) words.add(RectF(r).apply { offset(v.left.toFloat(), v.top.toFloat()); inset(-KEEP_CLEAR, -KEEP_CLEAR) })
        }
        val bits = Ornaments.confetti(CONFETTI_SEED, CONFETTI_COUNT, width.toFloat(), height.toFloat())
        // The mock draws the confetti at 90% opacity as one layer.
        val layer = canvas.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(), (CONFETTI_OPACITY * 255).toInt())
        for (b in bits) {
            if (words.any { RectF.intersects(it, b.bounds) }) { confettiLeftOut++; continue }
            b.draw(canvas, bitPaint)
            confettiShown++
        }
        canvas.restoreToCount(layer)
    }

    companion object {
        /** Mock: confetti(11, 150, 1920, 1080). The tall hang uses the same count over its own size. */
        const val CONFETTI_SEED = 11
        const val CONFETTI_COUNT = 150
        const val CONFETTI_OPACITY = 0.9f
        /** Space kept between a bit of confetti and any word. */
        const val KEEP_CLEAR = 6f
    }
}
