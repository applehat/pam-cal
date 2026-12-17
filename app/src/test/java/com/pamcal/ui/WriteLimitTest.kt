package com.pamcal.ui

import android.text.SpannableStringBuilder
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The sheet's 120-character limit counts code points, as the store and the phone API do. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [27])
class WriteLimitTest {
    private val cake = "🎂"
    private val limit = WriteSheet.codePointLimit(WriteSheet.MAX_TEXT)

    /** What the field holds after [typed] is inserted at the end of [have]. */
    private fun type(have: String, typed: String): String {
        val dest = SpannableStringBuilder(have)
        val out = limit.filter(typed, 0, typed.length, dest, dest.length, dest.length) ?: typed
        return have + out
    }

    @Test fun emojiCountOnce() {
        val full = type(cake.repeat(119), cake)
        assertEquals(120, full.codePointCount(0, full.length))
        assertEquals(240, full.length)
        assertEquals(full, type(full, cake))
        assertEquals(full, type(full, "x"))
    }

    @Test fun aPasteIsCutToWhatFitsWithoutSplittingAnEmoji() {
        val have = "x".repeat(118)
        val out = type(have, cake.repeat(5))
        assertEquals(have + cake + cake, out)
    }
}
