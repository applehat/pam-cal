package com.pamcal.watch

import android.content.Context
import android.os.Process
import android.os.SystemClock
import android.util.Log
import com.pamcal.BuildConfig
import com.pamcal.core.CrashRule
import com.pamcal.sound.StartupSong
import java.io.File
import java.io.FileOutputStream
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A small rolling crash log in the app's files: `files/crashes/`, one text file per crash, the
 * last [KEEP] kept. Each starts with one line the app reads back (`boot=... elapsed=... kind=...`)
 * and then, for a person, the frame's time, the app version and the stack.
 *
 * [install] sets the uncaught-exception handler in each process: it writes the file, then ends
 * the process itself, the way `kill -9` would. It does not hand the crash to Android's own
 * handler, because this firmware's Android then puts "PamCal has stopped" over the calendar on the
 * very first crash, and no setting on it turns that off (docs/crash-recovery.md "Coming back after a crash"). To
 * Android it is a process that died; as the Home app it is started again in about 2 s.
 *
 * The main process's crashes and the watcher's kills of a frozen app (kind [FROZEN]) count
 * towards safe mode ([CrashRule]); the watcher's own crashes do not.
 *
 * To read it: `adb -s <serial> shell su -c "cat /data/data/com.pamcal/files/crashes/\*"`.
 */
object CrashLog {
    private const val TAG = "PamCalCrash"
    const val KEEP = 20
    const val CRASH = "crash"
    const val FROZEN = "frozen"
    const val WATCH_CRASH = "watch-crash"
    private const val DIR = "crashes"
    private const val CLEARED = "cleared"

    /** [end] runs after the entry is written: by default the process ends at once. The desktop tests pass their own. */
    fun install(context: Context, processName: String, end: (Thread, Throwable) -> Unit = { _, _ -> endProcess() }) {
        val app = context.applicationContext
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            try {
                Log.e(TAG, "crash in $processName, thread ${thread.name}", e)
                val kind = if (processName.endsWith(":watch")) WATCH_CRASH else CRASH
                record(app, kind, "process $processName, thread ${thread.name}\n\n${stack(e)}")
            } catch (_: Throwable) {
                // Never let the log stop the crash from ending the process.
            }
            end(thread, e)
        }
    }

    private fun endProcess() {
        Process.killProcess(Process.myPid())
        System.exit(10)
    }

    /** Writes one entry, synced to the flash before it returns, and drops the oldest beyond [KEEP]. */
    @Synchronized
    fun record(context: Context, kind: String, text: String) {
        val dir = dir(context)
        val files = entries(dir)
        val next = (files.lastOrNull()?.nameWithoutExtension?.toLongOrNull() ?: 0L) + 1
        val now = moment(context)
        val wall = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS zzz", Locale.US).format(Date())
        val body = buildString {
            append("boot=").append(now.boot).append(" elapsed=").append(now.elapsedMs).append(" kind=").append(kind).append('\n')
            append("PamCal ").append(BuildConfig.VERSION_NAME).append(" (").append(BuildConfig.VERSION_CODE).append(")")
            append(if (BuildConfig.DEBUG) " debug" else "").append('\n')
            append("Frame time ").append(wall).append(" (may be wrong after a power cut)\n")
            append(text).append('\n')
        }
        val file = File(dir, String.format(Locale.US, "%010d.txt", next))
        FileOutputStream(file).use { out ->
            out.write(body.toByteArray())
            out.fd.sync()
        }
        Log.e(TAG, "recorded ${file.name}: $kind")
        for (old in entries(dir).dropLast(KEEP)) old.delete()
    }

    /** The crashes that count towards safe mode, oldest first. */
    fun crashes(context: Context): List<CrashRule.Moment> = entries(dir(context)).mapNotNull { f ->
        val head = runCatching { f.bufferedReader().use { it.readLine() } }.getOrNull() ?: return@mapNotNull null
        val fields = head.split(' ').mapNotNull { p -> p.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
        val kind = fields["kind"]
        if (kind != CRASH && kind != FROZEN) return@mapNotNull null
        val elapsed = fields["elapsed"]?.toLongOrNull() ?: return@mapNotNull null
        CrashRule.Moment(fields["boot"] ?: return@mapNotNull null, elapsed)
    }

    /** True when the next start should be the safe screen, not the calendar. */
    fun safeMode(context: Context): Boolean = runCatching {
        CrashRule.safeMode(crashes(context), moment(context), cleared(context))
    }.getOrDefault(false)

    /** "Try again": the crashes so far no longer count. */
    fun clear(context: Context) {
        val now = moment(context)
        File(dir(context), CLEARED).writeText("${now.boot} ${now.elapsedMs}\n")
    }

    private fun cleared(context: Context): CrashRule.Moment? = runCatching {
        val parts = File(dir(context), CLEARED).readText().trim().split(' ')
        CrashRule.Moment(parts[0], parts[1].toLong())
    }.getOrNull()

    /** Now, on this boot: the boot count and the kernel's boot id, and uptime. */
    fun moment(context: Context): CrashRule.Moment {
        val mark = StartupSong.bootMark(context)
        return CrashRule.Moment("${mark.count ?: ""}|${mark.id ?: ""}", SystemClock.elapsedRealtime())
    }

    private fun dir(context: Context): File = File(context.filesDir, DIR).apply { mkdirs() }

    private fun entries(dir: File): List<File> =
        (dir.listFiles { f -> f.name.endsWith(".txt") } ?: emptyArray()).sortedBy { it.name }

    fun stack(e: Throwable): String = StringWriter().also { e.printStackTrace(PrintWriter(it)) }.toString()

    /** This process's name: "com.pamcal" for the calendar, "com.pamcal:watch" for the watcher. API 27 has no Application.getProcessName. */
    fun processName(): String = runCatching {
        File("/proc/self/cmdline").readBytes().takeWhile { it != 0.toByte() }.toByteArray().toString(Charsets.UTF_8)
    }.getOrDefault("")
}
