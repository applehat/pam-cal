package com.pamcal.settings

import android.content.Context
import android.graphics.Canvas
import android.graphics.RectF
import com.pamcal.ui.Draw
import com.pamcal.ui.Tokens

/**
 * The plain question before Restart or Turn off: a card over a dark scrim, like the write
 * sheet's, with Cancel and the action. While the command runs the card says so; if it failed,
 * it says that in plain words and keeps Cancel. Tapping the scrim is Cancel.
 */
class ConfirmSheet(context: Context) : PaintedScreen(context) {

    enum class State { ASKING, WORKING, FAILED }

    var title: String = ""
    var note: String = ""
    var yes: String = ""
    var working: String = ""
    var failed: String = ""
    var state: State = State.ASKING
        set(value) { field = value; invalidate() }

    var onCancel: () -> Unit = {}
    var onYes: () -> Unit = {}

    override val paperColor: Int? get() = null

    fun ask(action: FramePower.Action) {
        if (action == FramePower.Action.RESTART) {
            title = Words.RESTART_ASK; note = Words.RESTART_ASK_NOTE; yes = Words.RESTART_YES
            working = Words.RESTARTING; failed = Words.RESTART_FAILED
        } else {
            title = Words.TURN_OFF_ASK; note = Words.TURN_OFF_ASK_NOTE; yes = Words.TURN_OFF_YES
            working = Words.TURNING_OFF; failed = Words.TURN_OFF_FAILED
        }
        state = State.ASKING
    }

    override fun paintScreen(c: Canvas, w: Int, h: Int) {
        val T = Tokens.Text
        val C = Tokens.Color
        c.drawColor(C.SCRIM)
        // Anywhere off the card is Cancel, but not while the command runs.
        tap(RectF(0f, 0f, w.toFloat(), h.toFloat())) { if (state != State.WORKING) onCancel() }

        val cardW = if (tall) 920f else 1040f
        val padX = Tokens.Size.SHEET_PADDING.left.toFloat()
        val padY = Tokens.Size.SHEET_PADDING.top.toFloat()
        val inner = cardW - 2 * padX
        val line = when (state) {
            State.ASKING -> note
            State.WORKING -> working
            State.FAILED -> failed
        }
        val lines = wrap(line, T.SHEET_FIELD, inner)
        val cardH = padY + T.SHEET_TITLE.line + 28f + lines.size * T.SHEET_FIELD.line + 40f + 88f + padY
        val left = (w - cardW) / 2f
        val top = (h - cardH) / 2f
        val card = RectF(left, top, left + cardW, top + cardH)
        Draw.shadow(c, left, top, cardW.toInt(), cardH.toInt(), Tokens.Size.SHEET_CORNER.toFloat())
        Draw.outlinedRound(c, card, Tokens.Size.SHEET_CORNER.toFloat(), C.PAPER, C.PAPER, 0f)
        // Taps on the card itself do nothing.
        tap(card) {}

        var y = top + padY
        text(c, title, left + padX, y, T.SHEET_TITLE, C.INK)
        y += T.SHEET_TITLE.line + 28f
        val color = if (state == State.FAILED) C.CLAY else C.INK_2
        for (l in lines) { text(c, l, left + padX, y, T.SHEET_FIELD, color); y += T.SHEET_FIELD.line }
        y += 40f

        val right = card.right - padX
        if (state != State.WORKING) {
            val cancelW = maxOf(180f, width(Tokens.Words.CANCEL, T.BUTTON) + 2 * Tokens.Size.PILL_PADDING)
            if (state == State.ASKING) {
                val yesW = maxOf(180f, width(yes, T.BUTTON) + 2 * Tokens.Size.PILL_PADDING)
                pill(c, RectF(right - yesW, y, right, y + 88f), yes, Style.GREEN, T.BUTTON, action = { onYes() })
                pill(c, RectF(right - yesW - 24f - cancelW, y, right - yesW - 24f, y + 88f), Tokens.Words.CANCEL, Style.QUIET, T.BUTTON, action = { onCancel() })
            } else {
                pill(c, RectF(right - cancelW, y, right, y + 88f), Tokens.Words.CANCEL, Style.QUIET, T.BUTTON, action = { onCancel() })
            }
        }
    }
}
