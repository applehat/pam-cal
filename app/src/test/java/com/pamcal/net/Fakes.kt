package com.pamcal.net

import com.pamcal.AppClock
import com.pamcal.core.Plan
import com.pamcal.data.PlanStore
import java.nio.charset.StandardCharsets
import java.time.LocalDate

/** A PlanStore in memory, with the same id, position and skip behavior as SqlitePlanStore. */
class FakeStore : PlanStore {
    val plans = LinkedHashMap<Long, Plan>()
    val skips = HashMap<Long, MutableSet<LocalDate>>()
    var changes = 0
    var writeThreads = ArrayList<String>()
    private var nextId = 1L
    private val listeners = ArrayList<PlanStore.Listener>()

    override fun plansFor(range: ClosedRange<LocalDate>): List<Plan> = plans.values.toList()
    override fun skipsFor(range: ClosedRange<LocalDate>): Map<Long, Set<LocalDate>> = skips.mapValues { it.value.toSet() }

    override fun add(plan: Plan): Plan {
        require(plan.text.isNotBlank())
        val position = plans.values.filter { it.start == plan.start }.maxOfOrNull { it.position + 1 } ?: 0
        val stored = plan.copy(id = nextId++, position = position, text = plan.text.trim())
        plans[stored.id] = stored
        changed()
        return stored
    }

    override fun edit(plan: Plan) {
        require(plans.containsKey(plan.id))
        plans[plan.id] = plan
        changed()
    }

    override fun erase(id: Long, onlyDay: LocalDate?) {
        val p = plans[id] ?: return
        if (onlyDay == null || p.repeat == com.pamcal.core.Repeat.NONE) {
            plans.remove(id)
            skips.remove(id)
        } else {
            skips.getOrPut(id) { HashSet() }.add(onlyDay)
        }
        changed()
    }

    private fun changed() {
        changes++
        writeThreads.add(Thread.currentThread().name)
        listeners.forEach { it.onPlansChanged() }
    }

    override fun addListener(listener: PlanStore.Listener) { listeners.add(listener) }
    override fun removeListener(listener: PlanStore.Listener) { listeners.remove(listener) }
}

class FakeClock(var today: LocalDate = LocalDate.of(2026, 12, 15)) : AppClock {
    val sets = ArrayList<Pair<Long, String?>>()
    override fun today() = today
    override fun nowMinutes() = 600
    override fun looksRight() = true
    override fun setTime(epochMs: Long, zoneId: String?): Boolean {
        sets.add(epochMs to zoneId)
        return true
    }
    override fun addListener(listener: Runnable) {}
    override fun removeListener(listener: Runnable) {}
}

fun request(method: String, target: String, body: String? = null): HttpRequest {
    val raw = buildString {
        append("$method $target HTTP/1.1\r\nHost: frame\r\n")
        if (body != null) append("Content-Type: application/json\r\nContent-Length: ${body.toByteArray(StandardCharsets.UTF_8).size}\r\n")
        append("\r\n")
        if (body != null) append(body)
    }
    return HttpParser.read(raw.byteInputStream(StandardCharsets.UTF_8))!!
}

@Suppress("UNCHECKED_CAST")
fun HttpResponse.json(): Map<String, Any> = Json.parse(String(body, StandardCharsets.UTF_8)) as Map<String, Any>
