package com.pamcal.watch

import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.util.Log
import com.pamcal.core.WatchRule
import com.pamcal.core.WatchRule.Act
import com.pamcal.ui.HomeIntent

/**
 * The watcher. It runs in its own small process (`com.pamcal:watch`, no screens, no plans, no
 * fonts), started at boot and by the app, and every [WatchRule.TICK_MS] it looks at the calendar:
 *
 * - Is the main process running, and is a PamCal screen the one in front? Asked of Android
 *   ([ActivityManager.getRunningAppProcesses], which lists only this app's own processes).
 * - Is Android showing a "has stopped" or "isn't responding" dialog for it? Asked of Android too
 *   ([ActivityManager.getProcessesInErrorState]). Killing the process takes the dialog with it.
 * - Is the main thread answering? It sends a ping broadcast; the main process answers it on its
 *   main thread ([WatchLink.Pulse]), so a frozen screen stops answering even though its process
 *   is alive.
 *
 * [WatchRule] decides. It never acts while Android's Settings is open through PamCal's own row,
 * or while the screen rests; the main process tells it both ([WatchLink]).
 *
 * It holds no wakelock: the frame never sleeps (the screen rests by its light only), so a plain
 * Handler keeps time. It runs as a foreground service so Android does not stop it when the
 * calendar is not in front; there is no status bar on the frame, so its notification is never seen.
 */
class WatchService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var am: ActivityManager

    private var mainPid: Int? = null
    private var processSince = 0L
    private var lastAnswer = 0L
    private var awaySince: Long? = null
    private var androidSettingsSince: Long? = null
    private var resting = false
    private var lastAct = Act.NOTHING
    private var restarting = false

    private val pong = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.getIntExtra(WatchLink.EXTRA_PID, -1) == mainPid) lastAnswer = SystemClock.elapsedRealtime()
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            runCatching { look() }.onFailure { Log.w(TAG, "look failed", it) }
            handler.postDelayed(this, WatchRule.TICK_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        foreground()
        registerReceiver(pong, IntentFilter(WatchLink.PONG), null, handler)
        handler.postDelayed(tick, FIRST_LOOK_MS)
        Log.i(TAG, "watching")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Every start may have come through startForegroundService; answer it every time.
        foreground()
        val now = SystemClock.elapsedRealtime()
        when (intent?.action) {
            WatchLink.ACTION_ANDROID_SETTINGS -> { androidSettingsSince = now; Log.i(TAG, "Android settings open") }
            WatchLink.ACTION_REST -> resting = intent.getBooleanExtra(WatchLink.EXTRA_RESTING, false)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        runCatching { unregisterReceiver(pong) }
        super.onDestroy()
    }

    private fun look() {
        if (restarting) return
        val now = SystemClock.elapsedRealtime()
        val main = am.runningAppProcesses?.firstOrNull { it.processName == packageName }
        // Android 8.1 leaves a process that has crashed or is not responding out of the running
        // list above, so its error is asked for on its own.
        val failing = am.processesInErrorState?.firstOrNull { it.processName == packageName }
        val pid = main?.pid ?: failing?.pid
        val alive = pid != null
        val inFront = main?.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
        val error = failing != null
        if (pid != mainPid) {
            // A new main process (or none): its start counts as an answer, and it starts bright.
            mainPid = pid
            processSince = now
            lastAnswer = now
            resting = false
        }
        awaySince = if (alive && inFront) null else (awaySince ?: now)
        androidSettingsSince = WatchRule.androidSettingsStillOpen(androidSettingsSince, now, inFront)
        val seen = WatchRule.Seen(now, alive, inFront, lastAnswer, processSince, awaySince, androidSettingsSince, resting, error)
        val act = WatchRule.decide(seen)
        if (act != lastAct) Log.i(TAG, "$act: $seen")
        lastAct = act
        when (act) {
            Act.NOTHING -> if (alive) ping()
            Act.START_HOME -> {
                awaySince = now // wait the full time again before the next try
                startHome("not in front or not running")
            }
            Act.RESTART -> restartFrozen(pid!!, now - lastAnswer, error)
            Act.KILL -> {
                runCatching { CrashLog.record(this, CrashLog.FROZEN, "Android showed an error dialog over Android settings; the watcher ended the app.") }
                Process.killProcess(pid!!)
            }
        }
    }

    private fun ping() {
        sendBroadcast(Intent(WatchLink.PING).setPackage(packageName).addFlags(Intent.FLAG_RECEIVER_FOREGROUND))
    }

    /**
     * The main thread has not answered: write it down, ask it for its stacks (SIGQUIT writes them to
     * /data/anr, as an ANR would), then kill it and start the calendar.
     */
    private fun restartFrozen(pid: Int, silentMs: Long, error: Boolean) {
        restarting = true
        runCatching {
            val why = if (error) "Android showed an error dialog for it" else "The main thread did not answer for ${silentMs / 1000} s"
            CrashLog.record(this, CrashLog.FROZEN, "$why; the watcher restarted it. Its stacks went to /data/anr/ (SIGQUIT).")
        }
        if (!error) Process.sendSignal(pid, Process.SIGNAL_QUIT)
        handler.postDelayed({
            Process.killProcess(pid)
            startHome(if (error) "error dialog" else "frozen for ${silentMs / 1000} s")
            restarting = false
        }, STACKS_MS)
    }

    private fun startHome(why: String) {
        Log.w(TAG, "starting the calendar: $why")
        runCatching {
            startActivity(HomeIntent.of(this))
        }.onFailure { Log.w(TAG, "could not start the calendar", it) }
    }

    private fun foreground() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Watcher", NotificationManager.IMPORTANCE_MIN))
            Notification.Builder(this, CHANNEL)
        } else @Suppress("DEPRECATION") Notification.Builder(this)
        startForeground(NOTIFICATION_ID, builder.setSmallIcon(android.R.drawable.ic_menu_rotate).setContentTitle("PamCal").build())
    }

    companion object {
        private const val TAG = "PamCalWatch"
        private const val NOTIFICATION_ID = 8
        private const val CHANNEL = "watch"
        /** The first look after the watcher starts; at boot the calendar is still coming up. */
        private const val FIRST_LOOK_MS = 5_000L
        /** Time for the frozen process to write its stacks before it is killed. */
        private const val STACKS_MS = 1_500L
    }
}
