package com.pamcal.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.pamcal.R

/** Shapes the screens share: icons, buttons, dotted lines, the logo. */
object Draw {

    /**
     * The mock's icons are 24-unit SVG paths, stroked 2.4 with round ends.
     * Each is drawn into a square of [size] px whose top left is ([x], [y]).
     */
    enum class Icon { PREV, NEXT, PHONE, GEAR, PLUS, PENCIL, CHECK, CLOCK, DOWN, UP, REPEAT, CALENDAR }

    fun icon(canvas: Canvas, icon: Icon, x: Float, y: Float, size: Float, color: Int) {
        val k = size / 24f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.4f * k
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            this.color = color
        }
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(k, k)
        p.strokeWidth = 2.4f
        when (icon) {
            Icon.PREV -> canvas.drawPath(Path().apply { moveTo(15f, 5f); lineTo(8f, 12f); lineTo(15f, 19f) }, p)
            Icon.NEXT -> canvas.drawPath(Path().apply { moveTo(9f, 5f); lineTo(16f, 12f); lineTo(9f, 19f) }, p)
            Icon.PHONE -> {
                canvas.drawRoundRect(RectF(7f, 2.5f, 17f, 21.5f), 2.5f, 2.5f, p)
                canvas.drawLine(11f, 18f, 13f, 18f, p)
            }
            Icon.GEAR -> {
                canvas.drawCircle(12f, 12f, 6.2f, p)
                canvas.drawCircle(12f, 12f, 1.6f, p)
                p.strokeWidth = 3.6f
                p.strokeCap = Paint.Cap.BUTT
                val spokes = floatArrayOf(
                    12f, 2.6f, 12f, 5.6f, 12f, 18.4f, 12f, 21.4f, 2.6f, 12f, 5.6f, 12f, 18.4f, 12f, 21.4f, 12f,
                    5.35f, 5.35f, 7.45f, 7.45f, 16.55f, 16.55f, 18.65f, 18.65f,
                    18.65f, 5.35f, 16.55f, 7.45f, 7.45f, 16.55f, 5.35f, 18.65f,
                )
                canvas.drawLines(spokes, p)
            }
            Icon.PLUS -> canvas.drawPath(Path().apply { moveTo(12f, 5f); lineTo(12f, 19f); moveTo(5f, 12f); lineTo(19f, 12f) }, p)
            Icon.PENCIL -> canvas.drawPath(
                Path().apply {
                    // M4 20l1-4L16.5 4.5a2.1 2.1 0 013 3L8 19l-4 1z. The arc is a half circle round (18, 6).
                    moveTo(4f, 20f); lineTo(5f, 16f); lineTo(16.5f, 4.5f)
                    val r = 2.1213f
                    arcTo(RectF(18f - r, 6f - r, 18f + r, 6f + r), -135f, 180f, false)
                    lineTo(8f, 19f); close()
                },
                p,
            )
            Icon.CHECK -> canvas.drawPath(Path().apply { moveTo(5f, 12.5f); lineTo(9.5f, 17f); lineTo(19f, 7.5f) }, p)
            Icon.CLOCK -> {
                canvas.drawCircle(12f, 12f, 8.5f, p)
                canvas.drawPath(Path().apply { moveTo(12f, 7.5f); lineTo(12f, 12f); lineTo(15f, 14f) }, p)
            }
            Icon.DOWN -> canvas.drawPath(Path().apply { moveTo(6f, 9.5f); lineTo(12f, 15.5f); lineTo(18f, 9.5f) }, p)
            Icon.UP -> canvas.drawPath(Path().apply { moveTo(6f, 14.5f); lineTo(12f, 8.5f); lineTo(18f, 14.5f) }, p)
            // Not in the mock: the small green chips for a repeat and for a run of days.
            Icon.REPEAT -> {
                val o = RectF(4f, 4f, 20f, 20f)
                canvas.drawPath(Path().apply { arcTo(o, 180f, 130f, true); moveTo(13.4f, 3.4f); lineTo(17.1f, 5.9f); lineTo(14.8f, 9.2f) }, p)
                canvas.drawPath(Path().apply { arcTo(o, 0f, 130f, true); moveTo(10.6f, 20.6f); lineTo(6.9f, 18.1f); lineTo(9.2f, 14.8f) }, p)
            }
            Icon.CALENDAR -> {
                canvas.drawRoundRect(RectF(4f, 5.5f, 20f, 20.5f), 2.5f, 2.5f, p)
                canvas.drawLines(floatArrayOf(4f, 10f, 20f, 10f, 8.5f, 3f, 8.5f, 7f, 15.5f, 3f, 15.5f, 7f), p)
            }
        }
        canvas.restore()
    }

    /** A box with a [width] px outline drawn inside its edge, like a CSS border. */
    fun outlinedRound(canvas: Canvas, r: RectF, radius: Float, fill: Int?, outline: Int, width: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        if (fill != null) {
            p.color = fill
            canvas.drawRoundRect(r, radius, radius, p)
        }
        p.style = Paint.Style.STROKE
        p.strokeWidth = width
        p.color = outline
        val h = width / 2f
        canvas.drawRoundRect(RectF(r.left + h, r.top + h, r.right - h, r.bottom - h), radius - h, radius - h, p)
    }

    /**
     * A CSS "2px dotted" line across, the way Chrome draws it (read off the mock's
     * pixels): a square dot at each end, and between them dots a dot's width
     * apart, centered, at least 1 px clear of the end dots. Snapped to whole pixels.
     */
    fun dottedRow(canvas: Canvas, left: Float, right: Float, top: Float, thick: Float, color: Int) {
        val p = Paint().apply { this.color = color }
        val y = Math.round(top).toFloat()
        val l = Math.round(left).toFloat()
        val r = Math.round(right).toFloat()
        if (r - l < thick) return
        canvas.drawRect(l, y, l + thick, y + thick, p)
        if (r - l < thick * 2) return
        canvas.drawRect(r - thick, y, r, y + thick, p)
        val space = (r - thick) - (l + thick)
        val n = ((space - 2f + thick) / (thick * 2)).toInt()
        if (n <= 0) return
        val offset = (space - (n * thick * 2 - thick)) / 2f
        for (i in 0 until n) {
            val x = Math.round(l + thick + offset + i * thick * 2).toFloat()
            canvas.drawRect(x, y, x + thick, y + thick, p)
        }
    }

    // ---------------------------------------------------------------- shadow

    private val shadowCache = HashMap<Long, Bitmap>()

    /**
     * The sheet's shadow, CSS "0 18px 60px rgba(20, 12, 0, .35)", under a box of [w] × [h] with
     * corner [radius] whose top left is ([x], [y]). Blurred once per size into a bitmap: on the
     * frame's Android 8.1 a hardware canvas ignores BlurMaskFilter and shadow layers.
     */
    fun shadow(canvas: Canvas, x: Float, y: Float, w: Int, h: Int, radius: Float) {
        val sigma = 30f // CSS blur 60px is a Gaussian of sigma 30.
        val margin = (sigma * 3).toInt()
        val bmp = synchronized(shadowCache) {
            shadowCache.getOrPut(w.toLong() shl 32 or h.toLong()) {
                val b = Bitmap.createBitmap(w + margin * 2, h + margin * 2, Bitmap.Config.ALPHA_8)
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    // Android's blur radius is (sigma - 0.5) / 0.57735.
                    maskFilter = android.graphics.BlurMaskFilter((sigma - 0.5f) / 0.57735f, android.graphics.BlurMaskFilter.Blur.NORMAL)
                }
                Canvas(b).drawRoundRect(RectF(margin.toFloat(), margin.toFloat(), (margin + w).toFloat(), (margin + h).toFloat()), radius, radius, p)
                b
            }
        }
        val p = Paint(Paint.FILTER_BITMAP_FLAG).apply { color = 0x59140C00 }
        canvas.drawBitmap(bmp, x - margin, y + 18f - margin, p)
    }

    // ------------------------------------------------------------------ logo

    private val logoCache = HashMap<Int, Bitmap>()
    private val wordmarkCache = HashMap<Int, Bitmap>()

    /**
     * brand/sun.png and brand/girl.png stacked in a square of [size] px, with
     * the cream disc behind Pam. docs/design.md "Logo". Made once per size.
     */
    fun logo(context: Context, size: Int): Bitmap = synchronized(logoCache) {
        logoCache.getOrPut(size) {
            val s = size.toFloat()
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            val inset = s * Tokens.Size.LOGO_DISC_INSET
            c.drawOval(RectF(inset, inset, s - inset, s - inset), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Tokens.Color.CREAM })
            val w = s * Tokens.Size.LOGO_SCALE
            val left = s * Tokens.Size.LOGO_SHIFT_X
            val top = s * Tokens.Size.LOGO_SHIFT_Y
            for (res in intArrayOf(R.drawable.brand_sun, R.drawable.brand_girl)) {
                val src = decode(context, res)
                val h = w * src.height / src.width
                val small = shrink(src, Math.round(w))
                c.drawBitmap(small, null, RectF(left, top, left + w, top + h), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
                small.recycle()
            }
            out
        }
    }

    /** brand/wordmark.png at [height] px tall, as it is. */
    fun wordmark(context: Context, height: Int): Bitmap = synchronized(wordmarkCache) {
        wordmarkCache.getOrPut(height) {
            val src = decode(context, R.drawable.brand_wordmark)
            val w = Math.round(src.width.toFloat() * height / src.height)
            val half = shrink(src, w)
            val out = Bitmap.createBitmap(w, height, Bitmap.Config.ARGB_8888)
            Canvas(out).drawBitmap(half, null, RectF(0f, 0f, w.toFloat(), height.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
            if (half !== out) half.recycle()
            out
        }
    }

    private fun decode(context: Context, res: Int): Bitmap =
        BitmapFactory.decodeResource(context.resources, res, BitmapFactory.Options().apply { inScaled = false })

    /** Halves [src] with filtering until it is less than twice [width] wide, so the last step does not alias. Recycles [src]. */
    private fun shrink(src: Bitmap, width: Int): Bitmap {
        var b = src
        while (b.width >= width * 2) {
            val next = Bitmap.createBitmap(b.width / 2, b.height / 2, Bitmap.Config.ARGB_8888)
            Canvas(next).drawBitmap(b, null, RectF(0f, 0f, next.width.toFloat(), next.height.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
            b.recycle()
            b = next
        }
        return b
    }
}
