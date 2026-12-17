package com.pamcal.watch

import android.content.Context
import android.graphics.Canvas
import android.graphics.RectF
import com.pamcal.settings.PaintedScreen
import com.pamcal.ui.Tokens

/**
 * The safe screen, shown instead of the calendar when PamCal has crashed more than three times in
 * five minutes (CrashRule). Plain paper, two lines, two buttons. Nothing seasonal, no pictures,
 * no song: the fewer parts it has, the less can go wrong in it.
 */
class SafeModeView(context: Context) : PaintedScreen(context) {
    var onTryAgain: () -> Unit = {}
    var onRestart: () -> Unit = {}

    /** "Restarting the calendar." while it works; the failure in clay if it did not. Null shows the buttons. */
    var message: String? = null
    var failed = false

    private val T = Tokens.Text
    private val C = Tokens.Color

    override fun paintScreen(c: Canvas, w: Int, h: Int) {
        val cx = w / 2f
        val bh = Tokens.Size.MAIN_BUTTON_HEIGHT.toFloat()
        val block = 76f + 28f + T.CONNECT_LEAD.line + 72f + bh
        var y = (h - block) / 2f
        textCentered(c, TITLE, cx, y, 76f, T.CONNECT_TITLE, C.INK)
        y += 76f + 28f
        textCentered(c, SAFE, cx, y, T.CONNECT_LEAD.line, T.CONNECT_LEAD, C.INK_2)
        y += T.CONNECT_LEAD.line + 72f
        val msg = message
        if (msg != null && !failed) {
            textCentered(c, msg, cx, y, bh, T.CONNECT_LEAD, C.INK)
            return
        }
        val tryW = 320f
        val restartW = width(RESTART, T.BUTTON) + 2 * 48f
        val gap = 32f
        val left = cx - (tryW + gap + restartW) / 2f
        pill(c, RectF(left, y, left + tryW, y + bh), TRY_AGAIN, Style.GOLD, T.MAIN_BUTTON, action = { onTryAgain() })
        pill(c, RectF(left + tryW + gap, y, left + tryW + gap + restartW, y + bh), RESTART, Style.QUIET, T.BUTTON, action = { onRestart() })
        if (msg != null) textCentered(c, msg, cx, y + bh + 40f, 44f, T.CONNECT_STEP_TEXT, C.CLAY)
    }

    companion object {
        const val TITLE = "Something went wrong."
        const val SAFE = "Your plans are safe."
        const val TRY_AGAIN = "Try again"
        const val RESTART = "Restart the calendar"
        const val RESTARTING = "Restarting the calendar."
        const val RESTART_FAILED = "It did not restart. Try again, or unplug it and plug it back in."
    }
}
