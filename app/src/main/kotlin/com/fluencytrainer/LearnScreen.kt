package com.fluencytrainer

import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView

/**
 * Learn mode (see [LearnEngine]): untimed, one batch of unlearned cards per session. Every answer is
 * saved as it is given, so leaving part-way loses nothing. Nothing here is charted.
 */
class LearnScreen(act: MainActivity, private val deckId: Long) : Screen(act) {

    private enum class State { EMPTY, ASK, FEEDBACK, DONE }

    private var state = State.EMPTY
    private var engine: LearnEngine? = null
    private var options: List<String> = emptyList()   // answers on screen for the current card, shuffled
    private var typed = ""                             // NUMERIC entry, "-" prefix for negative
    private var revealed = false                       // RECALL: back shown
    private var lastCard: Card? = null
    private var lastGiven = ""
    private var lastCorrect = false

    private val handler = Handler(Looper.getMainLooper())
    private val advance = Runnable { if (state == State.FEEDBACK) next() }

    private val deck get() = act.decks.deck(deckId)
    override val title get() = "Learn · " + (deck?.name ?: "Deck")

    override fun createView(): View = when (state) {
        State.EMPTY -> emptyView()
        State.ASK -> askView()
        State.FEEDBACK -> feedbackView()
        State.DONE -> doneView()
    }

    private fun begin() {
        val d = deck
        val cards = d?.cards.orEmpty()
        if (d == null || Learn.learnable(cards).isEmpty()) { state = State.EMPTY; return }
        val e = LearnEngine(cards, d.learn, act.decks.learnMode(deckId), System.currentTimeMillis())
        engine = e
        if (e.isDone) { state = State.DONE; return }
        state = State.ASK
        showCard()
    }

    /** Prepares the current card: fresh option order, empty entry. */
    private fun showCard() {
        val e = engine ?: return
        val c = e.current ?: run { finish(); return }
        options = if (e.step() == LearnStep.BUTTONS || e.step() == LearnStep.CHOICE) e.options(c) else emptyList()
        typed = ""
        revealed = false
    }

    private fun next() {
        handler.removeCallbacks(advance)
        val e = engine ?: return
        if (e.isDone) finish() else { state = State.ASK; showCard() }
        act.render()
    }

    private fun finish() {
        state = State.DONE
        act.backup.runIfChanged()
    }

    /** Scores the current card, saves progress, and shows feedback (or moves straight on). */
    private fun submit(correct: Boolean, given: String, v: View, feedback: Boolean = true) {
        val e = engine ?: return
        val c = e.current ?: return
        v.performHapticFeedback(if (correct) HapticFeedbackConstants.KEYBOARD_TAP else HapticFeedbackConstants.LONG_PRESS)
        e.answer(correct)
        act.decks.saveLearn(deckId, e.states)
        lastCard = c; lastGiven = given; lastCorrect = correct
        if (!feedback) { next(); return }
        state = State.FEEDBACK
        act.render()
        if (correct) handler.postDelayed(advance, CORRECT_PAUSE_MS)
    }

    /* ---------------- views ---------------- */

    private fun emptyView(): View = act.vertical(20) {
        add(act.text("This deck has no cards with an answer on the back, so there is nothing to learn.", 16f))
    }

    private fun header(e: LearnEngine): View = act.horizontal {
        add(act.text("${e.remaining} card${if (e.remaining == 1) "" else "s"} left in this batch", 15f, R.color.text_dim), w = 0, weight = 1f)
        add(act.text("Learned ${e.learnedCount}/${e.total}", 15f, R.color.text_dim) { gravity = Gravity.END }, w = WRAP)
    }

    private fun frontCard(c: Card, below: String?, belowColor: Int = R.color.text_dim): View = act.vertical(20) {
        background = act.cardBg()
        gravity = Gravity.CENTER
        add(act.text(c.front, 36f, bold = true) {
            gravity = Gravity.CENTER
            setAutoSizeTextTypeUniformWithConfiguration(16, 56, 2, TypedValue.COMPLEX_UNIT_SP)
        }, h = 0, weight = 2f)
        if (below != null) add(act.text(below, 20f, belowColor) {
            gravity = Gravity.CENTER
            setAutoSizeTextTypeUniformWithConfiguration(12, 28, 2, TypedValue.COMPLEX_UNIT_SP)
        }, h = 0, weight = 1f)
    }

    private fun askView(): View {
        val e = engine ?: return emptyView()
        val c = e.current ?: return emptyView()
        val step = e.step()
        val checking = e.level(c.front) == LearnState.RECALLED
        return act.vertical(16) {
            add(header(e))
            val hint = when {
                checking -> "Check from last time: do you still know it?"
                step == LearnStep.RECALL -> "Now without options: say it, then check."
                else -> null
            }
            if (hint != null) add(act.text(hint, 14f, R.color.primary), top = 4)
            val below = when (step) {
                LearnStep.RECALL -> if (revealed) c.back else "tap Show answer to check"
                LearnStep.NUMERIC -> typed.replace("-", "−").ifEmpty { "type the number" }
                else -> null
            }
            val belowColor = if ((step == LearnStep.RECALL && revealed) || (step == LearnStep.NUMERIC && typed.isNotEmpty()))
                R.color.primary else R.color.text_dim
            add(frontCard(c, below, belowColor), top = 8, h = 0, weight = 1f)
            when (step) {
                LearnStep.BUTTONS, LearnStep.CHOICE -> add(optionButtons(c), top = 12)
                LearnStep.NUMERIC -> add(keypad(c), top = 12)
                LearnStep.RECALL -> add(recallButtons(), top = 12)
                null -> {}
            }
        }
    }

    /** The shuffled answers: two columns when there are more than four. */
    private fun optionButtons(c: Card): View = act.vertical(0) {
        val e = engine ?: return@vertical
        val cols = if (options.size > 4) 2 else 1
        options.chunked(cols).forEachIndexed { i, row ->
            add(act.horizontal {
                row.forEachIndexed { j, opt ->
                    if (j > 0) addView(View(act), act.dp(8), 1)
                    add(act.button(opt, Tone.NEUTRAL) { v -> submit(Learn.isCorrect(e.mode, c, opt), opt, v) }.apply {
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                        minHeight = act.dp(56)
                    }, w = 0, weight = 1f)
                }
                if (row.size < cols) { addView(View(act), act.dp(8), 1); add(View(act), w = 0, weight = 1f) }
            }, top = if (i == 0) 0 else 6)
        }
    }

    /** Number entry: digits, sign, delete, Check. (The keys stay put; only answer options are shuffled.) */
    private fun keypad(c: Card): View = act.vertical(0) {
        val e = engine ?: return@vertical
        val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("±", "0", "⌫"))
        rows.forEachIndexed { i, row ->
            add(act.horizontal {
                row.forEachIndexed { j, k ->
                    if (j > 0) addView(View(act), act.dp(8), 1)
                    add(act.button(k, Tone.NEUTRAL) { key(k) }.apply { setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f) },
                        w = 0, h = act.dp(56), weight = 1f)
                }
            }, top = if (i == 0) 0 else 6)
        }
        val check = act.button("Check", Tone.PRIMARY) { v ->
            if (typed.trimStart('-').isNotEmpty()) submit(Learn.isCorrect(e.mode, c, typed), typed.replace("-", "−"), v)
        }.apply { setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f) }
        if (typed.trimStart('-').isEmpty()) check.alpha = 0.5f
        add(check, top = 8, h = act.dp(60))
    }

    private fun key(k: String) {
        typed = when (k) {
            "⌫" -> typed.dropLast(1)
            "±" -> if (typed.startsWith("-")) typed.drop(1) else "-$typed"
            else -> if (typed.trimStart('-').length >= 9) typed else typed + k
        }
        act.render()
    }

    private fun recallButtons(): View =
        if (!revealed) act.button("Show answer", Tone.PRIMARY) { revealed = true; act.render() }.apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            minHeight = act.dp(72)
        }
        else act.horizontal {
            add(act.button("Missed", Tone.NOT_YET) { submit(false, "", it, feedback = false) }.apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            }, w = 0, h = act.dp(72), weight = 1f)
            addView(View(act), act.dp(12), 1)
            add(act.button("Got it", Tone.CORRECT) { submit(true, "", it, feedback = false) }.apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            }, w = 0, h = act.dp(72), weight = 1f)
        }

    private fun feedbackView(): View {
        val e = engine ?: return emptyView()
        val c = lastCard ?: return emptyView()
        return act.vertical(16) {
            add(header(e))
            val card = act.vertical(20) {
                background = act.cardBg(R.color.surface, if (lastCorrect) R.color.correct else R.color.not_yet).apply {
                    setStroke(act.dp(3), act.color(if (lastCorrect) R.color.correct else R.color.not_yet))
                }
                gravity = Gravity.CENTER
                isClickable = true
                setOnClickListener { next() }
                add(act.text(if (lastCorrect) "✓ Right" else "✗ Not yet", 22f,
                    if (lastCorrect) R.color.correct else R.color.not_yet, bold = true) { gravity = Gravity.CENTER })
                add(act.text(c.front, 30f, bold = true) {
                    gravity = Gravity.CENTER
                    setAutoSizeTextTypeUniformWithConfiguration(16, 44, 2, TypedValue.COMPLEX_UNIT_SP)
                }, top = 12, h = 0, weight = 1f)
                if (!lastCorrect && lastGiven.isNotEmpty()) {
                    add(act.text("You answered: $lastGiven", 16f, R.color.text_dim) { gravity = Gravity.CENTER }, top = 8)
                }
                add(act.text(c.back, 24f, R.color.primary, bold = true) {
                    gravity = Gravity.CENTER
                    setAutoSizeTextTypeUniformWithConfiguration(14, 32, 2, TypedValue.COMPLEX_UNIT_SP)
                }, top = 8, h = 0, weight = 1f)
                if (!lastCorrect) add(act.text("It comes back in a few cards.", 14f, R.color.text_dim) { gravity = Gravity.CENTER }, top = 8)
            }
            add(card, top = 8, h = 0, weight = 1f)
            add(act.button(if (lastCorrect) "Next" else "Got it, next", if (lastCorrect) Tone.NEUTRAL else Tone.PRIMARY) { next() }.apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            }, top = 12, h = act.dp(64))
        }
    }

    private fun doneView(): View = ScrollView(act).apply {
        val e = engine
        val sum = act.decks.learnSummary(deckId)
        addView(act.vertical(20) {
            add(act.text(if (e != null && e.answered > 0) "Batch done!" else "Nothing to learn right now", 28f, bold = true) {
                gravity = Gravity.CENTER
            })
            if (e != null && e.answered > 0) {
                val parts = ArrayList<String>()
                if (e.batch > 0) parts += "${e.batch} card${if (e.batch == 1) "" else "s"} recalled"
                if (e.checks > 0) parts += "${e.learnedNow} of ${e.checks} checked card${if (e.checks == 1) "" else "s"} now learned"
                parts += "${e.misses} miss${if (e.misses == 1) "" else "es"} along the way"
                add(act.text(parts.joinToString(" · ") + ".", 15f, R.color.text_dim) { gravity = Gravity.CENTER }, top = 8)
            }
            add(learnProgress(act, sum), top = 16)
            if (sum.recalled > 0) add(act.text(
                "${sum.recalled} recalled card${if (sum.recalled == 1) "" else "s"} will be checked at the start of your " +
                    "next Learn session. Come back later, so the check tests your memory.",
                14f, R.color.text_dim,
            ) { gravity = Gravity.CENTER }, top = 8)

            if (sum.ready) {
                add(act.button("Start 1-minute timing", Tone.CORRECT) { act.replace(DrillScreen(act, deckId)) }, top = 24, h = act.dp(64))
            }
            if (sum.unlearned - sum.recalled > 0) {
                add(act.button("Next batch", if (sum.ready) Tone.NEUTRAL else Tone.PRIMARY) { begin(); act.render() },
                    top = if (sum.ready) 8 else 24, h = act.dp(56))
            }
            add(act.button("Done", Tone.NEUTRAL) { act.pop() }, top = 8)
        })
    }

    override fun onHide() {
        handler.removeCallbacks(advance)
        act.backup.runIfChanged()
    }

    private companion object { const val CORRECT_PAUSE_MS = 900L }

    // Last in the class so every property above is initialised first.
    init { begin() }
}

/** "Learned 87 / 155 · ready for timings" line, shared by the deck page and Learn. */
fun learnProgress(act: MainActivity, s: DeckManager.LearnSummary): View = act.vertical(0) {
    val pct = if (s.total == 0) 0 else s.learned * 100 / s.total
    add(act.text("Learned ${s.learned} / ${s.total} ($pct%)", 17f, if (s.ready) R.color.correct else R.color.text, bold = true) {
        gravity = Gravity.CENTER
    })
    add(act.text(
        if (s.ready) "Ready for timings: at least ${(Learn.READY_SHARE * 100).toInt()}% learned."
        else "Timings work best once ${(Learn.READY_SHARE * 100).toInt()}% are learned.",
        13f, if (s.ready) R.color.correct else R.color.text_dim,
    ) { gravity = Gravity.CENTER }, top = 2)
}
