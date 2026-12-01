package com.fluencytrainer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.random.Random

class FeaturesTest {
    @get:Rule val tmp = TemporaryFolder()
    private val utc: ZoneId = ZoneOffset.UTC
    private fun mgr() = DeckManager(FakeStore.create(tmp.newFolder()))
    private fun at(day: Int, hour: Int = 9) =
        LocalDate.of(2026, 11, 1).plusDays(day.toLong()).atStartOfDay(utc).plusHours(hour.toLong()).toInstant().toEpochMilli()

    /* ---------- engine ---------- */

    @Test fun practiceLoopsForTheFullMinuteAndRecordsAnswers() {
        val cards = listOf(Card("a", "1"), Card("b", "2"), Card("c", "3"))
        val e = DrillEngine(cards, random = Random(3), loop = true)
        e.start(0)
        repeat(10) { e.mark(it % 2 == 0, 1_000L + it) }
        assertFalse(e.isEnded)                 // ran past the 3 cards without ending
        assertEquals(10, e.answers.size)
        for (i in 1 until e.answers.size) assertTrue(e.answers[i].front != e.answers[i - 1].front)
        assertTrue(e.tick(60_000))
        assertFalse(e.finishedDeckEarly)
    }

    @Test fun regularTimingStillEndsAtDeckEnd() {
        val e = DrillEngine(listOf(Card("a", "1"), Card("b", "2")))
        e.start(0)
        e.mark(true, 100)
        assertTrue(e.mark(false, 200))
        assertEquals(listOf(true, false), e.answers.map { it.correct })
    }

    /* ---------- card status ---------- */

    private fun answers(vararg pairs: Pair<String, Boolean>) = pairs.map { Answer(it.first, it.second) }

    @Test fun notYetIsMoreThan25PercentOfLast5RegularAnswers() {
        val m = mgr()
        val d = m.createDeck("D", listOf(Card("a", ""), Card("b", ""), Card("c", "")))
        // a: N C C C C C -> last 5 all correct -> not a Not Yet (the old miss has dropped out)
        // b: C C C C N   -> 1/5 = 20% -> not a Not Yet
        // c: C C C N N   -> 2/5 = 40% -> Not Yet
        val a = listOf(false, true, true, true, true, true)
        val b = listOf(true, true, true, true, false, true).take(5)
        val c = listOf(true, true, true, false, false)
        for (i in 0 until 6) {
            val list = ArrayList<Answer>()
            a.getOrNull(i)?.let { list += Answer("a", it) }
            b.getOrNull(i)?.let { list += Answer("b", it) }
            c.getOrNull(i)?.let { list += Answer("c", it) }
            m.addSession(d.id, at(i), list.count { it.correct }, list.count { !it.correct }, 60_000, answers = list)
        }
        assertEquals(listOf("c"), m.notYetCards(d.id).map { it.card.front })
        assertEquals(2, m.notYetCards(d.id).single().notYetsRecent)
    }

    @Test fun practiceNeverChangesStatus() {
        val m = mgr()
        val d = m.createDeck("D", listOf(Card("a", ""), Card("b", "")))
        m.addSession(d.id, at(0), 1, 1, 60_000, answers = answers("a" to true, "b" to false))
        assertEquals(listOf("b"), m.notYetCards(d.id).map { it.card.front })
        // Lots of correct practice on b: still a Not Yet.
        m.addSession(d.id, at(0, 10), 20, 0, 60_000, practice = true, answers = List(20) { Answer("b", true) })
        assertEquals(listOf("b"), m.notYetCards(d.id).map { it.card.front })
        // Practice is not the "last" timing and doesn't count toward days at aim.
        assertEquals(at(0), m.lastSession(d.id)!!.startedAt)
    }

    @Test fun hardestCardsRankByRecentRateThenTotal() {
        val m = mgr()
        val d = m.createDeck("D", listOf(Card("a", ""), Card("b", ""), Card("c", ""), Card("ok", "")))
        m.addSession(d.id, at(0), 0, 0, 60_000, answers = answers("a" to false, "b" to false, "c" to true, "ok" to true))
        m.addSession(d.id, at(1), 0, 0, 60_000, answers = answers("a" to false, "b" to true, "c" to false, "ok" to true))
        assertEquals(listOf("a", "b", "c"), m.hardestCards(d.id, 20).map { it.front })
        assertEquals(listOf("a"), m.hardestCards(d.id, 1).map { it.front })
    }

    /* ---------- habit + aim ---------- */

    @Test fun streakCountsBackFromTodayOrYesterday() {
        val m = mgr()
        val d = m.createDeck("D", listOf(Card("a", "")))
        listOf(0, 1, 2, 4, 5).forEach { m.addSession(d.id, at(it), 5, 0, 60_000) }
        val day = { n: Int -> LocalDate.of(2026, 11, 1).plusDays(n.toLong()) }
        assertEquals(2, m.streak(d.id, utc, today = day(5)))   // days 4,5
        assertEquals(2, m.streak(d.id, utc, today = day(6)))   // today not done yet: still 4,5
        assertEquals(0, m.streak(d.id, utc, today = day(7)))   // missed day 6
        assertEquals(3, m.streak(d.id, utc, today = day(2)))
    }

    @Test fun daysAtAimUsesBestOfDayAndIgnoresPractice() {
        val m = mgr()
        val d = m.createDeck("D", listOf(Card("a", "")), aim = 40)
        m.addSession(d.id, at(0), 30, 0, 60_000)
        m.addSession(d.id, at(1), 41, 0, 60_000)
        m.addSession(d.id, at(2), 35, 0, 60_000)
        m.addSession(d.id, at(2, 10), 45, 0, 60_000)       // best of day 2 is at aim
        m.addSession(d.id, at(3), 10, 0, 60_000, practice = true) // ignored
        assertEquals(2, m.daysAtAim(d.id, utc))
        m.addSession(d.id, at(4), 50, 0, 60_000)
        assertEquals(3, m.daysAtAim(d.id, utc))
    }

    /* ---------- aim from deck name ---------- */

    @Test fun aimParsedFromName() {
        assertEquals(45, DeckManager.aimFromName("VGC 01: Defensive Type Chart (aim 45)"))
        assertEquals(45, DeckManager.aimFromName("x (Aim: 45)"))
        assertEquals(60, DeckManager.aimFromName("x (AIM 60/min)"))
        assertEquals(60, DeckManager.aimFromName("x ( aim 60 per minute )"))
        assertEquals(30, DeckManager.aimFromName("(aim 20) old (aim 30)"))
        assertEquals(null, DeckManager.aimFromName("Times tables 6–9"))
        assertEquals(null, DeckManager.aimFromName("aim 45 without brackets"))
        assertEquals(null, DeckManager.aimFromName("x (aim 0)"))
    }

    @Test fun nameAimAppliesOnCreateUpdateImportAndStartup() {
        val dir = tmp.newFolder()
        val m = DeckManager(FakeStore.create(dir))
        val d = m.createDeck("VGC 01: Defensive Type Chart (aim 45)", listOf(Card("a", "")), aim = 10)
        assertEquals(45, m.deck(d.id)!!.aim)                 // name wins over the field
        m.updateDeck(d.id, "VGC 01: Defensive Type Chart (aim 50)", listOf(Card("a", "")), aim = 45)
        assertEquals(50, m.deck(d.id)!!.aim)
        m.updateDeck(d.id, "VGC 01", listOf(Card("a", "")), aim = 33)
        assertEquals(33, m.deck(d.id)!!.aim)                 // no aim in name: field is used

        m.importJson("""{"name":"Imported (aim 70)","cards":[{"front":"q","back":"a"}]}""")
        assertEquals(70, m.decks().first { it.name.startsWith("Imported") }.aim)

        // Decks saved before this feature get their aim from the name at start-up.
        val legacyDir = tmp.newFolder()
        java.io.File(legacyDir, "data.json").writeText(
            """{"version":1,"nextId":5,"decks":[{"id":1,"name":"Old deck (aim 40)","createdAt":1,"cards":[{"front":"q","back":"a"}]}],"sessions":[]}""")
        assertEquals(40, DeckManager(FakeStore.create(legacyDir)).deck(1)!!.aim)
    }

    /* ---------- import replace ---------- */

    @Test fun replaceKeepsDeckAndHistory() {
        val m = mgr()
        val d = m.createDeck("Verbs", listOf(Card("ser", "to be")), aim = 50)
        m.addSession(d.id, at(0), 10, 1, 60_000)
        val file = """{"name":"verbs","cards":[{"front":"ser","back":"to be"},{"front":"ir","back":"to go"}]}"""
        val parsed = m.parseImport(file)
        assertEquals(listOf("verbs"), m.conflicts(parsed))
        val r = m.importParsed(parsed, replaceExisting = true)
        assertEquals(1, r.replaced)
        assertEquals(0, r.decks)
        val updated = m.decks().single()
        assertEquals(d.id, updated.id)
        assertEquals(2, updated.cards.size)
        assertEquals(50, updated.aim)                       // file had no aim: kept
        assertEquals(1, m.sessionsFor(d.id).size)           // history kept
        // Add-as-new still duplicates.
        m.importParsed(m.parseImport(file), replaceExisting = false)
        assertEquals(2, m.decks().size)
    }

    @Test fun answersAndAimSurviveSaveLoadAndBackup() {
        val dir = tmp.newFolder()
        val m = DeckManager(FakeStore.create(dir))
        val d = m.createDeck("D", listOf(Card("a", "1")), aim = 60)
        m.addSession(d.id, at(0), 1, 0, 60_000, practice = true, answers = answers("a" to true))
        val m2 = DeckManager(FakeStore.create(dir))
        val s = m2.sessionsFor(d.id).single()
        assertTrue(s.practice)
        assertEquals(answers("a" to true), s.answers)
        assertEquals(60, m2.deck(d.id)!!.aim)
        val m3 = mgr()
        m3.importJson(m2.exportBackup())
        val d3 = m3.decks().single()
        assertEquals(60, d3.aim)
        assertTrue(m3.sessionsFor(d3.id).single().practice)
    }
}
