package com.pamcal.sound

/**
 * Which boot the frame is on. Android 8.1 gives three ways to tell, from best to worst:
 * Settings.Global.BOOT_COUNT (counted by Android itself at every boot), the kernel's
 * boot_id (a fresh random id per boot), and SystemClock.elapsedRealtime, which only starts
 * again from zero. The wall clock is no use: the frame has no clock chip and the date jumps.
 */
data class BootMark(val count: Int?, val id: String?, val elapsedMs: Long) {

    /** True when [earlier] was taken on this same boot. */
    fun sameBootAs(earlier: BootMark): Boolean = when {
        count != null && earlier.count != null -> count == earlier.count
        !id.isNullOrEmpty() && !earlier.id.isNullOrEmpty() -> id == earlier.id
        // Last resort: uptime only grows within a boot. A reboot that has already run longer
        // than the stored mark would be missed, so this is used only if both of the above fail.
        else -> elapsedMs >= earlier.elapsedMs
    }

    fun encode(): String = "${count ?: ""}|${id ?: ""}|$elapsedMs"

    companion object {
        fun decode(s: String?): BootMark? {
            val parts = s?.split('|') ?: return null
            if (parts.size != 3) return null
            val elapsed = parts[2].toLongOrNull() ?: return null
            return BootMark(parts[0].toIntOrNull(), parts[1].ifEmpty { null }, elapsed)
        }
    }
}

/** What to do about the start-up song when PamCal comes up. */
enum class StartupChoice {
    /** First start on this boot, the song is on, and nothing else has played it: play it. */
    PLAY,
    /** PamCal already came up once on this boot (the app was reopened, or the screen woke). */
    NOT_FIRST_START,
    /** The "Start-up song" setting is Off. */
    TURNED_OFF,
    /** The boot animation carries the song and was allowed to play it on this boot. */
    BOOT_ANIMATION_PLAYED,
}

object StartupRule {

    /**
     * Decides once per start. Whatever the answer, the caller stores [now] as the handled boot,
     * so turning the song on later in the day never sets it off at the next app start.
     */
    fun decide(songOn: Boolean, now: BootMark, lastHandled: BootMark?, bootAnimationPlays: Boolean): StartupChoice = when {
        lastHandled != null && now.sameBootAs(lastHandled) -> StartupChoice.NOT_FIRST_START
        !songOn -> StartupChoice.TURNED_OFF
        bootAnimationPlays -> StartupChoice.BOOT_ANIMATION_PLAYED
        else -> StartupChoice.PLAY
    }

    /** Boot reasons for which Android 8.1's boot animation keeps quiet (bootanimation_main.cpp). */
    private val QUIET_BOOT_REASONS = listOf("kernel_panic", "Panic", "Watchdog")

    /**
     * Mirrors playSoundsAllowed() in Android 8.1's bootanimation, for a boot that has finished:
     * the installed boot zip has an audio.wav, persist.sys.bootanim.play_sound is not false
     * (unset means allowed), and the boot was not a crash reboot.
     */
    fun bootAnimationPlays(zipHasAudio: Boolean, playSoundProp: String?, bootReason: String?): Boolean {
        if (!zipHasAudio) return false
        if (!propBool(playSoundProp, default = true)) return false
        if (!bootReason.isNullOrEmpty() && QUIET_BOOT_REASONS.any { it.equals(bootReason, ignoreCase = true) }) return false
        return true
    }

    /** property_get_bool from libcutils. */
    fun propBool(value: String?, default: Boolean): Boolean = when (value?.trim()) {
        "1", "y", "yes", "on", "true" -> true
        "0", "n", "no", "off", "false" -> false
        else -> default
    }
}
