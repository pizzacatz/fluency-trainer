package com.fluencytrainer

import org.json.JSONArray
import org.json.JSONObject

/** One SAFMEDS card. The learner sees [front] and says/does the answer on [back]. */
data class Card(val front: String, val back: String)

data class Deck(
    val id: Long,
    val name: String,
    val cards: List<Card>,
    val createdAt: Long,
)

/**
 * One timing. Counts are raw tallies; frequencies are derived from the actual counting time,
 * which is 60 s normally and shorter only when the learner exhausts the deck early.
 */
data class Session(
    val id: Long,
    val deckId: Long,
    val startedAt: Long,      // epoch millis
    val corrects: Int,
    val notYets: Int,
    val durationMs: Long,
) {
    val minutes: Double get() = durationMs.coerceAtLeast(1L) / 60_000.0
    val correctPerMin: Double get() = corrects / minutes
    val notYetPerMin: Double get() = notYets / minutes

    /** Record floor = 1 / counting time: the lowest non-zero frequency this timing could record. */
    val recordFloor: Double get() = 1.0 / minutes
}

/* ---------- JSON mapping (platform org.json; no serialization library) ---------- */

internal fun Card.toJson() = JSONObject().put("front", front).put("back", back)

internal fun Deck.toJson(includeId: Boolean = true) = JSONObject().apply {
    if (includeId) put("id", id)
    put("name", name)
    put("createdAt", createdAt)
    put("cards", JSONArray().apply { cards.forEach { put(it.toJson()) } })
}

internal fun Session.toJson() = JSONObject()
    .put("id", id)
    .put("deckId", deckId)
    .put("startedAt", startedAt)
    .put("corrects", corrects)
    .put("notYets", notYets)
    .put("durationMs", durationMs)

internal fun cardsFromJson(arr: JSONArray?): List<Card> {
    if (arr == null) return emptyList()
    val out = ArrayList<Card>(arr.length())
    for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        val front = o.optString("front").trim()
        if (front.isEmpty()) continue
        out += Card(front, o.optString("back").trim())
    }
    return out
}

internal fun deckFromJson(o: JSONObject, id: Long = o.optLong("id")) = Deck(
    id = id,
    name = o.optString("name").trim().ifEmpty { "Untitled deck" },
    cards = cardsFromJson(o.optJSONArray("cards")),
    createdAt = o.optLong("createdAt", System.currentTimeMillis()),
)

internal fun sessionFromJson(o: JSONObject, id: Long = o.optLong("id"), deckId: Long = o.optLong("deckId")) =
    Session(
        id = id,
        deckId = deckId,
        startedAt = o.optLong("startedAt"),
        corrects = o.optInt("corrects").coerceAtLeast(0),
        notYets = o.optInt("notYets").coerceAtLeast(0),
        durationMs = o.optLong("durationMs", 60_000L).coerceIn(1_000L, 3_600_000L),
    )
