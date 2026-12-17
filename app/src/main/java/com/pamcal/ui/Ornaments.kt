package com.pamcal.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin

/**
 * The season ornaments and edge decorations, drawn in code from SVG path data.
 * Coordinates are in real pixels. No bitmaps.
 */
object Ornaments {

    /** One shape of an ornament: where it reaches left and right in the 480 × 110 box, and how to draw it. */
    class Piece(val left: Float, val right: Float, val draw: (Canvas) -> Unit)

    /**
     * A row of shapes in a [WIDTH] × [HEIGHT] box that sits in the month header's empty gap,
     * its right edge [Tokens.Size.HEADER_GAP] left of the arrows (or of "Back to today").
     */
    class Ornament(val pieces: List<Piece>)

    const val WIDTH = 480f
    const val HEIGHT = 110f
    /** The box sits this far below the month column's top padding (mock: top 30 against padding 26). */
    const val TOP_BELOW_PADDING = 4f
    /** Fewer than this many shapes left after making room, and the ornament hides. */
    const val MIN_PIECES = 2

    /**
     * The shapes that fit when the box can start no further left than [roomLeft] and must end at
     * [roomRight]: all of them when there is room, else whole shapes are dropped from the left
     * until the rest fit. Null when fewer than [MIN_PIECES] would be left.
     */
    fun fit(o: Ornament, roomLeft: Float, roomRight: Float): List<Piece>? {
        val boxLeft = roomRight - WIDTH
        val sorted = o.pieces.sortedBy { it.left }
        var i = 0
        while (i < sorted.size && boxLeft + sorted[i].left < roomLeft) i++
        val kept = sorted.subList(i, sorted.size)
        return if (kept.size >= MIN_PIECES) o.pieces.filter { it in kept } else null
    }

    // ------------------------------------------------------------- paints

    private fun fill(color: Int, alpha: Float = 1f) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        if (alpha < 1f) this.alpha = (alpha * 255).roundToInt()
    }

    private fun stroke(color: Int, width: Float, round: Boolean = true) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = width
        if (round) { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    }

    private inline fun Canvas.at(x: Float, y: Float, scale: Float = 1f, rotate: Float = 0f, block: Canvas.() -> Unit) {
        save(); translate(x, y); if (rotate != 0f) rotate(rotate); if (scale != 1f) scale(scale, scale); block(); restore()
    }

    private fun c(rgb: Long) = (0xFF000000 or rgb).toInt()

    // ------------------------------------------------------------- shapes

    /** Five-pointed star, the inner points at 0.42 of [r]. */
    fun star(cx: Float, cy: Float, r: Float, color: Int) = Piece(cx - r, cx + r) { cv ->
        val p = Path()
        for (i in 0 until 10) {
            val a = PI / 5 * i - PI / 2
            val rr = if (i % 2 == 1) r * 0.42f else r
            // The mock rounds each point to 0.1 px.
            val x = ((cx + rr * cos(a)) * 10).roundToLong() / 10f
            val y = ((cy + rr * sin(a)) * 10).roundToLong() / 10f
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
        cv.drawPath(p, fill(color))
    }

    fun flake(cx: Float, cy: Float, r: Float, color: Int) = Piece(cx - r - 3, cx + r + 3) { cv ->
        val p = stroke(color, 5f)
        for (i in 0 until 3) cv.at(cx, cy, rotate = i * 60f) { drawLine(-r, 0f, r, 0f, p) }
    }

    private val pumpkinStem = c(0x4d6b2f)
    fun pumpkin(cx: Float, cy: Float, s: Float) = Piece(cx - 34 * s, cx + 34 * s) { cv ->
        cv.at(cx, cy, s) {
            drawRoundRect(RectF(-4f, -40f, 4f, -26f), 3f, 3f, fill(pumpkinStem))
            drawOval(RectF(-34f, -27f, 2f, 27f), fill(c(0xe8791c)))
            drawOval(RectF(-2f, -27f, 34f, 27f), fill(c(0xe8791c)))
            drawOval(RectF(-17f, -29f, 17f, 29f), fill(c(0xf59331)))
        }
    }

    private val leafPath = Svg.path("M0-34C22-22 26 8 0 34C-26 8-22-22 0-34Z")
    private val leafStem = Svg.path("M0-26V44")
    fun leaf(cx: Float, cy: Float, rot: Float, color: Int) = Piece(cx - 30, cx + 30) { cv ->
        cv.at(cx, cy, rotate = rot) {
            drawPath(leafPath, fill(color))
            drawPath(leafStem, stroke(c(0x6b3a17), 3f))
        }
    }

    private val eggPath = Svg.path("M0-40C20-40 30-8 30 8C30 28 16 40 0 40C-16 40-30 28-30 8C-30-8-20-40 0-40Z")
    private val eggZig = Svg.path("M-28-2l9-9 9 9 10-9 10 9 9-9 8 8")
    fun egg(cx: Float, cy: Float, color: Int, stripe: Int) = Piece(cx - 30, cx + 30) { cv ->
        cv.at(cx, cy) {
            drawPath(eggPath, fill(color))
            drawPath(eggZig, stroke(stripe, 5f))
            drawCircle(-10f, 20f, 4f, fill(stripe))
            drawCircle(10f, 20f, 4f, fill(stripe))
        }
    }

    private val batPath = Svg.path("M0 4C-10-12-30-14-46-2C-38-4-34 2-32 10C-26 4-20 6-16 14C-12 8-6 8 0 14C6 8 12 8 16 14C20 6 26 4 32 10C34 2 38-4 46-2C30-14 10-12 0 4Z")
    fun bat(cx: Float, cy: Float, s: Float) = Piece(cx - 46 * s, cx + 46 * s) { cv ->
        cv.at(cx, cy, s) {
            val p = fill(c(0x2a1b3d))
            drawPath(batPath, p)
            drawCircle(0f, 2f, 8f, p)
        }
    }

    /** The Halloween moon: a gold disc with a paper disc over it. */
    fun moon() = Piece(32f, 108f) { cv ->
        cv.drawCircle(70f, 50f, 38f, fill(c(0xffd77a)))
        cv.drawCircle(86f, 40f, 34f, fill(Tokens.Color.PAPER))
    }

    fun balloon(cx: Float, cy: Float, color: Int) = Piece(cx - 30, cx + 30) { cv ->
        val string = Path().apply { moveTo(cx, cy + 40); rQuadTo(-10f, 24f, 4f, 50f) }
        cv.drawPath(string, stroke(c(0x8a7a66), 2.5f, round = false))
        cv.drawOval(RectF(cx - 30, cy - 38, cx + 30, cy + 38), fill(color))
        cv.drawOval(RectF(cx - 17, cy - 25, cx - 3, cy - 3), fill(0xFFFFFFFF.toInt(), 0.35f))
    }

    private val heartPath = Svg.path("M0 26C-44-6-22-40 0-16C22-40 44-6 0 26Z")
    private fun drawHeart(cv: Canvas, cx: Float, cy: Float, s: Float, color: Int) =
        cv.at(cx, cy, s) { drawPath(heartPath, fill(color)) }
    fun heart(cx: Float, cy: Float, s: Float, color: Int) = Piece(cx - 33 * s, cx + 33 * s) { cv -> drawHeart(cv, cx, cy, s, color) }

    private val shamrockStem = Svg.path("M0 8q4 22-10 34")
    fun shamrock(cx: Float, cy: Float, s: Float) = Piece(cx - 40 * s, cx + 40 * s) { cv ->
        cv.at(cx, cy, s) {
            drawPath(shamrockStem, stroke(c(0x1f8a4c), 6f))
            val leafColor = c(0x27a35b)
            drawHeart(this, 0f, -22f, 0.62f, leafColor)
            for (r in floatArrayOf(120f, -120f)) {
                save(); rotate(r, 0f, 2f); drawHeart(this, 0f, -22f, 0.62f, leafColor); restore()
            }
        }
    }

    fun coin(cx: Float, cy: Float, r: Float) = Piece(cx - r, cx + r) { cv ->
        cv.drawCircle(cx, cy, r, fill(Tokens.Color.GOLD))
        cv.drawCircle(cx, cy, r - 6, stroke(c(0xe9ae00), 3f, round = false))
    }

    fun daisy(cx: Float, cy: Float, s: Float, petal: Int) = Piece(cx - 38 * s, cx + 38 * s) { cv ->
        cv.at(cx, cy, s) {
            val p = fill(petal)
            for (i in 0 until 8) { save(); rotate(i * 45f); drawOval(RectF(-9f, -38f, 9f, -6f), p); restore() }
            drawCircle(0f, 0f, 11f, fill(Tokens.Color.GOLD))
        }
    }

    private val tulipStem = Svg.path("M0 6V46")
    private val tulipLeaf = Svg.path("M0 34q18-4 20-22q-14 2-20 22z")
    private val tulipHead = Svg.path("M-20-30q6 10 10 0q4-12 10 0q6-12 10 0q4 10 10 0q4 40-20 40q-24 0-20-40z")
    fun tulip(cx: Float, cy: Float, color: Int) = Piece(cx - 20, cx + 20) { cv ->
        cv.at(cx, cy) {
            val green = c(0x3f8a4a)
            drawPath(tulipStem, stroke(green, 6f))
            drawPath(tulipLeaf, fill(green))
            drawPath(tulipHead, fill(color))
        }
    }

    private val tiePath = Svg.path("M-10-42h20l-5 12l12 46l-17 22l-17-22l12-46z")
    private val tieStripes = Svg.path("M-9 2l20-10M-12 18l25-12")
    fun tie(cx: Float, cy: Float, color: Int, stripe: Int) = Piece(cx - 17, cx + 17) { cv ->
        cv.at(cx, cy) {
            drawPath(tiePath, fill(color))
            drawPath(tieStripes, stroke(stripe, 5f, round = false))
        }
    }

    private val acornCap = Svg.path("M-21 0q21-26 42 0z")
    fun acorn(cx: Float, cy: Float, rot: Float) = Piece(cx - 24, cx + 24) { cv ->
        cv.at(cx, cy, rotate = rot) {
            drawOval(RectF(-17f, -12f, 17f, 36f), fill(c(0xb5762c)))
            val brown = fill(c(0x6b4320))
            drawPath(acornCap, brown)
            drawRoundRect(RectF(-3f, -22f, 3f, -12f), 3f, 3f, brown)
        }
    }

    private val pineTree = Svg.path("M0-44l22 30h-12l18 26h-14l20 26h-68l20-26h-14l18-26h-12z")
    private val pineSnow = Svg.path("M0-44l10 14q-10 6-20 0zM-18 12q18 8 36 0l6 8q-24 10-48 0z")
    fun pine(cx: Float, cy: Float, s: Float) = Piece(cx - 34 * s, cx + 34 * s) { cv ->
        cv.at(cx, cy, s) {
            drawRect(-6f, 34f, 6f, 48f, fill(c(0x6b4320)))
            drawPath(pineTree, fill(c(0x2f6a45)))
            drawPath(pineSnow, fill(0xFFFFFFFF.toInt(), 0.85f))
        }
    }

    /** A melon slice: the mock's arcs "a40 40 0 0 0 80 0" are half circles that bow downward. */
    fun melon(cx: Float, cy: Float) = Piece(cx - 40, cx + 40) { cv ->
        cv.at(cx, cy) {
            fun bowl(r: Float) = Path().apply { moveTo(-r, -10f); arcTo(RectF(-r, -10f - r, r, -10f + r), 180f, -180f, false); close() }
            drawPath(bowl(40f), fill(c(0x3f8a4a)))
            drawPath(bowl(33f), fill(c(0xef5a5a)))
            val seed = fill(Tokens.Color.INK)
            drawCircle(-14f, 2f, 3f, seed); drawCircle(0f, 10f, 3f, seed); drawCircle(14f, 2f, 3f, seed)
        }
    }

    fun sunny(cx: Float, cy: Float, r: Float) = Piece(cx - r - 16, cx + r + 16) { cv ->
        cv.at(cx, cy) {
            val p = fill(Tokens.Color.GOLD)
            for (i in 0 until 12) { save(); rotate(i * 30f); drawRoundRect(RectF(-3f, -r - 16, 3f, -r - 4), 3f, 3f, p); restore() }
            drawCircle(0f, 0f, r, p)
        }
    }

    // ------------------------------------------------------------ confetti

    private val CONFETTI_COLORS = intArrayOf(c(0xffc704), c(0xe2336b), c(0x2f7fd1), c(0x3b8f4a), c(0xf08a24), c(0x8e44ad))

    /** One bit of confetti: a 16 × 8 strip turned about its corner, or a dot of radius 6. */
    class Bit(val x: Float, val y: Float, val color: Int, val rot: Float, val strip: Boolean) {
        /** Its box on the screen, for keeping it off words. */
        val bounds: RectF = if (!strip) RectF(x - 6, y - 6, x + 6, y + 6) else {
            val a = Math.toRadians(rot.toDouble())
            val xs = floatArrayOf(0f, 16f, 16f, 0f); val ys = floatArrayOf(0f, 0f, 8f, 8f)
            val r = RectF(Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE)
            for (k in 0 until 4) {
                val px = (x + xs[k] * cos(a) - ys[k] * sin(a)).toFloat()
                val py = (y + xs[k] * sin(a) + ys[k] * cos(a)).toFloat()
                r.union(px, py)
            }
            r
        }

        fun draw(cv: Canvas, paint: Paint) {
            paint.color = color
            if (strip) {
                cv.save(); cv.rotate(rot, x, y); cv.drawRoundRect(RectF(x, y, x + 16, y + 8), 2f, 2f, paint); cv.restore()
            } else cv.drawCircle(x, y, 6f, paint)
        }
    }

    /**
     * The mock's confetti(seed, n, w, h), the same bits in the same places: its random numbers
     * come from the same formula, done in doubles as JavaScript does it.
     */
    fun confetti(seed: Int, n: Int, w: Float, h: Float): List<Bit> {
        var s = seed.toLong()
        fun r(): Double {
            val v = s.toDouble() * 1103515245.0 + 12345.0
            s = v.toLong() and 0x7fffffffL
            return s.toDouble() / 0x7fffffff
        }
        val out = ArrayList<Bit>(n)
        repeat(n) {
            val x = r() * w
            val y = r() * h
            val color = CONFETTI_COLORS[(r() * 6).toInt()]
            val rot = (r() * 180).toInt().toFloat()
            val strip = r() > 0.5
            // toFixed(0): round half up.
            out.add(Bit(Math.floor(x + 0.5).toFloat(), Math.floor(y + 0.5).toFloat(), color, rot, strip))
        }
        return out
    }

    /** New Year's confetti, which sits in the ornament box behind the stars. */
    fun confettiPiece(seed: Int, n: Int) = Piece(0f, WIDTH) { cv ->
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        for (b in confetti(seed, n, WIDTH, HEIGHT)) b.draw(cv, p)
    }

    // ---------------------------------------------------------------- edges

    /** Christmas lights along the top, [w] wide: a wire in loops, a bulb under each loop. */
    fun lights(cv: Canvas, w: Float) {
        val cols = intArrayOf(c(0xd8372b), c(0xffc704), c(0x3b8f4a), c(0x2f7fd1), c(0xf08a24))
        // Mock: 26 bulbs across 1420. Other widths keep that spacing.
        val n = if (w == 1420f) 26 else maxOf(1, (w * 26 / 1420f).roundToInt())
        val seg = w / n
        val wire = Path().apply { moveTo(0f, 4f) }
        var qx = 0f; var qy = 0f
        for (i in 0 until n) {
            val x = (i + 0.5f) * seg
            wire.quadTo(x - seg / 4, 26f, x, 14f)
            qx = x - seg / 4; qy = 26f
            // T: the control point mirrors the last one about the current point.
            wire.quadTo(2 * x - qx, 2 * 14f - qy, (i + 1) * seg, 4f)
        }
        val ink = c(0x5b5346)
        cv.drawPath(wire, stroke(ink, 3f, round = false))
        for (i in 0 until n) {
            val x = (i + 0.5f) * seg
            cv.drawRoundRect(RectF(x - 5, 12f, x + 5, 21f), 2f, 2f, fill(ink))
            cv.drawOval(RectF(x - 10, 19f, x + 10, 49f), fill(cols[i % 5]))
        }
    }

    /** A string of pennants along the top, [w] wide, in [colors] by turn. */
    fun bunting(cv: Canvas, colors: IntArray, w: Float) {
        cv.drawPath(Path().apply { moveTo(0f, 6f); quadTo(w / 2, 30f, w, 6f) }, stroke(c(0x8a7a66), 3f, round = false))
        val n = (w / 64f).roundToInt()
        for (i in 0 until n) {
            val x = (i + 0.5f) * w / n
            val y = 6 + 24 * (1 - (2 * x / w - 1).pow(2)) * 0.98f
            val flag = Path().apply { moveTo(x - 22, y - 2); rLineTo(44f, 0f); rLineTo(-22f, 40f); close() }
            cv.drawPath(flag, fill(colors[i % colors.size]))
        }
    }

    /** Height the edge decorations reach down from the top, for keeping confetti count honest. */
    const val LIGHTS_HEIGHT = 60f
    const val BUNTING_HEIGHT = 80f

    private val hatPath = Svg.path("M35 6L8 72h54z")
    private val hatStripes = Svg.path("M22 38l30 10M16 54l38 12")

    /**
     * The party hat on the logo, as the mock places it on the 150 px wide-hang logo: a 62 × 72 box
     * 46 px right of the logo's left edge and 32 px above it, turned 10° left about its middle.
     * Other logo sizes scale it.
     */
    fun partyHat(cv: Canvas, logo: RectF) {
        val k = logo.width() / Tokens.Size.WIDE_LOGO
        val bw = 62f * k; val bh = 72f * k
        val bx = logo.left + 46f * k; val by = logo.top - 32f * k
        cv.save()
        cv.rotate(-10f, bx + bw / 2, by + bh / 2)
        // The 70 × 80 drawing fits the box by its width and centers in its height (SVG "meet").
        val s = minOf(bw / 70f, bh / 80f)
        cv.translate(bx + (bw - 70f * s) / 2, by + (bh - 80f * s) / 2)
        cv.scale(s, s)
        cv.drawPath(hatPath, fill(c(0xe2336b)))
        cv.drawPath(hatStripes, stroke(Tokens.Color.GOLD, 6f, round = false))
        cv.drawCircle(35f, 7f, 7f, fill(Tokens.Color.GOLD))
        cv.restore()
    }
}
