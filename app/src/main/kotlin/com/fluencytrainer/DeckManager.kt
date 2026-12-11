package com.fluencytrainer

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.time.LocalDate
import java.time.ZoneId

/**
 * All deck and session operations, plus the JSON share/backup format.
 *
 * Share format (one deck):
 * ```
 * { "format": "fluency-trainer-deck", "version": 1,
 *   "name": "Times tables 6-9",
 *   "cards": [ { "front": "6 × 7", "back": "42" }, ... ] }
 * ```
 * Backup format (everything, including timings):
 * ```
 * { "format": "fluency-trainer-backup", "version": 1,
 *   "decks": [ { "name": ..., "cards": [...], "sessions": [ {startedAt, corrects, notYets, durationMs} ] } ] }
 * ```
 * Import accepts either format, a bare array of decks, or a deck without the "format" key,
 * so hand-written files work too.
 */
class DeckManager(private val store: Store) {

    init {
        // A deck named like "VGC 01: Defensive Type Chart (aim 45)" takes its aim from the name.
        // Applied once at start-up so decks created before this feature pick it up too.
        var changed = false
        for (i in store.decks.indices) {
            val d = store.decks[i]
            val a = aimFromName(d.name)
            if (a != null && a != d.aim) { store.decks[i] = d.copy(aim = a); changed = true }
        }
        if (changed) store.save()
    }

    fun decks(): List<Deck> = store.decks.sortedBy { it.name.lowercase() }

    fun hasData(): Boolean = store.decks.isNotEmpty()

    fun deck(id: Long): Deck? = store.decks.firstOrNull { it.id == id }

    fun createDeck(name: String, cards: List<Card>, aim: Int? = null): Deck {
        val deck = Deck(store.newId(), name.trim().ifEmpty { "Untitled deck" }, cleanCards(cards),
            System.currentTimeMillis(), (aimFromName(name) ?: aim)?.takeIf { it > 0 })
        store.decks += deck
        store.save()
        return deck
    }

    fun updateDeck(id: Long, name: String, cards: List<Card>, aim: Int? = deck(id)?.aim) {
        val i = store.decks.indexOfFirst { it.id == id }
        if (i < 0) return
        store.decks[i] = store.decks[i].copy(
            name = name.trim().ifEmpty { "Untitled deck" }, cards = cleanCards(cards),
            aim = (aimFromName(name) ?: aim)?.takeIf { it > 0 })
        store.save()
    }

    /** Deletes the deck and all of its timings. */
    fun deleteDeck(id: Long) {
        store.decks.removeAll { it.id == id }
        store.sessions.removeAll { it.deckId == id }
        store.save()
    }

    /** Deletes several decks and all of their timings in one save. */
    fun deleteDecks(ids: Set<Long>) {
        if (ids.isEmpty()) return
        store.decks.removeAll { it.id in ids }
        store.sessions.removeAll { it.deckId in ids }
        store.save()
    }

    fun sessionCount(deckIds: Set<Long>): Int = store.sessions.count { it.deckId in deckIds }

    /**
     * For every group of decks sharing a name (case-insensitive), the ids of all but the newest
     * one, i.e. what is left behind after re-importing updated versions of decks.
     */
    fun olderDuplicates(): Set<Long> = store.decks
        .groupBy { it.name.trim().lowercase() }
        .values
        .filter { it.size > 1 }
        .flatMap { group -> group.sortedByDescending { it.createdAt }.drop(1) }
        .map { it.id }
        .toSet()

    fun sessionsFor(deckId: Long): List<Session> =
        store.sessions.filter { it.deckId == deckId }.sortedBy { it.startedAt }

    /** Latest regular (non-practice) timing. */
    fun lastSession(deckId: Long): Session? =
        store.sessions.filter { it.deckId == deckId && !it.practice }.maxByOrNull { it.startedAt }

    fun regularSessions(deckId: Long): List<Session> = sessionsFor(deckId).filter { !it.practice }
    fun practiceSessions(deckId: Long): List<Session> = sessionsFor(deckId).filter { it.practice }

    /* ---------------- per-card Not Yet status ---------------- */

    /**
     * A card's recent answers (oldest first) from REGULAR timings only, plus how long its recent
     * CORRECT answers took ([recentMs], milliseconds, oldest first).
     */
    data class CardStatus(
        val card: Card,
        val recent: List<Boolean>,
        val allNotYets: Int,
        val recentMs: List<Long> = emptyList(),
    ) {
        val notYetsRecent: Int get() = recent.count { !it }
        val notYetRate: Double get() = if (recent.isEmpty()) 0.0 else notYetsRecent.toDouble() / recent.size
        /** "Not Yet" card: more than 25% of its last [WINDOW] answers were Not Yet. */
        val isNotYet: Boolean get() = recent.isNotEmpty() && notYetRate > NOT_YET_THRESHOLD
        /** Typical (median) time for a correct answer, or null with too few timed answers. */
        val typicalMs: Long? get() = if (recentMs.size < MIN_TIMED) null else median(recentMs)
    }

    /**
     * Status of every card in the deck. Practice timings are ignored, so practising Not Yets never
     * changes which cards are Not Yets; only regular timings do. The first card of each timing is
     * left out of the speed figures because its time includes getting started.
     */
    fun cardStatuses(deckId: Long): List<CardStatus> {
        val d = deck(deckId) ?: return emptyList()
        val history = HashMap<String, ArrayList<Boolean>>()
        val times = HashMap<String, ArrayList<Long>>()
        for (s in regularSessions(deckId)) s.answers.forEachIndexed { i, a ->
            history.getOrPut(a.front) { ArrayList() } += a.correct
            if (a.correct && a.timed && i > 0) times.getOrPut(a.front) { ArrayList() } += a.ms
        }
        return d.cards.map { c ->
            val h = history[c.front].orEmpty()
            CardStatus(c, h.takeLast(WINDOW), h.count { !it }, times[c.front].orEmpty().takeLast(WINDOW))
        }
    }

    /** Distinct cards currently classed as Not Yet (duplicate fronts counted once). */
    fun notYetCards(deckId: Long): List<CardStatus> =
        cardStatuses(deckId).filter { it.isNotYet }.distinctBy { it.card.front }

    /** Typical time per correct card across the deck (median of the cards' typical times). */
    fun typicalMs(deckId: Long): Long? = typicalMs(cardStatuses(deckId))

    private fun typicalMs(statuses: List<CardStatus>): Long? {
        val per = statuses.distinctBy { it.card.front }.mapNotNull { it.typicalMs }
        return if (per.size < MIN_TIMED_CARDS) null else median(per)
    }

    /** Time above which a card counts as slow: twice the deck's typical time, and at least 1.5 s. */
    fun slowThresholdMs(deckId: Long): Long? = typicalMs(deckId)?.let { maxOf(it * SLOW_FACTOR, SLOW_MIN_MS) }

    /**
     * Slow cards, slowest first: answered correctly, but their typical time is at least twice the
     * deck's typical time (and over 1.5 s). A card you know but have to think about isn't fluent.
     */
    fun slowCards(deckId: Long): List<CardStatus> {
        val statuses = cardStatuses(deckId)
        val limit = typicalMs(statuses)?.let { maxOf(it * SLOW_FACTOR, SLOW_MIN_MS) } ?: return emptyList()
        return statuses.distinctBy { it.card.front }
            .filter { (it.typicalMs ?: 0L) >= limit }
            .sortedByDescending { it.typicalMs }
    }

    /**
     * Up to [n] hardest cards: Not Yet cards first (highest recent Not Yet rate, then most Not
     * Yets overall), then slow cards, slowest first.
     */
    fun hardestCards(deckId: Long, n: Int = 20): List<Card> {
        val statuses = cardStatuses(deckId).distinctBy { it.card.front }
        val slow = slowCards(deckId).map { it.card.front }.toSet()
        return statuses
            .filter { it.allNotYets > 0 || it.card.front in slow }
            .sortedWith(
                compareByDescending<CardStatus> { it.notYetRate }
                    .thenByDescending { it.allNotYets }
                    .thenByDescending { it.typicalMs ?: 0L }
            )
            .take(n)
            .map { it.card }
    }

    /** Card front → start time of the latest regular timing in which it was answered. */
    fun lastSeen(deckId: Long): Map<String, Long> {
        val out = HashMap<String, Long>()
        for (s in regularSessions(deckId)) for (a in s.answers) out[a.front] = s.startedAt
        return out
    }

    /** Cards not answered in any regular timing yet (only meaningful once timings record cards). */
    fun unseenCount(deckId: Long): Int {
        val seen = lastSeen(deckId)
        return deck(deckId)?.cards?.map { it.front }?.distinct()?.count { it !in seen } ?: 0
    }

    /** True if any regular timing recorded per-card answers (needed for card statuses). */
    fun hasCardData(deckId: Long): Boolean = regularSessions(deckId).any { it.answers.isNotEmpty() }

    /* ---------------- daily habit and fluency ---------------- */

    private fun timingDays(deckId: Long, zone: ZoneId) =
        regularSessions(deckId).map { Celeration.dayOf(it.startedAt, zone) }.toSet()

    fun timedToday(deckId: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean =
        LocalDate.now(zone) in timingDays(deckId, zone)

    /**
     * Consecutive calendar days with at least one regular timing, ending today, or yesterday when
     * today's timing hasn't been done yet (the streak isn't lost until the day is over).
     */
    fun streak(deckId: Long, zone: ZoneId = ZoneId.systemDefault(), today: LocalDate = LocalDate.now(zone)): Int {
        val days = timingDays(deckId, zone)
        var d = if (today in days) today else today.minusDays(1)
        var n = 0
        while (d in days) { n++; d = d.minusDays(1) }
        return n
    }

    /**
     * How many of the most recent charted days (best timing of each day) were at or above the aim,
     * counting back from the latest day. The deck is fluent when this reaches [FLUENT_DAYS].
     */
    fun daysAtAim(deckId: Long, zone: ZoneId = ZoneId.systemDefault()): Int {
        val aim = deck(deckId)?.aim ?: return 0
        return Celeration.daily(regularSessions(deckId), zone).asReversed().takeWhile { it.correct >= aim }.size
    }

    fun addSession(
        deckId: Long, startedAt: Long, corrects: Int, notYets: Int, durationMs: Long,
        practice: Boolean = false, answers: List<Answer> = emptyList(),
    ): Session {
        val s = Session(store.newId(), deckId, startedAt, corrects, notYets, durationMs, practice, answers)
        store.sessions += s
        store.save()
        return s
    }

    fun deleteSession(id: Long) {
        store.sessions.removeAll { it.id == id }
        store.save()
    }

    /* ---------------- Learn mode ---------------- */

    fun learnMode(deckId: Long): LearnMode = deck(deckId)?.let { Learn.mode(it.cards, it.learnMode) } ?: LearnMode.CHOICE

    data class LearnSummary(val total: Int, val learned: Int, val recalled: Int, val started: Int) {
        val ready: Boolean get() = total > 0 && learned >= kotlin.math.ceil(total * Learn.READY_SHARE)
        val unlearned: Int get() = total - learned
    }

    /** Learn progress over the deck's current cards (one per front). */
    fun learnSummary(deckId: Long): LearnSummary {
        val d = deck(deckId) ?: return LearnSummary(0, 0, 0, 0)
        val levels = Learn.learnable(d.cards).map { d.learn[it.front]?.level ?: LearnState.NEW }
        return LearnSummary(
            total = levels.size,
            learned = levels.count { it == LearnState.LEARNED },
            recalled = levels.count { it == LearnState.RECALLED },
            started = levels.count { it == LearnState.ONCE },
        )
    }

    /** Saves Learn progress, dropping fronts the deck no longer has. */
    fun saveLearn(deckId: Long, states: Map<String, LearnState>) {
        val i = store.decks.indexOfFirst { it.id == deckId }
        if (i < 0) return
        val d = store.decks[i]
        val fronts = d.cards.map { it.front }.toSet()
        store.decks[i] = d.copy(learn = states.filterKeys { it in fronts })
        store.save()
    }

    /** Forgets all Learn progress for the deck. */
    fun resetLearn(deckId: Long) = saveLearn(deckId, emptyMap())

    /* ---------------- phase change lines ---------------- */

    fun addPhase(deckId: Long, date: LocalDate, note: String) {
        val i = store.decks.indexOfFirst { it.id == deckId }
        if (i < 0) return
        val d = store.decks[i]
        store.decks[i] = d.copy(phases = (d.phases + Phase(date, note.trim())).sortedBy { it.date })
        store.save()
    }

    fun deletePhase(deckId: Long, phase: Phase) {
        val i = store.decks.indexOfFirst { it.id == deckId }
        if (i < 0) return
        val d = store.decks[i]
        val k = d.phases.indexOf(phase)
        if (k < 0) return
        store.decks[i] = d.copy(phases = d.phases.filterIndexed { j, _ -> j != k })
        store.save()
    }

    /* ---------------- import / export ---------------- */

    fun exportDeck(deck: Deck): String = JSONObject()
        .put("format", FORMAT_DECK)
        .put("version", 1)
        .put("name", deck.name)
        .apply { deck.aim?.let { put("aim", it) } }
        .apply { deck.learnMode?.let { put("learnMode", it) } }
        .put("cards", JSONArray().apply { deck.cards.forEach { put(it.toJson()) } })
        .toString(2)

    /** Every deck and timing. [withTime] = false leaves out the export time (for change detection). */
    fun exportBackup(withTime: Boolean = true): String {
        val decks = JSONArray()
        for (d in decks()) {
            val o = d.toJson(includeId = false)
            o.put("sessions", JSONArray().apply {
                sessionsFor(d.id).forEach { s ->
                    put(s.toJson().apply { remove("id"); remove("deckId") })
                }
            })
            decks.put(o)
        }
        return JSONObject()
            .put("format", FORMAT_BACKUP)
            .put("version", 1)
            .apply { if (withTime) put("exportedAt", System.currentTimeMillis()) }
            .put("decks", decks)
            .toString(2)
    }

    data class ImportResult(val decks: Int, val cards: Int, val sessions: Int, val replaced: Int = 0)

    /** Parses an import file into deck objects. Throws IllegalArgumentException with a readable message. */
    fun parseImport(text: String): List<JSONObject> {
        val parsed = try {
            JSONTokener(text.trim().removePrefix("﻿")).nextValue()
        } catch (e: Exception) {
            throw IllegalArgumentException("This file is not valid JSON.")
        }
        val deckObjects: List<JSONObject> = when (parsed) {
            is JSONArray -> (0 until parsed.length()).mapNotNull { parsed.optJSONObject(it) }
            is JSONObject -> parsed.optJSONArray("decks")
                ?.let { arr -> (0 until arr.length()).mapNotNull { arr.optJSONObject(it) } }
                ?: listOf(parsed)
            else -> emptyList()
        }
        val usable = deckObjects.filter { it.has("cards") }
        if (usable.isEmpty()) throw IllegalArgumentException("No decks found. A deck needs a \"cards\" list of {\"front\", \"back\"} items.")
        return usable
    }

    private fun nameKey(name: String) = name.trim().lowercase()

    /** Names of decks in [parsed] that match an existing deck's name (case-insensitive). */
    fun conflicts(parsed: List<JSONObject>): List<String> {
        val existing = store.decks.map { nameKey(it.name) }.toSet()
        return parsed.map { it.optString("name").trim() }.filter { nameKey(it) in existing }.distinct()
    }

    /** Parses [text] and adds every deck as a new deck. */
    fun importJson(text: String): ImportResult = importParsed(parseImport(text), replaceExisting = false)

    /**
     * Imports [parsed] decks. With [replaceExisting], a deck whose name matches an existing deck
     * replaces that deck's CARDS (and its aim, if the file has one) but keeps the deck itself, so
     * its chart history and card statuses survive. Timings in the file are merged in, skipping any
     * already present. Otherwise every deck is added as a new deck.
     */
    fun importParsed(parsed: List<JSONObject>, replaceExisting: Boolean): ImportResult {
        var decks = 0
        var replaced = 0
        var cards = 0
        var sessions = 0
        for (o in parsed) {
            val incoming = deckFromJson(o, id = 0).let { d -> d.copy(aim = aimFromName(d.name) ?: d.aim) }
            // When several existing decks share the name, the newest one is updated.
            val target = if (replaceExisting) {
                store.decks.filter { nameKey(it.name) == nameKey(incoming.name) }.maxByOrNull { it.createdAt }
            } else null
            val deck: Deck
            if (target != null) {
                deck = target.copy(phases = (target.phases + incoming.phases).distinct().sortedBy { it.date }, cards = incoming.cards, aim = aimFromName(target.name) ?: incoming.aim ?: target.aim,
                    learn = target.learn + incoming.learn, learnMode = incoming.learnMode)
                store.decks[store.decks.indexOfFirst { it.id == target.id }] = deck
                replaced++
            } else {
                deck = incoming.copy(id = store.newId(), createdAt = System.currentTimeMillis())
                store.decks += deck
                decks++
            }
            cards += deck.cards.size
            val have = store.sessions.filter { it.deckId == deck.id }.map { it.startedAt }.toHashSet()
            o.optJSONArray("sessions")?.let { arr ->
                for (k in 0 until arr.length()) {
                    val so = arr.optJSONObject(k) ?: continue
                    val at = so.optLong("startedAt")
                    if (at <= 0L || !have.add(at)) continue
                    store.sessions += sessionFromJson(so, id = store.newId(), deckId = deck.id)
                    sessions++
                }
            }
        }
        store.save()
        return ImportResult(decks, cards, sessions, replaced)
    }

    private fun cleanCards(cards: List<Card>) =
        cards.map { Card(it.front.trim(), it.back.trim()) }.filter { it.front.isNotEmpty() }

    companion object {
        const val FORMAT_DECK = "fluency-trainer-deck"
        const val FORMAT_BACKUP = "fluency-trainer-backup"

        /** Card status uses each card's last WINDOW answers in regular timings. */
        const val WINDOW = 5
        const val NOT_YET_THRESHOLD = 0.25

        /** Slow cards: at least SLOW_FACTOR × the deck's typical time and at least SLOW_MIN_MS. */
        const val SLOW_FACTOR = 2L
        const val SLOW_MIN_MS = 1500L
        /** Timed correct answers a card needs before it gets a typical time. */
        const val MIN_TIMED = 2
        /** Cards with a typical time needed before the deck gets one (and slow cards are named). */
        const val MIN_TIMED_CARDS = 5

        fun median(v: List<Long>): Long {
            val s = v.sorted()
            return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2
        }

        /** "1.3 s" */
        fun seconds(ms: Long): String = Celeration.trimNumber(ms / 1000.0, 1) + " s"
        private val AIM_IN_NAME = Regex(
            """\(\s*aim\s*[:=]?\s*(\d{1,4})\s*(?:/\s*min|per\s*min(?:ute)?)?\s*\)""",
            RegexOption.IGNORE_CASE,
        )

        /**
         * The aim written in a deck name, e.g. "(aim 45)", "(Aim: 45)", "(aim 45/min)".
         * The last one wins if there are several. Returns null when the name has none.
         */
        fun aimFromName(name: String): Int? =
            AIM_IN_NAME.findAll(name).lastOrNull()?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it > 0 }

        /** Consecutive charted days at or above the aim that count as fluent. */
        const val FLUENT_DAYS = 3

        /**
         * Bulk-entry parser: one card per line, front and back separated by a tab, " | ",
         * " = " or " - ". Lines without a separator become front-only cards.
         */
        fun parseBulk(text: String): List<Card> = text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { line ->
                val sep = listOf("\t", "|", " = ", " - ", ";").firstOrNull { line.contains(it) }
                if (sep == null) Card(line, "")
                else Card(line.substringBefore(sep).trim(), line.substringAfter(sep).trim())
            }
            .filter { it.front.isNotEmpty() }
            .toList()
    }
}
