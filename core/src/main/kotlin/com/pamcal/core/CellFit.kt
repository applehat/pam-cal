package com.pamcal.core

/**
 * The fitting rule of docs/design.md "Fitting plans in a box", to the letter.
 *
 * 1. Plans are laid out as wrapped text at full size. Text is never shrunk.
 * 2. Ribbons first, then plans with no time in the order written, then timed plans, earliest first.
 *    A dotted line ([CellMetrics.planGapPx]) sits between plans.
 * 3. If they do not all fit, whole plans are dropped from the end, one at a time, and "+N more" is
 *    shown under what is left. N counts dropped plans and any ribbon past [CellMetrics.maxRibbons].
 * 4. If one plan alone is still too tall it is cut to the lines that fit; the screen ends the
 *    last line with an ellipsis.
 * 5. Words break only at spaces, unless one word is wider than the box: that is the measurer's job.
 *
 * Holidays take their height but are never counted.
 */
object CellFit {

    /**
     * @param day The box.
     * @param widthPx Width of the text area of the box.
     * @param heightPx Height under the date row that ribbons, the holiday and the plans share.
     *   The screens take the sun of today's box off before calling.
     * @param metrics Pixel sizes for this hang and row count. [CellMetrics.holidayLinePx] is the
     *   whole height the holiday takes in this box: the screens pass one line wide, and the
     *   wrapped height tall.
     * @param measurer Counts wrapped lines at the plan size.
     * @param timeLead Width of the time that leads a timed plan, given its minutes. When null the
     *   short time and a space ("3pm ") are put in front of the text and measured with no lead.
     *   The screens that draw the time in a bolder, smaller face should pass the real width.
     */
    fun fit(
        day: DayCell,
        widthPx: Int,
        heightPx: Int,
        metrics: CellMetrics,
        measurer: TextMeasurer,
        timeLead: ((Int) -> Int)? = null,
    ): CellLayout {
        var room = heightPx
        if (day.holiday != null) room -= metrics.holidayLinePx

        // Ribbons come first. Past the cap, or past what the height holds, they are counted.
        val shownRibbons = ArrayList<RibbonPart>()
        for (r in day.ribbons) {
            if (shownRibbons.size >= metrics.maxRibbons) break
            if (room < metrics.ribbonPx && shownRibbons.isNotEmpty()) break
            shownRibbons.add(r)
            room -= metrics.ribbonPx
        }
        val hiddenRibbons = day.ribbons.size - shownRibbons.size

        val ordered = day.plans.withIndex()
            .sortedWith(
                compareBy<IndexedValue<DayPlan>>({ it.value.timeMinutes != null }, { it.value.timeMinutes ?: 0 }, { it.index }),
            )
            .map { it.value }
        val lines = ordered.map { linesOf(it, widthPx, measurer, timeLead) }

        fun heightOf(count: Int): Int {
            if (count == 0) return 0
            var h = metrics.planGapPx * (count - 1)
            for (i in 0 until count) h += lines[i] * metrics.planLinePx
            return h
        }

        var kept = ordered.size
        var hidden = hiddenRibbons
        fun more(): Int = if (hidden > 0) metrics.morePx else 0

        while (kept > 1 && heightOf(kept) + more() > room) {
            kept--
            hidden++
        }
        // Dropping a plan may be what makes "+N more" appear; the loop above already counted it
        // in more() before testing, so what is left fits with its line.

        val fitted = ArrayList<FittedPlan>(kept)
        for (i in 0 until kept) {
            val plan = ordered[i]
            var maxLines = lines[i]
            if (kept == 1 && heightOf(1) + more() > room) {
                maxLines = maxOf(1, (room - more()) / metrics.planLinePx).coerceAtMost(lines[i])
            }
            fitted.add(FittedPlan(plan, maxLines))
        }
        return CellLayout(shownRibbons, fitted, hidden)
    }

    private fun linesOf(plan: DayPlan, widthPx: Int, measurer: TextMeasurer, timeLead: ((Int) -> Int)?): Int {
        val time = plan.timeMinutes
        val lines = when {
            time == null -> measurer.lineCount(plan.text, widthPx, 0)
            timeLead != null -> measurer.lineCount(plan.text, widthPx, timeLead(time))
            else -> measurer.lineCount(Format.shortTime(time) + " " + plan.text, widthPx, 0)
        }
        return maxOf(1, lines)
    }
}
