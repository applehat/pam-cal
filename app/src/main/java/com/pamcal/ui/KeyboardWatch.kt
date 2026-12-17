package com.pamcal.ui

import android.app.Activity
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.widget.PopupWindow

/**
 * Measures the keyboard. HomeActivity is adjustNothing, so its own window never learns how tall
 * the keyboard is. This keeps an invisible, zero-wide popup that resizes for the keyboard, and
 * reports the height it loses: 0 when the keyboard is down.
 *
 * Not yet seen on the frame: written from how Android 8.1 resizes an adjustResize window.
 */
class KeyboardWatch(private val activity: Activity, private val onHeight: (Int) -> Unit) {
    private val probe = View(activity)
    private val popup = PopupWindow(probe, 0, WindowManager.LayoutParams.MATCH_PARENT).apply {
        softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        inputMethodMode = PopupWindow.INPUT_METHOD_NEEDED
        setBackgroundDrawable(ColorDrawable(0))
        isTouchable = false
        isFocusable = false
    }
    private var last = -1
    private val listener = ViewTreeObserver.OnGlobalLayoutListener { measure() }

    /** Starts watching. Call once the activity's window is showing (after onResume, from a post). */
    fun start(anchor: View) {
        if (popup.isShowing || activity.isFinishing) return
        if (anchor.windowToken == null) return
        probe.viewTreeObserver.addOnGlobalLayoutListener(listener)
        popup.showAtLocation(anchor, Gravity.NO_GRAVITY, 0, 0)
    }

    fun stop() {
        probe.viewTreeObserver.removeOnGlobalLayoutListener(listener)
        if (popup.isShowing) popup.dismiss()
    }

    private fun measure() {
        val visible = Rect()
        probe.getWindowVisibleDisplayFrame(visible)
        val screen = activity.window.decorView.rootView.height
        if (screen <= 0) return
        val h = (screen - visible.bottom).coerceAtLeast(0)
        if (h != last) {
            last = h
            onHeight(h)
        }
    }
}
