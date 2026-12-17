package com.pamcal.watch

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** At boot, start the watcher (it runs in the watcher's own process, like this receiver). */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) WatchLink.start(context)
    }
}
