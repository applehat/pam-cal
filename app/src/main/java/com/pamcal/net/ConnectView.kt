package com.pamcal.net

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.pamcal.ui.Draw
import com.pamcal.ui.Run
import com.pamcal.ui.Tokens
import com.pamcal.ui.advance
import com.pamcal.ui.baselineIn
import com.pamcal.ui.drawTextCss
import com.pamcal.ui.layoutText
import com.pamcal.ui.textPaint

/**
 * "Add plans from your phone": docs/screenshots/wide-phone-open1.png and wide-phone-open2.png.
 * Wide puts the two cards side by side,
 * tall stacks them. Before the Wi‑Fi is up, one card in their place says what is happening.
 */
@SuppressLint("ViewConstructor")
class ConnectView(context: Context) : View(context) {

    sealed class Screen {
        /**
         * The two squares. [password] empty is an open network. [fallbackUrl], when there is one, is
         * shown small under [url] for a phone that cannot use the name (the open PamCal network).
         */
        data class Steps(val ssid: String, val password: String, val url: String, val joined: Boolean, val fallbackUrl: String? = null) : Screen()
        data class Message(val title: String, val text: String, val button: String?) : Screen()
    }

    var screen: Screen = Screen.Message(STARTING_TITLE, STARTING_TEXT, null)
        set(value) {
            if (field == value) return
            field = value
            qrCache.clear()
            invalidate()
        }

    var onDone: () -> Unit = {}
    var onButton: () -> Unit = {}

    private val C = Tokens.Color
    private val S = Tokens.Size
    private val T = Tokens.Text

    private val title = textPaint(context, T.CONNECT_TITLE, C.INK)
    private val lead = textPaint(context, T.CONNECT_LEAD, C.INK_2)
    private val stepNumber = textPaint(context, T.CONNECT_STEP_NUMBER, C.INK)
    private val stepTitle = textPaint(context, T.CONNECT_STEP_TITLE, C.INK)
    private val stepText = textPaint(context, T.CONNECT_STEP_TEXT, C.INK_2)
    private val key = textPaint(context, T.CONNECT_KEY, C.INK_2)
    private val hint = textPaint(context, T.CONNECT_HINT, C.INK_2)
    private val button = textPaint(context, T.BUTTON, C.CREAM)
    private val value = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textSize = T.CONNECT_VALUE_SIZE
        letterSpacing = T.CONNECT_VALUE_TRACKING
        color = C.INK
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    private val qrCache = HashMap<String, BitMatrix?>()
    private var doneRect = RectF()
    private var buttonRect: RectF? = null

    private val wide: Boolean get() = width >= height

    // ------------------------------------------------------------------ draw

    /** Where the last picture put each step card and each QR square (its white box), for tests. */
    val stepCards = ArrayList<RectF>()
    val qrBoxes = ArrayList<RectF>()

    override fun onDraw(canvas: Canvas) {
        stepCards.clear()
        qrBoxes.clear()
        canvas.drawColor(C.PAPER)
        val pad = S.CONNECT_PADDING
        val left = pad.left.toFloat()
        val right = width - pad.right.toFloat()
        val inner = right - left

        // Title and lead.
        var y = pad.top.toFloat()
        val titleBlock = layoutText(listOf(Run(TITLE, title)), inner, T.CONNECT_TITLE.line, title)
        titleBlock.draw(canvas, left, y)
        y += titleBlock.height + S.CONNECT_LEAD_TOP
        val leadBlock = layoutText(listOf(Run(LEAD, lead)), inner, T.CONNECT_LEAD.line, lead)
        leadBlock.draw(canvas, left, y)
        y += leadBlock.height + S.CONNECT_STEPS_TOP
        val stepsTop = y

        // Footer: the hint at the left, Done at the right, centered on each other.
        val doneW = S.DONE_PADDING * 2 + button.advance(DONE)
        val footBottom = height - pad.bottom.toFloat()
        val hintBlock = layoutText(listOf(Run(HINT, hint)), inner - doneW - 32f, T.CONNECT_HINT.line, hint)
        val footH = maxOf(S.PILL_HEIGHT.toFloat(), hintBlock.height)
        val footTop = footBottom - footH
        hintBlock.draw(canvas, left, footTop + (footH - hintBlock.height) / 2f)
        doneRect = RectF(right - doneW, footTop + (footH - S.PILL_HEIGHT) / 2f, right, footTop + (footH + S.PILL_HEIGHT) / 2f)
        pill(canvas, doneRect, DONE)

        val stepsBottom = footTop - S.CONNECT_FOOTER_TOP
        val area = RectF(left, stepsTop, right, stepsBottom)
        when (val s = screen) {
            is Screen.Steps -> drawSteps(canvas, area, s)
            is Screen.Message -> drawMessage(canvas, area, s)
        }
    }

    private fun drawSteps(canvas: Canvas, area: RectF, s: Screen.Steps) {
        val gap = S.CONNECT_STEPS_GAP.toFloat()
        val b1 = if (s.joined) S.CONNECT_STEP_OUTLINE else S.CONNECT_STEP_OUTLINE_ACTIVE
        val b2 = if (s.joined) S.CONNECT_STEP_OUTLINE_ACTIVE else S.CONNECT_STEP_OUTLINE
        val r1: RectF
        val r2: RectF
        if (wide) {
            // CSS grid 1fr 1fr: the right card grows to fit the address, which cannot wrap.
            val half = (area.width() - gap) / 2f
            val fixed = S.CONNECT_STEP_PADDING.left + S.CONNECT_STEP_PADDING.right + S.QR_SIZE + S.CONNECT_STEP_GAP
            val rightW = maxOf(half, fixed + 2f * b2 + value.advance(s.url))
            r1 = RectF(area.left, area.top, area.right - gap - rightW, area.bottom)
            r2 = RectF(area.right - rightW, area.top, area.right, area.bottom)
        } else {
            val h = (area.height() - gap) / 2f
            r1 = RectF(area.left, area.top, area.right, area.top + h)
            r2 = RectF(area.left, area.bottom - h, area.right, area.bottom)
        }
        val wifiQr = WifiText.joinQr(s.ssid, s.password)
        val open = s.password.isEmpty()
        val wifiKeys = listOf("Wi-Fi name" to s.ssid, "Password" to if (open) NO_PASSWORD else WifiText.grouped(s.password))
        val pageKeys = listOf(TYPE_THIS to s.url) + (s.fallbackUrl?.let { listOf(FALLBACK + it to "") } ?: emptyList())
        if (s.joined) {
            step(canvas, r1, b1, C.STEP_DONE, C.STEP_DONE_OUTLINE, wifiQr, null,
                "Phone is connected", "Nice. One more square to go.", wifiKeys)
            step(canvas, r2, b2, C.CELL, C.GREEN_2, s.url, "2",
                "Now point it at this one", if (open) OPEN_STEP_2 else "It opens the calendar on your phone. Type there and it shows up here.",
                pageKeys)
        } else {
            step(canvas, r1, b1, C.CELL, C.GREEN_2, wifiQr, "1",
                "Point your phone's camera at this square", if (open) OPEN_STEP_1 else "Tap the message that pops up to join the calendar's own Wi-Fi.",
                wifiKeys)
            val alpha = Math.round(S.CONNECT_STEP_OFF_ALPHA * 255)
            canvas.saveLayerAlpha(r2, alpha)
            step(canvas, r2, b2, C.CELL, C.RULE, s.url, "2",
                "Then this one opens the calendar", "Waiting for your phone to join…", pageKeys)
            canvas.restore()
        }
    }

    /** One card: QR on the left, the words on the right, both centered down the card. [number] null draws the check. */
    private fun step(
        canvas: Canvas, r: RectF, border: Int, bg: Int, outline: Int, qrText: String, number: String?,
        heading: String, text: String, keys: List<Pair<String, String>>,
    ) {
        Draw.outlinedRound(canvas, r, S.CONNECT_STEP_CORNER.toFloat(), bg, outline, border.toFloat())
        stepCards.add(RectF(r))
        val p = S.CONNECT_STEP_PADDING
        val cl = r.left + border + p.left
        val ct = r.top + border + p.top
        val cr = r.right - border - p.right
        val cb = r.bottom - border - p.bottom
        val ch = cb - ct

        // The QR box: white, 2 px rule outline, 22 px padding.
        val q = S.QR_SIZE.toFloat()
        val qt = ct + (ch - q) / 2f
        val box = RectF(cl, qt, cl + q, qt + q)
        Draw.outlinedRound(canvas, box, S.QR_CORNER.toFloat(), C.QR_LIGHT, C.RULE, S.QR_OUTLINE.toFloat())
        qrBoxes.add(RectF(box))
        val inset = (S.QR_OUTLINE + S.QR_PADDING).toFloat()
        drawQr(canvas, qrText, RectF(box.left + inset, box.top + inset, box.right - inset, box.bottom - inset))

        // The words.
        val tl = cl + q + S.CONNECT_STEP_GAP
        val tw = cr - tl
        val headBlock = layoutText(listOf(Run(heading, stepTitle)), tw, T.CONNECT_STEP_TITLE.line, stepTitle)
        val textBlock = layoutText(listOf(Run(text, stepText)), tw, T.CONNECT_STEP_TEXT.line, stepText)
        val keyBlocks = keys.map { (k, _) -> layoutText(listOf(Run(k, key)), tw, T.CONNECT_KEY.line, key) }
        val valueLine = T.CONNECT_VALUE_LINE
        val total = S.CONNECT_STEP_NUMBER + S.CONNECT_STEP_TITLE_TOP + headBlock.height +
            S.CONNECT_STEP_TEXT_TOP + textBlock.height + S.CONNECT_KEYS_TOP +
            keyBlocks.sumOf { it.height.toDouble() }.toFloat() + keys.count { it.second.isNotEmpty() } * valueLine
        var y = ct + (ch - total) / 2f

        val n = S.CONNECT_STEP_NUMBER.toFloat()
        fill.color = if (number == null) C.GREEN_2 else C.GOLD
        canvas.drawCircle(tl + n / 2f, y + n / 2f, n / 2f, fill)
        if (number != null) {
            val w = stepNumber.advance(number)
            canvas.drawTextCss(number, tl + (n - w) / 2f, stepNumber.baselineIn(y, n), stepNumber)
        } else {
            check(canvas, tl + (n - 44f) / 2f, y + (n - 44f) / 2f, 44f, C.CREAM)
        }
        y += n + S.CONNECT_STEP_TITLE_TOP
        headBlock.draw(canvas, tl, y)
        y += headBlock.height + S.CONNECT_STEP_TEXT_TOP
        textBlock.draw(canvas, tl, y)
        y += textBlock.height + S.CONNECT_KEYS_TOP
        keys.forEachIndexed { i, (_, v) ->
            keyBlocks[i].draw(canvas, tl, y)
            y += keyBlocks[i].height
            // A key with no value is a small line of its own (the numeric address under pam.cal).
            if (v.isEmpty()) return@forEachIndexed
            canvas.drawTextCss(v, tl, value.baselineIn(y, valueLine), value)
            y += valueLine
        }
    }

    private fun drawMessage(canvas: Canvas, area: RectF, m: Screen.Message) {
        Draw.outlinedRound(canvas, area, S.CONNECT_STEP_CORNER.toFloat(), C.CELL, C.RULE, S.CONNECT_STEP_OUTLINE.toFloat())
        val w = minOf(area.width() - 160f, 1100f)
        val l = area.centerX() - w / 2f
        val headBlock = layoutText(listOf(Run(m.title, stepTitle)), w, T.CONNECT_STEP_TITLE.line, stepTitle)
        val textBlock = layoutText(listOf(Run(m.text, stepText)), w, T.CONNECT_STEP_TEXT.line, stepText)
        val buttonH = if (m.button != null) 40f + S.PILL_HEIGHT else 0f
        var y = area.centerY() - (headBlock.height + S.CONNECT_STEP_TEXT_TOP + textBlock.height + buttonH) / 2f
        headBlock.draw(canvas, l, y)
        y += headBlock.height + S.CONNECT_STEP_TEXT_TOP
        textBlock.draw(canvas, l, y)
        y += textBlock.height
        buttonRect = m.button?.let {
            val bw = S.DONE_PADDING * 2 + button.advance(it)
            val r = RectF(l, y + 40f, l + bw, y + 40f + S.PILL_HEIGHT)
            pill(canvas, r, it)
            r
        }
    }

    /** Green pill: Done, and the message card's button. */
    private fun pill(canvas: Canvas, r: RectF, label: String) {
        fill.color = C.GREEN_2
        canvas.drawRoundRect(r, r.height() / 2f, r.height() / 2f, fill)
        val w = button.advance(label)
        canvas.drawTextCss(label, r.centerX() - w / 2f, button.baselineIn(r.top, r.height()), button)
    }

    /** The mock's check icon, path "M5 12.5l4.5 4.5L19 7.5" on a 24 grid, stroked 2.4 with round ends. */
    private fun check(canvas: Canvas, x: Float, y: Float, size: Float, color: Int) {
        val k = size / 24f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.4f * k
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            this.color = color
        }
        val path = Path().apply {
            moveTo(x + 5f * k, y + 12.5f * k)
            lineTo(x + 9.5f * k, y + 17f * k)
            lineTo(x + 19f * k, y + 7.5f * k)
        }
        canvas.drawPath(path, p)
    }

    /** Draws [text] as a QR code centered in [r], whole-pixel modules, with a one-module quiet zone as the mock has. */
    private fun drawQr(canvas: Canvas, text: String, r: RectF) {
        val m = qrCache.getOrPut(text) { encode(text) } ?: return
        val n = m.width
        val module = Math.floor((r.width() / (n + 2)).toDouble()).toFloat().coerceAtLeast(1f)
        val size = module * n
        val x0 = Math.round(r.centerX() - size / 2f).toFloat()
        val y0 = Math.round(r.centerY() - size / 2f).toFloat()
        val p = Paint().apply { color = C.QR_DARK }
        for (yy in 0 until n) {
            var xx = 0
            while (xx < n) {
                if (!m.get(xx, yy)) { xx++; continue }
                val start = xx
                while (xx < n && m.get(xx, yy)) xx++
                canvas.drawRect(x0 + start * module, y0 + yy * module, x0 + xx * module, y0 + (yy + 1) * module, p)
            }
        }
    }

    // ----------------------------------------------------------------- touch

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_UP) {
            when {
                doneRect.contains(e.x, e.y) -> onDone()
                buttonRect?.contains(e.x, e.y) == true && screen is Screen.Message -> onButton()
            }
        }
        return true
    }

    companion object {
        const val TITLE = "Add plans from your phone"
        const val LEAD = "The calendar makes its own little Wi-Fi just for this. It has no internet, and it turns off when you tap Done."
        const val HINT = "Plans you add from the phone appear on the calendar right away."
        const val DONE = "Done"
        const val STARTING_TITLE = "Starting the calendar's own Wi-Fi"
        const val NO_PASSWORD = "None"
        const val TYPE_THIS = "Or type this in the phone's browser"
        const val FALLBACK = "If that does not open: "
        const val OPEN_STEP_1 = "Tap the message that pops up to join the calendar's own Wi-Fi. There is no password."
        const val OPEN_STEP_2 = "It opens the calendar on your phone. If the phone offers \"Sign in\" for the Wi-Fi, tapping that opens it too."
        const val STARTING_TEXT = "This takes a few seconds."

        /** QR at error correction M, no margin (the view draws its own quiet zone). */
        fun encode(text: String): BitMatrix? = try {
            QRCodeWriter().encode(
                text, BarcodeFormat.QR_CODE, 0, 0,
                mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M),
            )
        } catch (e: Exception) {
            null
        }
    }
}
