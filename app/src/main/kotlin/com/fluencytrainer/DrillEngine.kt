package com.fluencytrainer

import kotlin.random.Random

/**
 * SAFMEDS timing logic, independent of the UI (times are passed in, so it is unit-testable).
 *
 * Say All Fast, Minute Every Day, Shuffled:
 *  - the deck is shuffled at the start of every timing; with [lastSeen], cards never seen come
 *    first, then the ones seen longest ago (shuffled within each group), so a deck bigger than
 *    one minute's worth rotates through every card instead of leaving some to chance;
 *  - the clock runs for [durationMs] and never stops for a Not Yet — errors are just tallied;
 *  - regular timing ([loop] = false): if the learner gets through every card before time is up,
 *    the timing ends there and frequency is computed over the actual elapsed time;
 *  - Not Yet practice ([loop] = true): the (usually small) set is reshuffled and keeps coming
 *    for the full minute, so each card gets several repetitions.
 */
class DrillEngine(
    cards: List<Card>,
    val durationMs: Long = DEFAULT_DURATION_MS,
    private val random: Random = Random.Default,
    val loop: Boolean = false,
    /** Card front → when it was last answered (epoch ms). Missing = never seen. */
    lastSeen: Map<String, Long> = emptyMap(),
) {
    private val source: List<Card> = cards
    // Stable sort after the shuffle keeps cards with the same last-seen time in random order.
    private val order = ArrayList<Card>(cards.shuffled(random).sortedBy { lastSeen[it.front] ?: Long.MIN_VALUE })

    var corrects = 0
        private set
    var notYets = 0
        private set
    var startedAtElapsed = -1L
        private set
    private var endedAtElapsed = -1L
    private var shownAtElapsed = -1L   // when the current card appeared

    /** Every scored card in answer order. */
    val answers = ArrayList<Answer>()

    val deckSize: Int get() = source.size
    val position: Int get() = corrects + notYets
    val current: Card? get() = if (isEnded) null else order.getOrNull(position)
    val isStarted: Boolean get() = startedAtElapsed >= 0
    val isEnded: Boolean get() = endedAtElapsed >= 0
    /** True when a regular timing ended because every card was answered before time ran out. */
    val finishedDeckEarly: Boolean get() = !loop && isEnded && position >= order.size && elapsedMs < durationMs

    val elapsedMs: Long
        get() = if (isEnded) endedAtElapsed - startedAtElapsed else 0L

    fun start(nowElapsed: Long) {
        check(!isStarted) { "already started" }
        require(order.isNotEmpty()) { "deck is empty" }
        startedAtElapsed = nowElapsed
        shownAtElapsed = nowElapsed
    }

    fun remainingMs(nowElapsed: Long): Long =
        if (!isStarted) durationMs
        else if (isEnded) 0L
        else (durationMs - (nowElapsed - startedAtElapsed)).coerceAtLeast(0L)

    /** Call from the UI clock; ends the timing once the minute is up. Returns true if ended. */
    fun tick(nowElapsed: Long): Boolean {
        if (isStarted && !isEnded && nowElapsed - startedAtElapsed >= durationMs) {
            endedAtElapsed = startedAtElapsed + durationMs
        }
        return isEnded
    }

    /** Scores the current card. Taps after the minute is up are ignored. Returns true if ended. */
    fun mark(correct: Boolean, nowElapsed: Long): Boolean {
        if (!isStarted || tick(nowElapsed)) return isEnded
        val card = order[position]
        answers += Answer(card.front, correct, (nowElapsed - shownAtElapsed).coerceAtLeast(1L))
        shownAtElapsed = nowElapsed
        if (correct) corrects++ else notYets++
        if (position >= order.size) {
            if (loop) appendPass(last = card)
            else endedAtElapsed = nowElapsed.coerceAtLeast(startedAtElapsed + 1)
        }
        return isEnded
    }

    /** Adds another shuffled pass, avoiding the same card twice in a row across the boundary. */
    private fun appendPass(last: Card) {
        val next = source.shuffled(random).toMutableList()
        if (next.size > 1 && next.first() == last) {
            val swap = 1 + random.nextInt(next.size - 1)
            next[0] = next[swap].also { next[swap] = next[0] }
        }
        order += next
    }

    private val minutes: Double get() = elapsedMs.coerceAtLeast(1L) / 60_000.0
    val correctPerMin: Double get() = corrects / minutes
    val notYetPerMin: Double get() = notYets / minutes

    companion object {
        const val DEFAULT_DURATION_MS = 60_000L
    }
}
