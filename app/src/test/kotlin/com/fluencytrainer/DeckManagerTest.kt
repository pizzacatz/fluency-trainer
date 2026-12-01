package com.fluencytrainer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DeckManagerTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun parseBulkSeparators() {
        val c = DeckManager.parseBulk("6 × 7 | 42\nperro\tdog\n\n9 - 2 = 7\nlonely")
        assertEquals(listOf(Card("6 × 7", "42"), Card("perro", "dog"), Card("9 - 2", "7"), Card("lonely", "")), c)
    }

    @Test fun importAcceptsDeckArrayAndBackup() {
        val m = DeckManager(FakeStore.create(tmp.newFolder()))
        m.importJson("""{"name":"A","cards":[{"front":"1","back":"one"},{"front":"","back":"x"}]}""")
        m.importJson("""[{"name":"B","cards":[{"front":"2","back":"two"}]}]""")
        val r = m.importJson("""{"format":"fluency-trainer-backup","decks":[{"name":"C","cards":[{"front":"3","back":"3"}],
            "sessions":[{"startedAt":1700000000000,"corrects":10,"notYets":1,"durationMs":60000}]}]}""")
        assertEquals(1, r.sessions)
        assertEquals(listOf("A", "B", "C"), m.decks().map { it.name })
        assertEquals(1, m.decks()[0].cards.size)
        assertThrows(IllegalArgumentException::class.java) { m.importJson("not json") }
        assertThrows(IllegalArgumentException::class.java) { m.importJson("""{"hello":1}""") }
    }

    @Test fun bulkDeleteAndOlderDuplicates() {
        val m = DeckManager(FakeStore.create(tmp.newFolder()))
        val oldA = m.createDeck("Verbs", listOf(Card("ser", "to be")))
        Thread.sleep(5)
        val newA = m.createDeck("verbs ", listOf(Card("ser", "to be"), Card("ir", "to go")))
        val b = m.createDeck("Nouns", listOf(Card("perro", "dog")))
        m.addSession(oldA.id, 1_700_000_000_000, 10, 1, 60_000)
        m.addSession(b.id, 1_700_000_000_000, 10, 1, 60_000)

        assertEquals(setOf(oldA.id), m.olderDuplicates())
        assertEquals(1, m.sessionCount(setOf(oldA.id)))

        m.deleteDecks(setOf(oldA.id, b.id))
        assertEquals(listOf(newA.id), m.decks().map { it.id })
        assertEquals(0, m.sessionCount(setOf(oldA.id, b.id)))
        assertTrue(m.olderDuplicates().isEmpty())
    }

    /** Every deck shipped in docs/examples must import cleanly. */
    @Test fun exampleDecksImport() {
        val files = java.io.File("../docs/examples").listFiles { f -> f.extension == "json" }.orEmpty()
        assertTrue("no example decks found", files.isNotEmpty())
        for (f in files) {
            val m = DeckManager(FakeStore.create(tmp.newFolder()))
            val r = m.importJson(f.readText())
            assertEquals(f.name, 1, r.decks)
            assertTrue(f.name, r.cards >= 20)
        }
    }

    @Test fun roundTripExportImportAndPersistence() {
        val dir = tmp.newFolder()
        val m = DeckManager(FakeStore.create(dir))
        val d = m.createDeck("Verbs", listOf(Card("ser", "to be"), Card("estar", "to be (state)")))
        m.addSession(d.id, 1_700_000_000_000, 12, 3, 60_000)
        val backup = m.exportBackup()

        val m2 = DeckManager(FakeStore.create(dir)) // reload from disk
        assertEquals(1, m2.decks().size)
        assertEquals(1, m2.sessionsFor(d.id).size)

        val m3 = DeckManager(FakeStore.create(tmp.newFolder()))
        m3.importJson(backup)
        m3.importJson(m.exportDeck(d))
        assertEquals(2, m3.decks().size)
        assertEquals(d.cards, m3.decks()[0].cards)
    }
}

/** android.util.AtomicFile is a stub in JVM unit tests, so tests store to a plain file. */
object FakeStore {
    fun create(dir: java.io.File): Store = Store(object : DataFile {
        private val f = java.io.File(dir, "data.json")
        override fun read(): String? = if (f.exists()) f.readText() else null
        override fun write(text: String) = f.writeText(text)
        override fun keepCorruptCopy(text: String) {}
    })
}
