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

private const val TITLE_TAG = "deck-title"

private val dateFmt: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
private val dateTimeFmt: DateTimeFormatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)

private fun safeFileName(name: String) =
    name.replace(Regex("[^A-Za-z0-9._ -]"), "_").trim().ifEmpty { "deck" }.take(60)

/* ============================== Deck list (home) ============================== */

class DeckListScreen(act: MainActivity) : Screen(act) {

    // Bulk-delete selection mode: entered with "Select" or a long-press on a deck.
    private var selecting = false
    private val selected = linkedSetOf<Long>()
    private val rows = HashMap<Long, View>()

    override val title get() = if (selecting) "${selected.size} selected" else "Fluency Trainer"
    override val interceptsBack get() = selecting

    override fun actions(): List<Pair<String, () -> Unit>> = if (selecting) listOf(
        (if (selected.size == act.decks.decks().size) "None" else "All") to { toggleAll() },
        "Delete" to { confirmDelete() },
    ) else buildList {
        if (act.decks.decks().isNotEmpty()) add("Select" to { enterSelection(null) })
        add("About" to { act.push(AboutScreen(act)) })
    }

    override fun onBack(): Boolean {
        if (!selecting) return false
        exitSelection()
        return true
    }

    override fun createView(): View = ScrollView(act).apply {
        addView(act.vertical {
            val decks = act.decks.decks()
            rows.clear()

            if (selecting) {
                add(act.text("Tap decks to select them, then tap Delete. Back cancels.", 14f, R.color.text_dim), bottom = 8)
                val dupes = act.decks.olderDuplicates()
                if (dupes.isNotEmpty()) {
                    add(act.button("Select older duplicates (${dupes.size})", Tone.NEUTRAL) {
                        selected.clear()
                        selected += dupes
                        refreshSelection()
                    }, bottom = 4)
                    add(act.text(
                        "Selects every deck that has a newer deck with the same name, e.g. old copies " +
                            "left after re-importing updated decks. Timings belong to their own deck, " +
                            "so check the timing counts before deleting.",
                        13f, R.color.text_dim,
                    ), bottom = 12)
                }
            } else {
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
            }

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

            val nameCounts = decks.groupingBy { it.name.trim().lowercase() }.eachCount()
            for (d in decks) {
                val row = deckRow(d, duplicateName = (nameCounts[d.name.trim().lowercase()] ?: 0) > 1)
                rows[d.id] = row
                add(row, bottom = 10)
            }

            if (!selecting) {
                if (decks.isNotEmpty()) {
                    add(act.button(BackupScreen.summary(act), Tone.NEUTRAL) { act.push(BackupScreen(act)) }, top = 12)
                }
                add(act.text("Version ${act.updates.currentVersion()} · Check for updates", 13f, R.color.primary) {
                    gravity = Gravity.CENTER
                    setPadding(0, act.dp(12), 0, act.dp(12))
                    setOnClickListener { act.updates.check(manual = true) }
                }, top = 16)
            }
        })
    }

    private fun deckRow(d: Deck, duplicateName: Boolean): View = act.vertical(14) {
        isClickable = true
        isFocusable = true
        setOnClickListener {
            if (selecting) toggle(d.id) else act.push(DeckDetailScreen(act, d.id))
        }
        setOnLongClickListener {
            if (selecting) toggle(d.id) else enterSelection(d.id)
            true
        }
        add(act.text(d.name, 18f, bold = true).apply { tag = TITLE_TAG })
        val sessions = act.decks.sessionsFor(d.id)
        val last = act.decks.lastSession(d.id)
        val sub = buildString {
            append("${d.cards.size} card${if (d.cards.size == 1) "" else "s"}")
            if (selecting || duplicateName) append(" · ${sessions.size} timing${if (sessions.size == 1) "" else "s"}")
            if (last != null) {
                append(" · last: ${Celeration.freq(last.correctPerMin)} correct/min, ")
                append("${Celeration.freq(last.notYetPerMin)} not yet/min")
                append(" (${Celeration.dayOf(last.startedAt).format(dateFmt)})")
            }
            // Same-named decks (e.g. after re-importing) are told apart by when they were added.
            if (duplicateName) append(" · added ${java.time.Instant.ofEpochMilli(d.createdAt)
                .atZone(java.time.ZoneId.systemDefault()).format(dateTimeFmt)}")
        }
        add(act.text(sub, 14f, R.color.text_dim), top = 4)
        if (!selecting && d.cards.isNotEmpty()) add(habitLine(act, d.id, 14f), top = 4)
        styleRow(this, d, d.id in selected)
    }

    private fun styleRow(row: View, d: Deck, isSelected: Boolean) {
        row.background = if (isSelected) act.cardBg(R.color.surface, R.color.danger).apply { setStroke(act.dp(2), act.color(R.color.danger)) }
        else act.cardBg()
        row.findViewWithTag<android.widget.TextView>(TITLE_TAG)?.text =
            if (selecting) (if (isSelected) "☑  " else "☐  ") + d.name else d.name
    }

    private fun enterSelection(first: Long?) {
        selecting = true
        selected.clear()
        first?.let { selected += it }
        act.render()
    }

    private fun exitSelection() {
        selecting = false
        selected.clear()
        act.render()
    }

    private fun toggle(id: Long) {
        if (!selected.remove(id)) selected += id
        refreshSelection()
    }

    private fun toggleAll() {
        val all = act.decks.decks().map { it.id }
        if (selected.size == all.size) selected.clear() else { selected.clear(); selected += all }
        refreshSelection()
    }

    /** Restyles rows in place (keeps the scroll position) and updates the top bar count. */
    private fun refreshSelection() {
        for (d in act.decks.decks()) rows[d.id]?.let { styleRow(it, d, d.id in selected) }
        act.refreshChrome()
    }

    private fun confirmDelete() {
        if (selected.isEmpty()) { act.toast("Tap decks to select them first."); return }
        val ids = selected.toSet()
        val timings = act.decks.sessionCount(ids)
        val n = ids.size
        act.confirm(
            "Delete $n deck${if (n == 1) "" else "s"}?",
            "This also deletes $timings timing${if (timings == 1) "" else "s"} recorded on " +
                "${if (n == 1) "it" else "them"} and can't be undone. Save a backup first (Backup on the home " +
                "screen) if you might want them later.",
            "Delete",
        ) {
            act.decks.deleteDecks(ids)
            act.toast("Deleted $n deck${if (n == 1) "" else "s"}.")
            selecting = false
            selected.clear()
            act.render()
        }
    }

    private fun importDecks() = act.openDocument { uri ->
        val parsed = try {
            act.decks.parseImport(act.readText(uri))
        } catch (e: Exception) {
            act.toast("Import failed: ${e.message ?: "unreadable file"}")
            return@openDocument
        }
        val clash = act.decks.conflicts(parsed)
        if (clash.isEmpty()) { doImport(parsed, replace = false); return@openDocument }
        val shown = clash.take(8).joinToString("\n") { "• $it" } + if (clash.size > 8) "\n• …and ${clash.size - 8} more" else ""
        android.app.AlertDialog.Builder(act)
            .setTitle(if (clash.size == 1) "Deck already exists" else "${clash.size} decks already exist")
            .setMessage("$shown\n\nReplace their cards with the ones in this file? Their timings, " +
                "chart and Not Yet history are kept. Or add the file's decks as separate new decks.")
            .setPositiveButton("Replace cards") { _, _ -> doImport(parsed, replace = true) }
            .setNeutralButton("Add as new") { _, _ -> doImport(parsed, replace = false) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun doImport(parsed: List<org.json.JSONObject>, replace: Boolean) {
        try {
            val r = act.decks.importParsed(parsed, replace)
            val parts = buildList {
                if (r.replaced > 0) add("updated ${r.replaced} deck${if (r.replaced == 1) "" else "s"}")
                if (r.decks > 0) add("added ${r.decks} deck${if (r.decks == 1) "" else "s"}")
                add("${r.cards} cards")
                if (r.sessions > 0) add("${r.sessions} timings")
            }
            act.toast(parts.joinToString(", ").replaceFirstChar { it.uppercase() } + ".")
            act.render()
        } catch (e: Exception) {
            act.toast("Import failed: ${e.message ?: "unreadable file"}")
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
        val dm = act.decks
        val regular = dm.regularSessions(d.id)
        val practiceCount = dm.practiceSessions(d.id).size
        return ScrollView(act).apply {
            addView(act.vertical {
                add(act.text(
                    "${d.cards.size} cards · ${regular.size} timings" +
                        (if (practiceCount > 0) " · $practiceCount practice" else "") +
                        (if (dm.hasCardData(d.id)) dm.unseenCount(d.id).let { u ->
                            if (u > 0) " · $u not seen yet" else " · all cards seen"
                        } else ""),
                    15f, R.color.text_dim,
                ))
                add(habitLine(act, d.id, 15f), top = 4)

                regular.lastOrNull()?.let { s ->
                    add(act.horizontal {
                        add(bigStat(act, Celeration.freq(s.correctPerMin), "Correct / min", R.color.correct), w = 0, weight = 1f)
                        add(bigStat(act, Celeration.freq(s.notYetPerMin), "Not Yet / min", R.color.not_yet), w = 0, weight = 1f)
                    }, top = 12)
                    add(act.text("Last timing: ${Celeration.dayOf(s.startedAt).format(dateFmt)}", 13f, R.color.text_dim) {
                        gravity = Gravity.CENTER
                    }, top = 4)
                }

                // Aim and fluency.
                val aim = d.aim
                if (aim == null) {
                    add(act.text("No aim set. Tap Edit to set a target correct/min.", 14f, R.color.text_dim) {
                        gravity = Gravity.CENTER
                    }, top = 8)
                } else {
                    val atAim = dm.daysAtAim(d.id)
                    add(act.text(
                        when {
                            atAim >= DeckManager.FLUENT_DAYS -> "Aim $aim/min · Fluent ✓ ($atAim days in a row at aim)"
                            atAim > 0 -> "Aim $aim/min · at aim $atAim of ${DeckManager.FLUENT_DAYS} days needed"
                            else -> "Aim $aim correct/min"
                        },
                        15f, if (atAim >= DeckManager.FLUENT_DAYS) R.color.correct else R.color.text, bold = true,
                    ) { gravity = Gravity.CENTER }, top = 10)
                }

                // Learn first (memory), then timings (fluency).
                val learn = dm.learnSummary(d.id)
                if (learn.total > 0) {
                    add(learnProgress(act, learn), top = 16)
                    val how = when (dm.learnMode(d.id)) {
                        LearnMode.BUTTONS -> "tap the answer"
                        LearnMode.NUMERIC -> "type the number"
                        LearnMode.CHOICE -> "pick, then recall"
                    }
                    val label = if (learn.ready) "Learn ($how)" else "Learn: next ${minOf(Learn.BATCH, learn.unlearned)} cards ($how)"
                    add(act.button(label, if (learn.ready) Tone.NEUTRAL else Tone.PRIMARY) { act.push(LearnScreen(act, d.id)) },
                        top = 8, h = act.dp(if (learn.ready) 48 else 64))
                }

                val start = act.button("Start 1-minute timing", Tone.CORRECT) { act.push(DrillScreen(act, d.id)) }
                if (d.cards.isEmpty()) {
                    start.isEnabled = false
                    start.alpha = 0.5f
                    add(act.text("Add some cards before starting a timing.", 14f, R.color.text_dim), top = 16)
                }
                add(start, top = if (learn.total > 0) 8 else 20, h = act.dp(64))

                // Not Yet practice.
                val notYets = dm.notYetCards(d.id)
                val practiceBtn = act.button(
                    if (notYets.isEmpty()) "Not Yet practice" else "Not Yet practice (${notYets.size} card${if (notYets.size == 1) "" else "s"})",
                    Tone.NOT_YET,
                ) { act.push(DrillScreen(act, d.id, practice = true)) }
                if (notYets.isEmpty()) { practiceBtn.isEnabled = false; practiceBtn.alpha = 0.5f }
                add(practiceBtn, top = 8)
                add(act.text(
                    if (!dm.hasCardData(d.id)) "Not Yet cards appear after your first timing in this version."
                    else if (notYets.isEmpty()) "No Not Yet cards: every card has 25% or fewer Not Yets in its last 5 answers."
                    else "Drills only cards with more than 25% Not Yets in their last 5 answers. Practice is " +
                        "compared with your aim but doesn't change a card's Not Yet status.",
                    13f, R.color.text_dim,
                ), top = 4)

                add(act.button("Standard Celeration Chart") { act.push(ChartScreen(act, d.id)) }, top = 12)

                val hardest = dm.hardestCards(d.id, HARDEST)
                if (hardest.isNotEmpty()) {
                    add(act.button("Make a deck of the ${hardest.size} hardest cards", Tone.NEUTRAL) { makeHardest(d, hardest) }, top = 8)
                }

                add(act.horizontal {
                    add(act.button("Export deck", Tone.NEUTRAL) { export(d) }, w = 0, weight = 1f)
                    addView(View(act), act.dp(12), 1)
                    add(act.button("Delete deck", Tone.DANGER) { delete(d) }, w = 0, weight = 1f)
                }, top = 24)

                if (notYets.isNotEmpty()) {
                    add(act.text("Not Yet cards (${notYets.size})", 16f, bold = true), top = 24, bottom = 6)
                    add(act.text(notYets.joinToString("\n") { st ->
                        "${st.card.front}  →  ${st.card.back}   (${st.notYetsRecent}/${st.recent.size} Not Yet)"
                    }, 14f, R.color.not_yet))
                }

                val slow = dm.slowCards(d.id)
                val typical = dm.typicalMs(d.id)
                if (typical != null) {
                    add(act.text("Slow cards (${slow.size})", 16f, bold = true), top = 24, bottom = 2)
                    add(act.text(
                        "Typical time per correct card: ${DeckManager.seconds(typical)}. A card is slow when " +
                            "you get it right but it usually takes at least twice that (and over " +
                            "${DeckManager.seconds(DeckManager.SLOW_MIN_MS)}). Knowing it but having to " +
                            "think isn't fluent yet. Slow cards go into the hardest-cards deck too.",
                        13f, R.color.text_dim,
                    ), bottom = 6)
                    if (slow.isNotEmpty()) add(act.text(slow.joinToString("\n") { st ->
                        "${st.card.front}  →  ${st.card.back}   (${DeckManager.seconds(st.typicalMs ?: 0)})"
                    }, 14f, R.color.primary))
                }

                if (d.cards.isNotEmpty()) {
                    add(act.text("Cards", 16f, bold = true), top = 24, bottom = 6)
                    val preview = d.cards.take(PREVIEW)
                    add(act.text(preview.joinToString("\n") { "${it.front}  →  ${it.back}" }, 14f, R.color.text_dim))
                    if (d.cards.size > PREVIEW) add(act.text("… and ${d.cards.size - PREVIEW} more", 14f, R.color.text_dim), top = 4)
                }
            })
        }
    }

    private fun makeHardest(d: Deck, cards: List<Card>) {
        val name = "${d.name} – hardest ${cards.size}"
        act.confirm(
            "Make \"$name\"?",
            "Creates a new deck from the ${cards.size} cards you've marked Not Yet most often " +
                "(by their last 5 answers, then overall), then your slowest cards. It gets its own " +
                "chart; this deck is unchanged.",
            "Create",
        ) {
            val nd = act.decks.createDeck(name, cards, d.aim)
            act.push(DeckDetailScreen(act, nd.id))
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

    companion object {
        private const val PREVIEW = 30
        private const val HARDEST = 20
    }
}

/** "✓ Timed today · 5-day streak" / "Not timed today · 3-day streak" for a deck. */
fun habitLine(act: MainActivity, deckId: Long, size: Float): View {
    val today = act.decks.timedToday(deckId)
    val streak = act.decks.streak(deckId)
    val text = buildString {
        append(if (today) "✓ Timed today" else "○ Not timed today")
        if (streak > 1) append(" · 🔥 $streak-day streak")
    }
    return act.text(text, size, if (today) R.color.correct else R.color.not_yet)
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
    private var aimText = original?.aim?.toString() ?: ""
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
            val aimInput = act.input("e.g. 60", aimText).apply {
                inputType = android.text.InputType.TYPE_CLASS_NUMBER
                onChange { aimText = it; dirty = true }
            }
            add(act.input("e.g. Spanish verbs, 7 times table", name).apply {
                onChange {
                    name = it; dirty = true
                    // "(aim 45)" in the name sets the aim, live.
                    DeckManager.aimFromName(it)?.let { a ->
                        if (aimInput.text.toString() != a.toString()) aimInput.setText(a.toString())
                    }
                }
            })

            add(act.text("Aim (correct per minute, optional)", 14f, R.color.text_dim), top = 16)
            add(aimInput)
            add(act.text(
                "Tip: put \"(aim 45)\" in the deck name and the aim follows it automatically. The deck " +
                    "counts as fluent after ${DeckManager.FLUENT_DAYS} days in a row at or above the aim.",
                13f, R.color.text_dim,
            ))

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
        val aim = aimText.trim().toIntOrNull()?.takeIf { it > 0 }
        if (aimText.isNotBlank() && aim == null) { act.toast("Aim must be a whole number above 0, or blank."); return }
        if (deckId == null) {
            val d = act.decks.createDeck(name, cards, aim)
            dirty = false
            act.replace(DeckDetailScreen(act, d.id))
        } else {
            act.decks.updateDeck(deckId, name, cards, aim)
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
