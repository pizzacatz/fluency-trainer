package com.fluencytrainer

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import java.time.LocalDate

/**
 * Automatic backup to a folder the learner picks once (Storage Access Framework tree; no storage
 * permission). After data changes, the full backup (every deck and timing) is written to
 * "fluency-trainer-backup.json" in that folder, plus one dated copy per day, keeping the last
 * [KEEP_DAILY] days. Writes happen on a background thread and only when the data changed.
 *
 * App data is excluded from Android's own backup (allowBackup=false), so without this a lost or
 * reset phone means a lost chart history.
 */
class BackupManager(private val ctx: Context, private val dataSnapshot: () -> String, private val hasData: () -> Boolean) {

    private val prefs = ctx.getSharedPreferences("backup", Context.MODE_PRIVATE)
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var running = false

    /** Chosen folder, or null when automatic backup is off. */
    val folder: Uri? get() = prefs.getString(KEY_TREE, null)?.let(Uri::parse)
    val lastBackupAt: Long get() = prefs.getLong(KEY_AT, 0L)
    val lastError: String? get() = prefs.getString(KEY_ERROR, null)

    /** Human-readable folder name, e.g. "Download" or "Drive › Fluency". */
    fun folderName(): String = folder?.let { uri ->
        try {
            DocumentsContract.getTreeDocumentId(uri).substringAfter(':').ifEmpty { "Selected folder" }
        } catch (_: Exception) { "Selected folder" }
    } ?: "Not set"

    /** Stores a folder returned by ACTION_OPEN_DOCUMENT_TREE and backs up immediately. */
    fun setFolder(tree: Uri, onDone: (String?) -> Unit) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            ctx.contentResolver.takePersistableUriPermission(tree, flags)
        } catch (e: SecurityException) {
            onDone("Android didn't allow access to that folder. Try another one."); return
        }
        folder?.takeIf { it != tree }?.let { old ->
            try { ctx.contentResolver.releasePersistableUriPermission(old, flags) } catch (_: Exception) {}
        }
        prefs.edit().putString(KEY_TREE, tree.toString()).remove(KEY_HASH).remove(KEY_ERROR).apply()
        runNow(force = true, onDone = onDone)
    }

    fun turnOff() {
        folder?.let { old ->
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            try { ctx.contentResolver.releasePersistableUriPermission(old, flags) } catch (_: Exception) {}
        }
        prefs.edit().remove(KEY_TREE).remove(KEY_HASH).remove(KEY_ERROR).apply()
    }

    /** Backs up if a folder is set and the data changed since the last backup. */
    fun runIfChanged() = runNow(force = false, onDone = null)

    /**
     * Writes the backup on a background thread. [onDone] runs on the main thread with null on
     * success or an error message.
     */
    fun runNow(force: Boolean, onDone: ((String?) -> Unit)?) {
        val tree = folder ?: run { onDone?.invoke("Pick a backup folder first."); return }
        // Never overwrite a good backup with an empty data set (e.g. after a damaged data file).
        if (!hasData()) { onDone?.invoke("There's nothing to back up yet."); return }
        if (running) { onDone?.invoke(null); return }
        val text = dataSnapshot() // taken on the main thread, so the data isn't changing under us
        val hash = text.hashCode()
        if (!force && prefs.getInt(KEY_HASH, 0) == hash && prefs.contains(KEY_HASH)) { onDone?.invoke(null); return }
        running = true
        Thread {
            val error = try {
                write(tree, text)
                null
            } catch (e: Exception) {
                "Backup failed: ${e.message ?: e.javaClass.simpleName}. Pick the folder again in Backup."
            }
            main.post {
                running = false
                if (error == null) {
                    prefs.edit().putInt(KEY_HASH, hash).putLong(KEY_AT, System.currentTimeMillis()).remove(KEY_ERROR).apply()
                } else {
                    prefs.edit().putString(KEY_ERROR, error).apply()
                }
                onDone?.invoke(error)
            }
        }.start()
    }

    private fun write(tree: Uri, text: String) {
        val cr = ctx.contentResolver
        val dir = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val children = listChildren(tree)

        fun writeFile(name: String) {
            val uri = children[name] ?: DocumentsContract.createDocument(cr, dir, "application/json", name)
                ?: error("couldn't create $name")
            cr.openOutputStream(uri, "wt").use { out ->
                requireNotNull(out) { "couldn't open $name" }
                out.write(text.toByteArray(Charsets.UTF_8))
            }
        }

        writeFile(FILE_NAME)
        writeFile("$DAILY_PREFIX${LocalDate.now()}.json")

        // Keep only the newest KEEP_DAILY dated copies (only files this app named).
        val dated = children.keys.filter { DAILY_NAME.matches(it) } + "$DAILY_PREFIX${LocalDate.now()}.json"
        dated.distinct().sortedDescending().drop(KEEP_DAILY).forEach { name ->
            children[name]?.let { try { DocumentsContract.deleteDocument(cr, it) } catch (_: Exception) {} }
        }
    }

    /** File name → document URI for the folder's direct children. */
    private fun listChildren(tree: Uri): Map<String, Uri> {
        val out = HashMap<String, Uri>()
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        ctx.contentResolver.query(
            childrenUri,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val name = c.getString(1) ?: continue
                out[name] = DocumentsContract.buildDocumentUriUsingTree(tree, id)
            }
        }
        return out
    }

    companion object {
        const val FILE_NAME = "fluency-trainer-backup.json"
        private const val DAILY_PREFIX = "fluency-trainer-backup-"
        private val DAILY_NAME = Regex("""fluency-trainer-backup-\d{4}-\d{2}-\d{2}\.json""")
        const val KEEP_DAILY = 7
        private const val KEY_TREE = "tree"
        private const val KEY_HASH = "hash"
        private const val KEY_AT = "at"
        private const val KEY_ERROR = "error"
    }
}
