package com.pamcal.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import java.io.File

/**
 * Pictures of the pop-overs as they are on the glass: the December calendar (wide-home, tall-home)
 * underneath, then each layer laid out over the whole glass and drawn on top, in order.
 */
object PopoverShots {
    fun size(wide: Boolean): Pair<Int, Int> =
        if (wide) Tokens.Size.WIDE_WIDTH to Tokens.Size.WIDE_HEIGHT else Tokens.Size.TALL_WIDTH to Tokens.Size.TALL_HEIGHT

    /** Lays [v] out over the whole glass. */
    fun layOut(v: View, wide: Boolean) {
        val (w, h) = size(wide)
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
    }

    /** The calendar, then [layers] over it. Each is laid out first; [beforeDraw] runs after layout (to scroll). */
    fun over(wide: Boolean, vararg layers: View, beforeDraw: () -> Unit = {}): Bitmap {
        val sample = SampleData.december()
        val bitmap = Harness(sample.today, sample.plans, wide).render()
        for (v in layers) {
            if (v is Popover) v.show() else v.visibility = View.VISIBLE
            layOut(v, wide)
        }
        beforeDraw()
        val canvas = Canvas(bitmap)
        for (v in layers) v.draw(canvas)
        return bitmap
    }

    fun save(name: String, bitmap: Bitmap) {
        val out = File(System.getProperty("pamcal.builtDir") ?: "build/screenshots")
        out.mkdirs()
        val f = File(out, "$name.png")
        f.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        check(f.length() > 0) { "$f was not written" }
    }
}
