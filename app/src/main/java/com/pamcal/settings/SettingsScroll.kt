package com.pamcal.settings

import android.annotation.SuppressLint
import android.content.Context
import android.widget.ScrollView

/**
 * Scrolls the Settings rows on the glass. It tells [content] the size of the glass before
 * measuring it, so the rows lay out wide or tall from the glass, not from their own height, and
 * it keeps the title and the way back at the top while they scroll. The scroll bar never fades,
 * so it is plain there is more below.
 */
@SuppressLint("ViewConstructor")
class SettingsScroll(context: Context, val content: SettingsView) : ScrollView(context) {

    init {
        addView(content)
        isVerticalScrollBarEnabled = true
        isScrollbarFadingEnabled = false
        scrollBarSize = 12
        overScrollMode = OVER_SCROLL_NEVER
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        content.setViewport(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.getSize(heightMeasureSpec))
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        content.scrollTop = t.toFloat()
    }
}
