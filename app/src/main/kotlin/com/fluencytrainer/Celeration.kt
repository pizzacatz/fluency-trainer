package com.fluencytrainer

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * Standard Celeration Chart math.
 *
 * Celeration is the change in frequency per unit of time, expressed as a multiplier per week
 * (×2 = doubling every week, ÷2 = halving). On a semi-log chart a constant celeration is a
 * straight line, so we fit an ordinary least-squares line to log10(frequency) against
 * calendar day and convert the slope to a weekly factor: celeration = 10^(slope × 7).
 */
object Celeration {

    /** One charted day: the day's best timing (most corrects; ties broken by fewest not yets). */
    data class DayPoint(
        val day: Int,            // successive calendar day, day 0 = date of the first timing
        val date: LocalDate,
        val correct: Double,     // counts per minute
        val notYet: Double,
        val floor: Double,       // record floor of that timing (1 / counting minutes)
    )

    /** log10(y) = intercept + slope · x */
    data class Fit(val slope: Double, val intercept: Double, val n: Int, val xFrom: Double, val xTo: Double) {
        fun at(x: Double): Double = 10.0.pow(intercept + slope * x)
        /** Weekly multiplier (only meaningful when x is in calendar days). */
        val weekly: Double get() = 10.0.pow(slope * 7)
    }

    const val MIN_POINTS = 3

    fun dayOf(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate()

    /** Aggregates timings to one point per calendar day (the conventional daily-chart rule). */
    fun daily(sessions: List<Session>, zone: ZoneId = ZoneId.systemDefault()): List<DayPoint> {
        if (sessions.isEmpty()) return emptyList()
        val first = sessions.minOf { dayOf(it.startedAt, zone) }
        return sessions
            .groupBy { dayOf(it.startedAt, zone) }
            .map { (date, list) ->
                val best = list.maxWith(compareBy<Session>({ it.correctPerMin }, { -it.notYetPerMin }))
                DayPoint(
                    day = ChronoUnit.DAYS.between(first, date).toInt(),
                    date = date,
                    correct = best.correctPerMin,
                    notYet = best.notYetPerMin,
                    floor = best.recordFloor,
                )
            }
            .sortedBy { it.day }
    }

    /**
     * Least-squares fit on log10(y). Zero frequencies cannot be logged; by charting convention
     * they are plotted below the record floor and left out of the celeration line.
     * Returns null when fewer than [MIN_POINTS] non-zero points exist or all x are equal.
     */
    fun fit(xs: List<Double>, ys: List<Double>): Fit? {
        val pts = xs.zip(ys).filter { it.second > 0.0 }
        if (pts.size < MIN_POINTS) return null
        val n = pts.size.toDouble()
        val mx = pts.sumOf { it.first } / n
        val ly = pts.map { log10(it.second) }
        val my = ly.sum() / n
        var sxx = 0.0
        var sxy = 0.0
        pts.forEachIndexed { i, p ->
            val dx = p.first - mx
            sxx += dx * dx
            sxy += dx * (ly[i] - my)
        }
        if (sxx == 0.0) return null
        val slope = sxy / sxx
        return Fit(slope, my - slope * mx, pts.size, pts.first().first, pts.last().first)
    }

    fun fitCorrect(days: List<DayPoint>) = fit(days.map { it.day.toDouble() }, days.map { it.correct })
    fun fitNotYet(days: List<DayPoint>) = fit(days.map { it.day.toDouble() }, days.map { it.notYet })

    /**
     * Splits [days] into phases at the given phase-start days (each phase starts ON its day).
     * Returns one list per phase, including empty ones, so index i is phase i (0 = before the
     * first phase change).
     */
    fun splitPhases(days: List<DayPoint>, starts: List<Int>): List<List<DayPoint>> {
        val bounds = starts.sorted()
        return (0..bounds.size).map { i ->
            val from = if (i == 0) Int.MIN_VALUE else bounds[i - 1]
            val to = if (i == bounds.size) Int.MAX_VALUE else bounds[i]
            days.filter { it.day >= from && it.day < to }
        }
    }

    /**
     * Formats a multiplicative value the way Precision Teaching (and the ptvalue R package)
     * does: values ≥ 1 as "×v", values < 1 as "÷(1/v)", e.g. 1.5 → "×1.5", 0.5 → "÷2".
     * Never shows a bare fraction such as "×0.67".
     */
    fun format(value: Double, decimals: Int = 2): String {
        if (value.isNaN() || value <= 0.0 || value.isInfinite()) return "—"
        val sign = if (value >= 1.0) "×" else "÷"
        val magnitude = if (value >= 1.0) value else 1.0 / value
        return sign + trimNumber(magnitude, decimals)
    }

    /** "×1.45 per week — acceleration" style description. */
    fun describe(value: Double): String {
        val f = format(value)
        val rounded = trimNumber(if (value >= 1) value else 1 / value, 2)
        return when {
            rounded == "1" -> "$f per week (no change)"
            value > 1.0 -> "$f per week (acceleration)"
            else -> "$f per week (deceleration)"
        }
    }

    fun trimNumber(v: Double, decimals: Int = 2): String {
        val scale = 10.0.pow(decimals)
        val r = (v * scale).roundToLong() / scale
        return if (abs(r - r.roundToLong()) < 1e-9) r.roundToLong().toString()
        else r.toString().trimEnd('0').trimEnd('.')
    }

    /** Frequency for display: "42", "7.5", "0.83". */
    fun freq(v: Double): String = when {
        v >= 100 -> v.roundToLong().toString()
        v >= 10 -> trimNumber(v, 1)
        else -> trimNumber(v, 2)
    }
}
