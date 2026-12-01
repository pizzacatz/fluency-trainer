package com.fluencytrainer

import android.view.View
import android.widget.ScrollView
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Automatic backup settings plus one-off backup files. */
class BackupScreen(act: MainActivity) : Screen(act) {
    override val title = "Backup"

    override fun createView(): View = ScrollView(act).apply {
        val b = act.backup
        addView(act.vertical(20) {
            add(act.text("Automatic backup", 19f, bold = true), bottom = 6)
            add(act.text(
                "Your decks and timings live only on this phone. Pick a folder once (for example " +
                    "Documents or a Google Drive folder; Android doesn't allow Download itself) and " +
                    "the app saves a full backup there " +
                    "whenever your data changes: after each timing and when you leave the app. " +
                    "It keeps ${BackupManager.FILE_NAME} plus a dated copy for each of the last " +
                    "${BackupManager.KEEP_DAILY} days.",
                15f,
            ))

            val on = b.folder != null
            add(act.text(
                if (on) "On · folder: ${b.folderName()}" else "Off",
                16f, if (on) R.color.correct else R.color.not_yet, bold = true,
            ), top = 12)
            if (on) add(act.text(lastLine(b.lastBackupAt), 14f, R.color.text_dim), top = 2)
            b.lastError?.let { add(act.text(it, 14f, R.color.danger), top = 4) }

            add(act.button(if (on) "Change folder" else "Choose backup folder") {
                act.openFolder { uri ->
                    b.setFolder(uri) { err ->
                        act.toast(err ?: "Backed up to ${b.folderName()}.")
                        act.render()
                    }
                }
            }, top = 12)
            if (on) {
                add(act.button("Back up now", Tone.NEUTRAL) {
                    b.runNow(force = true) { err -> act.toast(err ?: "Backed up."); act.render() }
                }, top = 8)
                add(act.button("Turn off automatic backup", Tone.NEUTRAL) {
                    b.turnOff(); act.render()
                }, top = 8)
            }

            add(act.text("One-off backup file", 19f, bold = true), top = 28, bottom = 6)
            add(act.text("Save every deck and timing to a file you choose, e.g. to send to another phone.", 15f))
            add(act.button("Save a backup file…", Tone.NEUTRAL) { saveFile() }, top = 8)

            add(act.text("Restoring", 19f, bold = true), top = 28, bottom = 6)
            add(act.text(
                "On the home screen tap Import and pick the backup file. Decks that already exist " +
                    "can be replaced or added as new; timings already on the phone aren't doubled up.",
                15f,
            ))
        })
    }

    private fun lastLine(at: Long): String =
        if (at == 0L) "Not backed up yet."
        else "Last backup: " + Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT))

    private fun saveFile() = act.createDocument(BackupManager.FILE_NAME) { uri ->
        try {
            act.writeText(uri, act.decks.exportBackup())
            act.toast("Backup saved.")
        } catch (e: Exception) {
            act.toast("Backup failed: ${e.message}")
        }
    }

    companion object {
        /** Short status for the home-screen button. */
        fun summary(act: MainActivity): String {
            val b = act.backup
            return when {
                b.folder == null -> "Backup · automatic backup is off"
                b.lastError != null -> "Backup · ⚠ last backup failed"
                else -> "Backup · automatic, on"
            }
        }
    }
}
