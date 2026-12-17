package com.pamcal.settings

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.pamcal.ui.HomeIntent

/**
 * Floats one gold "Back to the calendar" button over Android's Settings, so
 * nobody is stranded there (the frame has no Back or Home button).
 *
 * It runs as a foreground service so Android does not stop it while PamCal is
 * in the background, however deep into Android's Settings she wanders. It
 * removes its window and stops when any PamCal screen comes to the front
 * ([pamcalInFront], called from App's activity callbacks), so the button never
 * sits over PamCal's own screens.
 */
class OverlayService : Service() {
    private var windowManager: WindowManager? = null

    /** The floating button while it is on screen. */
    internal var overlayView: View? = null
        private set

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        startForeground(NOTIFICATION_ID, notification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_HIDE) hideNow() else showNow()
        return START_NOT_STICKY
    }

    internal fun showNow() {
        if (overlayView != null) return
        val view = BackPillView(this).apply { onTap = { backToCalendar() } }
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.END
            x = MARGIN
            y = MARGIN
        }
        try {
            windowManager?.addView(view, lp)
            overlayView = view
        } catch (e: Exception) {
            // No grant after all: do not leave a service running for nothing.
            stopSelf()
        }
    }

    internal fun hideNow() {
        overlayView?.let { runCatching { windowManager?.removeView(it) } }
        overlayView = null
        stopForeground(true)
        stopSelf()
    }

    private fun backToCalendar() {
        startActivity(HomeIntent.of(this), AndroidSettings.noAnimation(this))
        // The button comes down when the calendar is in front (App calls
        // pamcalInFront on resume), so Android's Settings is never shown without it.
    }

    override fun onDestroy() {
        overlayView?.let { runCatching { windowManager?.removeView(it) } }
        overlayView = null
        if (instance === this) instance = null
        super.onDestroy()
    }

    private fun notification(): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Back button", NotificationManager.IMPORTANCE_MIN))
            Notification.Builder(this, CHANNEL)
        } else @Suppress("DEPRECATION") Notification.Builder(this)
        return builder.setSmallIcon(android.R.drawable.ic_menu_revert).setContentTitle("PamCal").build()
    }

    companion object {
        private const val ACTION_HIDE = "com.pamcal.HIDE_BACK_BUTTON"
        private const val NOTIFICATION_ID = 7
        private const val CHANNEL = "back"
        private const val MARGIN = 48

        @Volatile
        internal var instance: OverlayService? = null

        /** Puts the button up. Call just before starting Android's Settings. */
        fun show(context: Context) {
            val i = Intent(context, OverlayService::class.java)
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(i) else context.startService(i)
        }

        /** A PamCal screen is in front: take the button down. Does nothing when it is not up. */
        fun pamcalInFront() {
            instance?.hideNow()
        }
    }
}
