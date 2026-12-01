package com.fluencytrainer

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

/*
 * Tiny programmatic-UI toolkit over platform widgets. No XML layouts, no AndroidX, no Compose:
 * this is what keeps the release APK in the tens of kilobytes instead of megabytes.
 */

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()
fun Context.dpF(v: Float): Float = v * resources.displayMetrics.density
fun Context.color(id: Int): Int = getColor(id)

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

fun Context.vertical(padding: Int = 16, block: LinearLayout.() -> Unit = {}): LinearLayout =
    LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val p = dp(padding)
        setPadding(p, p, p, p)
        block()
    }

fun Context.horizontal(block: LinearLayout.() -> Unit = {}): LinearLayout =
    LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        block()
    }

fun Context.text(
    s: CharSequence,
    sizeSp: Float = 16f,
    colorRes: Int = R.color.text,
    bold: Boolean = false,
    block: TextView.() -> Unit = {},
): TextView = TextView(this).apply {
    text = s
    setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
    setTextColor(color(colorRes))
    if (bold) typeface = Typeface.DEFAULT_BOLD
    setLineSpacing(0f, 1.15f)
    block()
}

enum class Tone { PRIMARY, CORRECT, NOT_YET, NEUTRAL, DANGER }

fun Context.button(label: String, tone: Tone = Tone.PRIMARY, onClick: (View) -> Unit): Button =
    Button(this).apply {
        text = label
        isAllCaps = false
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        val (bg, fg) = when (tone) {
            Tone.PRIMARY -> R.color.primary to R.color.on_primary
            Tone.CORRECT -> R.color.correct to R.color.on_primary
            Tone.NOT_YET -> R.color.not_yet to R.color.on_primary
            Tone.DANGER -> R.color.danger to R.color.on_primary
            Tone.NEUTRAL -> R.color.divider to R.color.text
        }
        backgroundTintList = ColorStateList.valueOf(color(bg))
        setTextColor(color(fg))
        setOnClickListener(onClick)
    }

fun Context.input(hint: String, value: String = "", multiLine: Boolean = false): EditText =
    EditText(this).apply {
        this.hint = hint
        setText(value)
        setTextColor(color(R.color.text))
        setHintTextColor(color(R.color.text_dim))
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
            (if (multiLine) InputType.TYPE_TEXT_FLAG_MULTI_LINE else 0)
        if (!multiLine) maxLines = 1
    }

/** Rounded "card" background. */
fun Context.cardBg(colorRes: Int = R.color.surface, strokeRes: Int = R.color.divider): GradientDrawable =
    GradientDrawable().apply {
        cornerRadius = dpF(12f)
        setColor(color(colorRes))
        setStroke(dp(1), color(strokeRes))
    }

fun lp(w: Int = MATCH, h: Int = WRAP, weight: Float = 0f, top: Int = 0, bottom: Int = 0, ctx: Context? = null) =
    LinearLayout.LayoutParams(w, h, weight).apply {
        if (ctx != null) {
            topMargin = ctx.dp(top)
            bottomMargin = ctx.dp(bottom)
        }
    }

fun LinearLayout.add(v: View, top: Int = 0, bottom: Int = 0, w: Int = MATCH, h: Int = WRAP, weight: Float = 0f): View {
    addView(v, lp(w, h, weight, top, bottom, context))
    return v
}

fun Context.divider(): View = View(this).apply { setBackgroundColor(color(R.color.divider)) }
