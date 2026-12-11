package com.fluencytrainer

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.ceil

/**
 * Learn mode (see [LearnEngine]): untimed, one batch of unlearned cards per session. Nothing here is
 * charted.
 *
 * Built for speed on cards you know:
 *  - the session view is built once and updated in place: every region has a fixed size, so nothing
 *    moves between cards (only the words change);
 *  - answers register on finger-down, not on release;
 *  - a right answer flashes the card green and the next card is already there; only a miss stops,
 *    showing the right answer until you tap to go on;
 *  - progress is written a moment after you stop answering (and when you leave), not on every tap;
 *  - with the number pad, the answer is checked as soon as you've typed as many digits as it has.
 */
class LearnScreen(act: MainActivity, private val deckId: Long) : Screen(act) {

    private enum class State { EMPTY, ASK, DONE }

    private var state = State.EMPTY
    private var engine: LearnEngine? = null
    private var options: List<String> = emptyList()   // answers on screen for the current card, shuffled
    private var typed = ""                             // number pad entry, "-" prefix for negative
    private var revealed = false                       // RECALL: back shown
    /** Set while a missed card is shown with its answer; the next tap moves on. */
    private var missed: Card? = null
    private var missedAt = 0L
    private var missedGiven: String? = null
    /** Answer key → button colour, fixed for the session (positions shuffle; colours follow answers). */
    private var colorOf: Map<String, Int> = emptyMap()

    private val handler = Handler(Looper.getMainLooper())
    private val saveNow = Runnable { engine?.let { act.decks.saveLearn(deckId, it.states) } }

    // Session views (rebuilt only by createView).
    private var headerView: TextView? = null
    private var hintView: TextView? = null
    private var cardBox: LinearLayout? = null
    private var cardBg: GradientDrawable? = null
    private var frontView: TextView? = null
    private var belowView: TextView? = null
    private var answerArea: LinearLayout? = null
    private var cells: List<TextView> = emptyList()
    private var gridRows: List<View> = emptyList()
    private var flash: ValueAnimator? = null

    private val deck get() = act.decks.deck(deckId)
    override val title get() = "Learn · " + (deck?.name ?: "Deck")

    override fun createView(): View = when (state) {
        State.EMPTY -> act.vertical(20) {
            add(act.text("This deck has no cards with an answer on the back, so there is nothing to learn.", 16f))
        }
        State.ASK -> sessionView().also { bind() }
        State.DONE -> doneView()
    }

    private fun begin() {
        val d = deck
        val cards = d?.cards.orEmpty()
        if (d == null || Learn.learnable(cards).isEmpty()) { state = State.EMPTY; return }
        val e = LearnEngine(cards, d.learn, act.decks.learnMode(deckId), System.currentTimeMillis())
        engine = e
        colorOf = e.keys.sortedBy { it.lowercase() }.mapIndexed { i, k -> k to PALETTE[i % PALETTE.size] }.toMap()
        if (e.isDone) { state = State.DONE; return }
        state = State.ASK
        prepareCard()
    }

    /** New card: fresh option order, empty entry. */
    private fun prepareCard() {
        val e = engine ?: return
        val c = e.current ?: return
        val step = e.step()
        options = if (step == LearnStep.BUTTONS || step == LearnStep.CHOICE) e.options(c) else emptyList()
        typed = ""
        revealed = false
        missed = null
        missedGiven = null
    }

    /* ---------------- answering ---------------- */

    private fun submit(correct: Boolean, given: String?, v: View) {
        val e = engine ?: return
        val c = e.current ?: return
        v.performHapticFeedback(if (correct) HapticFeedbackConstants.KEYBOARD_TAP else HapticFeedbackConstants.LONG_PRESS)
        val step = e.step()
        e.answer(correct)
        scheduleSave()
        if (correct) { flash(R.color.correct); advance(); return }
        if (step == LearnStep.RECALL) { flash(R.color.not_yet); advance(); return } // the back was already seen
        missed = c; missedGiven = given; missedAt = SystemClock.uptimeMillis()
        bind()
    }

    /** From a missed card: any tap after a short pause moves on (the pause stops a double tap skipping it). */
    private fun continueFromMiss(): Boolean {
        if (missed == null) return false
        if (SystemClock.uptimeMillis() - missedAt >= MISS_DWELL_MS) advance()
        return true
    }

    private fun advance() {
        val e = engine ?: return
        if (e.isDone) { finish(); return }
        prepareCard()
        bind()
    }

    private fun finish() {
        handler.removeCallbacks(saveNow)
        saveNow.run()
        act.backup.runIfChanged()
        state = State.DONE
        act.render()
    }

    private fun scheduleSave() {
        handler.removeCallbacks(saveNow)
        handler.postDelayed(saveNow, SAVE_DELAY_MS)
    }

    private fun flash(colorRes: Int) {
        val bg = cardBg ?: return
        flash?.cancel()
        flash = ValueAnimator.ofArgb(act.color(colorRes), act.color(R.color.surface)).apply {
            duration = FLASH_MS
            addUpdateListener { bg.setColor(it.animatedValue as Int) }
            start()
        }
    }

    /* ---------------- the session view (built once) ---------------- */

    private fun sessionView(): View {
        val e = engine ?: return View(act)
        return act.vertical(16) {
            headerView = act.text("", 15f, R.color.text_dim) { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
            add(headerView!!)
            // Always present, so a hint appearing never moves the card.
            hintView = act.text("", 14f, R.color.primary) { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
            add(hintView!!, top = 2, h = act.dp(20))

            cardBg = act.cardBg()
            cardBox = act.vertical(16) {
                background = cardBg
                gravity = Gravity.CENTER
                frontView = act.text("", FRONT_SP, bold = true) { gravity = Gravity.CENTER; shrinkToFit(FRONT_SP) }
                add(frontView!!, h = 0, weight = 3f)
                belowView = act.text("", BELOW_SP, R.color.primary, bold = true) { gravity = Gravity.CENTER; shrinkToFit(BELOW_SP) }
                add(belowView!!, h = 0, weight = 2f)
            }
            onDown(cardBox!!) { continueFromMiss() }
            add(cardBox!!, top = 6, h = 0, weight = 1f)

            answerArea = act.vertical(0)
            add(answerArea!!, top = 12, h = answerAreaHeight(e))
            buildAnswerArea(e)
        }
    }

    private val gap get() = act.dp(GAP_DP)
    private val areaWidth get() = act.resources.displayMetrics.widthPixels - act.dp(32)

    /** Fixed for the session, so switching between pick and recall steps never moves anything. */
    private fun answerAreaHeight(e: LearnEngine): Int {
        val screenH = act.resources.displayMetrics.heightPixels
        return when (e.mode) {
            LearnMode.NUMERIC -> act.dp(4 * 56 + 3 * 8 + 8 + 60)
            else -> {
                val n = if (e.mode == LearnMode.CHOICE) Learn.OPTIONS else e.keys.size
                val rows = ceil(n / 2.0).toInt().coerceAtLeast(1)
                val cellW = (areaWidth - gap) / 2
                // Square when it fits; never more than half the screen.
                minOf(rows * cellW + (rows - 1) * gap, (screenH * 0.5).toInt())
            }
        }
    }

    /** Button grid (2 columns) or number pad. Cells are reused; only their text and colour change. */
    private fun buildAnswerArea(e: LearnEngine) {
        val area = answerArea ?: return
        area.removeAllViews()
        if (e.mode == LearnMode.NUMERIC) { buildKeypad(area); return }
        val n = if (e.mode == LearnMode.CHOICE) Learn.OPTIONS else e.keys.size
        val rows = ceil(n / 2.0).toInt().coerceAtLeast(1)
        val list = ArrayList<TextView>()
        val rowList = ArrayList<View>()
        for (r in 0 until rows) {
            val row = act.horizontal { gravity = Gravity.FILL }
            for (col in 0 until 2) {
                if (col > 0) row.addView(View(act), gap, 1)
                val index = r * 2 + col
                val cell = cellView()
                onDown(cell) { v -> tapCell(index, v) }
                row.add(cell, w = 0, h = MATCH, weight = 1f)
                list += cell
            }
            area.add(row, top = if (r == 0) 0 else GAP_DP, h = 0, weight = 1f)
            rowList += row
        }
        cells = list
        gridRows = rowList
    }

    private fun cellView(): TextView = act.text("", CELL_SP, bold = true) {
        gravity = Gravity.CENTER
        setPadding(act.dp(8), act.dp(8), act.dp(8), act.dp(8))
        setTextColor(Color.parseColor("#101418"))
        background = GradientDrawable().apply { cornerRadius = act.dpF(16f) }
        shrinkToFit(CELL_SP)
    }

    private fun tapCell(index: Int, v: View) {
        if (continueFromMiss()) return
        val e = engine ?: return
        val c = e.current ?: return
        when (e.step()) {
            LearnStep.BUTTONS, LearnStep.CHOICE -> {
                val opt = options.getOrNull(index) ?: return
                submit(Learn.isCorrect(e.mode, c, opt), opt, v)
            }
            LearnStep.RECALL -> when {
                !revealed -> { revealed = true; bind() }
                index % 2 == 0 -> submit(false, null, v)   // left: Missed
                else -> submit(true, null, v)              // right: Got it
            }
            else -> {}
        }
    }

    private fun buildKeypad(area: LinearLayout) {
        val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("±", "0", "⌫"))
        val list = ArrayList<TextView>()
        rows.forEachIndexed { i, row ->
            area.add(act.horizontal {
                row.forEachIndexed { j, k ->
                    if (j > 0) addView(View(act), act.dp(8), 1)
                    val key = act.text(k, 24f, bold = true) {
                        gravity = Gravity.CENTER
                        background = act.cardBg(R.color.divider)
                    }
                    onDown(key) { v -> keypad(k, v) }
                    add(key, w = 0, h = MATCH, weight = 1f)
                }
            }, top = if (i == 0) 0 else 8, h = act.dp(56))
        }
        val check = act.text("Check", 20f, R.color.on_primary, bold = true) {
            gravity = Gravity.CENTER
            background = act.cardBg(R.color.primary, R.color.primary)
        }
        onDown(check) { v -> keypad("OK", v) }
        area.add(check, top = 8, h = act.dp(60))
        list += check
        cells = list
    }

    private fun keypad(k: String, v: View) {
        if (continueFromMiss()) return
        val e = engine ?: return
        val c = e.current ?: return
        val digits = typed.trimStart('-')
        when (k) {
            "⌫" -> typed = typed.dropLast(1).let { if (it == "-") "" else it }
            "±" -> typed = if (typed.startsWith("-")) typed.drop(1) else "-$typed"
            "OK" -> if (digits.isNotEmpty()) { submit(Learn.isCorrect(e.mode, c, typed), typed.replace("-", "−"), v); return }
            else -> if (digits.length < 9) typed += k
        }
        v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        // Check as soon as the entry has as many digits as the answer.
        val want = Learn.number(Learn.key(c))?.let { kotlin.math.abs(it).toString().length } ?: 0
        val have = typed.trimStart('-').length
        if (k != "⌫" && k != "±" && have > 0 && have == want) { submit(Learn.isCorrect(e.mode, c, typed), typed.replace("-", "−"), v); return }
        bind()
    }

    /** Fills the fixed views for the current card. */
    private fun bind() {
        val e = engine ?: return
        val shown = missed ?: e.current ?: return
        val step = if (missed != null) null else e.step()
        val checking = missed == null && e.level(shown.front) == LearnState.RECALLED

        headerView?.text = "Learned ${e.learnedCount}/${e.total} · ${e.remaining} left in this batch"
        hintView?.text = when {
            missed != null -> "Not yet: tap anywhere to go on"
            checking -> "Check from last time"
            step == LearnStep.RECALL -> "No options: say it, then check"
            else -> ""
        }
        hintView?.setTextColor(act.color(if (missed != null) R.color.not_yet else R.color.primary))

        frontView?.text = shown.front
        cardBg?.setStroke(act.dp(if (missed != null) 3 else 1), act.color(if (missed != null) R.color.not_yet else R.color.divider))
        if (missed != null) { flash?.cancel(); cardBg?.setColor(act.color(R.color.surface)) }

        belowView?.text = when {
            // Number pad: say what was typed. Buttons: the tapped one is outlined instead.
            missed != null -> (if (e.mode == LearnMode.NUMERIC) missedGiven?.let { "✗ $it\n" } ?: "" else "") + shown.back
            step == LearnStep.RECALL && revealed -> shown.back
            step == LearnStep.NUMERIC -> typed.replace("-", "−").ifEmpty { " " }
            else -> " "
        }
        belowView?.setTextColor(act.color(if (missed != null) R.color.not_yet else R.color.primary))

        if (e.mode != LearnMode.NUMERIC) bindCells(e, shown, step)
    }

    private fun bindCells(e: LearnEngine, card: Card, step: LearnStep?) {
        val answer = Learn.key(card)
        if (step == LearnStep.RECALL) {
            // Same fixed area: first row only, filling it. One wide "Show answer", then Missed | Got it.
            gridRows.forEachIndexed { r, row -> row.visibility = if (r == 0) View.VISIBLE else View.GONE }
            (gridRows.firstOrNull() as? LinearLayout)?.getChildAt(1)?.visibility = if (revealed) View.VISIBLE else View.GONE
            cells.forEachIndexed { i, cell ->
                val bg = cell.background as GradientDrawable
                bg.setStroke(0, 0)
                cell.alpha = 1f
                when {
                    i > 1 -> cell.visibility = View.GONE
                    !revealed -> {
                        cell.visibility = if (i == 0) View.VISIBLE else View.GONE
                        cell.text = "Show answer"; bg.setColor(act.color(R.color.primary))
                    }
                    else -> {
                        cell.visibility = View.VISIBLE
                        cell.text = if (i == 0) "Missed" else "Got it"
                        bg.setColor(act.color(if (i == 0) R.color.not_yet else R.color.correct))
                    }
                }
            }
            return
        }
        gridRows.forEach { it.visibility = View.VISIBLE }
        (gridRows.firstOrNull() as? LinearLayout)?.getChildAt(1)?.visibility = View.VISIBLE
        cells.forEachIndexed { i, cell ->
            val bg = cell.background as GradientDrawable
            val opt = options.getOrNull(i)
            cell.visibility = if (opt == null) View.INVISIBLE else View.VISIBLE
            if (opt == null) return@forEachIndexed
            cell.text = opt
            bg.setColor(if (e.mode == LearnMode.CHOICE) PALETTE[i % PALETTE.size] else colorOf[opt] ?: PALETTE[0])
            val isAnswer = opt == answer
            val tapped = missed != null && opt == missedGiven && !isAnswer
            cell.alpha = when { missed == null || isAnswer -> 1f; tapped -> 0.5f; else -> 0.2f }
            when {
                missed != null && isAnswer -> bg.setStroke(act.dp(4), Color.WHITE)
                tapped -> bg.setStroke(act.dp(4), act.color(R.color.not_yet))
                else -> bg.setStroke(0, 0)
            }
        }
    }

    /**
     * Text stays at [maxSp] and shrinks only when it doesn't fit its fixed box, so short text never
     * changes size between cards and long text is never cut off.
     */
    private fun TextView.shrinkToFit(maxSp: Float) =
        setAutoSizeTextTypeUniformWithConfiguration(12, maxSp.toInt(), 1, TypedValue.COMPLEX_UNIT_SP)

    /** Acts on finger-down (faster than a click, which waits for release); accessibility still clicks. */
    @SuppressLint("ClickableViewAccessibility")
    private fun onDown(v: View, block: (View) -> Unit) {
        v.isClickable = true
        v.setOnClickListener { block(it) }
        v.setOnTouchListener { view, ev ->
            if (ev.actionMasked == MotionEvent.ACTION_DOWN) block(view)
            true
        }
    }

    /* ---------------- done ---------------- */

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
        flash?.cancel()
        handler.removeCallbacks(saveNow)
        saveNow.run()
        act.backup.runIfChanged()
    }

    private companion object {
        const val GAP_DP = 10
        const val FRONT_SP = 30f
        const val BELOW_SP = 22f
        const val CELL_SP = 26f
        const val FLASH_MS = 260L
        const val MISS_DWELL_MS = 350L
        const val SAVE_DELAY_MS = 1200L

        /** Distinct, bright on the dark theme, dark text readable on each. */
        val PALETTE = intArrayOf(
            Color.parseColor("#64B5F6"), // blue
            Color.parseColor("#FFB74D"), // orange
            Color.parseColor("#BA68C8"), // purple
            Color.parseColor("#4DB6AC"), // teal
            Color.parseColor("#F06292"), // pink
            Color.parseColor("#FFF176"), // yellow
            Color.parseColor("#AED581"), // lime
            Color.parseColor("#A1887F"), // brown
        )
    }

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
