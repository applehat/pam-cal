package com.pamcal.ui

import android.graphics.Path

/**
 * Reads the path data the mock writes in SVG ("M0-34C22-22 26 8 0 34Z") into an Android Path,
 * so the season ornaments are drawn from SVG shapes.
 * Commands M L H V C Q T Z, absolute and relative. Arcs are not read: the one arc in the mock
 * (the melon) is drawn with Path.arcTo where it is used.
 */
object Svg {

    fun path(d: String): Path {
        val p = Path()
        val t = Tokens(d)
        var cmd = ' '
        var x = 0f; var y = 0f
        var sx = 0f; var sy = 0f
        // Last quadratic control point, for T.
        var qx = Float.NaN; var qy = Float.NaN
        while (true) {
            val c = t.command()
            if (c != null) cmd = c else if (!t.hasNumber()) break
            val rel = cmd.isLowerCase()
            val ox = if (rel) x else 0f
            val oy = if (rel) y else 0f
            var quad = false
            when (cmd.uppercaseChar()) {
                'M' -> {
                    x = ox + t.num(); y = oy + t.num(); p.moveTo(x, y); sx = x; sy = y
                    // Numbers after a moveto are linetos.
                    cmd = if (rel) 'l' else 'L'
                }
                'L' -> { x = ox + t.num(); y = oy + t.num(); p.lineTo(x, y) }
                'H' -> { x = ox + t.num(); p.lineTo(x, y) }
                'V' -> { y = oy + t.num(); p.lineTo(x, y) }
                'C' -> {
                    val x1 = ox + t.num(); val y1 = oy + t.num()
                    val x2 = ox + t.num(); val y2 = oy + t.num()
                    x = ox + t.num(); y = oy + t.num()
                    p.cubicTo(x1, y1, x2, y2, x, y)
                }
                'Q' -> {
                    qx = ox + t.num(); qy = oy + t.num()
                    x = ox + t.num(); y = oy + t.num()
                    p.quadTo(qx, qy, x, y); quad = true
                }
                'T' -> {
                    val cx = if (qx.isNaN()) x else 2 * x - qx
                    val cy = if (qy.isNaN()) y else 2 * y - qy
                    qx = cx; qy = cy
                    x = ox + t.num(); y = oy + t.num()
                    p.quadTo(cx, cy, x, y); quad = true
                }
                'Z' -> { p.close(); x = sx; y = sy }
                else -> throw IllegalArgumentException("SVG command $cmd is not read")
            }
            if (!quad) { qx = Float.NaN; qy = Float.NaN }
            if (cmd.uppercaseChar() == 'Z' && !t.hasCommand()) break
        }
        return p
    }

    private class Tokens(val s: String) {
        var i = 0
        private fun skip() { while (i < s.length && (s[i] == ' ' || s[i] == ',' || s[i] == '\n')) i++ }
        fun hasCommand(): Boolean { skip(); return i < s.length && s[i].isLetter() }
        fun hasNumber(): Boolean { skip(); return i < s.length && (s[i].isDigit() || s[i] == '-' || s[i] == '.' || s[i] == '+') }
        fun command(): Char? { skip(); return if (i < s.length && s[i].isLetter()) s[i++] else null }
        fun num(): Float {
            skip()
            val start = i
            if (i < s.length && (s[i] == '-' || s[i] == '+')) i++
            var dot = false
            while (i < s.length && (s[i].isDigit() || (s[i] == '.' && !dot))) { if (s[i] == '.') dot = true; i++ }
            return s.substring(start, i).toFloat()
        }
    }
}
