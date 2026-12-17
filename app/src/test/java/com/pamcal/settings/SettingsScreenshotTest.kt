package com.pamcal.settings

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import org.robolectric.RuntimeEnvironment
import com.pamcal.ui.Popover
import com.pamcal.ui.PopoverShots
import com.pamcal.ui.Tokens
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDateTime

/** Settings and Set the date as pop-overs on the calendar, both hangs, into docs/screenshots/, through Android's own Canvas and text code; and their taps. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [27])
class SettingsScreenshotTest {
    private val out = File(System.getProperty("pamcal.builtDir") ?: "build/screenshots")

    private fun settingsView() = SettingsView(RuntimeEnvironment.getApplication()).apply {
        weekStart = java.time.DayOfWeek.SUNDAY
        showHolidays = true
        hang = com.pamcal.Hang.AUTOMATIC
        brightness = 3
        startupSong = true
        volume = 3
        dateLine = "Tuesday, December 15, 2026 · 7:42 PM"
        clockLooksWrong = false
        version = "1.0.0"
    }

    private fun dateView(wrong: Boolean) = SetDateView(RuntimeEnvironment.getApplication()).apply {
        clockLooksWrong = wrong
        load(LocalDateTime.of(2026, 12, 15, 19, 7))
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

    /** Settings as it scrolls: the glass size decides wide or tall, the bitmap holds every row. */
    private fun renderAll(v: SettingsView, wide: Boolean): Bitmap {
        val w = if (wide) Tokens.Size.WIDE_WIDTH else Tokens.Size.TALL_WIDTH
        val h = if (wide) Tokens.Size.WIDE_HEIGHT else Tokens.Size.TALL_HEIGHT
        v.setViewport(w, h)
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        v.layout(0, 0, w, v.measuredHeight)
        val b = Bitmap.createBitmap(w, v.measuredHeight, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        return b
    }


    private fun save(name: String, b: Bitmap) {
        out.mkdirs()
        val f = File(out, "$name.png")
        f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(f.length() > 0)
    }

    // ------------------------------------------- the pop-overs, over the calendar

    private val ctx get() = RuntimeEnvironment.getApplication()

    private fun settingsPopover(v: SettingsView = settingsView()) = Popover(ctx, SettingsScroll(ctx, v))

    /** Settings over the calendar, scrolled to the top or to the bottom. */
    private fun settingsShot(wide: Boolean, v: SettingsView = settingsView(), bottom: Boolean = false, vararg over: View): Bitmap {
        val p = settingsPopover(v)
        return PopoverShots.over(wide, p, *over) {
            if (bottom) {
                val scroll = p.content as SettingsScroll
                scroll.scrollTo(0, v.height - scroll.height)
                // The scroll view's listener runs on layout; give the rows the same scroll now.
                v.scrollTop = scroll.scrollY.toFloat()
            }
        }
    }

    private fun confirm(action: FramePower.Action, state: ConfirmSheet.State = ConfirmSheet.State.ASKING) =
        ConfirmSheet(ctx).apply { ask(action); this.state = state }

    private val tallChoices: SettingsView.() -> Unit = {
        hang = com.pamcal.Hang.TALL; weekStart = java.time.DayOfWeek.MONDAY; showHolidays = false; clockLooksWrong = true; brightness = 4; startupSong = false; volume = 5
    }

    @Test fun wideSettings() {
        save("wide-settings", settingsShot(true))
        save("wide-settings-scrolled", settingsShot(true, bottom = true))
    }

    @Test fun tallSettings() {
        save("tall-settings", settingsShot(false, settingsView().apply(tallChoices)))
        save("tall-settings-scrolled", settingsShot(false, settingsView().apply(tallChoices), bottom = true))
    }

    @Test fun settingsWithTheScreenOffAtNightAndDimWhenLeftAlone() {
        val rest = com.pamcal.core.ScreenRest.RestSettings(com.pamcal.core.ScreenRest.AtNight.OFF, 21 * 60 + 30, 7 * 60, com.pamcal.core.ScreenRest.LeftAlone.DIM_15)
        save("wide-settings-rest", settingsShot(true, settingsView().apply { this.rest = rest }, bottom = true))
        save("tall-settings-rest", settingsShot(false, settingsView().apply { this.rest = rest }, bottom = true))
    }

    @Test fun stayOnHidesNightIsFrom() {
        val v = settingsView()
        assertNotNull(v.rows().find { it == SettingsView.Row.NIGHT_FROM })
        v.rest = com.pamcal.core.ScreenRest.RestSettings(atNight = com.pamcal.core.ScreenRest.AtNight.STAY_ON)
        assertNull(v.rows().find { it == SettingsView.Row.NIGHT_FROM })
    }

    @Test fun wideConfirmRestart() = save("wide-confirm-restart", settingsShot(true, bottom = true, over = arrayOf(confirm(FramePower.Action.RESTART))))
    @Test fun wideConfirmTurnOff() = save("wide-confirm-off", settingsShot(true, bottom = true, over = arrayOf(confirm(FramePower.Action.TURN_OFF))))
    @Test fun tallConfirmRestart() = save("tall-confirm-restart", settingsShot(false, bottom = true, over = arrayOf(confirm(FramePower.Action.RESTART))))
    @Test fun tallConfirmTurnOff() = save("tall-confirm-off", settingsShot(false, bottom = true, over = arrayOf(confirm(FramePower.Action.TURN_OFF))))
    @Test fun wideConfirmFailed() = save("wide-confirm-off-failed", settingsShot(true, bottom = true, over = arrayOf(confirm(FramePower.Action.TURN_OFF, ConfirmSheet.State.FAILED))))
    @Test fun wideSetDate() = save("wide-setdate", PopoverShots.over(true, Popover(ctx, dateView(true))))
    @Test fun tallSetDate() = save("tall-setdate", PopoverShots.over(false, Popover(ctx, dateView(false).apply { load(LocalDateTime.of(2027, 9, 28, 9, 30)) })))
    /** Set the date opened from Settings: its card over the Settings card. */
    @Test fun wideSetDateOverSettings() = save("wide-setdate-over-settings", settingsShot(true, over = arrayOf(Popover(ctx, dateView(false)))))

    /** Every tap target in the cards is at least 88 px and inside its card, wide and tall. */
    @Test fun everyTapTargetFitsTheCard() {
        for (wide in listOf(true, false)) {
            val v = settingsView()
            val p = settingsPopover(v)
            PopoverShots.over(wide, p)
            val d = dateView(true)
            PopoverShots.over(wide, Popover(ctx, d))
            for (screen in listOf<PaintedScreen>(v, d)) {
                assertTrue(screen.targets.size > 8)
                for (t in screen.targets) {
                    assertTrue("$t too small", t.width() >= 88f && t.height() >= 88f)
                    assertTrue("$t off the card (wide=$wide)", t.left >= 0 && t.top >= 0 && t.right <= screen.width && t.bottom <= screen.height)
                }
            }
        }
    }

    private fun tap(v: View, x: Float, y: Float) {
        val t = SystemClock.uptimeMillis()
        v.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0))
        v.dispatchTouchEvent(MotionEvent.obtain(t, t + 50, MotionEvent.ACTION_UP, x, y, 0))
    }

    @Test fun tappingTheSettingsPillsCallsBack() {
        val v = settingsView()
        var chosen: java.time.DayOfWeek? = null
        var holidays: Boolean? = null
        var back = 0
        v.onWeekStart = { chosen = it }
        v.onHolidays = { holidays = it }
        v.onBack = { back++ }
        render(v, true)
        // Wide: rows 114 tall from 160. Week row, second pill "Monday" is right of the label column.
        tap(v, 64f + 410f + 150f + 12f + 75f, 160f + 114f + 57f)
        assertEquals(java.time.DayOfWeek.MONDAY, chosen)
        tap(v, 64f + 410f + 150f + 12f + 75f, 160f + 228f + 57f)
        assertEquals(false, holidays)
        tap(v, 1800f, 40f + 38f)
        assertEquals(1, back)
    }


    @Test fun tappingTheStartupSongRowCallsBack() {
        val v = settingsView()
        var song: Boolean? = null
        var volume: Int? = null
        v.onStartupSong = { song = it }
        v.onVolume = { volume = it }
        renderAll(v, true)
        val y = v.rowTop(SettingsView.Row.SONG)!! + 57f
        tap(v, 64f + 410f + 150f + 12f + 75f, y)   // Off
        assertEquals(false, song)
        tap(v, 64f + 410f + 75f, y)                // On
        assertEquals(true, song)
        // Quieter starts 56 px after Off; Louder is the last target on the row.
        tap(v, 64f + 410f + 150f + 12f + 150f + 56f + 40f, y)
        assertEquals(2, volume)
        val louder = v.targets.filter { it.top < y && it.bottom > y }.maxByOrNull { it.right }!!
        tap(v, louder.centerX(), y)
        assertEquals(4, volume)
    }

    @Test fun everyTapTargetIsAtLeast88PxAndOnScreen() {
        for (wide in listOf(true, false)) for (v in listOf<PaintedScreen>(settingsView(), dateView(true))) {
            if (v is SettingsView) renderAll(v, wide) else render(v, wide)
            assertTrue(v.targets.size > 8)
            val w = if (wide) 1920f else 1080f
            val h = v.height.toFloat()
            for (t in v.targets) {
                assertTrue("$t too small", t.width() >= 88f && t.height() >= 88f)
                assertTrue("$t off screen", t.left >= 0 && t.top >= 0 && t.right <= w && t.bottom <= h)
            }
        }
    }

    @Test fun steppingChangesTheDateAndSetCallsBack() {
        val v = dateView(true)
        var set = 0
        v.onSet = { set++ }
        render(v, true)
        assertEquals(12, v.month)
        v.month = 1; v.day = 31; v.year = 2027
        assertEquals(LocalDateTime.of(2027, 1, 31, 19, 7), v.chosen())
        v.month = 2   // day clamps to the end of February when read
        assertEquals(LocalDateTime.of(2027, 2, 28, 19, 7), v.chosen())
        v.pm = false; v.hour12 = 12
        assertEquals(0, v.chosen().hour)
        v.pm = true
        assertEquals(12, v.chosen().hour)
        render(v, true)
        tap(v, 1800f, 1080f - 40f - 48f)
        assertEquals(1, set)
    }


    @Test fun restRowsCallBack() {
        for (wide in listOf(true, false)) {
            val v = settingsView()
            var atNight: com.pamcal.core.ScreenRest.AtNight? = null
            var start: Int? = null
            var end: Int? = null
            var alone: com.pamcal.core.ScreenRest.LeftAlone? = null
            var restart = 0
            var off = 0
            v.onAtNight = { atNight = it }
            v.onNightStart = { start = it }
            v.onNightEnd = { end = it }
            v.onLeftAlone = { alone = it }
            v.onRestart = { restart++ }
            v.onTurnOff = { off++ }
            renderAll(v, wide)
            fun onRow(r: SettingsView.Row) = v.targets.filter { it.top >= v.rowTop(r)!! && it.bottom <= v.rowTop(r)!! + 400f && it.height() < 200f }
                .sortedWith(compareBy({ it.top }, { it.left }))
            val night = onRow(SettingsView.Row.AT_NIGHT).filter { it.top < v.rowTop(SettingsView.Row.AT_NIGHT)!! + 100f }
            tap(v, night[2].centerX(), night[2].centerY())
            assertEquals(com.pamcal.core.ScreenRest.AtNight.OFF, atNight)
            val from = onRow(SettingsView.Row.NIGHT_FROM).filter { it.top < v.rowTop(SettingsView.Row.NIGHT_FROM)!! + 100f }
            assertEquals(4, from.size)
            tap(v, from[0].centerX(), from[0].centerY()); assertEquals(21 * 60 + 30, start)
            tap(v, from[1].centerX(), from[1].centerY()); assertEquals(22 * 60 + 30, start)
            tap(v, from[2].centerX(), from[2].centerY()); assertEquals(5 * 60 + 30, end)
            tap(v, from[3].centerX(), from[3].centerY()); assertEquals(6 * 60 + 30, end)
            val alone3 = v.targets.filter { it.top >= v.rowTop(SettingsView.Row.LEFT_ALONE)!! && it.top < v.rowTop(SettingsView.Row.SONG)!! }
                .sortedWith(compareBy({ it.top }, { it.left }))
            tap(v, alone3.last().centerX(), alone3.last().centerY())
            assertEquals(com.pamcal.core.ScreenRest.LeftAlone.DIM_60, alone)
            val r = v.rowTop(SettingsView.Row.RESTART)!!
            val rp = v.targets.first { it.top >= r - 1f && it.top < r + 60f }
            tap(v, rp.centerX(), rp.centerY()); assertEquals(1, restart)
            val o = v.rowTop(SettingsView.Row.TURN_OFF)!!
            val op = v.targets.first { it.top >= o - 1f && it.top < o + 60f }
            tap(v, op.centerX(), op.centerY()); assertEquals(1, off)
        }
    }

    @Test fun confirmSheetCancelAndYes() {
        val sheet = ConfirmSheet(RuntimeEnvironment.getApplication()).apply { ask(FramePower.Action.TURN_OFF) }
        var yes = 0
        var cancel = 0
        sheet.onYes = { yes++ }
        sheet.onCancel = { cancel++ }
        render(sheet, true)
        val pills = sheet.targets.filter { it.height() == 88f }.sortedBy { it.left }
        assertEquals(2, pills.size)
        tap(sheet, pills[1].centerX(), pills[1].centerY()); assertEquals(1, yes)
        tap(sheet, pills[0].centerX(), pills[0].centerY()); assertEquals(1, cancel)
        tap(sheet, 20f, 20f); assertEquals(2, cancel)            // the scrim
        sheet.state = ConfirmSheet.State.WORKING
        render(sheet, true)
        tap(sheet, 20f, 20f); assertEquals(2, cancel)            // not while it works
        assertTrue(sheet.targets.none { it.height() == 88f })
    }
}
