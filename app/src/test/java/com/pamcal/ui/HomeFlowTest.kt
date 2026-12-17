package com.pamcal.ui

import com.pamcal.core.OfferKind
import com.pamcal.core.Plan
import com.pamcal.core.Repeat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.YearMonth

/**
 * The home screen driven the way Pam drives it: taps and typing on the drawn screen, through
 * HomeController, into a real SqlitePlanStore (Robolectric runs Android's own SQLite). Each test
 * then reads what the month would draw.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [27])
class HomeFlowTest {

    private fun d(m: Int, day: Int, y: Int = 2026) = LocalDate.of(y, m, day)

    /** What the month draws in the box for [date]. */
    private fun Harness.box(date: LocalDate) = controller.model!!.days.single { it.date == date && it.inMonth }

    private fun Harness.write(day: LocalDate, words: String) {
        tap("day:$day")
        tap("write")
        type(words)
        pass(WriteSheet.OFFER_DELAY_MS)
    }

    @Test fun bakeCookiesAt3pm() = Harness(d(12, 15)).run {
        write(d(12, 18), "Bake cookies at 3pm")
        assertEquals(listOf(OfferKind.TIME), layout.sheet.offers.map { it.kind })
        assertEquals("Set the time to 3:00 PM", layout.sheet.offers.single().label)
        tap("offer:TIME")
        assertEquals("Bake cookies", layout.sheet.text)
        assertEquals(15 * 60, layout.sheet.time)
        render()
        assertTrue(layout.sheet.targets.find("set:TIME") != null)
        assertTrue(layout.sheet.targets.find("offer:TIME") == null)
        tap("save")
        assertFalse(layout.sheet.isOpen)
        val plan = box(d(12, 18)).plans.single()
        assertEquals("Bake cookies", plan.text)
        assertEquals(15 * 60, plan.timeMinutes)
        // The panel stays on the day, with the new plan on it.
        assertEquals(d(12, 18), controller.selected)
        assertEquals(listOf(PanelView.Card(plan.planId, "Bake cookies", "3:00 PM")), layout.panel.cards)
        // Stored, not just drawn.
        assertEquals(listOf("Bake cookies"), store.plansFor(d(12, 18)..d(12, 18)).map { it.text })
    }

    @Test fun warmingTheSheetChangesNothingOnScreen() = Harness(d(12, 15)).run {
        val before = render()
        layout.sheet.warmUp()
        assertFalse(layout.sheet.isOpen)
        assertFalse(layout.sheet.optionsOpen)
        assertFalse("warming asks for no layout pass", layout.sheet.isLayoutRequested)
        assertTrue("same pixels after warming", before.sameAs(render()))
        // And the sheet still opens and works as usual afterwards.
        write(d(12, 18), "Bake cookies at 3pm")
        assertEquals(listOf(OfferKind.TIME), layout.sheet.offers.map { it.kind })
        tap("cancel")
        assertFalse(layout.sheet.isOpen)
        assertTrue(store.plansFor(d(12, 18)..d(12, 18)).isEmpty())
    }

    @Test fun ignoringTheOfferSavesTheWordsAsTyped() = Harness(d(12, 15)).run {
        write(d(12, 18), "Bake cookies at 3pm")
        tap("save")
        val plan = box(d(12, 18)).plans.single()
        assertEquals("Bake cookies at 3pm", plan.text)
        assertNull(plan.timeMinutes)
    }

    @Test fun offersWaitForTheTypingToStop() = Harness(d(12, 15)).run {
        tap("day:${d(12, 18)}")
        tap("write")
        type("Bake cookies at 3pm")
        pass(WriteSheet.OFFER_DELAY_MS - 50)
        assertTrue(layout.sheet.offers.isEmpty())
        pass(50)
        assertEquals(1, layout.sheet.offers.size)
        assertTrue(PlanParserCheck.noOffer(this, "Buy 3 pies"))
    }

    @Test fun weeklyPlanEraseOneDayThenTheRest() = Harness(d(12, 15)).run {
        // Friday the 18th, every week, set through More options.
        write(d(12, 18), "Yoga")
        tap("more")
        tap("repeat:week")
        tap("save")
        val fridays = listOf(d(12, 18), d(12, 25))
        for (f in fridays) assertEquals(listOf("Yoga"), box(f).plans.map { it.text })
        assertTrue(box(d(12, 11)).plans.isEmpty())
        tap("next")
        assertEquals(listOf("Yoga"), box(d(1, 1, 2027)).plans.map { it.text })
        tap("back")
        assertEquals(YearMonth.of(2026, 12), controller.shown)

        // Just the 25th.
        tap("day:${d(12, 25)}")
        val id = layout.panel.cards.single().planId
        assertEquals("Every week", layout.panel.cards.single().caption)
        tap("plan:$id")
        tap("erase")
        assertEquals(WriteSheet.Question.REPEATING, layout.sheet.question)
        tap("just-this-day")
        assertFalse(layout.sheet.isOpen)
        assertTrue(box(d(12, 25)).plans.isEmpty())
        assertEquals(listOf("Yoga"), box(d(12, 18)).plans.map { it.text })
        assertEquals(mapOf(id to setOf(d(12, 25))), store.skipsFor(d(12, 1)..d(12, 31)))

        // Every time.
        tap("day:${d(12, 18)}")
        tap("plan:$id")
        tap("erase")
        tap("every-time")
        assertTrue(box(d(12, 18)).plans.isEmpty())
        assertTrue(store.plansFor(d(12, 1)..d(12, 31, 2027)).isEmpty())
    }

    @Test fun keepItErasesNothing() = Harness(d(12, 15), listOf(Plan(0, d(12, 18), null, null, "Groceries", Repeat.NONE, 0))).run {
        tap("day:${d(12, 18)}")
        tap("plan:${layout.panel.cards.single().planId}")
        tap("erase")
        assertEquals(WriteSheet.Question.PLAIN, layout.sheet.question)
        assertTrue(layout.sheet.targets.find("just-this-day") == null)
        tap("keep")
        assertNull(layout.sheet.question)
        assertTrue(layout.sheet.isOpen)
        tap("erase")
        tap("erase-yes")
        assertTrue(box(d(12, 18)).plans.isEmpty())
    }

    @Test fun editingChangesTheWordsAndKeepsThePlan() = Harness(d(12, 15), listOf(Plan(0, d(12, 18), null, 9 * 60, "Hair", Repeat.NONE, 0))).run {
        tap("day:${d(12, 18)}")
        val id = layout.panel.cards.single().planId
        assertEquals("9:00 AM", layout.panel.cards.single().caption)
        tap("plan:$id")
        assertEquals("Hair", layout.sheet.text)
        type(" and nails")
        tap("save")
        val plan = box(d(12, 18)).plans.single()
        assertEquals(id, plan.planId)
        assertEquals("Hair and nails", plan.text)
        assertEquals(9 * 60, plan.timeMinutes)
    }

    @Test fun aRunOfDaysFromTheOffer() = Harness(d(12, 15)).run {
        write(d(12, 24), "Kids visiting for 4 days")
        tap("offer:DAYS")
        assertEquals("Kids visiting", layout.sheet.text)
        tap("save")
        for (day in 24..27) assertEquals(listOf("Kids visiting"), box(d(12, day)).ribbons.map { it.text })
        assertTrue(box(d(12, 28)).ribbons.isEmpty())
    }

    @Test fun theDaysRowAndThePicker() = Harness(d(12, 15)).run {
        clock.minutes = 10 * 60 + 20
        write(d(12, 24), "Trip")
        tap("more")
        tap("time:pick")
        assertEquals(11 * 60, layout.sheet.time) // the next whole hour
        tap("hour:3"); tap("pm"); tap("min:45"); tap("min:+5")
        assertEquals(15 * 60 + 50, layout.sheet.time)
        tap("days:more")
        assertNull(layout.sheet.time) // a run of days has no time
        assertEquals(d(12, 25), layout.sheet.end)
        tap("through:prev") // cannot go before the day after
        assertEquals(d(12, 25), layout.sheet.end)
        repeat(40) { tap("through:next") }
        assertEquals(d(12, 24).plusDays(31), layout.sheet.end) // at most 31 days out
        tap("repeat:week") // a weekly plan is one day
        assertNull(layout.sheet.end)
        tap("days:more")
        tap("repeat:year")
        tap("save")
        val run = store.plansFor(d(12, 24)..d(12, 24)).single()
        assertEquals(Repeat.YEAR, run.repeat)
        assertEquals(d(12, 25), run.end)
    }

    @Test fun saveNeedsWordsAndCancelThrowsThemAway() = Harness(d(12, 15)).run {
        tap("day:${d(12, 18)}")
        tap("write")
        type("   ")
        tap("save")
        assertTrue(layout.sheet.isOpen)
        type("Something")
        tap("cancel")
        assertFalse(layout.sheet.isOpen)
        tap("write")
        assertEquals("", layout.sheet.text)
        type("Something else")
        touch(5f, 5f) // the scrim
        assertFalse(layout.sheet.isOpen)
        assertTrue(store.plansFor(d(12, 1)..d(12, 31)).isEmpty())
    }

    @Test fun moreOptionsAndBackToTheWords() = Harness(d(12, 15)).run {
        write(d(12, 18), "Tea")
        tap("more")
        assertTrue(layout.sheet.optionsOpen)
        tap("fewer")
        assertFalse(layout.sheet.optionsOpen)
        tap("more")
        tap("field")
        assertFalse(layout.sheet.optionsOpen)
        // A taken offer's green chip opens More options.
        layout.sheet.input.setText("Tea at noon")
        pass(WriteSheet.OFFER_DELAY_MS)
        tap("offer:TIME")
        tap("set:TIME")
        assertTrue(layout.sheet.optionsOpen)
    }

    @Test fun tappingDaysArrowsSwipesAndToday() = Harness(d(12, 15)).run {
        assertTrue(controller.atRest)
        tap("day:${d(12, 18)}")
        assertEquals(d(12, 18), controller.selected)
        assertEquals(d(12, 18), layout.month.selected)
        tap("day:${d(12, 20)}")
        assertEquals(d(12, 20), layout.panel.day)
        tap("today")
        assertTrue(controller.atRest)
        assertNull(layout.panel.day)

        tap("prev")
        assertEquals(YearMonth.of(2026, 11), controller.shown)
        assertTrue(layout.month.offMonth)
        tap("next"); tap("next")
        assertEquals(YearMonth.of(2027, 1), controller.shown)
        // Swipe left on the month: the month after. Right: the month before.
        touch(900f, 600f, 500f, 610f)
        assertEquals(YearMonth.of(2027, 2), controller.shown)
        touch(500f, 600f, 900f, 590f)
        assertEquals(YearMonth.of(2027, 1), controller.shown)
        // A short slide is neither a swipe nor a tap.
        touch(500f, 600f, 560f, 600f)
        assertEquals(YearMonth.of(2027, 1), controller.shown)
        assertNull(controller.selected)
        tap("back")
        assertTrue(controller.atRest)
        assertFalse(layout.month.offMonth)
    }

    @Test fun theFaintDaysCannotBeTapped() = Harness(d(12, 15)).run {
        render()
        assertNull(layout.month.targets.find("day:${d(11, 30)}"))
    }

    @Test fun backToRestAfterTwoMinutes() = Harness(d(12, 15)).run {
        tap("day:${d(12, 18)}")
        tap("next")
        pass(Tokens.Time.REST_AFTER_MS - 1000)
        assertFalse(controller.atRest)
        pass(1000)
        assertTrue(controller.atRest)
        assertEquals(YearMonth.of(2026, 12), controller.shown)
    }

    @Test fun anOpenSheetWithWordsWaitsTenMinutes() = Harness(d(12, 15)).run {
        tap("day:${d(12, 18)}")
        tap("write")
        type("Half a thought")
        pass(Tokens.Time.REST_AFTER_MS + 1000)
        assertTrue(layout.sheet.isOpen)
        pass(Tokens.Time.REST_AFTER_TYPED_MS)
        assertFalse(layout.sheet.isOpen)
        assertTrue(controller.atRest)
        assertTrue(store.plansFor(d(12, 1)..d(12, 31)).isEmpty())
    }

    @Test fun anEmptySheetWaitsTwoMinutes() = Harness(d(12, 15)).run {
        tap("day:${d(12, 18)}")
        tap("write")
        pass(Tokens.Time.REST_AFTER_MS + 1000)
        assertFalse(layout.sheet.isOpen)
    }

    @Test fun midnightAtRestFollowsIntoTheNextMonth() = Harness(d(12, 31)).run {
        clock.moveTo(d(1, 1, 2027))
        assertEquals(YearMonth.of(2027, 1), controller.shown)
        assertTrue(box(d(1, 1, 2027)).isToday)
        assertEquals(d(1, 1, 2027), layout.panel.today)
    }

    @Test fun midnightWithADayOpenLeavesTheMonthAlone() = Harness(d(12, 31)).run {
        tap("day:${d(12, 20)}")
        clock.moveTo(d(1, 1, 2027))
        assertEquals(YearMonth.of(2026, 12), controller.shown)
        assertEquals(d(12, 20), controller.selected)
        assertFalse(box(d(12, 31)).isToday)
        assertTrue(layout.month.offMonth)
    }

    @Test fun phoneAndSettingsOpenByName() = Harness(d(12, 15)).run {
        tap("phone")
        tap("settings")
        assertEquals(listOf(HomeController.CONNECT, HomeController.SETTINGS), opened)
    }

    @Test fun theStoreChangingRedrawsTheMonth() = Harness(d(12, 15)).run {
        store.add(Plan(0, d(12, 22), null, null, "From the phone", Repeat.NONE, 0))
        assertEquals(listOf("From the phone"), box(d(12, 22)).plans.map { it.text })
    }

    @Test fun theSheetSitsAboveTheKeyboard() {
        for (wide in listOf(true, false)) Harness(d(12, 15), wide = wide).run {
            tap("day:${d(12, 18)}")
            tap("write")
            type("Bake cookies at 3pm")
            pass(WriteSheet.OFFER_DELAY_MS)
            // The mock's keyboard, then the frame's measured one (436 wide), then a taller one.
            for (kb in listOf(0, 436, if (wide) 560 else 900)) {
                layout.sheet.keyboardHeight = kb
                render()
                val sheet = layout.sheet.targets.find("sheet")!!.rect
                val keyboardTop = h - (if (kb == 0) (if (wide) 440 else 660) else kb)
                assertTrue("wide=$wide kb=$kb sheet ${sheet.bottom} keyboard $keyboardTop", sheet.bottom <= keyboardTop)
                assertTrue(sheet.top >= 0f)
                // Every button is still on the sheet.
                for (id in listOf("save", "cancel", "more", "offer:TIME")) {
                    assertTrue(id, layout.sheet.targets.find(id)!!.rect.centerY() < keyboardTop)
                }
            }
        }
    }

    @Test fun backButtonClosesTheSheetThenGoesToRest() = Harness(d(12, 15)).run {
        tap("day:${d(12, 18)}")
        tap("write")
        controller.back()
        assertFalse(layout.sheet.isOpen)
        assertEquals(d(12, 18), controller.selected)
        controller.back()
        assertTrue(controller.atRest)
    }

    @Test fun settingsAreFollowed() = Harness(d(12, 15)).run {
        settings.weekStart = java.time.DayOfWeek.MONDAY
        settings.showHolidays = false
        controller.refresh()
        assertEquals(java.time.DayOfWeek.MONDAY, controller.model!!.columns.first())
        assertNull(box(d(12, 25)).holiday)
    }
}

/** A typed text that must give no offer. */
private object PlanParserCheck {
    fun noOffer(h: Harness, words: String): Boolean {
        h.layout.sheet.input.setText(words)
        h.pass(WriteSheet.OFFER_DELAY_MS)
        return h.layout.sheet.offers.isEmpty()
    }
}
