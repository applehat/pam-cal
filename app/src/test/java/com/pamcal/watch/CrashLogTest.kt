package com.pamcal.watch

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.View
import com.pamcal.ui.HomeActivity
import com.pamcal.ui.Tokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/** The crash log, the safe-mode decision as the app makes it, and the safe screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [27])
class CrashLogTest {
    private val ctx get() = RuntimeEnvironment.getApplication()
    private val dir get() = File(ctx.filesDir, "crashes")

    @Before fun clean() {
        dir.deleteRecursively()
        org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofMinutes(30))
    }

    @Test fun keepsTheLastTwentyWithVersionAndTime() {
        repeat(25) { CrashLog.record(ctx, CrashLog.WATCH_CRASH, "number $it") }
        val files = dir.listFiles { f -> f.name.endsWith(".txt") }!!.sortedBy { it.name }
        assertEquals(CrashLog.KEEP, files.size)
        assertTrue(files.first().readText().contains("number 5"))
        val last = files.last().readText()
        assertTrue(last, last.startsWith("boot="))
        assertTrue(last, last.contains("kind=watch-crash"))
        assertTrue(last, last.contains("PamCal 1.0.0 (1)"))
        assertTrue(last, last.contains("Frame time "))
        assertTrue(last, last.contains("number 24"))
        // The watcher's own crashes never count towards safe mode.
        assertTrue(CrashLog.crashes(ctx).isEmpty())
    }

    @Test fun fourCrashesInFiveMinutesMakeTheSafeScreenAndTryAgainClearsIt() {
        repeat(3) { CrashLog.record(ctx, CrashLog.CRASH, "crash $it"); SystemClock.sleep(10_000) }
        assertFalse(CrashLog.safeMode(ctx))
        CrashLog.record(ctx, CrashLog.FROZEN, "frozen")
        assertTrue(CrashLog.safeMode(ctx))
        CrashLog.clear(ctx)
        SystemClock.sleep(1_000)
        assertFalse(CrashLog.safeMode(ctx))
    }

    @Test fun crashesFiveMinutesAgoNoLongerCount() {
        repeat(4) { CrashLog.record(ctx, CrashLog.CRASH, "crash $it") }
        assertTrue(CrashLog.safeMode(ctx))
        SystemClock.sleep(5 * 60_000L + 1)
        assertFalse(CrashLog.safeMode(ctx))
    }

    @Test fun theHandlerWritesTheStackThenEndsTheProcess() {
        var passedOn: Throwable? = null
        val original = Thread.getDefaultUncaughtExceptionHandler()
        val boom = IllegalStateException("boom on purpose")
        try {
            CrashLog.install(ctx, "com.pamcal") { _, e -> passedOn = e }
            Thread.getDefaultUncaughtExceptionHandler()!!.uncaughtException(Thread.currentThread(), boom)
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(original)
        }
        assertEquals(boom, passedOn)
        val text = dir.listFiles { f -> f.name.endsWith(".txt") }!!.single().readText()
        assertTrue(text, text.contains("kind=crash"))
        assertTrue(text, text.contains("java.lang.IllegalStateException: boom on purpose"))
        assertTrue(text, text.contains("CrashLogTest"))
        assertEquals(1, CrashLog.crashes(ctx).size)
    }

    @Test fun homeOpensTheSafeScreenAfterACrashLoopAndTryAgainOpensTheCalendar() {
        repeat(4) { CrashLog.record(ctx, CrashLog.CRASH, "crash $it") }
        val controller = Robolectric.buildActivity(HomeActivity::class.java).setup()
        val activity = controller.get()
        val content = activity.findViewById<android.view.ViewGroup>(android.R.id.content)
        val safe = content.getChildAt(0) as SafeModeView
        // No welcome over it, and no calendar under it.
        assertEquals(null, org.robolectric.Shadows.shadowOf(activity).nextStartedActivity)
        safe.onTryAgain()
        val again = Robolectric.buildActivity(HomeActivity::class.java).setup().get()
        assertTrue(again.controller.atRest)
        assertFalse(CrashLog.safeMode(ctx))
    }

    @Test fun safeScreenTargetsAreBigEnough() {
        for (wide in listOf(true, false)) {
            val v = render(SafeModeView(ctx), wide)
            assertEquals(2, v.targets.size)
            for (t in v.targets) assertTrue(t.toString(), t.height() >= 88f && t.width() >= 88f)
        }
    }

    @Test fun renderSafeScreens() {
        val out = File(System.getProperty("pamcal.builtDir") ?: "build/screenshots").apply { mkdirs() }
        for (wide in listOf(true, false)) {
            val v = render(SafeModeView(ctx), wide)
            v.bitmap.compress(Bitmap.CompressFormat.PNG, 100, File(out, if (wide) "wide-safe.png" else "tall-safe.png").outputStream())
        }
        val failed = render(SafeModeView(ctx).apply { message = SafeModeView.RESTART_FAILED; failed = true }, true)
        failed.bitmap.compress(Bitmap.CompressFormat.PNG, 100, File(out, "wide-safe-failed.png").outputStream())
    }

    private class Rendered(val bitmap: Bitmap, val targets: List<android.graphics.RectF>)

    private fun render(v: SafeModeView, wide: Boolean): Rendered {
        val w = if (wide) Tokens.Size.WIDE_WIDTH else Tokens.Size.TALL_WIDTH
        val h = if (wide) Tokens.Size.WIDE_HEIGHT else Tokens.Size.TALL_HEIGHT
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        return Rendered(b, v.targets)
    }
}
