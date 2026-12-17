package com.pamcal.ui

import android.os.Handler
import android.os.Looper
import com.pamcal.AppClock
import com.pamcal.AppSettings
import com.pamcal.core.ComingUp
import com.pamcal.core.DayItems
import com.pamcal.core.Format
import com.pamcal.core.MonthGrid
import com.pamcal.core.MonthModel
import com.pamcal.core.Plan
import com.pamcal.core.Recurrence
import com.pamcal.core.Repeat
import com.pamcal.core.Seasons
import com.pamcal.data.PlanStore
import java.time.LocalDate
import java.time.YearMonth

/**
 * What the home screen shows and what a tap on it does. It reads plans from [store], the day
 * from [clock] and the choices from [settings], and redraws [layout] whenever any of them says
 * it changed. docs/design.md "Behavior".
 *
 * State is small: the month on screen and the open day. At rest there is no open day and the
 * month is the current one.
 *
 * [open] opens a pop-over by name ([CONNECT], [SETTINGS], [SET_DATE]); the desktop
 * tests pass one that only records the name.
 */
class HomeController(
    val layout: HomeLayout,
    private val store: PlanStore,
    private val clock: AppClock,
    private val settings: AppSettings,
    private val open: (name: String) -> Boolean,
) {
    /** The month on screen. */
    var shown: YearMonth = YearMonth.from(clock.today())
        private set

    /** The open day, or null at rest. */
    var selected: LocalDate? = null
        private set

    var today: LocalDate = clock.today()
        private set

    /** The month as last drawn. */
    val model: MonthModel? get() = layout.month.model

    private var plansById: Map<Long, Plan> = emptyMap()
    private var dayItems: DayItems? = null
    private val handler = Handler(Looper.getMainLooper())
    private val rest = Runnable { goToRest(); onIdle?.invoke() }

    /** Called on every [poke]: something happened on the screen. Screen rest counts from here. */
    var onPoke: (() -> Unit)? = null

    /** Called when two minutes (ten with words in a sheet) went by and the screen went back to rest. */
    var onIdle: (() -> Unit)? = null

    /** True while a pop-over is over the calendar: no return to rest is counted. */
    var held: () -> Boolean = { false }
    private var started = false

    val atRest: Boolean get() = selected == null && !layout.sheet.isOpen && shown == YearMonth.from(today)

    private val storeListener = PlanStore.Listener { refresh() }
    private val clockListener = Runnable { onDayChanged() }
    private val settingsListener = Runnable { refresh() }

    init {
        layout.onTouched = { poke() }
        layout.month.listener = object : MonthView.Listener {
            override fun onDay(date: LocalDate) = select(date)
            override fun onMonth(step: Int) = changeMonth(step)
            override fun onBackToToday() = goToRest()
        }
        layout.panel.listener = object : PanelView.Listener {
            override fun onPhone() { open(CONNECT) }
            override fun onSettings() { open(SETTINGS) }
            override fun onToday() = goToRest()
            override fun onWrite() { selected?.let { layout.sheet.openAdd(it) }; poke() }
            override fun onPlan(planId: Long) = editPlan(planId)
        }
        layout.sheet.nowMinutes = { clock.nowMinutes() }
        layout.sheet.listener = object : WriteSheet.Listener {
            override fun onSave(plan: Plan) {
                try {
                    if (plan.id == 0L) store.add(plan) else store.edit(plan)
                } catch (e: IllegalArgumentException) {
                    // The sheet only builds plans the store takes. If one is refused, keep the words.
                    return
                }
                closeSheet()
            }
            override fun onErase(planId: Long, onlyDay: LocalDate?) {
                store.erase(planId, onlyDay)
                closeSheet()
            }
            override fun onCancel() = closeSheet()
            override fun onTyping() = poke()
        }
    }

    /** Listens to the store, the clock and the settings, and draws. Call from onCreate or onStart. */
    fun start() {
        if (started) return
        started = true
        store.addListener(storeListener)
        clock.addListener(clockListener)
        settings.addListener(settingsListener)
        onDayChanged()
        poke()
    }

    fun stop() {
        if (!started) return
        started = false
        store.removeListener(storeListener)
        clock.removeListener(clockListener)
        settings.removeListener(settingsListener)
        handler.removeCallbacks(rest)
    }

    /** Pauses the return to rest, while another screen is in front. */
    fun pause() = handler.removeCallbacks(rest)

    /** Back on screen: the day may have changed while another screen was in front. */
    fun resume() {
        onDayChanged()
        poke()
    }

    // ------------------------------------------------------------- actions

    fun select(date: LocalDate) {
        if (selected == date) return
        // Grid and panel change in the same frame, with no fade: on this
        // hardware a frame takes 130 ms or more, so a 150 ms fade was drawn as
        // two uneven steps, and the panel showed the old day after the grid
        // had moved on.
        selected = date
        refresh()
    }

    fun changeMonth(step: Int) {
        shown = shown.plusMonths(step.toLong())
        refresh()
    }

    /** Back to rest: the current month, Today and Coming up, no sheet. */
    fun goToRest() {
        if (layout.sheet.isOpen) layout.sheet.close()
        today = clock.today()
        val current = YearMonth.from(today)
        selected = null
        shown = current
        refresh()
    }

    private fun editPlan(planId: Long) {
        val plan = plansById[planId] ?: return
        val day = selected ?: return
        // A run of days opens on its first day, so its "Through" counts from there.
        val occurrence = Recurrence.occurrenceCovering(plan, day)
        layout.sheet.openEdit(plan, occurrence?.start ?: day)
        poke()
    }

    private fun closeSheet() {
        layout.sheet.close()
        refresh()
        poke()
    }

    /** Back button: close the sheet, else go back to rest. Never leaves the Home app. */
    fun back() {
        if (layout.sheet.isOpen) closeSheet() else goToRest()
    }

    // ------------------------------------------------------------ the clock

    private fun onDayChanged() {
        val before = today
        val wasAtRest = selected == null && !layout.sheet.isOpen && shown == YearMonth.from(before)
        today = clock.today()
        // At rest the frame follows midnight, into the next month if need be.
        if (wasAtRest) shown = YearMonth.from(today)
        refresh()
    }

    // ------------------------------------------------------ return to rest

    /** Something happened: wait again before going back to rest. Ten minutes with words in an open sheet. */
    fun poke() {
        handler.removeCallbacks(rest)
        onPoke?.invoke()
        // Under a pop-over (Use my phone, Settings, the welcome) the calendar never goes back to
        // rest by itself; it counts again from when the pop-over closes (resume).
        if (!started || held()) return
        val sheet = layout.sheet
        val wait = if (sheet.isOpen && sheet.text.isNotBlank()) Tokens.Time.REST_AFTER_TYPED_MS else Tokens.Time.REST_AFTER_MS
        handler.postDelayed(rest, wait)
    }

    // ------------------------------------------------------------- drawing

    /** Reads the plans the screen needs and puts them on it. */
    fun refresh() {
        today = clock.today()
        val weekStart = settings.weekStart
        val holidays = settings.showHolidays
        val month = shown.atDay(1)..shown.atEndOfMonth()
        val span = settings.comingUp
        val ahead = ComingUp.window(today, span)
        val ranges = listOfNotNull(month, ahead, today..today, selected?.let { it..it })
        val plans = LinkedHashMap<Long, Plan>()
        val skips = HashMap<Long, MutableSet<LocalDate>>()
        for (r in ranges) {
            for (p in store.plansFor(r)) plans[p.id] = p
            for ((id, days) in store.skipsFor(r)) skips.getOrPut(id) { HashSet() }.addAll(days)
        }
        val all = plans.values.toList()
        plansById = plans

        // Today's look follows today, never the month on screen.
        val look = lookFor(today)
        layout.look = look

        layout.month.model = Birthday.dress(MonthGrid.build(shown.year, shown.monthValue, today, weekStart, all, skips, holidays), look)
        layout.month.selected = selected
        layout.month.offMonth = shown != YearMonth.from(today)

        val panel = layout.panel
        panel.today = today
        panel.todayItems = Birthday.dress(Recurrence.itemsOn(today, all, skips, holidays), look).let { items ->
            // On the birthday the panel's title says it; the printed day is not repeated under it.
            if (look.birthday && items.holiday == Birthday.PRINTED_BIRTHDAY) items.copy(holiday = null) else items
        }
        panel.comingUp = Birthday.dress(ComingUp.build(today, all, skips, COMING_UP_LIMIT, span), look, ahead).take(COMING_UP_LIMIT)
        val day = selected
        if (day == null) {
            dayItems = null
            panel.day = null
            panel.cards = emptyList()
            panel.dayHoliday = null
        } else {
            val items = Birthday.dress(Recurrence.itemsOn(day, all, skips, holidays), look)
            dayItems = items
            panel.day = day
            panel.dayHoliday = items.holiday
            panel.cards = items.ribbons.map { r ->
                val yearly = plans[r.planId]?.repeat == Repeat.YEAR
                PanelView.Card(r.planId, r.text, caption(null, if (yearly) Repeat.YEAR else Repeat.NONE, Format.throughCaption(r.through)))
            } + items.plans.map { p -> PanelView.Card(p.planId, p.text, caption(p.timeMinutes, p.repeat, null)) }
        }
    }

    /**
     * Seasonal looks: On / Off, the Settings row. This is the one place that turns every season,
     * holiday and birthday look back to the original screen with no ornament. A change in
     * Settings reaches here through the settings listener, which calls [refresh].
     */
    val seasonalLooks: Boolean get() = settings.seasonalLooks

    /** The look for [day]: the season table's when [seasonalLooks] is on, else plain. */
    fun lookFor(day: LocalDate): ScreenLook =
        if (!seasonalLooks) ScreenLook.PLAIN else Themes.forLook(Seasons.lookOn(day), day)

    /** "9:30 AM · Every week · Through Sunday the 27th", the parts that apply, or null. */
    private fun caption(time: Int?, repeat: Repeat, through: String?): String? =
        listOfNotNull(time?.let { Format.longTime(it) }, if (repeat == Repeat.NONE) null else WriteSheet.repeatWord(repeat), through)
            .joinToString(Tokens.Words.CAPTION_SEPARATOR).ifEmpty { null }

    companion object {
        /** How many Coming up rows to ask for. The panel shows only the rows that fit whole. */
        const val COMING_UP_LIMIT = 12

        // The pop-overs over the calendar, in its own window (Layers).
        const val CONNECT = Layers.CONNECT
        const val SETTINGS = Layers.SETTINGS
        const val SET_DATE = Layers.SET_DATE
        const val WELCOME = Layers.WELCOME
    }
}
