package com.fluencytrainer

import android.app.AlertDialog
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.ProgressBar
import android.widget.TextView
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** A published GitHub release that carries an APK asset. */
data class Release(
    val version: String,       // "1.2.3"
    val apkUrl: String,
    val size: Long,
    val sha256: String?,       // from the GitHub asset digest, when GitHub provides one
    val notes: String,
    val pageUrl: String,
)

/**
 * Network + version logic for the self-updater (no Android UI, so it is unit-testable).
 * Uses plain HttpURLConnection and org.json: no networking library.
 */
object Updater {
    const val REPO = "pizzacatz/fluency-trainer"
    const val API_LATEST = "https://api.github.com/repos/$REPO/releases/latest"
    const val RELEASES_PAGE = "https://github.com/$REPO/releases/latest"

    /** Parses the GitHub "latest release" JSON. Returns null if it has no .apk asset. */
    fun parseRelease(json: String): Release? {
        val o = JSONObject(json)
        val tag = o.optString("tag_name")
        val assets = o.optJSONArray("assets") ?: return null
        for (i in 0 until assets.length()) {
            val a = assets.optJSONObject(i) ?: continue
            if (!a.optString("name").endsWith(".apk", ignoreCase = true)) continue
            val digest = a.optString("digest").takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")
            return Release(
                version = tag.removePrefix("v"),
                apkUrl = a.optString("browser_download_url"),
                size = a.optLong("size"),
                sha256 = digest?.lowercase(),
                notes = o.optString("body").trim(),
                pageUrl = o.optString("html_url", RELEASES_PAGE),
            )
        }
        return null
    }

    /** True when [remote] is a higher dotted version than [local] ("1.10.0" > "1.9.3"). */
    fun isNewer(remote: String, local: String): Boolean {
        fun parts(v: String) = v.trim().removePrefix("v").split('.', '-', '+')
            .map { p -> p.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val r = parts(remote)
        val l = parts(local)
        for (i in 0 until maxOf(r.size, l.size)) {
            val a = r.getOrElse(i) { 0 }
            val b = l.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true // GitHub serves assets via an https redirect
            setRequestProperty("User-Agent", "FluencyTrainer-Android")
            setRequestProperty("Accept", "application/vnd.github+json")
        }

    /** Blocking; call off the main thread. */
    fun fetchLatest(): Release? {
        val c = open(API_LATEST)
        try {
            if (c.responseCode == 404) return null // no releases yet
            if (c.responseCode != 200) throw IOException("GitHub returned HTTP ${c.responseCode}")
            return parseRelease(c.inputStream.bufferedReader().use { it.readText() })
        } finally {
            c.disconnect()
        }
    }

    /**
     * Blocking download to [dest] with progress callbacks. Verifies size and, when GitHub
     * publishes one, the SHA-256 digest. Throws on failure or cancellation.
     */
    fun download(r: Release, dest: File, onProgress: (Long, Long) -> Unit, isCancelled: () -> Boolean) {
        val c = open(r.apkUrl).apply { setRequestProperty("Accept", "application/octet-stream") }
        val md = MessageDigest.getInstance("SHA-256")
        try {
            if (c.responseCode != 200) throw IOException("Download failed: HTTP ${c.responseCode}")
            val total = c.contentLengthLong.takeIf { it > 0 } ?: r.size
            var done = 0L
            c.inputStream.use { input ->
                dest.outputStream().use { out ->
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        if (isCancelled()) throw IOException("Cancelled")
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        md.update(buf, 0, n)
                        done += n
                        onProgress(done, total)
                    }
                }
            }
            if (r.size > 0 && done != r.size) throw IOException("Download incomplete ($done of ${r.size} bytes)")
            val hex = md.digest().joinToString("") { "%02x".format(it) }
            if (r.sha256 != null && hex != r.sha256) throw IOException("Checksum mismatch: the download is corrupt")
        } catch (e: Exception) {
            dest.delete()
            throw e
        } finally {
            c.disconnect()
        }
    }
}

/**
 * UI side of the self-updater: check → offer → download with progress → system installer.
 *
 * Installation goes through PackageInstaller sessions, which need no FileProvider (and so no
 * AndroidX). Android always shows its own confirmation, and only installs the update if it is
 * signed with the same key as the installed app.
 */
class UpdateManager(private val act: MainActivity) {

    /** Set by a successful check; the home screen shows a banner while it is non-null. */
    var available: Release? = null
        private set

    private val prefs = act.getSharedPreferences("updates", 0)
    var autoCheck: Boolean
        get() = prefs.getBoolean("auto", true)
        set(v) { prefs.edit().putBoolean("auto", v).apply() }

    private var checking = false
    private var pendingInstall: File? = null
    private val apkFile get() = File(act.cacheDir, "update.apk")

    fun currentVersion(): String = try {
        act.packageManager.getPackageInfo(act.packageName, 0).versionName ?: "0"
    } catch (_: Exception) {
        "0"
    }

    /** Quiet daily check on launch; shows a home-screen banner if an update exists. */
    fun autoCheckIfDue() {
        apkFile.delete() // leftover from a previous update
        if (!autoCheck) return
        val last = prefs.getLong("lastCheck", 0L)
        if (System.currentTimeMillis() - last < DAY_MS) {
            // Re-surface a previously found update without hitting the network.
            prefs.getString("availableJson", null)?.let { restoreCached(it) }
            return
        }
        check(manual = false)
    }

    private fun restoreCached(json: String) {
        val r = runCatching { Updater.parseRelease(json) }.getOrNull() ?: return
        if (Updater.isNewer(r.version, currentVersion())) available = r
    }

    fun check(manual: Boolean) {
        if (checking) return
        checking = true
        if (manual) act.toast("Checking for updates…")
        Thread {
            val result = runCatching { fetchAndCache() }
            act.runOnUiThread {
                checking = false
                if (act.isFinishing || act.isDestroyed) return@runOnUiThread
                result.onSuccess { r ->
                    available = r?.takeIf { Updater.isNewer(it.version, currentVersion()) }
                    when {
                        available != null && manual -> offer(available!!)
                        available != null -> act.refreshHome()
                        manual -> act.toast("You have the latest version (${currentVersion()}).")
                    }
                }.onFailure { e ->
                    if (manual) act.toast("Couldn't check for updates: ${e.message ?: "no connection"}")
                }
            }
        }.start()
    }

    private fun fetchAndCache(): Release? {
        val r = Updater.fetchLatest()
        prefs.edit().putLong("lastCheck", System.currentTimeMillis())
            .putString("availableJson", r?.let { toJson(it) })
            .apply()
        return r
    }

    private fun toJson(r: Release) = JSONObject()
        .put("tag_name", "v" + r.version)
        .put("body", r.notes)
        .put("html_url", r.pageUrl)
        .put("assets", org.json.JSONArray().put(JSONObject()
            .put("name", "fluency-trainer.apk")
            .put("browser_download_url", r.apkUrl)
            .put("size", r.size)
            .apply { r.sha256?.let { put("digest", "sha256:$it") } }))
        .toString()

    /** "Version X is available" dialog. */
    fun offer(r: Release) {
        val notes = r.notes.take(1500).ifBlank { "No release notes." }
        AlertDialog.Builder(act)
            .setTitle("Update available: ${r.version}")
            .setMessage("You have ${currentVersion()}. Download size: ${r.size / 1024} KB.\n\n$notes")
            .setPositiveButton("Download & install") { _, _ -> download(r) }
            .setNeutralButton("View on GitHub") { _, _ -> act.openUrl(r.pageUrl) }
            .setNegativeButton("Later", null)
            .show()
    }

    private fun download(r: Release) {
        var cancelled = false
        val bar = ProgressBar(act, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000 }
        val label = act.text("Starting…", 14f, R.color.text_dim)
        val box = act.vertical(24) { add(bar); add(label, top = 8) }
        val dialog = AlertDialog.Builder(act)
            .setTitle("Downloading ${r.version}")
            .setView(box)
            .setCancelable(false)
            .setNegativeButton("Cancel") { _, _ -> cancelled = true }
            .show()
        val dest = apkFile
        Thread {
            var lastUi = 0L
            val result = runCatching {
                Updater.download(r, dest, { done, total ->
                    val now = System.currentTimeMillis()
                    if (now - lastUi > 100 || done == total) {
                        lastUi = now
                        act.runOnUiThread {
                            if (total > 0) bar.progress = (done * 1000 / total).toInt()
                            label.text = "${done / 1024} KB of ${total / 1024} KB"
                        }
                    }
                }, { cancelled })
            }
            act.runOnUiThread {
                if (dialog.isShowing) dialog.dismiss()
                result.onSuccess { install(dest) }
                    .onFailure { e -> if (!cancelled) act.toast("Update failed: ${e.message}") }
            }
        }.start()
    }

    /** Hands the APK to the system installer, first asking for "install unknown apps" if needed. */
    fun install(file: File) {
        if (Build.VERSION.SDK_INT >= 26 && !act.packageManager.canRequestPackageInstalls()) {
            pendingInstall = file
            AlertDialog.Builder(act)
                .setTitle("Allow updates")
                .setMessage("To install updates, Android needs you to allow Fluency Trainer to " +
                    "install apps. Turn on \"Allow from this source\", then come back.")
                .setPositiveButton("Open settings") { _, _ ->
                    try {
                        act.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:${act.packageName}")))
                    } catch (_: Exception) {
                        act.toast("Open Settings › Apps › Special access › Install unknown apps.")
                    }
                }
                .setNegativeButton("Cancel") { _, _ -> pendingInstall = null; file.delete() }
                .show()
            return
        }
        try {
            val installer = act.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            params.setAppPackageName(act.packageName)
            if (Build.VERSION.SDK_INT >= 31) {
                // Updating ourselves: Android may skip the extra prompt on 12+.
                params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            val id = installer.createSession(params)
            installer.openSession(id).use { session ->
                file.inputStream().use { input ->
                    session.openWrite("base.apk", 0, file.length()).use { out ->
                        input.copyTo(out)
                        session.fsync(out)
                    }
                }
                val status = Intent(act, MainActivity::class.java).setAction(ACTION_INSTALL_STATUS)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                session.commit(PendingIntent.getActivity(act, id, status, flags).intentSender)
            }
        } catch (e: Exception) {
            act.toast("Couldn't start the installer: ${e.message}")
        } finally {
            file.delete() // the session holds its own copy now
        }
    }

    /** Called from onResume: continue an install after the user granted the permission. */
    fun onResume() {
        val f = pendingInstall ?: return
        if (Build.VERSION.SDK_INT >= 26 && act.packageManager.canRequestPackageInstalls()) {
            pendingInstall = null
            if (f.exists()) install(f)
        }
    }

    /** Result callback from PackageInstaller (delivered to MainActivity.onNewIntent). */
    fun onInstallStatus(intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirm != null) act.startActivity(confirm)
            }
            PackageInstaller.STATUS_SUCCESS -> Unit // the app is restarted as the new version
            PackageInstaller.STATUS_FAILURE_ABORTED -> act.toast("Update cancelled.")
            PackageInstaller.STATUS_FAILURE_CONFLICT,
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> act.toast(
                "Android refused the update: it is signed differently from the installed app. " +
                    "Export a backup, uninstall, then install the new version.")
            else -> act.toast("Update failed: " +
                (intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "unknown error"))
        }
    }

    companion object {
        const val ACTION_INSTALL_STATUS = "com.fluencytrainer.INSTALL_STATUS"
        private const val DAY_MS = 24L * 60 * 60 * 1000
    }
}
