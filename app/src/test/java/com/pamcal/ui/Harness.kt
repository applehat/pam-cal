package com.pamcal.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import com.pamcal.AppClock
import com.pamcal.AppSettings
import com.pamcal.Hang
import com.pamcal.core.Plan
import com.pamcal.data.SqlitePlanStore
import org.junit.Assert.assertNotNull
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate

/** A clock the test sets. Calls its listeners when the day is changed, as the real one does at midnight. */
class TestClock(var day: LocalDate, var minutes: Int = 10 * 60) : AppClock {
    private val listeners = ArrayList<Runnable>()
    override fun today(): LocalDate = day
    override fun nowMinutes(): Int = minutes
    override fun looksRight(): Boolean = true
    override fun setTime(epochMs: Long, zoneId: String?): Boolean = false
    override fun addListener(listener: Runnable) { listeners.add(listener) }
    override fun removeListener(listener: Runnable) { listeners.remove(listener) }

    fun moveTo(next: LocalDate) {
        day = next
        listeners.toList().forEach { it.run() }
    }
}

class TestSettings(
    override var weekStart: DayOfWeek = DayOfWeek.SUNDAY,
    override var showHolidays: Boolean = true,
    override var hang: Hang = Hang.AUTOMATIC,
    override var seasonalLooks: Boolean = true,
    override var comingUp: com.pamcal.core.ComingUp.Span = com.pamcal.core.ComingUp.Span.DEFAULT,
) : AppSettings {
    private val listeners = ArrayList<Runnable>()
    override fun addListener(listener: Runnable) { listeners.add(listener) }
    override fun removeListener(listener: Runnable) { listeners.remove(listener) }

    /** Tells the listeners, as the real settings do after a change. */
    fun changed() = listeners.toList().forEach { it.run() }
}

/**
 * The home screen on the desktop: a real HomeLayout and HomeController over a real
 * SqlitePlanStore (in memory), a fixed clock, and the default settings, with seasonal looks off
 * unless [looks] is set. Robolectric runs
 * Android's own views, text and SQLite.
 */
class Harness(today: LocalDate, plans: List<Plan> = emptyList(), val wide: Boolean = true, looks: Boolean = false) {
    val context = RuntimeEnvironment.getApplication()
    val store = SqlitePlanStore(context, null)
    val clock = TestClock(today)
    // Seasonal looks are off unless asked for: the plain screenshots are the original look.
    val settings = TestSettings(hang = if (wide) Hang.WIDE else Hang.TALL, seasonalLooks = looks)
    val opened = ArrayList<String>()
    val layout = HomeLayout(context)
    val controller: HomeController
    val w = if (wide) Tokens.Size.WIDE_WIDTH else Tokens.Size.TALL_WIDTH
    val h = if (wide) Tokens.Size.WIDE_HEIGHT else Tokens.Size.TALL_HEIGHT

    init {
        for (p in plans) store.add(p)
        controller = HomeController(layout, store, clock, settings) { opened.add(it); false }
        controller.start()
        layout.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        layout.layout(0, 0, w, h)
        render()
    }

    /** Lays out and draws the screen, which also records where each thing can be tapped. */
    fun render(): Bitmap {
        idle()
        layout.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        layout.layout(0, 0, w, h)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        layout.draw(Canvas(bitmap))
        return bitmap
    }

    /** Runs what is due on the main thread now. */
    fun idle() = shadowOf(Looper.getMainLooper()).idle()

    /** Lets [ms] of time go by on the main thread. */
    fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    /** Taps the target called [id] wherever it was last drawn, through the whole screen's touch path. */
    fun tap(id: String) {
        render()
        val (view, target) = listOf(layout.sheet to layout.sheet.targets, layout.panel to layout.panel.targets, layout.month to layout.month.targets)
            .filter { it.first.visibility == View.VISIBLE }
            .firstNotNullOfOrNull { (v, t) -> t.find(id)?.let { v to it } }
            ?: throw AssertionError("Nothing called $id on screen")
        assertNotNull(target)
        touch(view.left + target.rect.centerX(), view.top + target.rect.centerY())
    }

    fun touch(x: Float, y: Float, toX: Float = x, toY: Float = y) {
        val t = SystemClock.uptimeMillis()
        layout.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0))
        if (toX != x || toY != y) layout.dispatchTouchEvent(MotionEvent.obtain(t, t + 50, MotionEvent.ACTION_MOVE, (x + toX) / 2f, (y + toY) / 2f, 0))
        layout.dispatchTouchEvent(MotionEvent.obtain(t, t + 100, MotionEvent.ACTION_UP, toX, toY, 0))
        idle()
    }

    /** Types into the sheet's words, as the keyboard would, one key at a time. */
    fun type(words: String) {
        val input = layout.sheet.input
        for (c in words) input.text.insert(input.selectionEnd.coerceAtLeast(0), c.toString())
        idle()
    }

    /**
     * Writes the screen to docs/screenshots/[name].png. With [keyboard], a stand-in for the
     * frame's keyboard is drawn where the mock draws it: the app never draws one.
     */
    fun shoot(name: String, keyboard: Boolean = false) {
        val bitmap = render()
        if (keyboard) drawKeyboard(Canvas(bitmap))
        val out = File(System.getProperty("pamcal.builtDir") ?: "build/screenshots")
        out.mkdirs()
        val file = File(out, "$name.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        check(file.length() > 0) { "$file was not written" }
    }

    /** The mock's keyboard box: 440 px wide hang, 660 tall, #D5D8DC, keys left out. */
    private fun drawKeyboard(c: Canvas) {
        val kh = if (wide) 440f else 660f
        c.drawRect(0f, h - kh, w.toFloat(), h.toFloat(), Paint().apply { color = 0xFFD5D8DC.toInt() })
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF8A9097.toInt(); textSize = 22f; textAlign = Paint.Align.CENTER }
        c.drawText("Android system keyboard, not drawn by the app (stand-in)", w / 2f, h - kh / 2f, p)
    }
}
