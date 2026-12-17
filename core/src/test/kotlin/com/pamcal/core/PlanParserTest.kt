package com.pamcal.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PlanParserTest {

    @Suppress("UNCHECKED_CAST")
    private fun rows(): List<Map<String, Any?>> {
        val text = javaClass.getResourceAsStream("/parser-cases.json")!!.readBytes().toString(Charsets.UTF_8)
        return (MiniJson.parse(text) as Map<String, Any?>)["cases"] as List<Map<String, Any?>>
    }

    private fun describe(o: Offer): String = when (o.kind) {
        OfferKind.TIME -> "time ${hhmm(o.timeMinutes!!)} [${o.matched}] -> ${o.remaining}"
        OfferKind.REPEAT -> "repeat ${o.repeat!!.wire} [${o.matched}] -> ${o.remaining}"
        OfferKind.DAYS -> "days ${o.through} [${o.matched}] -> ${o.remaining}"
    }

    private fun hhmm(m: Int) = "%02d:%02d".format(m / 60, m % 60)

    @Test
    @Suppress("UNCHECKED_CAST")
    fun everyRowOfTheCaseFilePasses() {
        val failures = ArrayList<String>()
        val all = rows()
        for (row in all) {
            val text = row["text"] as String
            val date = LocalDate.parse(row["date"] as String)
            val expected = (row["offers"] as List<Map<String, String>>).map {
                val kind = it["kind"]!!
                "$kind ${it["value"]} [${it["matched"]}] -> ${it["left"]}"
            }
            val actual = PlanParser.parse(text, date).map { o ->
                val head = when (o.kind) {
                    OfferKind.TIME -> "time ${hhmm(o.timeMinutes!!)}"
                    OfferKind.REPEAT -> "repeat ${o.repeat!!.wire}"
                    OfferKind.DAYS -> "days ${o.through}"
                }
                "$head [${o.matched}] -> ${o.remaining}"
            }
            if (expected != actual) failures.add("\"$text\" on $date\n    expected $expected\n    got      $actual")
        }
        assertTrue("${failures.size} of ${all.size} rows failed:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun theFileHasAtLeastTheRequiredRows() {
        val all = rows()
        assertTrue("rows: ${all.size}", all.size >= 100)
        val none = all.count { (it["offers"] as List<*>).isEmpty() }
        assertTrue("must-not-offer rows: $none", none >= 25)
    }

    @Test
    fun offersCarryTheirPositionsAndWords() {
        val text = "Bake cookies at 3pm"
        val offer = PlanParser.parse(text, LocalDate.of(2026, 12, 18)).single()
        assertEquals("at 3pm", text.substring(offer.start, offer.end))
        assertEquals("Set the time to 3:00 PM", offer.label)
        assertEquals("Takes “at 3pm” out of the words.", offer.note)
        assertTrue(offer.removesWords)
        assertEquals(900, offer.timeMinutes)
    }

    @Test
    fun labelsMatchTheDesign() {
        val d = LocalDate.of(2026, 12, 24)
        assertEquals("Through Sunday, December 27", PlanParser.parse("Kids through Sunday", d).single().label)
        assertEquals("Repeat every week", PlanParser.parse("Trash weekly", d).single().label)
        val b = PlanParser.parse("Mom's birthday", d).single()
        assertEquals("The words stay.", b.note)
        assertEquals(false, b.removesWords)
    }

    @Test
    fun anOptionAlreadySetIsNotOfferedAgain() {
        val d = LocalDate.of(2026, 12, 18)
        val offers = PlanParser.parse("Rent every month at 9am", d, skip = setOf(OfferKind.TIME))
        assertEquals(listOf(OfferKind.REPEAT), offers.map { it.kind })
    }

    @Test
    fun takingAnOfferThenReparsingFindsTheRest() {
        val d = LocalDate.of(2026, 12, 18)
        val first = PlanParser.parse("Rent every month at 9am", d).first { it.kind == OfferKind.TIME }
        val again = PlanParser.parse(first.remaining, d)
        assertEquals(listOf(OfferKind.REPEAT), again.map { it.kind })
        assertEquals("Rent", again.single().remaining)
    }

    @Test
    fun noRowGivesMoreThanThreeOffers() {
        for (row in rows()) {
            val n = PlanParser.parse(row["text"] as String, LocalDate.parse(row["date"] as String)).size
            assertTrue(n <= 3)
        }
    }
}
