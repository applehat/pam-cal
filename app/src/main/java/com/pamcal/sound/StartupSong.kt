package com.pamcal.sound

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import com.pamcal.R
import java.io.File
import java.util.zip.ZipFile

/**
 * The owner's jingle, "No Wifi Needed" (res/raw/startup_song.mp3, 12 s). PamCal plays it once
 * per boot, the first time it comes up after the boot. The owner chose the app over the boot
 * animation (docs/startup-song.md); the check below only keeps the two from doubling up if a boot
 * zip with audio is ever installed.
 */
object StartupSong {
    private const val TAG = "PamCalSong"
    private const val FILE = "pamcal_startup_song"
    private const val HANDLED = "handled_boot"

    /** Android 8.1's bootanimation reads this before it plays audio.wav. Unset means allowed. */
    const val PLAY_SOUND_PROP = "persist.sys.bootanim.play_sound"

    /** Where bootanimation looks, in its own order. The first that exists is the one it plays. */
    private val BOOT_ZIPS = listOf("/oem/media/bootanimation.zip", "/system/media/bootanimation.zip")

    private var player: MediaPlayer? = null

    /** What [claimStart] found: this boot, the boot last handled, and whether this is the first start on this boot. */
    class Start(val now: BootMark, val last: BootMark?) {
        val first: Boolean get() = last == null || !now.sameBootAs(last)
    }

    /**
     * The once-per-boot signal, shared by the song and the welcome screen: reads the boot last
     * handled, stores this boot as handled (first, with commit, so a crash cannot make it fire
     * twice), and says whether this is PamCal's first start on this boot. Call once, from
     * HomeActivity.onCreate. Quick enough for the main thread: one setting and one small file.
     */
    fun claimStart(context: Context): Start {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val start = Start(bootMark(app), BootMark.decode(prefs.getString(HANDLED, null)))
        prefs.edit().putString(HANDLED, start.now.encode()).commit()
        return start
    }

    /**
     * Plays the song if [start] is the first start on this boot and nothing stops it. Works off the
     * main thread (it opens the boot zip's index). [songOn] is the "Start-up song" setting.
     */
    fun onAppStart(context: Context, songOn: Boolean, start: Start) {
        val app = context.applicationContext
        Thread {
            val choice = StartupRule.decide(songOn, start.now, start.last, bootAnimationPlays())
            Log.i(TAG, "start: $choice (boot ${start.now.encode()}, last ${start.last?.encode()})")
            if (choice == StartupChoice.PLAY) android.os.Handler(app.mainLooper).post { play(app) }
        }.apply { name = "startup-song" }.start()
    }

    fun bootMark(context: Context): BootMark {
        val count = runCatching { Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT) }.getOrNull()
        val id = runCatching { File("/proc/sys/kernel/random/boot_id").readText().trim() }.getOrNull()
        return BootMark(count, id, SystemClock.elapsedRealtime())
    }

    /** True when this boot's animation will have played the song (see [StartupRule.bootAnimationPlays]). */
    fun bootAnimationPlays(): Boolean =
        StartupRule.bootAnimationPlays(bootZipHasAudio(), systemProperty(PLAY_SOUND_PROP), systemProperty("ro.boot.bootreason"))

    private fun bootZipHasAudio(): Boolean {
        val zip = BOOT_ZIPS.map(::File).firstOrNull { it.isFile } ?: return false
        return runCatching {
            ZipFile(zip).use { z -> z.entries().asSequence().any { it.name.endsWith("/audio.wav") } }
        }.getOrDefault(false)
    }

    @Suppress("PrivateApi")
    private fun systemProperty(key: String): String? = runCatching {
        Class.forName("android.os.SystemProperties").getMethod("get", String::class.java).invoke(null, key) as String
    }.getOrNull()

    val isPlaying: Boolean get() = runCatching { player?.isPlaying == true }.getOrDefault(false)

    /** Plays the song once, on the music stream, from the start. Never loops. Main thread. */
    fun play(context: Context) {
        stop()
        val afd = context.resources.openRawResourceFd(R.raw.startup_song) ?: return
        val mp = MediaPlayer()
        try {
            mp.setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
            )
            @Suppress("DEPRECATION")
            mp.setAudioStreamType(AudioManager.STREAM_MUSIC)
            mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            afd.close()
            mp.isLooping = false
            mp.setOnCompletionListener { done(it) }
            mp.setOnErrorListener { p, what, extra -> Log.w(TAG, "player error $what/$extra"); done(p); true }
            mp.prepare()
            player = mp
            mp.start()
        } catch (e: Exception) {
            Log.w(TAG, "could not play", e)
            runCatching { afd.close() }
            mp.release()
            if (player === mp) player = null
        }
    }

    fun stop() {
        player?.let { done(it) }
    }

    private fun done(p: MediaPlayer) {
        runCatching { p.stop() }
        p.release()
        if (player === p) player = null
    }
}
