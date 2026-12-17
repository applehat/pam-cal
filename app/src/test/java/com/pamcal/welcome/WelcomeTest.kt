package com.pamcal.welcome

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import com.pamcal.core.Seasons
import com.pamcal.sound.BootMark
import com.pamcal.sound.StartupSong
import com.pamcal.ui.TestClock
import com.pamcal.ui.Themes
import com.pamcal.ui.Tokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [27])
class WelcomeTest {
    private val out = File(System.getProperty("pamcal.builtDir") ?: "build/screenshots")

    // ------------------------------------------------------- once per boot

    @Test fun firstStartOnABootAndNeverAgainOnIt() {
        val boot5 = BootMark(5, "a", 40_000)
        assertTrue("never handled", StartupSong.Start(boot5, null).first)
        assertFalse("same boot, later", StartupSong.Start(BootMark(5, "a", 90_000), boot5).first)
        assertTrue("next boot", StartupSong.Start(BootMark(6, "b", 30_000), boot5).first)
        assertTrue("no boot count, new boot id", StartupSong.Start(BootMark(null, "b", 30_000), BootMark(null, "a", 900_000)).first)
    }

    @Test fun claimStartIsTrueOnceThenFalseOnTheSameBoot() {
        val ctx = RuntimeEnvironment.getApplication()
        assertTrue(StartupSong.claimStart(ctx).first)
        assertFalse(StartupSong.claimStart(ctx).first)
        assertFalse(StartupSong.claimStart(ctx).first)
        // A stored mark from another boot (what the owner's next reboot will look like).
        ctx.getSharedPreferences("pamcal_startup_song", 0).edit().putString("handled_boot", "|other-boot|999999999999").commit()
        assertTrue(StartupSong.claimStart(ctx).first)
        assertFalse(StartupSong.claimStart(ctx).first)
    }

    // ------------------------------------------------------- the buttons

    private class Clock(var right: Boolean) : com.pamcal.AppClock by TestClock(LocalDate.of(2026, 12, 16)) {
        var trusted = 0
        override fun looksRight() = right
        override fun markTrusted() { trusted++ }
    }

    @Test fun yesTrustsTheClockAndShowsTheCalendar() {
        val clock = Clock(true)
        val calls = ArrayList<String>()
        WelcomeActions(clock, { calls.add("setdate") }, { calls.add("close") }).yes()
        assertEquals(1, clock.trusted)
        assertEquals(listOf("close"), calls)
    }

    @Test fun fixOpensSetTheDateThenTheCalendar() {
        val clock = Clock(true)
        val calls = ArrayList<String>()
        WelcomeActions(clock, { calls.add("setdate") }, { calls.add("close") }).fix()
        assertEquals(0, clock.trusted)
        assertEquals(listOf("setdate", "close"), calls)
    }

    @Test fun aWrongClockIsLostTrack() {
        assertTrue(WelcomeActions.lostTrack(Clock(false)))
        assertFalse(WelcomeActions.lostTrack(Clock(true)))
    }

    @Test fun lostTrackOffersOnlyFix() {
        val v = view(lost = true)
        var yes = 0
        var fix = 0
        v.onYes = { yes++ }
        v.onFix = { fix++ }
        render(v, true)
        assertEquals(1, v.targets.size)
        tap(v, v.targets[0].centerX(), v.targets[0].centerY())
        assertEquals(0, yes)
        assertEquals(1, fix)
    }

    @Test fun theNormalScreenOffersBoth() {
        for (wide in listOf(true, false)) {
            val v = view(lost = false)
            var yes = 0
            var fix = 0
            v.onYes = { yes++ }
            v.onFix = { fix++ }
            render(v, wide)
            val t = v.targets.sortedBy { it.left }
            assertEquals(2, t.size)
            for (r in t) assertTrue("$r too small", r.height() >= 88f && r.width() >= 88f && r.right <= v.width && r.bottom <= v.height)
            tap(v, t[0].centerX(), t[0].centerY())
            tap(v, t[1].centerX(), t[1].centerY())
            assertEquals(1, yes)
            assertEquals(1, fix)
        }
    }

    @Test fun theWelcomeIsALayerOverTheCalendarThatStaysUntilAnswered() {
        val c = Robolectric.buildActivity(com.pamcal.ui.HomeActivity::class.java).setup()
        val a = c.get()
        val welcome = a.layers.welcome
        assertTrue("a first start opens it", welcome.isOpen)
        assertTrue("in the calendar's own window", welcome.view.parent === a.layers.root)
        assertEquals(null, shadowOf(a).nextStartedActivity)
        @Suppress("DEPRECATION") a.onBackPressed()
        assertTrue("back does not close it", welcome.isOpen)
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMinutes(30))
        assertTrue("no timeout", welcome.isOpen)
        // The Home intent (the gold button, the watcher) leaves it up too.
        c.newIntent(android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME))
        assertTrue(welcome.isOpen)
        welcome.view.onYes()
        assertFalse(welcome.isOpen)
        assertFalse(a.isFinishing)
    }

    @Test fun fixOpensSetTheDateAsAPopOver() {
        val c = Robolectric.buildActivity(com.pamcal.ui.HomeActivity::class.java).setup()
        val a = c.get()
        a.layers.welcome.view.onFix()
        assertFalse(a.layers.welcome.isOpen)
        assertTrue(a.layers.setDate.isOpen)
        assertEquals(null, shadowOf(a).nextStartedActivity)
        a.layers.setDate.view.onCancel()
        assertFalse(a.layers.anyOpen)
    }


    // ------------------------------------------------------- lost track

    @Test fun lostTrackShowsNoTimeOnlyWhenItWasLastRight() {
        for (wide in listOf(true, false)) {
            val v = view(lost = true, day = LocalDate.of(2026, 12, 15))
            v.minutes = 19 * 60 + 7
            render(v, wide)
            val all = v.written.joinToString(" ")
            assertTrue(all, all.contains("lost track of the time"))
            assertTrue(all, all.contains("It was last right on Wednesday,") && all.replace("\u00A0", " ").contains("December 16 at 5:41 PM."))
            assertFalse("no time as now: $all", all.contains("7:07"))
            assertFalse("no date as now: $all", all.contains("Tuesday, December 15"))
        }
        // Nothing ever saved: a plain request, still no time.
        val v = view(lost = true).apply { lastKnown = null; minutes = 19 * 60 + 7 }
        render(v, true)
        assertTrue(v.written.joinToString(" ").contains("Please set the date and time."))
        assertFalse(v.written.joinToString(" ").contains("7:07"))
    }

    /** A clock that went back to the floor after a power cut; the last save was Dec 16 5:41 PM. */
    private class LostClock : com.pamcal.AppClock by TestClock(LocalDate.of(2026, 12, 15), 19 * 60 + 7) {
        var right = false
        val last = java.time.LocalDateTime.of(2026, 12, 16, 17, 41).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        override fun looksRight() = right
        override fun lastTrustedMs() = last
        override fun bestGuessMs() = last + 75_000
    }

    @Test fun theWelcomeAndSetTheDateGoByTheSameBestGuess() {
        val clock = LostClock()
        val layer = WelcomeLayer(RuntimeEnvironment.getApplication(), clock, com.pamcal.ui.TestSettings(), {}, {})
        layer.open()
        assertTrue(layer.view.lostTrack)
        assertEquals("the look follows the best guess, not the floor", LocalDate.of(2026, 12, 16), layer.view.today)
        assertEquals(java.time.LocalDateTime.of(2026, 12, 16, 17, 41), layer.view.lastKnown)
        assertEquals(java.time.LocalDateTime.of(2026, 12, 16, 17, 42), com.pamcal.settings.SetDatePopover.startingPoint(clock))
    }

    @Test fun afterLostTrackFixAndCancelTheWelcomeComesBack() {
        val clock = LostClock()
        val calls = ArrayList<String>()
        val layer = WelcomeLayer(RuntimeEnvironment.getApplication(), clock, com.pamcal.ui.TestSettings(), { calls.add("setdate") }, { calls.add("closed") })
        layer.open()
        layer.view.onFix()
        assertEquals(listOf("setdate", "closed"), calls)
        assertFalse(layer.isOpen)
        // Cancel (or its two idle minutes, or the Home intent): the clock is still wrong.
        assertTrue(layer.setDateClosed())
        assertTrue(layer.isOpen)
        // Fix again, and this time the clock is set.
        layer.view.onFix()
        clock.right = true
        assertFalse(layer.setDateClosed())
        assertFalse(layer.isOpen)
        // The ordinary question's Fix never brings it back.
        layer.open()
        layer.view.onFix()
        clock.right = false
        assertFalse(layer.setDateClosed())
    }
    // ------------------------------------------------------- screenshots

    private fun view(lost: Boolean, day: LocalDate = LocalDate.of(2026, 12, 16)) = WelcomeView(RuntimeEnvironment.getApplication()).apply {
        today = day
        minutes = 14 * 60 + 41
        lostTrack = lost
        lastKnown = if (lost) java.time.LocalDateTime.of(2026, 12, 16, 17, 41) else null
        look = Themes.forLook(Seasons.lookOn(day), day)
    }

    private fun render(v: View, wide: Boolean): Bitmap {
        val w = if (wide) Tokens.Size.WIDE_WIDTH else Tokens.Size.TALL_WIDTH
        val h = if (wide) Tokens.Size.WIDE_HEIGHT else Tokens.Size.TALL_HEIGHT
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        return b
    }

    private fun save(name: String, b: Bitmap) {
        out.mkdirs()
        File(out, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun tap(v: View, x: Float, y: Float) {
        val t = SystemClock.uptimeMillis()
        v.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0))
        v.dispatchTouchEvent(MotionEvent.obtain(t, t + 50, MotionEvent.ACTION_UP, x, y, 0))
    }

    @Test fun wideWelcome() = save("wide-welcome", render(view(false), true))
    @Test fun tallWelcome() = save("tall-welcome", render(view(false), false))
    @Test fun wideWelcomeLostTrack() = save("wide-welcome-lost", render(view(true, LocalDate.of(2026, 12, 15)), true))
    @Test fun tallWelcomeLostTrack() = save("tall-welcome-lost", render(view(true, LocalDate.of(2026, 12, 15)), false))
    @Test fun wideWelcomeOnChristmas() = save("wide-welcome-xmas", render(view(false, LocalDate.of(2026, 12, 25)), true))
    @Test fun tallWelcomeInSpring() = save("tall-welcome-spring", render(view(false, LocalDate.of(2027, 4, 20)), false))
}
