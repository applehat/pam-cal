package com.pamcal.ui

import com.pamcal.core.Plan
import com.pamcal.core.Repeat
import java.time.LocalDate

/*
 * Tests only. The sample plans, as stored Plan rows,
 * so the screens can be drawn. They are written into a real
 * SqlitePlanStore in the order given, which gives them the ids 1, 2, 3 ... as here.
 */
object SampleData {

    /** A day to draw and the plans to store first. */
    class Sample(val today: LocalDate, val plans: List<Plan>)

    /** December 2026, today the 15th: wide-home, tall-home. With [empty], nothing written (wide-empty). */
    fun december(empty: Boolean = false): Sample {
        val d = { day: Int -> LocalDate.of(2026, 12, day) }
        val plans = if (empty) emptyList() else Builder().run {
            add(d(3), "Trash day", repeat = Repeat.WEEK)
            add(d(4), "Dr. Lewis", time = 9 * 60 + 30)
            add(d(8), "Hair", time = 14 * 60)
            add(d(12), "Bake cookies with Ruthie")
            add(d(15), "Water the ferns")
            add(d(15), "Lunch with Ann", time = 12 * 60 + 30)
            add(d(18), "Groceries")
            add(d(18), "Library books due")
            add(d(18), "Call Dottie")
            add(d(18), "Wrap presents")
            add(d(20), "Church potluck")
            add(d(24), "Kids visiting", end = d(27))
            add(d(28), "Dentist", time = 10 * 60 + 15)
            add(LocalDate.of(2027, 1, 2), "Take the tree down")
            list
        }
        return Sample(d(15), plans)
    }

    /** December 26, 2026: Coming up runs into January (wide/tall-comingup-next), and one plan is in March. */
    fun crossing(): Sample {
        val plans = Builder().run {
            add(LocalDate.of(2026, 12, 28), "Dentist", time = 10 * 60 + 15)
            add(LocalDate.of(2026, 12, 31), "New Year's Eve at Ann's")
            add(LocalDate.of(2027, 1, 2), "Take the tree down")
            add(LocalDate.of(2027, 1, 8), "Hair", time = 14 * 60)
            add(LocalDate.of(2027, 1, 19), "Book club")
            add(LocalDate.of(2027, 3, 4), "Eye doctor", time = 11 * 60)
            list
        }
        return Sample(LocalDate.of(2026, 12, 26), plans)
    }

    /** August 2026, today the 15th: wide-sixrow, tall-sixrow. */
    fun august(): Sample {
        val d = { day: Int -> LocalDate.of(2026, 8, day) }
        val plans = Builder().run {
            add(d(1), "Farmers market")
            add(d(3), "Eye doctor", time = 11 * 60)
            add(d(7), "Bridge at Carol's")
            add(d(11), "Book club")
            add(d(15), "Peach pie for Sunday")
            add(d(16), "Family picnic")
            add(d(19), "Oil change", time = 8 * 60 + 30)
            add(d(22), "Yard sale")
            add(d(22), "Pick up prescription")
            add(d(27), "Ruthie's birthday", repeat = Repeat.YEAR)
            add(d(30), "Church")
            add(d(31), "Water bill due")
            list
        }
        return Sample(d(15), plans)
    }

    // ------------------------------------------------ the seasons' months
    // [today] is the day to draw; the comparison renders set it to the
    // holiday itself where the mock drew a day of the old run of days.

    private fun month(y: Int, m: Int, today: Int, block: Builder.((Int) -> LocalDate) -> Unit): Sample {
        val d = { day: Int -> LocalDate.of(y, m, day) }
        val b = Builder()
        b.block(d)
        return Sample(d(today), b.list)
    }

    /** December 2026, the plans of [december]: Christmas and New Year's. */
    fun decemberOn(today: Int) = december().let { Sample(LocalDate.of(2026, 12, today), it.plans) }

    fun april(today: Int) = month(2026, 4, today) { d ->
        add(d(3), "Dye eggs with the kids")
        add(d(4), "Ham from the butcher")
        add(d(5), "Church", time = 10 * 60)
        add(d(5), "Egg hunt in the yard")
        add(d(9), "Dr. Lewis", time = 9 * 60 + 30)
        add(d(14), "Garden club")
        add(d(22), "Plant tomatoes")
    }

    fun july(today: Int) = month(2026, 7, today) { d ->
        add(d(3), "Make potato salad")
        add(d(4), "Cookout at Ann's", time = 16 * 60)
        add(d(4), "Fireworks", time = 21 * 60)
        add(d(9), "Hair", time = 14 * 60)
        add(d(18), "Peaches at the market")
        add(d(27), "Dentist", time = 10 * 60 + 15)
    }

    fun october(today: Int) = month(2026, 10, today) { d ->
        add(d(6), "Flu shot")
        add(d(17), "Pumpkin patch")
        add(d(24), "Church fall supper")
        add(d(30), "Carve pumpkins")
        add(d(31), "Candy by the door")
        add(d(31), "Trick-or-treaters", time = 18 * 60)
    }

    fun november(today: Int) = month(2026, 11, today) { d ->
        add(d(5), "Eye doctor", time = 11 * 60)
        add(d(14), "Rake leaves")
        add(d(21), "Shop for Thursday")
        add(d(24), "Pick up the turkey")
        add(d(25), "Kids visiting", end = d(29))
        add(d(25), "Bake pies")
        add(d(26), "Dinner", time = 14 * 60)
    }

    /** March 2027, the birthday's month. The 26th's two lines are built in, never stored. */
    fun march2027(today: Int) = month(2027, 3, today) { d ->
        add(d(4), "Dr. Lewis", time = 9 * 60 + 30)
        add(d(13), "Garden club")
        add(d(20), "First day of spring")
        add(d(27), "Dye eggs")
        add(d(28), "Church", time = 10 * 60)
    }

    fun february(today: Int) = month(2026, 2, today) { d ->
        add(d(3), "Dr. Lewis", time = 9 * 60 + 30)
        add(d(13), "Bake heart cookies")
        add(d(14), "Dinner out", time = 18 * 60)
        add(d(19), "Book club")
        add(d(25), "Hair", time = 14 * 60)
    }

    fun march2026(today: Int) = month(2026, 3, today) { d ->
        add(d(5), "Garden club")
        add(d(16), "Corned beef from the butcher")
        add(d(17), "Wear green")
        add(d(17), "Supper at Ann's", time = 17 * 60)
        add(d(20), "First day of spring")
        add(d(26), "Cake")
    }

    fun may(today: Int) = month(2026, 5, today) { d ->
        add(d(2), "Plant sale")
        add(d(10), "Brunch with the kids", time = 11 * 60)
        add(d(10), "Call Mom")
        add(d(14), "Dentist", time = 10 * 60 + 15)
        add(d(23), "Cookout")
    }

    fun june(today: Int) = month(2026, 6, today) { d ->
        add(d(6), "Farmers market")
        add(d(13), "Yard sale")
        add(d(21), "Grill out")
        add(d(21), "Ball game on TV", time = 15 * 60)
        add(d(27), "Peaches at the market")
    }

    fun september(today: Int) = month(2026, 9, today) { d ->
        add(d(3), "Eye doctor", time = 11 * 60)
        add(d(12), "Apple picking")
        add(d(19), "Football at Ruthie's")
        add(d(22), "First day of fall")
        add(d(26), "Church fall supper")
    }

    fun january2027(today: Int) = month(2027, 1, today) { d ->
        add(d(2), "Take the tree down")
        add(d(7), "Dr. Lewis", time = 9 * 60 + 30)
        add(d(14), "Soup for the Hendersons")
        add(d(23), "Quilting circle")
        add(d(28), "Seed catalogs")
    }

    private class Builder {
        val list = ArrayList<Plan>()
        fun add(start: LocalDate, text: String, time: Int? = null, end: LocalDate? = null, repeat: Repeat = Repeat.NONE) {
            val position = list.count { it.start == start }
            list.add(Plan(list.size + 1L, start, end, time, text, repeat, position))
        }
    }
}
