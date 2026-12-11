package com.fluencytrainer

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class LearnTest {
    private val typeCards = listOf(
        Card("Bug is _ to Fire", "Weak\n2×"), Card("Bug is _ to Grass", "Resistant\n½×"),
        Card("Dark is _ to Psychic", "Immune\n0×"), Card("Fire is _ to Water", "Weak\n2×"),
        Card("Normal is _ to Water", "Neutral\n1×"),
    )
    private val speedCards = (1..20).map { Card("Mon $it", "${it * 5 + 50} (0:${it * 5 + 70} · 32:${it * 5 + 102})") }
    private val natureCards = listOf("Adamant" to "+Atk, −SpA", "Brave" to "+Atk, −Spe", "Lonely" to "+Atk, −Def",
        "Naughty" to "+Atk, −SpD", "Modest" to "+SpA, −Atk", "Timid" to "+Spe, −Atk", "Bold" to "+Def, −Atk",
        "Calm" to "+SpD, −Atk", "Jolly" to "+Spe, −SpA", "Hardy" to "Neutral (×1.0 all)")
        .map { (f, b) -> Card(f, b) }

    @Test fun keyIsFirstLineOfBack() {
        assertEquals("Weak", Learn.key(Card("x", "Weak\n2×")))
        assertEquals("Extremely weak", Learn.key(Card("x", "Extremely weak\n4×\n(Dark / Steel)")))
        assertEquals("", Learn.key(Card("x", "")))
    }

    @Test fun numbersIncludingSignsAndUnicodeMinus() {
        assertEquals(151L, Learn.number("151 (0:171 · 32:203)"))
        assertEquals(5L, Learn.number("+5 (ally ×1.5 dmg)"))
        assertEquals(-7L, Learn.number("−7 (Trick Room)"))
        assertEquals(-3L, Learn.number("-3"))
        assertNull(Learn.number("60% (sleep)".replace("60", "sixty")))
        assertNull(Learn.number("1.5× boost"))
        assertNull(Learn.number("Never misses"))
    }

    @Test fun modeDetection() {
        assertEquals(LearnMode.BUTTONS, Learn.mode(typeCards))
        assertEquals(LearnMode.NUMERIC, Learn.mode(speedCards))
        assertEquals(LearnMode.CHOICE, Learn.mode(natureCards))
        // Overrides apply only when they fit the answers.
        assertEquals(LearnMode.CHOICE, Learn.mode(typeCards, "choice"))
        assertEquals(LearnMode.CHOICE, Learn.mode(natureCards, "numeric"))
        assertEquals(LearnMode.CHOICE, Learn.mode(natureCards, "buttons"))
        assertEquals(LearnMode.CHOICE, Learn.mode(speedCards, "choice"))
    }

    @Test fun numericCompare() {
        val c = Card("Mon", "−7 (Trick Room)")
        assertTrue(Learn.isCorrect(LearnMode.NUMERIC, c, "-7"))
        assertFalse(Learn.isCorrect(LearnMode.NUMERIC, c, "7"))
        assertFalse(Learn.isCorrect(LearnMode.NUMERIC, c, ""))
        assertTrue(Learn.isCorrect(LearnMode.NUMERIC, Card("A", "115 (+10)"), "115"))
    }

    @Test fun choiceOptionsHoldAnswerAndSimilarWrongOnes() {
        val keys = natureCards.map { Learn.key(it) }
        repeat(50) { seed ->
            val opts = Learn.options("+Atk, −SpA", keys, Random(seed))
            assertEquals(4, opts.size)
            assertEquals(4, opts.distinct().size)
            assertTrue("+Atk, −SpA" in opts)
            // Two most similar share a word with the answer.
            assertTrue(opts.count { it != "+Atk, −SpA" && ("atk" in it.lowercase() || "spa" in it.lowercase()) } >= 2)
        }
        assertEquals(2, Learn.options("a", listOf("a", "b"), Random(1)).size)
    }

    @Test fun answerPositionsAreShuffledPerCard() {
        val e = LearnEngine(typeCards, emptyMap(), LearnMode.BUTTONS, 1L, random = Random(3))
        val orders = (1..30).map { e.options(typeCards[0]) }
        orders.forEach { assertEquals(e.keys.toSet(), it.toSet()) }
        assertTrue(orders.distinct().size > 5)
        val c = LearnEngine(natureCards, emptyMap(), LearnMode.CHOICE, 1L, random = Random(3))
        val positions = (1..40).map { c.options(natureCards[0]).indexOf("+Atk, −SpA") }.toSet()
        assertEquals(setOf(0, 1, 2, 3), positions)
    }

    @Test fun stepsPerMode() {
        assertEquals(LearnStep.CHOICE, Learn.step(LearnMode.CHOICE, LearnState.NEW))
        assertEquals(LearnStep.RECALL, Learn.step(LearnMode.CHOICE, LearnState.ONCE))
        assertEquals(LearnStep.RECALL, Learn.step(LearnMode.CHOICE, LearnState.RECALLED))
        assertEquals(LearnStep.NUMERIC, Learn.step(LearnMode.NUMERIC, LearnState.ONCE))
        assertEquals(LearnStep.BUTTONS, Learn.step(LearnMode.BUTTONS, LearnState.RECALLED))
    }

    @Test fun batchRunsUntilEveryCardIsRecalledTwice() {
        val cards = (1..30).map { Card("q$it", "a$it") }
        val e = LearnEngine(cards, emptyMap(), LearnMode.CHOICE, 100L, batchSize = 12, random = Random(1))
        assertEquals(12, e.batch)
        assertEquals(0, e.checks)
        var guard = 0
        while (!e.isDone && guard++ < 1000) e.answer(true)
        assertEquals(24, e.answered) // each card: right once, then recalled
        assertEquals(12, e.states.values.count { it.level == LearnState.RECALLED && it.at == 100L })
        assertEquals(0, e.learnedCount)
    }

    @Test fun missComesBackAfterGapAndResetsLevel() {
        val cards = (1..12).map { Card("q$it", "a$it") }
        val e = LearnEngine(cards, emptyMap(), LearnMode.BUTTONS, 1L, random = Random(2))
        val first = e.current!!
        e.answer(false)
        assertEquals(LearnState.NEW, e.level(first.front))
        repeat(LearnEngine.GAP_MISS) { assertFalse(e.current == first); e.answer(true) }
        assertEquals(first, e.current)
        assertEquals(1, e.misses)
    }

    @Test fun neverTheSameCardTwiceInARowWithEnoughCards() {
        val cards = (1..12).map { Card("q$it", "a$it") }
        val e = LearnEngine(cards, emptyMap(), LearnMode.BUTTONS, 1L, random = Random(4))
        var prev: Card? = null
        var n = 0
        while (!e.isDone && n++ < 200) {
            val c = e.current!!
            if (e.remaining > 1) assertFalse(c == prev)
            prev = c
            e.answer(n % 3 != 0)
        }
        assertTrue(e.isDone)
    }

    @Test fun laterSessionChecksRecalledCardsFirst() {
        val cards = (1..20).map { Card("q$it", "a$it") }
        val earlier = mapOf("q1" to LearnState(LearnState.RECALLED, 50L), "q2" to LearnState(LearnState.RECALLED, 50L),
            "q3" to LearnState(LearnState.LEARNED, 40L), "q4" to LearnState(LearnState.ONCE, 50L))
        val e = LearnEngine(cards, earlier, LearnMode.BUTTONS, 100L, batchSize = 5, random = Random(5))
        assertEquals(2, e.checks)
        assertEquals(5, e.batch)
        assertTrue(e.current!!.front in setOf("q1", "q2"))
        e.answer(true)                                  // first check passes → learned
        e.answer(false)                                 // second check fails → relearned now
        assertEquals(2, e.states.values.count { it.level == LearnState.LEARNED })
        assertEquals(1, e.learnedNow)
        assertEquals(6, e.batch)
        // q4 (already started) is in the batch; q3 (learned) is not.
        val seen = HashSet<String>()
        var guard = 0
        while (!e.isDone && guard++ < 500) { seen += e.current!!.front; e.answer(true) }
        assertTrue("q4" in seen)
        assertFalse("q3" in seen)
    }

    @Test fun recalledThisSessionIsNotCheckedAgainInSameSession() {
        val cards = (1..3).map { Card("q$it", "a$it") }
        val e = LearnEngine(cards, mapOf("q1" to LearnState(LearnState.RECALLED, 100L)), LearnMode.BUTTONS, 100L)
        assertEquals(0, e.checks)
        assertEquals(2, e.batch)
    }

    @Test fun duplicateFrontsAndBlankBacksAreSkipped() {
        val cards = listOf(Card("a", "1"), Card("a", "1"), Card("b", ""), Card("c", "2"))
        assertEquals(2, LearnEngine(cards, emptyMap(), LearnMode.BUTTONS, 1L).total)
    }

    @Test fun progressRoundTripsThroughJsonAndSurvivesReplaceImport() {
        val m = DeckManager(Store(MemFile()))
        val d = m.createDeck("Speeds", speedCards)
        m.saveLearn(d.id, mapOf("Mon 1" to LearnState(LearnState.LEARNED, 7L), "gone" to LearnState(1, 7L)))
        assertEquals(setOf("Mon 1"), m.deck(d.id)!!.learn.keys)
        val back = deckFromJson(m.deck(d.id)!!.toJson())
        assertEquals(LearnState(LearnState.LEARNED, 7L), back.learn["Mon 1"])
        // A shared deck file carries no progress.
        assertFalse(JSONObject(m.exportDeck(m.deck(d.id)!!)).has("learn"))
        // Replacing the deck's cards keeps progress and takes the file's learnMode.
        val file = JSONObject().put("name", "Speeds").put("learnMode", "choice")
            .put("cards", org.json.JSONArray().put(JSONObject().put("front", "Mon 1").put("back", "55")))
        m.importParsed(listOf(file), replaceExisting = true)
        assertEquals(LearnState.LEARNED, m.deck(d.id)!!.learn["Mon 1"]?.level)
        assertEquals("choice", m.deck(d.id)!!.learnMode)
        val s = m.learnSummary(d.id)
        assertEquals(1, s.total); assertEquals(1, s.learned); assertTrue(s.ready)
    }

    private class MemFile : DataFile {
        var text: String? = null
        override fun read() = text
        override fun write(text: String) { this.text = text }
        override fun keepCorruptCopy(text: String) {}
    }
}
