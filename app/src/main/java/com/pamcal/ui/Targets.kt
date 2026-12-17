package com.pamcal.ui

import android.graphics.RectF
import android.view.MotionEvent
import kotlin.math.abs

/**
 * The places a view can be tapped, recorded while it draws, so what is tapped is exactly what is
 * on the glass. Each has a name ("save", "day:2026-12-18") that tests use to find it.
 */
class Targets {
    class Target(val id: String, val rect: RectF, val action: () -> Unit)

    private val list = ArrayList<Target>()

    val all: List<Target> get() = list

    fun clear() = list.clear()

    /** Adds a target. A rect shorter than the 88 px minimum is grown about its middle. */
    fun add(id: String, rect: RectF, action: () -> Unit) {
        val r = RectF(rect)
        val min = Tokens.Size.TAP_MIN.toFloat()
        if (r.height() < min) r.inset(0f, (r.height() - min) / 2f)
        list.add(Target(id, r, action))
    }

    /** The target under the point. Later targets were drawn on top, so they win. */
    fun at(x: Float, y: Float): Target? = list.lastOrNull { it.rect.contains(x, y) }

    fun find(id: String): Target? = list.lastOrNull { it.id == id }
}

/**
 * Turns touches into taps on [targets], and sideways swipes into [onSwipe] (-1 for a swipe to
 * the left, +1 to the right). A finger that moves more than [SLOP] px is not a tap: the frame's
 * reported density is wrong, so the system's touch slop is not used.
 */
class Tapper(private val targets: Targets, private val onSwipe: ((Int) -> Unit)? = null) {
    private var down: Targets.Target? = null
    private var downX = 0f
    private var downY = 0f
    private var moved = false

    fun onTouch(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                down = targets.at(e.x, e.y)
                downX = e.x
                downY = e.y
                moved = false
            }
            MotionEvent.ACTION_MOVE -> if (abs(e.x - downX) > SLOP || abs(e.y - downY) > SLOP) moved = true
            MotionEvent.ACTION_UP -> {
                val dx = e.x - downX
                val dy = e.y - downY
                val start = down
                down = null
                if (onSwipe != null && abs(dx) >= SWIPE && abs(dx) > abs(dy) * 1.5f) {
                    onSwipe.invoke(if (dx < 0) -1 else 1)
                } else if (!moved && start != null && targets.at(e.x, e.y)?.id == start.id) {
                    start.action()
                }
            }
            MotionEvent.ACTION_CANCEL -> down = null
        }
        return true
    }

    companion object {
        /** About 4 mm on this glass. */
        const val SLOP = 24f
        /** A sideways swipe of at least this many px, about 0.85 inch, changes the month. */
        const val SWIPE = 120f
    }
}
