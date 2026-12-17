package com.pamcal.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.pamcal.core.Plan
import com.pamcal.core.Repeat
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The real [PlanStore], on SQLiteOpenHelper. Schema and rules are docs/architecture.md "Plans".
 *
 * Writes are single transactions on the default rollback journal with synchronous FULL, so a
 * write that has returned survives the process being killed or the power going.
 *
 * Calls are synchronous and meant for the main thread: a month of plans is a handful of rows.
 *
 * Skips: [erase] with a day stores that day as given. [skipsFor] reaches 31 days before the
 * range, because core's Recurrence removes a whole multi-day occurrence when any one of its
 * days is skipped, and such an occurrence can begin up to 31 days before the day shown.
 *
 * @param name Database file name. Tests pass their own, or null for memory.
 * @param now Clock for `updated_at` only. It is not used for anything the calendar shows.
 */
class SqlitePlanStore(
    context: Context,
    name: String? = "pamcal.db",
    private val now: () -> Long = System::currentTimeMillis,
) : SQLiteOpenHelper(context.applicationContext, name, null, VERSION), PlanStore {

    private val listeners = CopyOnWriteArrayList<PlanStore.Listener>()

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE plan(
                id INTEGER PRIMARY KEY,
                start_date TEXT NOT NULL,
                end_date TEXT NULL,
                time_min INTEGER NULL,
                text TEXT NOT NULL,
                repeat TEXT NOT NULL,
                position INTEGER NOT NULL,
                updated_at INTEGER NOT NULL)""",
        )
        db.execSQL("CREATE TABLE plan_skip(plan_id INTEGER, date TEXT, PRIMARY KEY (plan_id, date))")
        db.execSQL("CREATE TABLE setting(key TEXT PRIMARY KEY, value TEXT NOT NULL)")
        db.execSQL("CREATE INDEX plan_start ON plan(start_date)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Version 1 is the only version so far.
    }

    // ------------------------------------------------------------------ reads

    override fun plansFor(range: ClosedRange<LocalDate>): List<Plan> {
        val out = ArrayList<Plan>()
        readableDatabase.rawQuery(
            """SELECT id, start_date, end_date, time_min, text, repeat, position FROM plan
               WHERE start_date <= ? AND (repeat <> 'none' OR COALESCE(end_date, start_date) >= ?)
               ORDER BY start_date, position, id""",
            arrayOf(range.endInclusive.toString(), range.start.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    Plan(
                        id = c.getLong(0),
                        start = LocalDate.parse(c.getString(1)),
                        end = if (c.isNull(2)) null else LocalDate.parse(c.getString(2)),
                        timeMinutes = if (c.isNull(3)) null else c.getInt(3),
                        text = c.getString(4),
                        repeat = Repeat.fromWire(c.getString(5)),
                        position = c.getInt(6),
                    ),
                )
            }
        }
        return out
    }

    override fun skipsFor(range: ClosedRange<LocalDate>): Map<Long, Set<LocalDate>> {
        val out = HashMap<Long, MutableSet<LocalDate>>()
        readableDatabase.rawQuery(
            "SELECT plan_id, date FROM plan_skip WHERE date >= ? AND date <= ?",
            arrayOf(range.start.minusDays(MAX_RUN_DAYS).toString(), range.endInclusive.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                out.getOrPut(c.getLong(0)) { HashSet() }.add(LocalDate.parse(c.getString(1)))
            }
        }
        return out
    }

    // ----------------------------------------------------------------- writes

    override fun add(plan: Plan): Plan {
        val checked = check(plan)
        val db = writableDatabase
        var stored = checked
        db.beginTransaction()
        try {
            val position = db.rawQuery(
                "SELECT COALESCE(MAX(position) + 1, 0) FROM plan WHERE start_date = ?",
                arrayOf(checked.start.toString()),
            ).use { c -> c.moveToFirst(); c.getInt(0) }
            val id = db.insertOrThrow("plan", null, values(checked, position))
            stored = checked.copy(id = id, position = position)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        notifyChanged()
        return stored
    }

    override fun edit(plan: Plan) {
        val checked = check(plan)
        val db = writableDatabase
        db.beginTransaction()
        try {
            val before = db.rawQuery(
                "SELECT start_date, end_date, repeat, position FROM plan WHERE id = ?",
                arrayOf(plan.id.toString()),
            ).use { c ->
                require(c.moveToFirst()) { "No plan with id ${plan.id}" }
                listOf(c.getString(0), c.getString(1), c.getString(2), c.getInt(3).toString())
            }
            // Position is kept: editing words does not reorder the day. A plan moved to another
            // day goes after the plans already there.
            val moved = before[0] != checked.start.toString()
            val position = if (moved) {
                db.rawQuery(
                    "SELECT COALESCE(MAX(position) + 1, 0) FROM plan WHERE start_date = ?",
                    arrayOf(checked.start.toString()),
                ).use { c -> c.moveToFirst(); c.getInt(0) }
            } else {
                before[3].toInt()
            }
            db.update("plan", values(checked, position), "id = ?", arrayOf(plan.id.toString()))
            // "Just this day" erasures belong to the plan as it was: if it now begins elsewhere,
            // runs differently or repeats differently, they no longer mean anything.
            if (moved || before[1] != checked.end?.toString() || before[2] != checked.repeat.wire) {
                db.delete("plan_skip", "plan_id = ?", arrayOf(plan.id.toString()))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        notifyChanged()
    }

    override fun erase(id: Long, onlyDay: LocalDate?) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val repeats = db.rawQuery("SELECT repeat FROM plan WHERE id = ?", arrayOf(id.toString())).use { c ->
                if (c.moveToFirst()) c.getString(0) != Repeat.NONE.wire else return@use null
            }
            if (repeats == null) {
                db.setTransactionSuccessful()
                return
            }
            if (onlyDay == null || !repeats) {
                // Erase every time. A plan that does not repeat has no "just this day".
                db.delete("plan_skip", "plan_id = ?", arrayOf(id.toString()))
                db.delete("plan", "id = ?", arrayOf(id.toString()))
            } else {
                db.execSQL("INSERT OR IGNORE INTO plan_skip(plan_id, date) VALUES (?, ?)", arrayOf<Any>(id, onlyDay.toString()))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        notifyChanged()
    }

    // -------------------------------------------------------------- listeners

    override fun addListener(listener: PlanStore.Listener) {
        listeners.addIfAbsent(listener)
    }

    override fun removeListener(listener: PlanStore.Listener) {
        listeners.remove(listener)
    }

    private fun notifyChanged() {
        for (l in listeners) l.onPlansChanged()
    }

    // --------------------------------------------------------------- settings

    /** Settings (week start, holidays on or off, hang) live in the same file. */
    fun getSetting(key: String): String? =
        readableDatabase.rawQuery("SELECT value FROM setting WHERE key = ?", arrayOf(key)).use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }

    fun putSetting(key: String, value: String) {
        writableDatabase.execSQL("INSERT OR REPLACE INTO setting(key, value) VALUES (?, ?)", arrayOf<Any>(key, value))
    }

    // ------------------------------------------------------------------ rules

    /** The rules of docs/architecture.md "Plans". Returns the plan with its text trimmed; refuses a plan that breaks one. */
    private fun check(plan: Plan): Plan {
        val text = plan.text.trim()
        require(text.isNotEmpty()) { "A plan needs at least one character" }
        // Characters are code points, as the phone API counts them (tools/phone-dev/API.md): an emoji is one.
        val chars = text.codePointCount(0, text.length)
        require(chars <= MAX_TEXT) { "A plan is at most $MAX_TEXT characters, this one is $chars" }
        require(text.none { it == '\n' || it == '\r' }) { "A plan is one line" }
        val time = plan.timeMinutes
        require(time == null || time in 0 until 24 * 60) { "Time out of range: $time" }
        val end = plan.end
        if (end != null) {
            require(end > plan.start) { "A run of days ends after it starts" }
            require(ChronoUnit.DAYS.between(plan.start, end) <= MAX_RUN_DAYS) { "A run is at most $MAX_RUN_DAYS days after its start" }
            require(time == null) { "A plan that runs more than one day has no time" }
            require(plan.repeat == Repeat.NONE || plan.repeat == Repeat.YEAR) { "A run of days repeats never or every year" }
        }
        return plan.copy(text = text)
    }

    private fun values(plan: Plan, position: Int) = ContentValues().apply {
        put("start_date", plan.start.toString())
        put("end_date", plan.end?.toString())
        put("time_min", plan.timeMinutes)
        put("text", plan.text)
        put("repeat", plan.repeat.wire)
        put("position", position)
        put("updated_at", now())
    }

    companion object {
        const val VERSION = 1
        const val MAX_TEXT = 120
        const val MAX_RUN_DAYS = 31L
    }
}
