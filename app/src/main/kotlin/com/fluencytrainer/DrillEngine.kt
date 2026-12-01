package com.fluencytrainer

import kotlin.random.Random

/**
 * SAFMEDS timing logic, independent of the UI (times are passed in, so it is unit-testable).
 *
 * Say All Fast, Minute Every Day, Shuffled:
 *  - the deck is shuffled at the start of every timing;
 *  - the clock runs for [durationMs] and never stops for a Not Yet — errors are just tallied;
 *  - if the learner gets through every card before time is up, the timing ends there and
 *    frequency is computed over the actual elapsed time (count ÷ minutes), as on a real deck.
 */
class DrillEngine(
    cards: List<Card>,
    val durationMs: Long = DEFAULT_DURATION_MS,
    random: Random = Random.Default,
) {
    private val order: List<Card> = cards.shuffled(random)

    var corrects = 0
        private set
    var notYets = 0
        private set
    var startedAtElapsed = -1L
        private set
    private var endedAtElapsed = -1L

    val deckSize: Int get() = order.size
    val position: Int get() = corrects + notYets
    val current: Card? get() = if (isEnded) null else order.getOrNull(position)
    val isStarted: Boolean get() = startedAtElapsed >= 0
    val isEnded: Boolean get() = endedAtElapsed >= 0
    /** True when the timing ended because every card was answered before time ran out. */
    val finishedDeckEarly: Boolean get() = isEnded && position >= order.size && elapsedMs < durationMs

    val elapsedMs: Long
        get() = if (isEnded) endedAtElapsed - startedAtElapsed else 0L

    fun start(nowElapsed: Long) {
        check(!isStarted) { "already started" }
        require(order.isNotEmpty()) { "deck is empty" }
        startedAtElapsed = nowElapsed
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
        if (correct) corrects++ else notYets++
        if (position >= order.size) endedAtElapsed = nowElapsed.coerceAtLeast(startedAtElapsed + 1)
        return isEnded
    }

    private val minutes: Double get() = elapsedMs.coerceAtLeast(1L) / 60_000.0
    val correctPerMin: Double get() = corrects / minutes
    val notYetPerMin: Double get() = notYets / minutes

    companion object {
        const val DEFAULT_DURATION_MS = 60_000L
    }
}
