package com.fluencytrainer

import android.app.AlertDialog
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val dateFmt: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

private fun safeFileName(name: String) =
    name.replace(Regex("[^A-Za-z0-9._ -]"), "_").trim().ifEmpty { "deck" }.take(60)

/* ============================== Deck list (home) ============================== */

class DeckListScreen(act: MainActivity) : Screen(act) {
    override val title = "Fluency Trainer"

    override fun actions() = listOf("About" to { act.push(AboutScreen(act)) })

    override fun createView(): View = ScrollView(act).apply {
        addView(act.vertical {
            val decks = act.decks.decks()

            act.updates.available?.let { r ->
                add(act.vertical(14) {
                    background = act.cardBg(R.color.surface, R.color.primary)
                    isClickable = true
                    setOnClickListener { act.updates.offer(r) }
                    add(act.text("Update available: ${r.version}", 16f, R.color.primary, bold = true))
                    add(act.text("Tap to download and install. Your decks and timings are kept.", 14f, R.color.text_dim), top = 2)
                }, bottom = 12)
            }

            add(act.horizontal {
                add(act.button("New deck") { act.push(DeckEditScreen(act, null)) }, w = 0, weight = 1f)
                addView(View(act), act.dp(12), 1)
                add(act.button("Import", Tone.NEUTRAL) { importDecks() }, w = 0, weight = 1f)
            }, bottom = 12)

            if (decks.isEmpty()) {
                add(act.text(
                    "No decks yet.\n\nFluency Trainer is a blank canvas: make a deck for anything you " +
                        "want to become fluent at — math facts, sight words, vocabulary, note names, " +
                        "terminology. Then do one 1-minute timing a day and watch your celeration on " +
                        "the Standard Celeration Chart.\n\nTip: \"Paste many\" in the deck editor lets " +
                        "you add a whole list at once (one card per line, front | back).",
                    15f, R.color.text_dim,
                ), top = 12)
            }

            for (d in decks) add(deckRow(d), bottom = 10)

            if (decks.isNotEmpty()) {
                add(act.button("Back up all decks and timings", Tone.NEUTRAL) { backup() }, top = 12)
            }
            add(act.text("Version ${act.updates.currentVersion()} · Check for updates", 13f, R.color.primary) {
                gravity = Gravity.CENTER
                setPadding(0, act.dp(12), 0, act.dp(12))
                setOnClickListener { act.updates.check(manual = true) }
            }, top = 16)
        })
    }

    private fun deckRow(d: Deck): View = act.vertical(14) {
        background = act.cardBg()
        isClickable = true
        isFocusable = true
        setOnClickListener { act.push(DeckDetailScreen(act, d.id)) }
        add(act.text(d.name, 18f, bold = true))
        val last = act.decks.lastSession(d.id)
        val sub = buildString {
            append("${d.cards.size} card${if (d.cards.size == 1) "" else "s"}")
            if (last != null) {
                append(" · last: ${Celeration.freq(last.correctPerMin)} correct/min, ")
                append("${Celeration.freq(last.notYetPerMin)} not yet/min")
                append(" (${Celeration.dayOf(last.startedAt).format(dateFmt)})")
            }
        }
        add(act.text(sub, 14f, R.color.text_dim), top = 4)
    }

    private fun importDecks() = act.openDocument { uri ->
        try {
            val r = act.decks.importJson(act.readText(uri))
            act.toast("Imported ${r.decks} deck(s), ${r.cards} cards" +
                if (r.sessions > 0) ", ${r.sessions} timings." else ".")
            act.render()
        } catch (e: Exception) {
            act.toast("Import failed: ${e.message ?: "unreadable file"}")
        }
    }

    private fun backup() = act.createDocument("fluency-trainer-backup.json") { uri ->
        try {
            act.writeText(uri, act.decks.exportBackup())
            act.toast("Backup saved.")
        } catch (e: Exception) {
            act.toast("Backup failed: ${e.message}")
        }
    }
}

/* ============================== Deck detail ============================== */

class DeckDetailScreen(act: MainActivity, private val deckId: Long) : Screen(act) {
    private val deck get() = act.decks.deck(deckId)
    override val title get() = deck?.name ?: "Deck"

    override fun actions() = listOf("Edit" to { act.push(DeckEditScreen(act, deckId)) })

    override fun createView(): View {
        val d = deck ?: return act.text("This deck no longer exists.")
        val sessions = act.decks.sessionsFor(d.id)
        return ScrollView(act).apply {
            addView(act.vertical {
                add(act.text("${d.cards.size} cards · ${sessions.size} timings", 15f, R.color.text_dim))
                sessions.lastOrNull()?.let { s ->
                    add(act.horizontal {
                        add(bigStat(act, Celeration.freq(s.correctPerMin), "Correct / min", R.color.correct), w = 0, weight = 1f)
                        add(bigStat(act, Celeration.freq(s.notYetPerMin), "Not Yet / min", R.color.not_yet), w = 0, weight = 1f)
                    }, top = 12)
                    add(act.text("Last timing: ${Celeration.dayOf(s.startedAt).format(dateFmt)}", 13f, R.color.text_dim) {
                        gravity = Gravity.CENTER
                    }, top = 4)
                }

                val start = act.button("Start 1-minute timing", Tone.CORRECT) { act.push(DrillScreen(act, d.id)) }
                if (d.cards.isEmpty()) {
                    start.isEnabled = false
                    start.alpha = 0.5f
                    add(act.text("Add some cards before starting a timing.", 14f, R.color.text_dim), top = 16)
                }
                add(start, top = 20, h = act.dp(64))
                add(act.button("Standard Celeration Chart") { act.push(ChartScreen(act, d.id)) }, top = 8)

                add(act.horizontal {
                    add(act.button("Export deck", Tone.NEUTRAL) { export(d) }, w = 0, weight = 1f)
                    addView(View(act), act.dp(12), 1)
                    add(act.button("Delete deck", Tone.DANGER) { delete(d) }, w = 0, weight = 1f)
                }, top = 24)

                if (d.cards.isNotEmpty()) {
                    add(act.text("Cards", 16f, bold = true), top = 24, bottom = 6)
                    val preview = d.cards.take(PREVIEW)
                    add(act.text(preview.joinToString("\n") { "${it.front}  →  ${it.back}" }, 14f, R.color.text_dim))
                    if (d.cards.size > PREVIEW) add(act.text("… and ${d.cards.size - PREVIEW} more", 14f, R.color.text_dim), top = 4)
                }
            })
        }
    }

    private fun export(d: Deck) = act.createDocument("${safeFileName(d.name)}.json") { uri ->
        try {
            act.writeText(uri, act.decks.exportDeck(d))
            act.toast("Deck exported.")
        } catch (e: Exception) {
            act.toast("Export failed: ${e.message}")
        }
    }

    private fun delete(d: Deck) = act.confirm(
        "Delete \"${d.name}\"?",
        "The deck and all of its timings will be removed. Export it first if you want to keep a copy.",
        "Delete",
    ) {
        act.decks.deleteDeck(d.id)
        act.pop()
    }

    companion object { private const val PREVIEW = 30 }
}

fun bigStat(act: MainActivity, value: String, label: String, colorRes: Int): View = act.vertical(8) {
    gravity = Gravity.CENTER_HORIZONTAL
    add(act.text(value, 44f, colorRes, bold = true) { gravity = Gravity.CENTER })
    add(act.text(label, 14f, R.color.text_dim) { gravity = Gravity.CENTER })
}

/* ============================== Deck editor ============================== */

class DeckEditScreen(act: MainActivity, private val deckId: Long?) : Screen(act) {
    private class Row(var front: String, var back: String)

    // Editor state lives here (not in the views) so the views can be rebuilt freely.
    private val original = deckId?.let { act.decks.deck(it) }
    private var name = original?.name ?: ""
    private val rows = (original?.cards ?: emptyList()).map { Row(it.front, it.back) }.toMutableList()
    private var dirty = false

    private lateinit var list: LinearLayout
    private lateinit var countView: android.widget.TextView

    override val title get() = if (deckId == null) "New deck" else "Edit deck"
    override val interceptsBack get() = true

    override fun actions() = listOf("Save" to { save() })

    override fun createView(): View = ScrollView(act).apply {
        addView(act.vertical {
            add(act.text("Deck name", 14f, R.color.text_dim))
            add(act.input("e.g. Spanish verbs, 7 times table", name).apply {
                onChange { name = it; dirty = true }
            })

            countView = act.text("", 16f, bold = true)
            add(countView, top = 20)
            add(act.text("Front is what the learner sees; back is the answer used to check.", 13f, R.color.text_dim), bottom = 8)

            list = act.vertical(0)
            add(list)
            rows.forEach { list.addView(rowView(it)) }
            updateCount()

            add(act.horizontal {
                add(act.button("+ Add card") {
                    val r = Row("", "")
                    rows += r
                    val v = rowView(r)
                    list.addView(v)
                    updateCount()
                    v.findViewWithTag<EditText>(FRONT_TAG)?.requestFocus()
                }, w = 0, weight = 1f)
                addView(View(act), act.dp(12), 1)
                add(act.button("Paste many…", Tone.NEUTRAL) { bulkAdd() }, w = 0, weight = 1f)
            }, top = 12)
            add(act.button("Save deck", Tone.CORRECT) { save() }, top = 20)
        })
    }

    private fun rowView(r: Row): View = act.horizontal {
        setPadding(0, act.dp(4), 0, act.dp(4))
        val front = act.input("Front", r.front).apply { tag = FRONT_TAG; onChange { r.front = it; dirty = true } }
        val back = act.input("Back", r.back).apply { onChange { r.back = it; dirty = true } }
        add(front, w = 0, weight = 1f)
        addView(View(act), act.dp(8), 1)
        add(back, w = 0, weight = 1f)
        val self = this
        add(act.text("✕", 20f, R.color.text_dim) {
            setPadding(act.dp(12), act.dp(8), act.dp(4), act.dp(8))
            contentDescription = "Remove card"
            setOnClickListener {
                rows.remove(r)
                list.removeView(self)
                dirty = true
                updateCount()
            }
        }, w = WRAP)
    }

    private fun updateCount() {
        countView.text = "Cards (${rows.count { it.front.isNotBlank() }})"
    }

    private fun bulkAdd() {
        val box = act.input("6 × 7 | 42\nperro | dog\nC4 | middle C", multiLine = true).apply {
            minLines = 6
            gravity = Gravity.TOP
        }
        val wrap = act.vertical(20) {
            add(act.text("One card per line. Separate front and back with  |  or a tab (also  =  or  ;  ).", 14f, R.color.text_dim), bottom = 8)
            add(box)
        }
        AlertDialog.Builder(act)
            .setTitle("Paste many cards")
            .setView(wrap)
            .setPositiveButton("Add") { _, _ ->
                val cards = DeckManager.parseBulk(box.text.toString())
                cards.forEach { c -> Row(c.front, c.back).also { rows += it; list.addView(rowView(it)) } }
                if (cards.isNotEmpty()) dirty = true
                updateCount()
                act.toast("Added ${cards.size} cards.")
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun save() {
        val cards = rows.map { Card(it.front, it.back) }
        if (name.isBlank()) { act.toast("Give the deck a name."); return }
        if (deckId == null) {
            val d = act.decks.createDeck(name, cards)
            dirty = false
            act.replace(DeckDetailScreen(act, d.id))
        } else {
            act.decks.updateDeck(deckId, name, cards)
            dirty = false
            act.pop()
        }
    }

    override fun onBack(): Boolean {
        if (!dirty) return false
        act.confirm("Discard changes?", "Your edits to this deck have not been saved.", "Discard") {
            dirty = false
            act.pop()
        }
        return true
    }

    companion object { private const val FRONT_TAG = "front" }
}

private fun EditText.onChange(block: (String) -> Unit) = addTextChangedListener(object : TextWatcher {
    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
    override fun afterTextChanged(s: Editable?) = block(s?.toString() ?: "")
})
