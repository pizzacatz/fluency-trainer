package com.fluencytrainer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDate

/** v1.5.0: per-card answer times, slow cards, phase change lines. */
class V15Test {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun engineRecordsTimePerCard() {
        val e = DrillEngine(listOf(Card("a", ""), Card("b", ""), Card("c", "")))
        e.start(1_000)
        e.mark(true, 2_500)
        e.mark(false, 2_900)
        assertEquals(listOf(1_500L, 400L), e.answers.map { it.ms })
    }

    @Test fun answerTimesSurviveSaveAndOldAnswersHaveNone() {
        val dir = tmp.newFolder()
        val m = DeckManager(FakeStore.create(dir))
        val d = m.createDeck("D", listOf(Card("a", "")))
        m.addSession(d.id, 1L, 1, 0, 60_000, answers = listOf(Answer("a", true, 1234), Answer("a", false)))
        val back = DeckManager(FakeStore.create(dir)).sessionsFor(d.id).single().answers
        assertEquals(listOf(Answer("a", true, 1234), Answer("a", false, 0)), back)
    }

    @Test fun slowCardIsTwiceTheTypicalTime() {
        val m = DeckManager(FakeStore.create(tmp.newFolder()))
        val names = listOf("a", "b", "c", "d", "e", "slow")
        val d = m.createDeck("D", names.map { Card(it, "") })
        repeat(3) { t ->
            // "warm-up" first answer is ignored in speed figures, even though it's very slow
            val ans = listOf(Answer("e", true, 9_000)) +
                names.filter { it != "slow" }.map { Answer(it, true, 1_000) } + Answer("slow", true, 3_000)
            m.addSession(d.id, 1L + t, ans.size, 0, 60_000, answers = ans)
        }
        assertEquals(1_000L, m.typicalMs(d.id))
        assertEquals(listOf("slow"), m.slowCards(d.id).map { it.card.front })
        assertEquals("slow", m.hardestCards(d.id).single().front)
    }

    @Test fun noSlowCardsWithoutEnoughTimedData() {
        val m = DeckManager(FakeStore.create(tmp.newFolder()))
        val d = m.createDeck("D", listOf(Card("a", ""), Card("b", "")))
        m.addSession(d.id, 1L, 2, 0, 60_000, answers = listOf(Answer("a", true), Answer("b", true)))
        assertNull(m.typicalMs(d.id))
        assertTrue(m.slowCards(d.id).isEmpty())
    }

    @Test fun phasesPersistAndSplitCeleration() {
        val dir = tmp.newFolder()
        val m = DeckManager(FakeStore.create(dir))
        val d = m.createDeck("D", listOf(Card("a", "")))
        m.addPhase(d.id, LocalDate.of(2026, 12, 8), "Split deck")
        m.addPhase(d.id, LocalDate.of(2026, 12, 1), "")
        val ph = DeckManager(FakeStore.create(dir)).deck(d.id)!!.phases
        assertEquals(listOf(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 8)), ph.map { it.date })

        val days = (0 until 10).map { Celeration.DayPoint(it, LocalDate.of(2026, 1, 1), 10.0, 1.0, 1.0) }
        val seg = Celeration.splitPhases(days, listOf(7, 3))
        assertEquals(listOf(listOf(0, 1, 2), listOf(3, 4, 5, 6), listOf(7, 8, 9)), seg.map { s -> s.map { it.day } })

        m.deletePhase(d.id, ph[0])
        assertEquals(listOf("Split deck"), m.deck(d.id)!!.phases.map { it.note })
    }

    @Test fun backupKeepsPhasesAndReplaceMergesThem() {
        val m = DeckManager(FakeStore.create(tmp.newFolder()))
        val d = m.createDeck("D", listOf(Card("a", "")))
        m.addPhase(d.id, LocalDate.of(2026, 12, 1), "New trick")
        val backup = m.exportBackup()
        val m2 = DeckManager(FakeStore.create(tmp.newFolder()))
        val d2 = m2.createDeck("D", listOf(Card("b", "")))
        m2.addPhase(d2.id, LocalDate.of(2026, 11, 1), "Mine")
        m2.importParsed(m2.parseImport(backup), replaceExisting = true)
        assertEquals(listOf("Mine", "New trick"), m2.deck(d2.id)!!.phases.map { it.note })
        // Importing the same backup again doesn't double the phase.
        m2.importParsed(m2.parseImport(backup), replaceExisting = true)
        assertEquals(2, m2.deck(d2.id)!!.phases.size)
    }

    @Test fun unseenCardsComeFirstThenLeastRecentlySeen() {
        val cards = (1..10).map { Card("c$it", "") }
        val seen = mapOf("c1" to 300L, "c2" to 300L, "c3" to 100L, "c4" to 200L) // c5..c10 never seen
        repeat(20) { seed ->
            val e = DrillEngine(cards, random = kotlin.random.Random(seed), lastSeen = seen)
            e.start(0)
            val order = (0 until 10).map { e.current!!.front.also { _ -> e.mark(true, 1L + it) } }
            assertEquals((5..10).map { "c$it" }.toSet(), order.take(6).toSet())
            assertEquals(listOf("c3", "c4"), order.subList(6, 8))
            assertEquals(setOf("c1", "c2"), order.takeLast(2).toSet())
        }
    }

    @Test fun lastSeenUsesRegularTimingsOnly() {
        val m = DeckManager(FakeStore.create(tmp.newFolder()))
        val d = m.createDeck("D", listOf(Card("a", ""), Card("b", ""), Card("c", "")))
        m.addSession(d.id, 10L, 1, 0, 60_000, answers = listOf(Answer("a", true)))
        m.addSession(d.id, 20L, 1, 0, 60_000, practice = true, answers = listOf(Answer("b", true)))
        m.addSession(d.id, 30L, 1, 0, 60_000, answers = listOf(Answer("a", false), Answer("c", true)))
        assertEquals(mapOf("a" to 30L, "c" to 30L), m.lastSeen(d.id))
        assertEquals(1, m.unseenCount(d.id))
    }
}
