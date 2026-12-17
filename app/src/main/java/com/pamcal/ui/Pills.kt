package com.pamcal.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF

/**
 * The buttons of docs/design.md "Buttons", drawn: a fixed height, the
 * label and its icon centered, round ends unless a corner is given, and the outline inside the
 * edge as a CSS border is. Sizes are real pixels from Tokens.
 */
class PillStyle(
    val text: Paint,
    /** The label's line box: the mock's buttons are all "line-height: 1". */
    val textLine: Float,
    val height: Float,
    val padLeft: Float,
    val padRight: Float = padLeft,
    val border: Float = 0f,
    val fill: Int? = null,
    val outline: Int? = null,
    /** Null for fully round ends. */
    val corner: Float? = null,
    val minWidth: Float = 0f,
    val icon: Float = Tokens.Size.PILL_ICON.toFloat(),
    val iconGap: Float = Tokens.Size.PILL_ICON_GAP.toFloat(),
) {
    fun width(label: String, left: Draw.Icon? = null, right: Draw.Icon? = null): Float =
        maxOf(minWidth, border * 2 + padLeft + padRight + content(label, left, right))

    private fun content(label: String, left: Draw.Icon?, right: Draw.Icon?): Float =
        (if (left != null) icon + iconGap else 0f) + text.advance(label) + (if (right != null) iconGap + icon else 0f)

    /** Draws the pill with its left edge at [x] and top at [y], [w] wide (its own width when null). Returns its box. */
    fun draw(canvas: Canvas, label: String, x: Float, y: Float, w: Float? = null, left: Draw.Icon? = null, right: Draw.Icon? = null): RectF {
        val width = w ?: width(label, left, right)
        val r = RectF(x, y, x + width, y + height)
        val radius = corner ?: (height / 2f)
        if (outline != null) {
            Draw.outlinedRound(canvas, r, radius, fill, outline, border)
        } else if (fill != null) {
            canvas.drawRoundRect(r, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fill })
        }
        // Content starts after the border and left padding; any width beyond its own centers it.
        val c = content(label, left, right)
        var cx = x + border + padLeft + (width - (border * 2 + padLeft + padRight + c)) / 2f
        val color = text.color
        if (left != null) {
            Draw.icon(canvas, left, cx, y + (height - icon) / 2f, icon, color)
            cx += icon + iconGap
        }
        canvas.drawTextCss(label, cx, text.baselineIn(y + (height - textLine) / 2f, textLine), text)
        cx += text.advance(label)
        if (right != null) Draw.icon(canvas, right, cx + iconGap, y + (height - icon) / 2f, icon, color)
        return r
    }
}

/** Every pill on the home screen and the write sheet. [palette] colors the quiet, ghost and gold pills for a season; the sheet keeps the plain one. */
class Pills(context: Context, palette: Palette = Palette()) {
    private val T = Tokens.Text
    private val S = Tokens.Size
    private val C = Tokens.Color
    private val h = S.PILL_HEIGHT.toFloat()
    private val pad = S.PILL_PADDING.toFloat()
    private val line = S.BUTTON_OUTLINE.toFloat()

    /** Cell fill, 3 px rule outline: Cancel, More options, Keep it. */
    val quiet = PillStyle(textPaint(context, T.BUTTON, C.INK), T.BUTTON.line, h, pad, border = line, fill = C.CELL, outline = palette.rule)

    /** No fill, green-line outline, cream: only on the panel. */
    val ghost = PillStyle(textPaint(context, T.BUTTON, C.CREAM), T.BUTTON.line, h, pad, border = line, outline = palette.panelLine)

    /** Confirm: Save, Done. Wider than the rest. */
    val green = PillStyle(textPaint(context, T.BUTTON, C.CREAM), T.BUTTON.line, h, S.SAVE_PADDING.toFloat(), fill = C.GREEN_2)

    /** Erase: clay text, pale clay outline. */
    val danger = PillStyle(textPaint(context, T.BUTTON, C.CLAY), T.BUTTON.line, h, pad, border = line, fill = C.CELL, outline = C.DANGER_OUTLINE)

    /** The one main action on a panel: "Write a plan", 96 tall. */
    val gold = PillStyle(textPaint(context, T.MAIN_BUTTON, C.INK), T.MAIN_BUTTON.line, S.MAIN_BUTTON_HEIGHT.toFloat(), pad, fill = palette.gold)

    /** An option in the sheet's rows, not chosen and chosen. */
    val option = PillStyle(
        textPaint(context, T.OPTION_PILL, C.INK), T.OPTION_PILL.line, S.OPTION_PILL_HEIGHT.toFloat(), S.OPTION_PILL_PADDING.toFloat(),
        border = line, fill = C.CELL, outline = C.RULE, minWidth = S.OPTION_PILL_MIN_WIDTH.toFloat(),
    )
    val optionOn = PillStyle(
        textPaint(context, T.OPTION_PILL, C.CREAM), T.OPTION_PILL.line, S.OPTION_PILL_HEIGHT.toFloat(), S.OPTION_PILL_PADDING.toFloat(),
        border = line, fill = C.GREEN_2, outline = C.GREEN_2, minWidth = S.OPTION_PILL_MIN_WIDTH.toFloat(),
    )

    /** A key of the time picker. Its width comes from the picker's grid. */
    val key = PillStyle(
        textPaint(context, T.PICKER_KEY, C.INK), T.PICKER_KEY.line, S.PICKER_KEY_HEIGHT.toFloat(), 0f,
        border = line, fill = C.CELL, outline = C.RULE, corner = S.PICKER_KEY_CORNER.toFloat(),
    )
    val keyOn = PillStyle(
        textPaint(context, T.PICKER_KEY, C.CREAM), T.PICKER_KEY.line, S.PICKER_KEY_HEIGHT.toFloat(), 0f,
        border = line, fill = C.GREEN_2, outline = C.GREEN_2, corner = S.PICKER_KEY_CORNER.toFloat(),
    )

    /** An offer: butter fill, 3 px gold outline, an icon before the words. */
    val offer = PillStyle(
        textPaint(context, T.OFFER_CHIP, C.INK), T.OFFER_CHIP.line, S.OFFER_CHIP_HEIGHT.toFloat(),
        S.OFFER_CHIP_PADDING_LEFT.toFloat(), S.OFFER_CHIP_PADDING_RIGHT.toFloat(),
        border = S.OFFER_CHIP_OUTLINE.toFloat(), fill = C.BUTTER, outline = C.GOLD,
        icon = S.OFFER_CHIP_ICON.toFloat(), iconGap = S.OFFER_CHIP_ICON_GAP.toFloat(),
    )

    /** Not in the mock: the small green chip that shows what an offer set. Its tap target is still 88 tall. */
    val set = PillStyle(
        textPaint(context, Tokens.Type(Tokens.Font.TEXT_700, SET_CHIP_TEXT), C.CREAM), SET_CHIP_TEXT, SET_CHIP_HEIGHT,
        SET_CHIP_PADDING_LEFT, SET_CHIP_PADDING_RIGHT, fill = C.GREEN_2, icon = SET_CHIP_ICON, iconGap = SET_CHIP_ICON_GAP,
    )

    companion object {
        // The small green chip, built from the offer chip's parts at a smaller size.
        const val SET_CHIP_HEIGHT = 56f
        const val SET_CHIP_TEXT = 26f
        const val SET_CHIP_PADDING_LEFT = 16f
        const val SET_CHIP_PADDING_RIGHT = 22f
        const val SET_CHIP_ICON = 28f
        const val SET_CHIP_ICON_GAP = 10f
    }
}
