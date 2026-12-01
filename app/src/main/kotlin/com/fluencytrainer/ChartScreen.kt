package com.fluencytrainer

import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit

/**
 * Standard Celeration Chart for one deck, plus the celeration values and the list of timings.
 */
class ChartScreen(act: MainActivity, private val deckId: Long) : Screen(act) {

    private enum class Mode { DAYS, SESSIONS }

    private var mode = Mode.DAYS
    private var page: Int? = null   // null = page containing the latest data

    override val title get() = (act.decks.deck(deckId)?.name ?: "Chart")

    override fun createView(): View {
        val sessions = act.decks.sessionsFor(deckId)
        return ScrollView(act).apply {
            addView(act.vertical(12) {
                add(act.horizontal {
                    add(modeButton("Calendar days", Mode.DAYS), w = 0, weight = 1f)
                    addView(View(act), act.dp(8), 1)
                    add(modeButton("Sessions", Mode.SESSIONS), w = 0, weight = 1f)
                }, bottom = 8)

                if (sessions.isEmpty()) {
                    add(act.text("No timings yet. Do a 1-minute timing and it will appear here.", 15f, R.color.text_dim), top = 16)
                    add(emptyChart(), top = 12)
                    return@vertical
                }
                when (mode) {
                    Mode.DAYS -> daysChart(this, sessions)
                    Mode.SESSIONS -> sessionsChart(this, sessions)
                }
                timingsList(this, sessions)
            })
        }
    }

    private fun modeButton(label: String, m: Mode) =
        act.button(label, if (mode == m) Tone.PRIMARY else Tone.NEUTRAL) {
            if (mode != m) { mode = m; page = null; act.render() }
        }

    private fun legend(hasPractice: Boolean, hasAim: Boolean): CharSequence = SpannableStringBuilder().apply {
        append("Count per minute (multiply scale)   ")
        colored("●", R.color.chart_correct); append(" Correct   ")
        colored("×", R.color.chart_not_yet); append(" Not Yet   ")
        if (hasPractice) { colored("◇", R.color.chart_practice); append(" Practice (correct)   ") }
        if (hasAim) { colored("- -", R.color.chart_aim); append(" Aim   ") }
        append("— record floor")
    }

    private val aim get() = act.decks.deck(deckId)?.aim?.toDouble()

    private val whenFmt = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)

    private fun describe(s: Session): String {
        val at = java.time.Instant.ofEpochMilli(s.startedAt).atZone(java.time.ZoneId.systemDefault()).format(whenFmt)
        return (if (s.practice) "Practice · " else "") + "$at\n" +
            "${Celeration.freq(s.correctPerMin)} correct/min · ${Celeration.freq(s.notYetPerMin)} not yet/min " +
            "(${s.corrects}/${s.notYets} in ${Celeration.trimNumber(s.durationMs / 1000.0, 1)} s)" +
            (aim?.let { a -> if (s.correctPerMin >= a) " · at aim ✓" else " · aim ${a.toInt()}" } ?: "")
    }

    /** Tap-to-inspect read-out shown under the chart. */
    private fun infoBox(chart: CelerationChartView): View {
        val tv = act.text("Tap a point on the chart to see its details.", 14f, R.color.text_dim) {
            setPadding(act.dp(4), act.dp(8), act.dp(4), act.dp(4))
        }
        chart.onTap = { text -> tv.text = text; tv.setTextColor(act.color(R.color.text)) }
        return tv
    }

    private fun SpannableStringBuilder.colored(s: String, colorRes: Int) {
        val start = length
        append(s)
        setSpan(ForegroundColorSpan(act.color(colorRes)), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        setSpan(StyleSpan(Typeface.BOLD), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    private fun chartFrame(chart: CelerationChartView): View = act.vertical(6) {
        background = act.cardBg(R.color.chart_bg)
        add(chart)
    }

    private fun emptyChart() = chartFrame(CelerationChartView(act))

    /* ---------------- calendar-day chart ---------------- */

    private fun daysChart(root: LinearLayout, all: List<Session>) {
        // Practice timings are drawn as their own markers and never feed the line or celeration.
        val sessions = all.filter { !it.practice }
        val practice = all.filter { it.practice }
        // Day 0 is the Sunday on or before the first timing, so heavy week lines are Sundays,
        // as on the printed daily chart.
        val firstDate = all.minOf { Celeration.dayOf(it.startedAt) }
        val origin = firstDate.minusDays((firstDate.dayOfWeek.value % 7).toLong())
        fun dayIndex(s: Session) = ChronoUnit.DAYS.between(origin, Celeration.dayOf(s.startedAt)).toInt()

        // One point per day: that day's best regular timing.
        val best = sessions.groupBy { dayIndex(it) }
            .mapValues { (_, l) -> l.maxWith(compareBy<Session>({ it.correctPerMin }, { -it.notYetPerMin })) }
            .toSortedMap()
        val days = best.map { (day, s) ->
            Celeration.DayPoint(day, Celeration.dayOf(s.startedAt), s.correctPerMin, s.notYetPerMin, s.recordFloor)
        }
        val practiceBest = practice.groupBy { dayIndex(it) }
            .mapValues { (_, l) -> l.maxBy { it.correctPerMin } }

        val lastDay = maxOf(days.lastOrNull()?.day ?: 0, practiceBest.keys.maxOrNull() ?: 0)
        val maxPage = lastDay / CelerationChartView.X_SPAN
        val pg = (page ?: maxPage).coerceIn(0, maxPage)
        val start = pg * CelerationChartView.X_SPAN
        val inWindow = days.filter { it.day >= start && it.day < start + CelerationChartView.X_SPAN }

        // Phases: celeration is fitted separately on each side of every phase change line.
        val phases = act.decks.deck(deckId)?.phases.orEmpty()
        val phaseDays = phases.map { ChronoUnit.DAYS.between(origin, it.date).toInt() }
        val segments = Celeration.splitPhases(inWindow, phaseDays)
        val fitsC = segments.map { Celeration.fitCorrect(it) }
        val fitsN = segments.map { Celeration.fitNotYet(it) }

        val chart = CelerationChartView(act).apply {
            points = best.map { (day, s) ->
                CelerationChartView.Point(day, s.correctPerMin, s.notYetPerMin, s.recordFloor, describe(s))
            }
            practicePoints = practiceBest.map { (day, s) -> CelerationChartView.PracticePoint(day, s.correctPerMin, describe(s)) }
            xStart = start
            xTitle = "Successive calendar days"
            fitsCorrect = fitsC.filterNotNull()
            fitsNotYet = fitsN.filterNotNull()
            phaseLines = phases.zip(phaseDays) { ph, day -> CelerationChartView.PhaseLine(day, ph.note) }
            aim = this@ChartScreen.aim
        }
        root.add(act.text(legend(practice.isNotEmpty(), aim != null), 13f, R.color.text_dim), bottom = 4)
        root.add(chartFrame(chart))
        root.add(infoBox(chart))
        root.add(act.text(
            "Day 0 = ${origin.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))} (Sunday). " +
                "Best timing of each day is charted.",
            12f, R.color.text_dim,
        ), top = 4)
        if (maxPage > 0) pager(root, pg, maxPage, "Days ${start}–${start + CelerationChartView.X_SPAN - 1}")

        root.add(act.text("Celeration", 18f, bold = true), top = 16)
        val dFmt = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        segments.forEachIndexed { i, seg ->
            if (phases.isNotEmpty()) {
                // Skip phases with no data on this page, except the current (last) one.
                if (seg.isEmpty() && i != segments.lastIndex) return@forEachIndexed
                val name = if (i == 0) "Before the first phase change"
                else phases[i - 1].let { (it.note.ifEmpty { "Phase $i" }) + " (from ${it.date.format(dFmt)})" }
                root.add(act.text(name, 15f, bold = true), top = 10)
            }
            root.add(celerationRow("Correct", fitsC[i], seg.count { it.correct > 0 }, R.color.correct), top = 6)
            root.add(celerationRow("Not Yet", fitsN[i], seg.count { it.notYet > 0 }, R.color.not_yet), top = 6)
        }
        root.add(act.text(
            "Celeration is the weekly multiplier of a straight line fitted to the daily points on the " +
                "multiply scale: ×2 means doubling every week, ÷2 halving. Aim for Corrects to " +
                "accelerate (×) and Not Yets to decelerate (÷). Zero counts sit below the record " +
                "floor and are left out of the line.",
            13f, R.color.text_dim,
        ), top = 8)
        phaseSection(root, phases)
    }

    /* ---------------- phase change lines ---------------- */

    private fun phaseSection(root: LinearLayout, phases: List<Phase>) {
        root.add(act.text("Phase changes", 18f, bold = true), top = 20)
        root.add(act.text(
            "When you change what you're doing (split the deck, a new memory trick, practising " +
                "Not Yets every day), add a phase change. It draws a vertical line on the chart and " +
                "celeration is worked out separately before and after it, so you can see whether " +
                "the change helped. Long-press a phase change to delete it.",
            13f, R.color.text_dim,
        ), top = 4)
        root.add(act.button("Add phase change", Tone.NEUTRAL) { addPhase() }, top = 8)
        val fmt = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        for (ph in phases.asReversed()) {
            val label = "${ph.date.format(fmt)}   ${ph.note.ifEmpty { "(no note)" }}"
            root.add(act.text(label, 14f) {
                setPadding(act.dp(8), act.dp(8), act.dp(8), act.dp(8))
                setOnLongClickListener {
                    act.confirm("Delete this phase change?", label, "Delete") {
                        act.decks.deletePhase(deckId, ph)
                        act.render()
                    }
                    true
                }
            }, top = 4)
        }
    }

    private fun addPhase() {
        val note = act.input("What changed? e.g. Split the deck in two")
        val box = act.vertical(20) { add(note) }
        android.app.AlertDialog.Builder(act)
            .setTitle("Add phase change")
            .setMessage("The line goes before the day you choose. Timings from that day on belong to the new phase.")
            .setView(box)
            .setPositiveButton("Starts today") { _, _ ->
                savePhase(java.time.LocalDate.now(), note.text.toString())
            }
            .setNeutralButton("Pick date…") { _, _ ->
                val t = java.time.LocalDate.now()
                android.app.DatePickerDialog(act, { _, y, m, d ->
                    savePhase(java.time.LocalDate.of(y, m + 1, d), note.text.toString())
                }, t.year, t.monthValue - 1, t.dayOfMonth).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun savePhase(date: java.time.LocalDate, note: String) {
        act.decks.addPhase(deckId, date, note.trim().take(80))
        page = null
        act.render()
    }

    private fun celerationRow(name: String, fit: Celeration.Fit?, nonZero: Int, colorRes: Int): View {
        val s = SpannableStringBuilder()
        val start = s.length
        s.append("$name:  ")
        s.setSpan(ForegroundColorSpan(act.color(colorRes)), start, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        s.setSpan(StyleSpan(Typeface.BOLD), start, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (fit != null) {
            val v = s.length
            s.append(Celeration.describe(fit.weekly))
            s.setSpan(StyleSpan(Typeface.BOLD), v, v + Celeration.format(fit.weekly).length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        } else {
            val need = Celeration.MIN_POINTS
            s.append("needs $need days with a non-zero count (have $nonZero)")
        }
        return act.text(s, 16f)
    }

    /* ---------------- per-session chart ---------------- */

    private fun sessionsChart(root: LinearLayout, sessions: List<Session>) {
        val hasPractice = sessions.any { it.practice }
        val maxPage = (sessions.size - 1) / CelerationChartView.X_SPAN
        val pg = (page ?: maxPage).coerceIn(0, maxPage)
        val start = pg * CelerationChartView.X_SPAN
        val chart = CelerationChartView(act).apply {
            points = sessions.withIndex().filter { !it.value.practice }.map { (i, s) ->
                CelerationChartView.Point(i, s.correctPerMin, s.notYetPerMin, s.recordFloor, describe(s))
            }
            practicePoints = sessions.withIndex().filter { it.value.practice }.map { (i, s) ->
                CelerationChartView.PracticePoint(i, s.correctPerMin, describe(s))
            }
            xStart = start
            xLabelOffset = 1
            xTitle = "Successive timings (sessions)"
            // A phase line sits before the first timing on or after the phase date.
            phaseLines = act.decks.deck(deckId)?.phases.orEmpty().map { ph ->
                val i = sessions.indexOfFirst { !Celeration.dayOf(it.startedAt).isBefore(ph.date) }
                CelerationChartView.PhaseLine(if (i < 0) sessions.size else i, ph.note)
            }
            aim = this@ChartScreen.aim
        }
        root.add(act.text(legend(hasPractice, aim != null), 13f, R.color.text_dim), bottom = 4)
        root.add(chartFrame(chart))
        root.add(infoBox(chart))
        if (maxPage > 0) pager(root, pg, maxPage, "Timings ${start + 1}–${start + CelerationChartView.X_SPAN}")
        root.add(act.text(
            "Every timing in order, regardless of date. Celeration is a change per calendar week, " +
                "so it is calculated in the Calendar days view.",
            13f, R.color.text_dim,
        ), top = 8)
    }

    private fun pager(root: LinearLayout, pg: Int, maxPage: Int, label: String) {
        root.add(act.horizontal {
            add(act.button("◀", Tone.NEUTRAL) { page = pg - 1; act.render() }.apply { isEnabled = pg > 0 }, w = WRAP)
            add(act.text(label, 14f, R.color.text_dim) { gravity = Gravity.CENTER }, w = 0, weight = 1f)
            add(act.button("▶", Tone.NEUTRAL) { page = pg + 1; act.render() }.apply { isEnabled = pg < maxPage }, w = WRAP)
        }, top = 4)
    }

    /* ---------------- timings list ---------------- */

    private fun timingsList(root: LinearLayout, sessions: List<Session>) {
        root.add(act.text("Timings", 18f, bold = true), top = 20)
        root.add(act.text("Long-press a timing to delete it.", 13f, R.color.text_dim), bottom = 6)
        val fmt = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        for (s in sessions.asReversed()) {
            val whenText = java.time.Instant.ofEpochMilli(s.startedAt).atZone(java.time.ZoneId.systemDefault()).format(fmt)
            val line = SpannableStringBuilder().apply {
                if (s.practice) colored("Practice  ", R.color.chart_practice)
                append("$whenText\n")
                colored(Celeration.freq(s.correctPerMin), R.color.correct); append(" correct/min   ")
                colored(Celeration.freq(s.notYetPerMin), R.color.not_yet); append(" not yet/min   ")
                append("(${s.corrects}/${s.notYets} in ${Celeration.trimNumber(s.durationMs / 1000.0, 1)} s)")
            }
            root.add(act.text(line, 14f) {
                setPadding(act.dp(8), act.dp(8), act.dp(8), act.dp(8))
                setOnLongClickListener {
                    act.confirm("Delete this timing?", whenText, "Delete") {
                        act.decks.deleteSession(s.id)
                        act.render()
                    }
                    true
                }
            })
            root.add(act.divider(), h = act.dp(1))
        }
    }
}
