package com.pamcal.sound

import android.content.Context
import android.media.AudioManager

/**
 * The music stream's volume in five steps, the stream the start-up song plays on. The frame has a
 * speaker and no volume buttons anyone will find, so Settings has Quieter and Louder for it.
 * It is Android's own setting, so it holds after a restart.
 */
object Volume {
    const val STEPS = 5

    /** Stream index for a step, 1 to [STEPS], on a stream whose top index is [max] (15 on the frame). */
    fun index(level: Int, max: Int): Int = Math.round(max * level.coerceIn(1, STEPS) / STEPS.toFloat())

    /** The step nearest to [index]. */
    fun level(index: Int, max: Int): Int {
        var best = 1
        for (l in 1..STEPS) if (Math.abs(index(l, max) - index) < Math.abs(index(best, max) - index)) best = l
        return best
    }

    private fun audio(context: Context) = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    fun level(context: Context): Int {
        val a = audio(context)
        return level(a.getStreamVolume(AudioManager.STREAM_MUSIC), a.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
    }

    /** False if Android refused. */
    fun set(context: Context, level: Int): Boolean = runCatching {
        val a = audio(context)
        val i = index(level, a.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
        a.setStreamVolume(AudioManager.STREAM_MUSIC, i, 0)
        a.getStreamVolume(AudioManager.STREAM_MUSIC) == i
    }.getOrDefault(false)
}
