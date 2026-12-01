package com.fluencytrainer

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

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

    fun decks(): List<Deck> = store.decks.sortedBy { it.name.lowercase() }

    fun deck(id: Long): Deck? = store.decks.firstOrNull { it.id == id }

    fun createDeck(name: String, cards: List<Card>): Deck {
        val deck = Deck(store.newId(), name.trim().ifEmpty { "Untitled deck" }, cleanCards(cards), System.currentTimeMillis())
        store.decks += deck
        store.save()
        return deck
    }

    fun updateDeck(id: Long, name: String, cards: List<Card>) {
        val i = store.decks.indexOfFirst { it.id == id }
        if (i < 0) return
        store.decks[i] = store.decks[i].copy(name = name.trim().ifEmpty { "Untitled deck" }, cards = cleanCards(cards))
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

    fun lastSession(deckId: Long): Session? =
        store.sessions.filter { it.deckId == deckId }.maxByOrNull { it.startedAt }

    fun addSession(deckId: Long, startedAt: Long, corrects: Int, notYets: Int, durationMs: Long): Session {
        val s = Session(store.newId(), deckId, startedAt, corrects, notYets, durationMs)
        store.sessions += s
        store.save()
        return s
    }

    fun deleteSession(id: Long) {
        store.sessions.removeAll { it.id == id }
        store.save()
    }

    /* ---------------- import / export ---------------- */

    fun exportDeck(deck: Deck): String = JSONObject()
        .put("format", FORMAT_DECK)
        .put("version", 1)
        .put("name", deck.name)
        .put("cards", JSONArray().apply { deck.cards.forEach { put(it.toJson()) } })
        .toString(2)

    fun exportBackup(): String {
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
            .put("exportedAt", System.currentTimeMillis())
            .put("decks", decks)
            .toString(2)
    }

    data class ImportResult(val decks: Int, val cards: Int, val sessions: Int)

    /**
     * Parses [text] and adds every deck found as a NEW deck (fresh ids, never overwriting
     * existing data). Throws IllegalArgumentException with a user-readable message on bad input.
     */
    fun importJson(text: String): ImportResult {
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

        var cards = 0
        var sessions = 0
        for (o in usable) {
            val deck = deckFromJson(o, id = store.newId()).copy(createdAt = System.currentTimeMillis())
            store.decks += deck
            cards += deck.cards.size
            o.optJSONArray("sessions")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val so = arr.optJSONObject(i) ?: continue
                    if (so.optLong("startedAt") <= 0L) continue
                    store.sessions += sessionFromJson(so, id = store.newId(), deckId = deck.id)
                    sessions++
                }
            }
        }
        store.save()
        return ImportResult(usable.size, cards, sessions)
    }

    private fun cleanCards(cards: List<Card>) =
        cards.map { Card(it.front.trim(), it.back.trim()) }.filter { it.front.isNotEmpty() }

    companion object {
        const val FORMAT_DECK = "fluency-trainer-deck"
        const val FORMAT_BACKUP = "fluency-trainer-backup"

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
