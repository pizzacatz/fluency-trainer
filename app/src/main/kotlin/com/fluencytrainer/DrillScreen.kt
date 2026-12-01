package com.fluencytrainer

import android.annotation.SuppressLint
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.ceil

/**
 * The SAFMEDS drill. Starts the clock as soon as it opens: RUNNING → DONE (saved).
 *
 * Regular timing: every card, charted, and its answers update each card's Not Yet status.
 * Not Yet practice ([practice] = true): only the deck's current Not Yet cards, reshuffled for the
 * full minute; saved and compared with the aim, but never charted on the main line and never
 * changing card status.
 *
 * Timing uses SystemClock.elapsedRealtime(), which is monotonic: changing the wall clock or
 * leaving the app does not pause or distort the minute. The clock never stops for a Not Yet.
 */
class DrillScreen(act: MainActivity, private val deckId: Long, private val practice: Boolean = false) : Screen(act) {

    private enum class State { EMPTY, RUNNING, DONE }

    private var state = State.EMPTY
    private var engine: DrillEngine? = null
    private var startedWallClock = 0L
    private var saved: Session? = null
    private var showBack = false

    private val handler = Handler(Looper.getMainLooper())
    private var timerView: TextView? = null
    private var countsView: TextView? = null
    private var frontView: TextView? = null
    private var backView: TextView? = null

    private val deck get() = act.decks.deck(deckId)

    override val title get() = (if (practice) "Not Yet practice · " else "") + (deck?.name ?: "Drill")
    override val interceptsBack get() = state == State.RUNNING

    override fun createView(): View = when (state) {
        State.EMPTY -> emptyView()
        State.RUNNING -> runningView()
        State.DONE -> doneView()
    }

    /** Cards for this mode: the whole deck, or the current Not Yet cards. */
    private fun drillCards(): List<Card> =
        if (practice) act.decks.notYetCards(deckId).map { it.card } else deck?.cards.orEmpty()

    private fun emptyView(): View = act.vertical(20) {
        add(act.text(
            if (practice) "No Not Yet cards right now: every card has 25% or fewer Not Yets in its " +
                "last 5 answers. Nice work."
            else "This deck has no cards yet. Add some cards, then start a timing.",
            16f,
        ))
    }

    /** Shuffles and starts the clock. Returns false if there is nothing to drill. */
    private fun beginTiming(): Boolean {
        val cards = drillCards()
        if (cards.isEmpty()) { state = State.EMPTY; return false }
        val seen = if (practice) emptyMap() else act.decks.lastSeen(deckId)
        engine = DrillEngine(cards, loop = practice, lastSeen = seen).also { it.start(SystemClock.elapsedRealtime()) }
        saved = null
        startedWallClock = System.currentTimeMillis()
        showBack = false
        state = State.RUNNING
        act.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        handler.post(ticker)
        return true
    }

    /* ---------------- RUNNING ---------------- */

    private val ticker = object : Runnable {
        override fun run() {
            val e = engine ?: return
            if (state != State.RUNNING) return
            if (e.tick(SystemClock.elapsedRealtime())) { finish(); return }
            updateRunning()
            handler.postDelayed(this, 100)
        }
    }

    private fun runningView(): View = act.vertical(16) {
        add(act.horizontal {
            timerView = act.text("", 40f, bold = true) {
                typeface = android.graphics.Typeface.create(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD)
            }
            add(timerView!!, w = 0, weight = 1f)
            countsView = act.text("", 16f, R.color.text_dim) { gravity = Gravity.END }
            add(countsView!!, w = WRAP)
        })

        val card = act.vertical(20) {
            background = act.cardBg()
            gravity = Gravity.CENTER
            isClickable = true
            contentDescription = "Card. Tap to check the answer. Swipe right for Correct, left for Not Yet."
            setOnClickListener {
                showBack = !showBack
                updateRunning()
            }
            frontView = act.text("", 40f, bold = true) {
                gravity = Gravity.CENTER
                setAutoSizeTextTypeUniformWithConfiguration(16, 64, 2, TypedValue.COMPLEX_UNIT_SP)
            }
            add(frontView!!, h = 0, weight = 2f)
            backView = act.text("", 22f, R.color.text_dim) {
                gravity = Gravity.CENTER
                setAutoSizeTextTypeUniformWithConfiguration(12, 32, 2, TypedValue.COMPLEX_UNIT_SP)
            }
            add(backView!!, h = 0, weight = 1f)
        }
        attachSwipe(card)
        add(card, top = 12, h = 0, weight = 1f)
        add(act.text("tap to check · swipe → Correct · swipe ← Not Yet", 13f, R.color.text_dim) {
            gravity = Gravity.CENTER
        }, top = 6)

        add(act.horizontal {
            add(act.button("Not Yet", Tone.NOT_YET) { mark(false, it) }.apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            }, w = 0, h = MATCH, weight = 1f)
            addView(View(act), act.dp(12), 1)
            add(act.button("Correct", Tone.CORRECT) { mark(true, it) }.apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            }, w = 0, h = MATCH, weight = 1f)
        }, top = 8, h = act.dp(96))
        updateRunning()
    }

    /**
     * Swipe scoring on the card: drag right past the threshold = Correct, left = Not Yet. The card
     * follows the finger and its border turns green/amber once the swipe will count; a short tap
     * still flips to the back.
     */
    @SuppressLint("ClickableViewAccessibility")
    private fun attachSwipe(card: View) {
        val threshold = act.dpF(90f)
        val slop = act.dpF(12f)
        var downX = 0f
        var downY = 0f
        var dragging = false
        card.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX; downY = ev.rawY; dragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX - downX
                    val dy = ev.rawY - downY
                    if (!dragging && abs(dx) > slop && abs(dx) > abs(dy)) dragging = true
                    if (dragging) {
                        v.translationX = dx
                        v.rotation = dx / 40f
                        v.background = if (abs(dx) < threshold) act.cardBg() else {
                            val c = if (dx > 0) R.color.correct else R.color.not_yet
                            act.cardBg(R.color.surface, c).apply { setStroke(act.dp(3), act.color(c)) }
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val dx = ev.rawX - downX
                    when {
                        dragging && abs(dx) >= threshold -> { resetCard(v, animate = false); mark(dx > 0, v) }
                        !dragging -> { resetCard(v, animate = false); v.performClick() }
                        else -> resetCard(v, animate = true)
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> { resetCard(v, animate = true); true }
                else -> false
            }
        }
    }

    private fun resetCard(v: View, animate: Boolean) {
        v.background = act.cardBg()
        if (animate) v.animate().translationX(0f).rotation(0f).setDuration(120).start()
        else { v.translationX = 0f; v.rotation = 0f }
    }

    private fun mark(correct: Boolean, v: View) {
        val e = engine ?: return
        if (state != State.RUNNING) return
        v.performHapticFeedback(if (correct) HapticFeedbackConstants.KEYBOARD_TAP else HapticFeedbackConstants.LONG_PRESS)
        showBack = false
        if (e.mark(correct, SystemClock.elapsedRealtime())) finish() else updateRunning()
    }

    private fun updateRunning() {
        val e = engine ?: return
        val remaining = e.remainingMs(SystemClock.elapsedRealtime())
        val secs = ((remaining + 999) / 1000).toInt()
        timerView?.text = "%d:%02d".format(secs / 60, secs % 60)
        countsView?.text = "Correct ${e.corrects}\nNot Yet ${e.notYets}"
        val c = e.current
        frontView?.text = c?.front ?: ""
        backView?.text = when {
            c == null -> ""
            showBack -> c.back.ifEmpty { "(no back)" }
            else -> "tap card to check"
        }
        backView?.setTextColor(act.color(if (showBack) R.color.primary else R.color.text_dim))
    }

    /* ---------------- DONE ---------------- */

    private fun finish() {
        val e = engine ?: return
        if (state != State.RUNNING) return
        handler.removeCallbacks(ticker)
        state = State.DONE
        act.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        saved = act.decks.addSession(deckId, startedWallClock, e.corrects, e.notYets, e.elapsedMs,
            practice = practice, answers = e.answers.toList())
        act.backup.runIfChanged()
        beep()
        act.render()
    }

    private fun doneView(): View = ScrollView(act).apply {
        val s = saved
        val e = engine
        val d = deck
        addView(act.vertical(20) {
            if (s == null || e == null) return@vertical
            add(act.text(if (practice) "Practice done!" else "Time!", 28f, bold = true) { gravity = Gravity.CENTER })
            add(act.horizontal {
                add(bigStat(act, Celeration.freq(s.correctPerMin), "Correct / min", R.color.correct), w = 0, weight = 1f)
                add(bigStat(act, Celeration.freq(s.notYetPerMin), "Not Yet / min", R.color.not_yet), w = 0, weight = 1f)
            }, top = 16)
            val secs = s.durationMs / 1000.0
            add(act.text(
                "${s.corrects} correct and ${s.notYets} not yet in ${Celeration.trimNumber(secs, 1)} s.",
                15f, R.color.text_dim,
            ) { gravity = Gravity.CENTER }, top = 8)

            // Progress against the deck's aim (regular and practice timings alike).
            d?.aim?.let { aim ->
                val gap = ceil(aim - s.correctPerMin).toInt()
                add(act.text(
                    if (gap <= 0) "At aim: $aim correct/min ✓" else "Aim $aim correct/min: $gap to go",
                    17f, if (gap <= 0) R.color.correct else R.color.text, bold = true,
                ) { gravity = Gravity.CENTER }, top = 12)
                val atAim = act.decks.daysAtAim(deckId)
                if (!practice && atAim >= DeckManager.FLUENT_DAYS) {
                    add(act.text(
                        "Fluent: $atAim days in a row at aim. Ready for a new deck; re-time this one " +
                            "now and then to check it sticks.",
                        14f, R.color.correct,
                    ) { gravity = Gravity.CENTER }, top = 4)
                }
            }

            if (e.finishedDeckEarly) {
                add(act.text(
                    "You went through the whole deck before the minute was up, so the counts were " +
                        "scaled to per minute. Add more cards so the deck lasts the full minute.",
                    14f, R.color.text_dim,
                ) { gravity = Gravity.CENTER }, top = 12)
            }
            add(act.text(
                if (practice) "Saved as a practice timing. It is compared with your aim and marked on " +
                    "the chart, but it isn't part of the main chart line and doesn't change which " +
                    "cards are Not Yets."
                else "Saved to your chart.",
                14f, R.color.text_dim,
            ) { gravity = Gravity.CENTER }, top = 8)

            // Review: the cards marked Not Yet in this timing, with their answers.
            val missed = e.answers.filter { !it.correct }.map { it.front }.distinct()
            if (missed.isNotEmpty()) {
                val backs = d?.cards.orEmpty().associate { it.front to it.back }
                add(act.text("Not Yet this timing (${missed.size})", 17f, bold = true), top = 24, bottom = 6)
                add(act.vertical(14) {
                    background = act.cardBg()
                    missed.forEachIndexed { i, f ->
                        add(act.text("$f  →  ${backs[f]?.ifEmpty { "(no back)" } ?: ""}", 16f),
                            top = if (i == 0) 0 else 6)
                    }
                })
            }

            // Slowest correct answers this timing (the first card includes getting started).
            val slowest = e.answers.drop(1).filter { it.correct && it.timed }
                .groupBy { it.front }.mapValues { (_, l) -> l.maxOf { it.ms } }
                .entries.sortedByDescending { it.value }.take(SLOWEST)
            if (slowest.isNotEmpty() && slowest.first().value >= DeckManager.SLOW_MIN_MS) {
                add(act.text("Slowest correct this timing", 17f, bold = true), top = 20, bottom = 6)
                add(act.vertical(14) {
                    background = act.cardBg()
                    slowest.forEachIndexed { i, (f, ms) ->
                        add(act.text("$f   ${DeckManager.seconds(ms)}", 16f), top = if (i == 0) 0 else 6)
                    }
                })
            }

            val notYetCount = act.decks.notYetCards(deckId).size
            if (notYetCount > 0) {
                add(act.button("Not Yet practice ($notYetCount card${if (notYetCount == 1) "" else "s"})", Tone.NOT_YET) {
                    if (practice) { if (beginTiming()) act.render() }
                    else act.replace(DrillScreen(act, deckId, practice = true))
                }, top = 24)
            }
            add(act.button("View chart") { act.replace(ChartScreen(act, deckId)) }, top = 8)
            if (!practice) {
                add(act.button("Another timing", Tone.NEUTRAL) { if (beginTiming()) act.render() }, top = 8)
            }
            add(act.button("Done", Tone.NEUTRAL) { act.pop() }, top = 8)
        })
    }

    private fun beep() {
        try {
            val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 70)
            tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 300)
            handler.postDelayed({ tg.release() }, 600)
        } catch (_: RuntimeException) {
            // Tone generator unavailable (e.g. audio busy) — silently skip.
        }
    }

    /* ---------------- lifecycle ---------------- */

    override fun onBack(): Boolean {
        if (state != State.RUNNING) return false
        act.confirm("Stop this timing?", "The timing will be discarded and not saved.", "Discard") {
            if (state == State.RUNNING) {
                handler.removeCallbacks(ticker)
                state = State.EMPTY
                engine = null
                act.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                act.pop()
            }
        }
        return true
    }

    override fun onHide() {
        handler.removeCallbacks(ticker)
        act.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private companion object { const val SLOWEST = 3 }

    // Last in the class so every property above (handler, ticker…) is initialised first.
    init { beginTiming() }
}
