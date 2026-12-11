package com.fluencytrainer

import kotlin.random.Random

/**
 * Learn mode: untimed memory building before fluency timings.
 *
 * Timings build speed on cards you already know; a card you don't know yet just gets a Not Yet and a
 * glance at its back, which builds little memory. Learn mode drills a small batch of unlearned cards
 * with a retrieval attempt and immediate correction until each one is recalled, then checks it again
 * in a later session before calling it learned. It never touches the chart.
 *
 * A card's answer key is the first line of its back ("Weak\n2×" → "Weak"), so the rest of the back can
 * hold extra notes that are shown as feedback. Answer positions are shuffled for every card, so a
 * position can't stand in for the answer. How a deck is answered ([LearnMode]):
 *  - BUTTONS: at most [MAX_BUTTONS] different answers: all of them as buttons.
 *  - NUMERIC: every answer starts with a whole number ("151 (0:171 …)", "+1", "−7"): type it on a keypad.
 *  - CHOICE: anything else: pick from [OPTIONS] answers (similar wrong ones first), then recall it
 *    without options and grade yourself.
 *
 * Card levels (per front): 0 new or missed → 1 right once → 2 recalled this session, to be checked in
 * a later session → 3 learned. Any miss sends a card back to 0.
 */
enum class LearnMode { BUTTONS, NUMERIC, CHOICE }

/** What the learner does for one card: tap a fixed button, type a number, pick an option, or self-grade. */
enum class LearnStep { BUTTONS, NUMERIC, CHOICE, RECALL }

/** Learning progress of one card: its level (0–3) and the Learn session that last changed it. */
data class LearnState(val level: Int, val at: Long) {
    companion object {
        const val NEW = 0
        const val ONCE = 1
        const val RECALLED = 2
        const val LEARNED = 3
    }
}

object Learn {
    const val MAX_BUTTONS = 8
    const val OPTIONS = 4
    const val BATCH = 12
    /** Share of a deck's cards that must be learned before it is ready for timings. */
    const val READY_SHARE = 0.9

    /** The gradable answer: the first non-blank line of the back. */
    fun key(card: Card): String = card.back.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: ""

    private val NUMBER = Regex("""^\s*([+\-−]?)\s*(\d{1,9})(?![\d.,/])""")

    /** The whole number an answer starts with ("−7 (Trick Room)" → -7), or null. */
    fun number(s: String): Long? {
        val m = NUMBER.find(s) ?: return null
        val n = m.groupValues[2].toLong()
        return if (m.groupValues[1] == "-" || m.groupValues[1] == "−") -n else n
    }

    /** Cards Learn mode can use: one per front, with a non-empty answer. */
    fun learnable(cards: List<Card>): List<Card> = cards.distinctBy { it.front }.filter { key(it).isNotEmpty() }

    /**
     * How [cards] are answered. [override] ("buttons", "numeric", "choice") comes from the deck file
     * and is used when it fits the answers.
     */
    fun mode(cards: List<Card>, override: String? = null): LearnMode {
        val keys = learnable(cards).map { key(it) }.distinct()
        val allNumbers = keys.isNotEmpty() && keys.all { number(it) != null }
        when (override?.trim()?.lowercase()) {
            "buttons" -> if (keys.size <= MAX_BUTTONS) return LearnMode.BUTTONS
            "numeric" -> if (allNumbers) return LearnMode.NUMERIC
            "choice" -> if (keys.size >= 2) return LearnMode.CHOICE
        }
        return when {
            keys.size <= MAX_BUTTONS -> LearnMode.BUTTONS
            allNumbers -> LearnMode.NUMERIC
            else -> LearnMode.CHOICE
        }
    }

    /** The step for a card at [level] in a deck answered by [mode]. */
    fun step(mode: LearnMode, level: Int): LearnStep = when (mode) {
        LearnMode.BUTTONS -> LearnStep.BUTTONS
        LearnMode.NUMERIC -> LearnStep.NUMERIC
        LearnMode.CHOICE -> if (level == LearnState.NEW) LearnStep.CHOICE else LearnStep.RECALL
    }

    /** Every different answer in the deck (BUTTONS shows all of them, shuffled for each card). */
    fun answers(cards: List<Card>): List<String> = learnable(cards).map { key(it) }.distinct()

    private fun tokens(s: String) = s.lowercase().split(Regex("""[^\p{L}\p{N}]+""")).filter { it.isNotEmpty() }.toSet()

    /**
     * [OPTIONS] answers including [answer], shuffled. Wrong ones: the two most similar to the answer
     * (most shared words) and one at random, so the right answer can't be spotted by its look alone.
     */
    fun options(answer: String, allKeys: List<String>, random: Random = Random.Default, n: Int = OPTIONS): List<String> {
        val others = allKeys.distinct().filter { it != answer }.shuffled(random)
        val mine = tokens(answer)
        val bySimilarity = others.sortedByDescending { (tokens(it) intersect mine).size } // stable: ties stay shuffled
        val wrong = ArrayList<String>()
        wrong += bySimilarity.take(minOf(2, n - 1))
        wrong += others.filter { it !in wrong }.take(n - 1 - wrong.size)
        return (wrong + answer).shuffled(random)
    }

    /** Typed or tapped answer check. Numbers compare by value; text compares the answer key. */
    fun isCorrect(mode: LearnMode, card: Card, given: String): Boolean =
        if (mode == LearnMode.NUMERIC) number(given)?.let { it == number(key(card)) } == true
        else given.trim() == key(card)
}

/**
 * One Learn session, independent of the UI. Cards in earlier sessions' level 2 come first (checked
 * once each); then a batch of up to [batchSize] unlearned cards (ones already started first, then in
 * deck order), shuffled, repeats until every batch card reaches level 2. A missed card comes back
 * [GAP_MISS] cards later; a card right once comes back [GAP_ONCE] cards later.
 */
class LearnEngine(
    cards: List<Card>,
    initial: Map<String, LearnState>,
    val mode: LearnMode,
    /** Identifies this session (its start time, epoch ms). */
    val sessionAt: Long,
    batchSize: Int = Learn.BATCH,
    private val random: Random = Random.Default,
) {
    private val all: List<Card> = Learn.learnable(cards)
    val keys: List<String> = all.map { Learn.key(it) }.distinct()
    private val fronts = all.map { it.front }.toSet()
    val states = HashMap<String, LearnState>(initial.filterKeys { it in fronts })
    private val queue = ArrayList<Card>()

    /** Cards checked at the start (recalled in an earlier session). */
    val checks: Int
    /** New or unfinished cards being learned this session. */
    var batch: Int
        private set
    var answered = 0
        private set
    var misses = 0
        private set
    /** Cards that reached LEARNED in this session. */
    var learnedNow = 0
        private set

    init {
        fun level(c: Card) = states[c.front]?.level ?: LearnState.NEW
        val due = all.filter { level(it) == LearnState.RECALLED && states[it.front]?.at != sessionAt }.shuffled(random)
        val started = all.filter { level(it) == LearnState.ONCE }
        val fresh = all.filter { level(it) == LearnState.NEW }
        val picked = (started + fresh).take(batchSize.coerceAtLeast(1)).shuffled(random)
        queue += due
        queue += picked
        checks = due.size
        batch = picked.size
    }

    fun level(front: String): Int = states[front]?.level ?: LearnState.NEW
    val current: Card? get() = queue.firstOrNull()
    val isDone: Boolean get() = queue.isEmpty()
    val remaining: Int get() = queue.map { it.front }.distinct().size
    val total: Int get() = all.size
    val learnedCount: Int get() = all.count { level(it.front) == LearnState.LEARNED }

    /** The step for the current card. */
    fun step(): LearnStep? = current?.let { Learn.step(mode, level(it.front)) }

    /** Scores the current card (from a tap, typed number, option or self-grade) and moves on. */
    fun answer(correct: Boolean) {
        val c = queue.removeFirstOrNull() ?: return
        answered++
        val was = level(c.front)
        val checking = was == LearnState.RECALLED
        if (!correct) {
            misses++
            states[c.front] = LearnState(LearnState.NEW, sessionAt)
            if (checking) batch++ // a failed check is relearned now
            reinsert(c, GAP_MISS)
            return
        }
        when (was) {
            LearnState.NEW -> { states[c.front] = LearnState(LearnState.ONCE, sessionAt); reinsert(c, GAP_ONCE) }
            LearnState.ONCE -> states[c.front] = LearnState(LearnState.RECALLED, sessionAt)
            else -> { states[c.front] = LearnState(LearnState.LEARNED, sessionAt); learnedNow++ }
        }
    }

    private fun reinsert(c: Card, gap: Int) {
        queue.add(minOf(gap, queue.size), c)
    }

    /** Answers to show for [card], in a fresh random order: every answer (BUTTONS) or [Learn.OPTIONS] (CHOICE). */
    fun options(card: Card): List<String> =
        if (mode == LearnMode.BUTTONS) keys.shuffled(random) else Learn.options(Learn.key(card), keys, random)

    companion object {
        const val GAP_MISS = 3
        const val GAP_ONCE = 5
    }
}
