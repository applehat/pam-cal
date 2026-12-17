package com.pamcal.ui

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.view.FrameMetrics
import android.view.View
import android.view.ViewTreeObserver
import android.view.Window

/**
 * Runs something once the next picture of a window is on the glass, not when it is asked for.
 *
 * The keyboard is another app's window. Asked to go at the moment the sheet changes, it went in
 * 10 to 20 ms, while the sheet's own new picture took 150 ms or more on this frame: for that
 * long the old sheet showed alone, without its keyboard (docs/display-flash.md). Asked once the sheet's new picture is finished, it goes one or two vsyncs after.
 *
 * "Finished" is Android's own frame report for the window ([Window.addOnFrameMetricsAvailableListener]),
 * for the first frame drawn after the call. If no report comes (nothing to draw, no hardware
 * drawing, a desktop test) it runs after [timeoutMs] anyway.
 */
object AfterFrame {

    fun run(view: View, timeoutMs: Long = 400, block: () -> Unit) {
        val window = (view.context as? Activity)?.window
        val main = Handler(Looper.getMainLooper())
        if (window == null || !view.isAttachedToWindow || !view.isHardwareAccelerated) {
            main.post(block)
            return
        }
        var fired = false
        // The vsync of the first frame drawn after this call; frames already on their way are not it.
        var vsyncNs = Long.MAX_VALUE
        val tree = view.rootView.viewTreeObserver
        lateinit var metrics: Window.OnFrameMetricsAvailableListener
        lateinit var onDraw: ViewTreeObserver.OnDrawListener
        val fire = Runnable {
            if (fired) return@Runnable
            fired = true
            runCatching { window.removeOnFrameMetricsAvailableListener(metrics) }
            if (tree.isAlive) runCatching { tree.removeOnDrawListener(onDraw) }
            block()
        }
        onDraw = ViewTreeObserver.OnDrawListener {
            // drawingTime is the frame's vsync in ms; FrameMetrics.VSYNC_TIMESTAMP is the same in ns.
            if (vsyncNs == Long.MAX_VALUE) vsyncNs = view.drawingTime * 1_000_000L - 1_000_000L
        }
        metrics = Window.OnFrameMetricsAvailableListener { _, m, _ ->
            if (m.getMetric(FrameMetrics.VSYNC_TIMESTAMP) >= vsyncNs) main.post(fire)
        }
        tree.addOnDrawListener(onDraw)
        window.addOnFrameMetricsAvailableListener(metrics, main)
        main.postDelayed(fire, timeoutMs)
        view.invalidate()
    }
}
