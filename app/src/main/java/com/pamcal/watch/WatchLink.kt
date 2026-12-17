package com.pamcal.watch

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Process

/**
 * The main process's side of the watcher ([WatchService], in `com.pamcal:watch`). Every call is
 * one small message and never throws: the calendar must not fail because its watcher did.
 */
object WatchLink {
    const val PING = "com.pamcal.watch.PING"
    const val PONG = "com.pamcal.watch.PONG"
    const val EXTRA_PID = "pid"
    const val ACTION_ANDROID_SETTINGS = "com.pamcal.watch.ANDROID_SETTINGS"
    const val ACTION_REST = "com.pamcal.watch.REST"
    const val EXTRA_RESTING = "resting"

    /** Starts the watcher if it is not running. From App.onCreate and at boot. */
    fun start(context: Context) {
        runCatching {
            val i = Intent(context, WatchService::class.java)
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(i) else context.startService(i)
        }
    }

    /** The "Android settings" row opened Android's Settings: leave it alone until a PamCal screen is back. */
    fun androidSettingsOpened(context: Context) = send(context, Intent(ACTION_ANDROID_SETTINGS))

    private var lastResting: Boolean? = null

    /** Screen rest changed: while dim or dark the watcher never acts on a living calendar. */
    fun resting(context: Context, resting: Boolean) {
        if (lastResting == resting) return
        lastResting = resting
        send(context, Intent(ACTION_REST).putExtra(EXTRA_RESTING, resting))
    }

    private fun send(context: Context, intent: Intent) {
        runCatching { context.startService(intent.setClass(context, WatchService::class.java)) }
    }

    /**
     * Answers the watcher's pings, on the main thread (a receiver registered with no handler runs
     * there), so a frozen screen stops answering. Registered once, in App.onCreate.
     */
    object Pulse : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            context.sendBroadcast(Intent(PONG).setPackage(context.packageName).putExtra(EXTRA_PID, Process.myPid()).addFlags(Intent.FLAG_RECEIVER_FOREGROUND))
        }

        fun register(context: Context) {
            runCatching { context.applicationContext.registerReceiver(this, IntentFilter(PING)) }
        }
    }
}
