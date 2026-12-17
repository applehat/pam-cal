package com.pamcal.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pamcal.core.Plan
import com.pamcal.core.Repeat
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/**
 * Runs two ways. On the desktop, `gradlew test` runs it under Robolectric, which has Android's
 * own SQLite (app/build.gradle.kts adds this folder to the unit tests, without the killStep
 * cases). On the frame, do not use `gradlew connectedDebugAndroidTest`: it uninstalls
 * com.pamcal when it ends, and that erases the owner's plans. Instead, with adb -s <serial>:
 *   gradlew assembleDebug assembleDebugAndroidTest
 *   adb install -r app-debug.apk; adb install -r app-debug-androidTest.apk
 *   adb shell am instrument -w -e class com.pamcal.data.SqlitePlanStoreTest
 *       -e notClass <the two killStep cases> com.pamcal.test/androidx.test.runner.AndroidJUnitRunner
 * It uses its own pamcal-test.db and never opens pamcal.db. Run on the frame 2026-12-16: 12 of 12
 * passed.
 *
 * The kill case: [aCommittedWriteSurvivesTheProcessBeingKilled] cannot kill its own process.
 * It writes with the writer left open and never closed, then reads the file through a second,
 * independent connection, which is what a restarted process sees. For a real kill run
 * [killStep1WriteThenDieNow] alone: it ends with Process.killProcess, so the run reports a
 * crash, which is expected. Then run [killStep2RowsAreStillThere]. Both run on the frame
 * 2026-12-16: step 1 reported "Process crashed", and step 2 then found the row and passed. They
 * are left out on the desktop, where ending the process would end the test run.
 */
@RunWith(AndroidJUnit4::class)
class SqlitePlanStoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dbName = "pamcal-test.db"
    private lateinit var store: SqlitePlanStore

    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)
    private fun plan(start: LocalDate, text: String = "Plan", end: LocalDate? = null, time: Int? = null, repeat: Repeat = Repeat.NONE) =
        Plan(0, start, end, time, text, repeat, 0)

    @Before fun open() {
        context.deleteDatabase(dbName)
        store = SqlitePlanStore(context, dbName)
    }

    @After fun close() {
        store.close()
        context.deleteDatabase(dbName)
    }

    private val december = d(2026, 12, 1)..d(2026, 12, 31)

    @Test fun addGivesAnIdAndPositionsAfterThePlansOnItsDay() {
        val a = store.add(plan(d(2026, 12, 18), "First"))
        val b = store.add(plan(d(2026, 12, 18), "Second"))
        val c = store.add(plan(d(2026, 12, 19), "Other day"))
        assertTrue(a.id > 0 && b.id > a.id)
        assertEquals(listOf(0, 1, 0), listOf(a.position, b.position, c.position))
        assertEquals(listOf("First", "Second", "Other day"), store.plansFor(december).map { it.text })
    }

    @Test fun textIsTrimmedAndTheRulesAreEnforced() {
        assertEquals("Hello", store.add(plan(d(2026, 12, 18), "  Hello \t")).text)
        refuses { store.add(plan(d(2026, 12, 18), "   ")) }
        refuses { store.add(plan(d(2026, 12, 18), "x".repeat(121))) }
        store.add(plan(d(2026, 12, 18), "x".repeat(120)))
        refuses { store.add(plan(d(2026, 12, 18), "two\nlines")) }
        refuses { store.add(plan(d(2026, 12, 18), "run with time", end = d(2026, 12, 20), time = 540)) }
        refuses { store.add(plan(d(2026, 12, 18), "run monthly", end = d(2026, 12, 20), repeat = Repeat.MONTH)) }
        refuses { store.add(plan(d(2026, 12, 18), "run weekly", end = d(2026, 12, 20), repeat = Repeat.WEEK)) }
        refuses { store.add(plan(d(2026, 12, 1), "too long", end = d(2027, 1, 2))) } // 32 days
        store.add(plan(d(2026, 12, 1), "31 days", end = d(2027, 1, 1)))
        store.add(plan(d(2026, 12, 24), "yearly run", end = d(2026, 12, 27), repeat = Repeat.YEAR))
    }

    /** 120 characters means 120 code points, as the phone API counts them: an emoji is one, though Kotlin's length says two. */
    @Test fun lengthCountsCodePointsSoEmojiCountOnce() {
        val cake = "\uD83C\uDF82" // birthday cake, outside the BMP
        val full = cake.repeat(120)
        assertEquals(240, full.length)
        assertEquals(full, store.add(plan(d(2026, 12, 18), full)).text)
        refuses { store.add(plan(d(2026, 12, 18), cake.repeat(121))) }
        val mixed = "Party " + cake.repeat(114)
        assertEquals(120, mixed.codePointCount(0, mixed.length))
        store.add(plan(d(2026, 12, 18), mixed))
        refuses { store.add(plan(d(2026, 12, 18), mixed + "!")) }
    }

    private fun refuses(block: () -> Unit) {
        try {
            block()
        } catch (e: IllegalArgumentException) {
            return
        }
        throw AssertionError("Expected IllegalArgumentException")
    }

    @Test fun plansForReturnsOverlappingRunsAndEarlierRepeats() {
        store.add(plan(d(2026, 11, 29), "Run into Dec", end = d(2026, 12, 2)))
        store.add(plan(d(2026, 12, 31), "Run past Dec", end = d(2027, 1, 2)))
        store.add(plan(d(2026, 11, 1), "Old plain"))
        store.add(plan(d(2026, 11, 1), "Old weekly", repeat = Repeat.WEEK))
        store.add(plan(d(2027, 1, 5), "Future"))
        assertEquals(
            setOf("Run into Dec", "Run past Dec", "Old weekly"),
            store.plansFor(december).map { it.text }.toSet(),
        )
    }

    @Test fun editReplacesEveryFieldAndKeepsTheId() {
        val p = store.add(plan(d(2026, 12, 18), "Old", repeat = Repeat.WEEK))
        store.edit(p.copy(text = "New", timeMinutes = 15 * 60, repeat = Repeat.MONTH))
        val got = store.plansFor(december).single()
        assertEquals(p.id, got.id)
        assertEquals("New", got.text)
        assertEquals(15 * 60, got.timeMinutes)
        assertEquals(Repeat.MONTH, got.repeat)
        refuses { store.edit(p.copy(id = 9999)) }
    }

    @Test fun eraseJustThisDayKeepsThePlanAndEraseEverythingRemovesBoth() {
        val p = store.add(plan(d(2026, 12, 4), "Yoga", repeat = Repeat.WEEK))
        store.erase(p.id, d(2026, 12, 18))
        store.erase(p.id, d(2026, 12, 18)) // twice is fine
        assertEquals(mapOf(p.id to setOf(d(2026, 12, 18))), store.skipsFor(december))
        assertEquals(1, store.plansFor(december).size)
        store.erase(p.id)
        assertTrue(store.plansFor(december).isEmpty())
        assertTrue(store.skipsFor(december).isEmpty())
    }

    @Test fun justThisDayOnAPlanThatDoesNotRepeatErasesIt() {
        val p = store.add(plan(d(2026, 12, 18), "Once"))
        store.erase(p.id, d(2026, 12, 18))
        assertTrue(store.plansFor(december).isEmpty())
    }

    @Test fun skipsForReachesBackForARunThatBeganEarlier() {
        val p = store.add(plan(d(2026, 12, 24), "Ski", end = d(2026, 12, 27), repeat = Repeat.YEAR))
        store.erase(p.id, d(2027, 12, 24))
        // skipsFor reaches 31 days back, so a range from February on no longer sees it.
        val february = d(2028, 2, 1)..d(2028, 2, 29)
        assertTrue(store.skipsFor(february).isEmpty())
        val january = d(2028, 1, 1)..d(2028, 1, 31)
        assertEquals(setOf(d(2027, 12, 24)), store.skipsFor(january)[p.id])
        val late = d(2027, 12, 26)..d(2027, 12, 31)
        assertEquals(setOf(d(2027, 12, 24)), store.skipsFor(late)[p.id])
    }

    @Test fun changingTheStartOrRepeatForgetsOldSkips() {
        val p = store.add(plan(d(2026, 12, 4), "Yoga", repeat = Repeat.WEEK))
        store.erase(p.id, d(2026, 12, 18))
        store.edit(p.copy(text = "Yoga now")) // words only: skips stay
        assertEquals(1, store.skipsFor(december).size)
        store.edit(p.copy(repeat = Repeat.MONTH))
        assertTrue(store.skipsFor(december).isEmpty())
    }

    @Test fun listenersHearEveryWriteAfterItIsStored() {
        var heard = 0
        val l = PlanStore.Listener { heard++ }
        store.addListener(l)
        val p = store.add(plan(d(2026, 12, 18)))
        store.edit(p.copy(text = "x"))
        store.erase(p.id)
        assertEquals(3, heard)
        store.removeListener(l)
        store.add(plan(d(2026, 12, 18)))
        assertEquals(3, heard)
    }

    @Test fun settingsRoundTrip() {
        assertEquals(null, store.getSetting("weekStart"))
        store.putSetting("weekStart", "MONDAY")
        store.putSetting("weekStart", "SUNDAY")
        assertEquals("SUNDAY", store.getSetting("weekStart"))
    }

    @Test fun aCommittedWriteSurvivesTheProcessBeingKilled() {
        store.add(plan(d(2026, 12, 18), "Survivor"))
        // store is still open and was never closed: a second helper sees only what is on disk.
        val reader = SqlitePlanStore(context, dbName)
        try {
            assertEquals(listOf("Survivor"), reader.plansFor(december).map { it.text })
        } finally {
            reader.close()
        }
    }

    @Test fun killStep1WriteThenDieNow() {
        context.deleteDatabase("pamcal-kill.db")
        val s = SqlitePlanStore(context, "pamcal-kill.db")
        s.add(plan(d(2026, 12, 18), "Written just before the kill"))
        android.os.Process.killProcess(android.os.Process.myPid())
    }

    @Test fun killStep2RowsAreStillThere() {
        val s = SqlitePlanStore(context, "pamcal-kill.db")
        try {
            assertEquals(listOf("Written just before the kill"), s.plansFor(december).map { it.text })
        } finally {
            s.close()
            context.deleteDatabase("pamcal-kill.db")
        }
    }
}
