package com.fluencytrainer

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * The SAFMEDS drill. READY → RUNNING (1-minute timing) → DONE (frequencies saved).
 *
 * Timing uses SystemClock.elapsedRealtime(), which is monotonic: changing the wall clock or
 * leaving the app does not pause or distort the minute. The clock never stops for a Not Yet.
 */
class DrillScreen(act: MainActivity, private val deckId: Long) : Screen(act) {

    private enum class State { READY, RUNNING, DONE }

    private var state = State.READY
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

    override val title get() = deck?.name ?: "Drill"
    override val interceptsBack get() = state == State.RUNNING

    override fun createView(): View = when (state) {
        State.READY -> readyView()
        State.RUNNING -> runningView()
        State.DONE -> doneView()
    }

    /* ---------------- READY ---------------- */

    private fun readyView(): View = ScrollView(act).apply {
        val d = deck
        addView(act.vertical(20) {
            if (d == null || d.cards.isEmpty()) {
                add(act.text("This deck has no cards yet.", 16f))
                return@vertical
            }
            add(act.text("${d.cards.size} cards, shuffled", 15f, R.color.text_dim))
            add(act.text("1-minute timing", 28f, bold = true), top = 4)
            add(act.text(
                "1.  Press Start — the minute begins immediately.\n" +
                    "2.  Look at the front and say (or do) the answer — fast.\n" +
                    "3.  Tap the card if you want to check the back.\n" +
                    "4.  Tap Correct or Not Yet. The clock keeps running either way.\n\n" +
                    "Your result is counted per minute, not as a percentage.",
                16f,
            ), top = 16)
            if (d.cards.size < 30) {
                add(act.text(
                    "Small deck: if you finish all ${d.cards.size} cards early, the timing stops there " +
                        "and your counts are scaled to per minute.",
                    14f, R.color.text_dim,
                ), top = 12)
            }
            add(act.button("Start", Tone.CORRECT) { start() }.apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            }, top = 28, h = act.dp(80))
        })
    }

    private fun start() {
        val d = deck ?: return
        if (d.cards.isEmpty()) return
        engine = DrillEngine(d.cards).also { it.start(SystemClock.elapsedRealtime()) }
        startedWallClock = System.currentTimeMillis()
        showBack = false
        state = State.RUNNING
        act.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        act.render()
        handler.post(ticker)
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
            contentDescription = "Card. Tap to check the answer."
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
        add(card, top = 12, h = 0, weight = 1f)

        add(act.horizontal {
            add(act.button("Not Yet", Tone.NOT_YET) { mark(false, it) }.apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            }, w = 0, h = MATCH, weight = 1f)
            addView(View(act), act.dp(12), 1)
            add(act.button("Correct", Tone.CORRECT) { mark(true, it) }.apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            }, w = 0, h = MATCH, weight = 1f)
        }, top = 12, h = act.dp(96))
        updateRunning()
    }

    private fun mark(correct: Boolean, v: View) {
        val e = engine ?: return
        if (state != State.RUNNING) return
        v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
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
        saved = act.decks.addSession(deckId, startedWallClock, e.corrects, e.notYets, e.elapsedMs)
        beep()
        act.render()
    }

    private fun doneView(): View = ScrollView(act).apply {
        val s = saved
        val e = engine
        addView(act.vertical(20) {
            if (s == null || e == null) return@vertical
            add(act.text("Time!", 28f, bold = true) { gravity = Gravity.CENTER })
            add(act.horizontal {
                add(bigStat(act, Celeration.freq(s.correctPerMin), "Correct / min", R.color.correct), w = 0, weight = 1f)
                add(bigStat(act, Celeration.freq(s.notYetPerMin), "Not Yet / min", R.color.not_yet), w = 0, weight = 1f)
            }, top = 16)
            val secs = s.durationMs / 1000.0
            add(act.text(
                "${s.corrects} correct and ${s.notYets} not yet in ${Celeration.trimNumber(secs, 1)} s.",
                15f, R.color.text_dim,
            ) { gravity = Gravity.CENTER }, top = 8)
            if (e.finishedDeckEarly) {
                add(act.text(
                    "You went through the whole deck before the minute was up, so the counts were " +
                        "scaled to per minute. Add more cards so the deck lasts the full minute.",
                    14f, R.color.text_dim,
                ) { gravity = Gravity.CENTER }, top = 12)
            }
            add(act.text("Saved to your chart.", 14f, R.color.text_dim) { gravity = Gravity.CENTER }, top = 8)

            add(act.button("View chart") { act.replace(ChartScreen(act, deckId)) }, top = 28)
            add(act.button("Another timing", Tone.NEUTRAL) {
                state = State.READY
                engine = null
                saved = null
                act.render()
            }, top = 8)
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
        act.confirm("Stop this timing?", "The timing will be discarded and not charted.", "Discard") {
            if (state == State.RUNNING) {
                handler.removeCallbacks(ticker)
                state = State.READY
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
}
