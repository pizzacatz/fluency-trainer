package com.fluencytrainer

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.tan

/**
 * Standard Celeration Chart renderer, drawn by hand on a Canvas (no charting library).
 *
 * Geometry follows the daily per-minute SCC:
 *  - X: 140 successive calendar days (20 weeks), heavy line every 7th day (Sundays when the
 *    caller aligns day 0 to a Sunday), labelled every 14 days.
 *  - Y: multiply (log10) scale. The paper chart spans 0.001–1000; this app shows 0.1–1000
 *    (4 cycles), which covers every 1-minute timing.
 *  - Aspect is fixed so a ×2-per-week celeration line rises at the standard ~34°: on the SCC
 *    that angle is what makes celerations comparable across charts, learners and skills.
 */
class CelerationChartView(context: Context) : View(context) {

    /** A plotted value. [x] is the day (or session) index within the whole record. */
    data class Point(val x: Int, val correct: Double, val notYet: Double, val floor: Double, val info: String = "")

    /** A Not Yet practice timing: drawn as a hollow diamond, not part of any line or fit. */
    data class PracticePoint(val x: Int, val correct: Double, val info: String = "")

    var points: List<Point> = emptyList()
    var practicePoints: List<PracticePoint> = emptyList()
    /** Corrects-per-minute aim, drawn as a dashed horizontal line. */
    var aim: Double? = null
    /** Called with the tapped point's description. */
    var onTap: ((String) -> Unit)? = null
    private var selX = Float.NaN
    private var selY = Float.NaN
    var xStart = 0                       // first x shown (page offset)
    var xLabelOffset = 0                 // sessions are labelled from 1
    var xTitle = "Successive calendar days"
    /** Celeration lines, one per phase. */
    var fitsCorrect: List<Celeration.Fit> = emptyList()
    var fitsNotYet: List<Celeration.Fit> = emptyList()
    /** Phase change lines: drawn just before day/session [PhaseLine.x], labelled with the note. */
    data class PhaseLine(val x: Int, val note: String)
    var phaseLines: List<PhaseLine> = emptyList()

    fun update() { requestLayout(); invalidate() }

    /* ---------------- geometry ---------------- */

    private val padL = context.dp(40).toFloat()
    private val padR = context.dp(10).toFloat()
    private val padT = context.dp(10).toFloat()
    private val padB = context.dp(40).toFloat()

    private val plotW get() = width - padL - padR
    private val plotH get() = height - padT - padB
    private val dayW get() = plotW / X_SPAN

    private fun xOf(x: Double): Float = padL + ((x - xStart) * dayW).toFloat()
    private fun yOf(v: Double): Float {
        val c = v.coerceIn(Y_MIN, Y_MAX)
        val frac = (log10(c) - log10(Y_MIN)) / DECADES
        return (padT + plotH * (1 - frac)).toFloat()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = getDefaultSize(suggestedMinimumWidth, widthMeasureSpec)
        val pw = w - padL - padR
        val h = (pw * PLOT_H_PER_W + padT + padB).toInt()
        setMeasuredDimension(w, h)
    }

    /* ---------------- paints ---------------- */

    private val bgPaint = Paint().apply { color = context.color(R.color.chart_bg) }
    private val minor = Paint().apply { color = context.color(R.color.chart_minor); strokeWidth = context.dpF(0.6f) }
    private val major = Paint().apply { color = context.color(R.color.chart_major); strokeWidth = context.dpF(1.1f) }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.color(R.color.chart_text); textSize = context.dpF(10f)
    }
    private val title = Paint(label).apply { textSize = context.dpF(11f); textAlign = Paint.Align.CENTER }
    private val cColor = context.color(R.color.chart_correct)
    private val nColor = context.color(R.color.chart_not_yet)
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cColor; style = Paint.Style.FILL }
    private val cross = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = nColor; strokeWidth = context.dpF(1.3f); strokeCap = Paint.Cap.ROUND
    }
    private fun linePaint(c: Int, alpha: Int, w: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = c; this.alpha = alpha; style = Paint.Style.STROKE; strokeWidth = context.dpF(w)
        strokeJoin = Paint.Join.ROUND
    }
    private val cLine = linePaint(cColor, 110, 1f)
    private val nLine = linePaint(nColor, 110, 1f)
    private val cFit = linePaint(cColor, 230, 2.4f).apply { pathEffect = DashPathEffect(floatArrayOf(context.dpF(8f), context.dpF(4f)), 0f) }
    private val nFit = linePaint(nColor, 230, 2.4f).apply { pathEffect = DashPathEffect(floatArrayOf(context.dpF(8f), context.dpF(4f)), 0f) }
    private val floorPaint = Paint().apply { color = context.color(R.color.chart_text); strokeWidth = context.dpF(1.2f) }
    private val fitLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = context.dpF(11f); isFakeBoldText = true
    }

    /* ---------------- drawing ---------------- */

    override fun onDraw(canvas: Canvas) {
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
        drawGrid(canvas)

        canvas.save()
        canvas.clipRect(padL - dayW, padT - context.dp(6), padL + plotW + dayW, padT + plotH + context.dp(6))
        val visible = points.filter { it.x >= xStart && it.x <= xStart + X_SPAN }

        // Record floor: a short dash at 1 / counting-minutes for each timing.
        val half = (dayW * 0.45f).coerceAtLeast(context.dpF(2f))
        for (p in visible) {
            val y = yOf(p.floor)
            canvas.drawLine(xOf(p.x.toDouble()) - half, y, xOf(p.x.toDouble()) + half, y, floorPaint)
        }

        drawSeries(canvas, visible, { it.correct }, cLine)
        drawSeries(canvas, visible, { it.notYet }, nLine)
        aim?.let { a ->
            val y = yOf(a)
            canvas.drawLine(padL, y, padL + plotW, y, aimPaint)
            aimLabel.textAlign = Paint.Align.RIGHT
            canvas.drawText("aim ${Celeration.trimNumber(a, 1)}", padL + plotW - context.dpF(2f), y - context.dpF(4f), aimLabel)
        }
        for (f in fitsCorrect) drawFit(canvas, f, cFit, cColor)
        for (f in fitsNotYet) drawFit(canvas, f, nFit, nColor)
        drawPhaseLines(canvas)

        // Marker size tracks day width (small on a phone, larger on a tablet/landscape).
        val r = (dayW * 0.42f).coerceIn(context.dpF(1.8f), context.dpF(3.6f))
        val k = (dayW * 0.45f).coerceIn(context.dpF(2f), context.dpF(3.8f))
        for (p in visible) {
            val x = xOf(p.x.toDouble())
            val yn = yOf(plotValue(p.notYet, p.floor))
            canvas.drawLine(x - k, yn - k, x + k, yn + k, cross)
            canvas.drawLine(x - k, yn + k, x + k, yn - k, cross)
            canvas.drawCircle(x, yOf(plotValue(p.correct, p.floor)), r, dot)
        }
        val dm = (r * 1.5f).coerceAtLeast(context.dpF(3.5f))
        for (p in practicePoints) {
            if (p.x < xStart || p.x > xStart + X_SPAN) continue
            val x = xOf(p.x.toDouble())
            val y = yOf(if (p.correct > 0) p.correct else Y_MIN)
            val path = Path().apply { moveTo(x, y - dm); lineTo(x + dm, y); lineTo(x, y + dm); lineTo(x - dm, y); close() }
            canvas.drawPath(path, practicePaint)
        }
        if (!selX.isNaN()) canvas.drawCircle(selX, selY, context.dpF(9f), selPaint)
        canvas.restore()
    }

    private val aimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.color(R.color.chart_aim); style = Paint.Style.STROKE; strokeWidth = context.dpF(1.6f)
        pathEffect = DashPathEffect(floatArrayOf(context.dpF(6f), context.dpF(5f)), 0f)
    }
    private val aimLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.color(R.color.chart_aim); textSize = context.dpF(10f); isFakeBoldText = true
    }
    private val practicePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.color(R.color.chart_practice); style = Paint.Style.STROKE; strokeWidth = context.dpF(1.6f)
    }
    private val selPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.color(R.color.text); style = Paint.Style.STROKE; strokeWidth = context.dpF(1.5f)
    }

    private val phasePaint = Paint().apply { color = context.color(R.color.text); strokeWidth = context.dpF(1.5f) }
    private val phaseLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.color(R.color.text); textSize = context.dpF(10f); textAlign = Paint.Align.RIGHT
    }

    /** Solid vertical line between the last day of one phase and the first of the next. */
    private fun drawPhaseLines(c: Canvas) {
        for (p in phaseLines) {
            if (p.x <= xStart || p.x > xStart + X_SPAN) continue
            val x = xOf(p.x - 0.5)
            c.drawLine(x, padT, x, padT + plotH, phasePaint)
            if (p.note.isEmpty()) continue
            // Note written upwards along the line, just right of it, from the top.
            val maxLen = plotH - context.dpF(8f)
            var text = p.note
            while (text.length > 1 && phaseLabel.measureText(text) > maxLen) text = text.dropLast(2) + "…"
            c.save()
            c.rotate(-90f, x, padT)
            c.drawText(text, x - context.dpF(4f), padT + context.dpF(11f), phaseLabel)
            c.restore()
        }
    }

    /* ---------------- tap to inspect ---------------- */

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (onTap == null) return super.onTouchEvent(ev)
        when (ev.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> return true
            android.view.MotionEvent.ACTION_UP -> {
                // Nearest marker (regular Correct, regular Not Yet, or practice) within reach.
                data class Hit(val x: Float, val y: Float, val info: String)
                val hits = ArrayList<Hit>()
                for (p in points) if (p.x >= xStart && p.x <= xStart + X_SPAN) {
                    val x = xOf(p.x.toDouble())
                    hits += Hit(x, yOf(plotValue(p.correct, p.floor)), p.info)
                    hits += Hit(x, yOf(plotValue(p.notYet, p.floor)), p.info)
                }
                for (p in practicePoints) if (p.x >= xStart && p.x <= xStart + X_SPAN) {
                    hits += Hit(xOf(p.x.toDouble()), yOf(if (p.correct > 0) p.correct else Y_MIN), p.info)
                }
                val reach = context.dpF(28f)
                val best = hits.minByOrNull { (it.x - ev.x) * (it.x - ev.x) + (it.y - ev.y) * (it.y - ev.y) }
                if (best != null && kotlin.math.hypot(best.x - ev.x, best.y - ev.y) <= reach) {
                    selX = best.x; selY = best.y
                    onTap?.invoke(best.info)
                    invalidate()
                }
                performClick()
                return true
            }
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    /** Zero counts are charted just below the record floor (they cannot sit on a log scale). */
    private fun plotValue(v: Double, floor: Double) = if (v > 0) v else floor / BELOW_FLOOR

    private fun drawSeries(c: Canvas, pts: List<Point>, value: (Point) -> Double, paint: Paint) {
        if (pts.size < 2) return
        val path = Path()
        pts.forEachIndexed { i, p ->
            val x = xOf(p.x.toDouble())
            val y = yOf(plotValue(value(p), p.floor))
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        c.drawPath(path, paint)
    }

    private fun drawFit(c: Canvas, fit: Celeration.Fit, paint: Paint, textColor: Int) {
        val from = maxOf(fit.xFrom, xStart.toDouble())
        val to = minOf(fit.xTo, (xStart + X_SPAN).toDouble())
        if (to <= from) return
        val x1 = xOf(from); val y1 = yOf(fit.at(from))
        val x2 = xOf(to); val y2 = yOf(fit.at(to))
        c.drawLine(x1, y1, x2, y2, paint)
        fitLabel.color = textColor
        val txt = Celeration.format(fit.weekly)
        val tw = fitLabel.measureText(txt)
        val tx = (x2 + context.dpF(4f)).coerceAtMost(padL + plotW - tw)
        c.drawText(txt, tx, y2 - context.dpF(6f), fitLabel)
    }

    private fun drawGrid(c: Canvas) {
        val top = padT
        val bottom = padT + plotH
        // Vertical day lines.
        label.textAlign = Paint.Align.CENTER
        for (i in 0..X_SPAN) {
            val x = padL + i * dayW
            c.drawLine(x, top, x, bottom, if (i % 7 == 0) major else minor)
            if (i % 14 == 0) c.drawText("${xStart + i + xLabelOffset}", x, bottom + context.dpF(13f), label)
        }
        // Horizontal multiply-scale lines: 1..9 × each decade, heavy at powers of ten.
        label.textAlign = Paint.Align.RIGHT
        val firstDecade = log10(Y_MIN).toInt()
        for (d in firstDecade until firstDecade + DECADES) {
            val base = 10.0.pow(d)
            for (m in 1..9) {
                val y = yOf(m * base)
                c.drawLine(padL, y, padL + plotW, y, if (m == 1) major else minor)
                if (m == 1) c.drawText(fmtAxis(base), padL - context.dpF(5f), y + context.dpF(3.5f), label)
                else if (m == 5) c.drawText("5", padL - context.dpF(5f), y + context.dpF(3.5f), label.also { it.alpha = 140 })
                label.alpha = 255
            }
        }
        val yTop = yOf(Y_MAX)
        c.drawLine(padL, yTop, padL + plotW, yTop, major)
        c.drawText(fmtAxis(Y_MAX), padL - context.dpF(5f), yTop + context.dpF(3.5f), label)

        c.drawText(xTitle, padL + plotW / 2, bottom + context.dpF(31f), title)
    }

    private fun fmtAxis(v: Double) = if (v < 1) Celeration.trimNumber(v, 3) else v.toLong().toString()

    companion object {
        const val X_SPAN = 140
        const val Y_MIN = 0.1
        const val Y_MAX = 1000.0
        const val DECADES = 4
        private const val BELOW_FLOOR = 1.4

        /**
         * Height of one decade in day-widths so that ×2/week is drawn at 34°:
         * tan(34°) = (log10(2) · decadeH) / (7 · dayW)  ⇒  decadeH = 7·tan(34°)/log10(2) · dayW.
         */
        private val DECADE_IN_DAYS = 7 * tan(34.0 * PI / 180) / log10(2.0)
        val PLOT_H_PER_W = (DECADES * DECADE_IN_DAYS / X_SPAN).toFloat()
    }
}
