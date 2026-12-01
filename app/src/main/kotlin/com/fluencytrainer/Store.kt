package com.fluencytrainer

import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Persistence layer: a single JSON document in app-internal storage, written atomically
 * (android.util.AtomicFile keeps a backup until the new file is fully written, so a crash
 * mid-write can never corrupt the data).
 *
 * Plain JSON was chosen over Room: Room adds the androidx runtime, SQLite wrappers and an
 * annotation processor for a dataset that is a few hundred kilobytes even after years of
 * daily timings. Data lives in app-internal storage only — never on external storage or a network.
 */
class Store(private val file: DataFile) {

    val decks = mutableListOf<Deck>()
    val sessions = mutableListOf<Session>()
    private var nextId = 1L

    init { load() }

    fun newId(): Long = nextId++

    private fun load() {
        val text = file.read() ?: return // first launch: nothing stored yet
        val root = try {
            JSONObject(text)
        } catch (_: Exception) {
            // Never crash-loop on a damaged file: keep a copy for recovery and start empty.
            file.keepCorruptCopy(text)
            return
        }
        nextId = root.optLong("nextId", 1L)
        root.optJSONArray("decks")?.let { arr ->
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { decks += deckFromJson(it) }
        }
        root.optJSONArray("sessions")?.let { arr ->
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { sessions += sessionFromJson(it) }
        }
        // Defensive: never hand out an id that is already used.
        val maxId = (decks.map { it.id } + sessions.map { it.id }).maxOrNull() ?: 0L
        if (nextId <= maxId) nextId = maxId + 1
    }

    fun save() {
        val root = JSONObject()
            .put("version", 1)
            .put("nextId", nextId)
            .put("decks", JSONArray().apply { decks.forEach { put(it.toJson()) } })
            .put("sessions", JSONArray().apply { sessions.forEach { put(it.toJson()) } })
        file.write(root.toString())
    }
}

/** Where the JSON document lives. Abstracted so the Store can be unit-tested on the JVM. */
interface DataFile {
    fun read(): String?
    fun write(text: String)
    fun keepCorruptCopy(text: String)
}

/** Production storage: app-internal file written via android.util.AtomicFile. */
class AtomicDataFile(private val dir: File, name: String = "fluency_data.json") : DataFile {
    private val atomic = AtomicFile(File(dir, name))

    override fun read(): String? = try {
        String(atomic.readFully(), Charsets.UTF_8)
    } catch (_: java.io.FileNotFoundException) {
        null
    }

    override fun write(text: String) {
        val out = atomic.startWrite()
        try {
            out.write(text.toByteArray(Charsets.UTF_8))
            atomic.finishWrite(out)
        } catch (e: Exception) {
            atomic.failWrite(out)
            throw e
        }
    }

    override fun keepCorruptCopy(text: String) {
        File(dir, "fluency_data.corrupt-${System.currentTimeMillis()}.json").writeText(text)
    }
}
