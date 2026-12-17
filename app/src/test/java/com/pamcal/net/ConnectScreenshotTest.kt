package com.pamcal.net

import android.graphics.Bitmap
import android.os.SystemClock
import android.view.MotionEvent
import com.pamcal.ui.Popover
import com.pamcal.ui.PopoverShots
import com.pamcal.ui.Tokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Use my phone as a pop-over on the calendar, both hangs, in each state it can show:
 * docs/screenshots/{wide,tall}-phone-starting.png, -open1 (ready), -open2 (a phone joined),
 * -fallback (Android's hotspot, with its name and password) and -failed.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [27])
class ConnectScreenshotTest {
    private val ctx = RuntimeEnvironment.getApplication()

    private fun open(joined: Boolean) =
        ConnectView.Screen.Steps(NamedWifi.SSID, "", WifiText.NAMED_URL, joined, fallbackUrl = WifiText.pageUrl(NamedWifi.ADDRESS))

    private val fallback = ConnectView.Screen.Steps("AndroidShare_1594", "e0fdece0080b", WifiText.pageUrl("192.168.43.1"), false)
    private val starting = ConnectView.Screen.Message(ConnectView.STARTING_TITLE, ConnectView.STARTING_TEXT, null)
    private val failed = ConnectView.Screen.Message("The calendar's Wi-Fi did not start.", UseMyPhone.FAILED_TEXT, "Try again")

    private fun popover(screen: ConnectView.Screen) = Popover(ctx, ConnectView(ctx).apply { this.screen = screen })

    private fun render(screen: ConnectView.Screen, wide: Boolean): Pair<Bitmap, ConnectView> {
        val p = popover(screen)
        return PopoverShots.over(wide, p) to (p.content as ConnectView)
    }

    @Test fun renderEveryState() {
        val states = listOf("starting" to starting, "open1" to open(false), "open2" to open(true), "fallback" to fallback, "failed" to failed)
        for (wide in listOf(true, false)) for ((name, screen) in states) {
            PopoverShots.save("${if (wide) "wide" else "tall"}-phone-$name", render(screen, wide).first)
        }
    }

    /** The squares must read from arm's length: as large in real pixels as on the old full screen, and whole. */
    @Test fun theSquaresKeepTheirFullSizeAndFitTheirCards() {
        for (wide in listOf(true, false)) for (screen in listOf(open(false), open(true), fallback)) {
            val v = render(screen, wide).second
            assertEquals(2, v.qrBoxes.size)
            assertEquals(2, v.stepCards.size)
            for ((i, q) in v.qrBoxes.withIndex()) {
                assertEquals(Tokens.Size.QR_SIZE.toFloat(), q.width(), 0.01f)
                assertEquals(Tokens.Size.QR_SIZE.toFloat(), q.height(), 0.01f)
                val card = v.stepCards[i]
                assertTrue("$q not inside $card (wide=$wide)", card.contains(q))
                assertTrue("$card off the pop-over (wide=$wide)", card.left >= 0 && card.top >= 0 && card.right <= v.width && card.bottom <= v.height)
            }
        }
    }

    @Test fun theFallbackStillShowsItsPassword() {
        // Different pictures: the password and its own words are drawn for the fallback.
        assertNotEquals(render(open(false), true).first.sameAs(render(fallback, true).first), true)
        assertEquals("WIFI:T:WPA;S:AndroidShare_1594;P:e0fdece0080b;;", WifiText.joinQr(fallback.ssid, fallback.password))
    }

    @Test fun tapsOffTheCardDoNothingAndDoneCloses() {
        val p = popover(open(false))
        val v = p.content as ConnectView
        var done = 0
        v.onDone = { done++ }
        PopoverShots.over(true, p)
        fun tap(x: Float, y: Float) {
            val t = SystemClock.uptimeMillis()
            p.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0))
            p.dispatchTouchEvent(MotionEvent.obtain(t, t + 50, MotionEvent.ACTION_UP, x, y, 0))
        }
        // The scrim, at each corner of the glass.
        for ((x, y) in listOf(4f to 4f, 1915f to 4f, 4f to 1075f, 1915f to 1075f)) tap(x, y)
        assertEquals(0, done)
        // Done is in the bottom right of the card.
        tap(p.card.right - 120f, p.card.bottom - 48f - Tokens.Size.PILL_HEIGHT / 2f)
        assertEquals(1, done)
    }
}
