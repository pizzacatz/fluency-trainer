package com.fluencytrainer

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher

/** A full-screen page. Screens build plain Views and are kept on a simple back stack. */
abstract class Screen(val act: MainActivity) {
    abstract val title: String
    /** Top-bar text actions (label → handler). */
    open fun actions(): List<Pair<String, () -> Unit>> = emptyList()
    abstract fun createView(): View
    open fun onHide() {}
    /** Return true to consume the back gesture (e.g. confirm before discarding a timing). */
    open fun onBack(): Boolean = false
    open val interceptsBack: Boolean get() = false
}

/**
 * Single activity hosting all screens. Uses only framework APIs (android.app.Activity — not
 * AppCompat) so the APK carries no AndroidX code at all.
 */
class MainActivity : Activity() {

    lateinit var decks: DeckManager
        private set
    lateinit var updates: UpdateManager
        private set
    lateinit var backup: BackupManager
        private set

    private val stack = ArrayList<Screen>()
    private lateinit var titleView: TextView
    private lateinit var backView: TextView
    private lateinit var actionsBar: LinearLayout
    private lateinit var content: FrameLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        decks = DeckManager(Store(AtomicDataFile(filesDir)))
        updates = UpdateManager(this)
        backup = BackupManager(this, { decks.exportBackup(withTime = false) }, { decks.hasData() })
        setContentView(buildChrome())
        setupEdgeToEdge() // after setContentView: the insets controller needs the decor view
        push(DeckListScreen(this))
        handleIntent(intent)
        updates.autoCheckIfDue()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.action == UpdateManager.ACTION_INSTALL_STATUS) updates.onInstallStatus(intent)
    }

    override fun onResume() {
        super.onResume()
        updates.onResume()
    }

    override fun onStop() {
        super.onStop()
        backup.runIfChanged() // leaving the app: save any changes to the backup folder
    }

    /** Re-renders the home screen if it is showing (e.g. to show the update banner). */
    fun refreshHome() {
        if (stack.size == 1) render()
    }

    /* ---------------- navigation ---------------- */

    fun push(screen: Screen) {
        stack.lastOrNull()?.onHide()
        stack += screen
        render()
    }

    fun pop() {
        if (stack.size <= 1) { finish(); return }
        stack.removeAt(stack.lastIndex).onHide()
        render()
    }

    /** Replaces the top screen (e.g. Drill → Chart without stacking). */
    fun replace(screen: Screen) {
        stack.removeAt(stack.lastIndex).onHide()
        stack += screen
        render()
    }

    /** Re-renders the current screen (after data changes or when it wants new top-bar actions). */
    fun render() {
        refreshChrome()
        content.removeAllViews()
        content.addView(stack.last().createView(), FrameLayout.LayoutParams(MATCH, MATCH))
    }

    /** Updates only the top bar (title, back arrow, actions), keeping the content and its scroll. */
    fun refreshChrome() {
        val s = stack.last()
        titleView.text = s.title
        backView.visibility = if (stack.size > 1 || s.interceptsBack) View.VISIBLE else View.GONE
        actionsBar.removeAllViews()
        for ((label, action) in s.actions()) {
            actionsBar.addView(barText(label).apply { setOnClickListener { action() } })
        }
        updateBackCallback()
    }

    private fun handleBack() {
        val top = stack.lastOrNull() ?: return
        if (top.onBack()) return
        pop()
    }

    /* Back handling: Android 13+ predictive back (onBackPressed is not called when targeting
       API 36), with the classic callback below that. The callback is registered only when
       there is somewhere to go back to, so the system "back to home" animation still works. */
    private var backCallback: Any? = null

    fun updateBackCallback() {
        if (Build.VERSION.SDK_INT < 33) return
        val want = stack.size > 1 || stack.lastOrNull()?.interceptsBack == true
        val registered = backCallback != null
        if (want && !registered) {
            val cb = OnBackInvokedCallback { handleBack() }
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb)
            backCallback = cb
        } else if (!want && registered) {
            onBackInvokedDispatcher.unregisterOnBackInvokedCallback(backCallback as OnBackInvokedCallback)
            backCallback = null
        }
    }

    @Deprecated("Used below API 33 only")
    override fun onBackPressed() {
        if (stack.size > 1 || stack.lastOrNull()?.interceptsBack == true) handleBack()
        else @Suppress("DEPRECATION") super.onBackPressed()
    }

    /* ---------------- Storage Access Framework ---------------- */

    private var pendingOpen: ((Uri) -> Unit)? = null
    private var pendingCreate: ((Uri) -> Unit)? = null
    private var pendingTree: ((Uri) -> Unit)? = null

    /** System folder picker (for the automatic backup folder). */
    fun openFolder(onPicked: (Uri) -> Unit) {
        pendingTree = onPicked
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            )
        }
        startForResult(i, REQ_TREE)
    }

    /** System file picker for reading — no storage permission needed. */
    fun openDocument(onPicked: (Uri) -> Unit) {
        pendingOpen = onPicked
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*" // many file managers label .json as octet-stream or text/plain
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "text/plain", "application/octet-stream"))
        }
        startForResult(i, REQ_OPEN)
    }

    /** System "save as" dialog for writing. */
    fun createDocument(suggestedName: String, onPicked: (Uri) -> Unit) {
        pendingCreate = onPicked
        val i = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, suggestedName)
        }
        startForResult(i, REQ_CREATE)
    }

    @Suppress("DEPRECATION")
    private fun startForResult(i: Intent, req: Int) {
        try {
            startActivityForResult(i, req)
        } catch (_: Exception) {
            toast("No file picker is available on this device.")
        }
    }

    @Deprecated("Platform API; AndroidX Activity Result is deliberately not used")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        val cb = when (requestCode) {
            REQ_OPEN -> pendingOpen.also { pendingOpen = null }
            REQ_CREATE -> pendingCreate.also { pendingCreate = null }
            REQ_TREE -> pendingTree.also { pendingTree = null }
            else -> null
        }
        if (resultCode == RESULT_OK && uri != null) cb?.invoke(uri)
    }

    fun readText(uri: Uri): String {
        contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "Could not open the file." }
            val bytes = input.readBytes()
            require(bytes.size <= MAX_IMPORT_BYTES) { "File is too large to be a deck." }
            return String(bytes, Charsets.UTF_8)
        }
    }

    fun writeText(uri: Uri, text: String) {
        contentResolver.openOutputStream(uri, "wt").use { out ->
            requireNotNull(out) { "Could not write the file." }
            out.write(text.toByteArray(Charsets.UTF_8))
        }
    }

    /* ---------------- links ---------------- */

    fun openUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
            toast("No browser found. Visit $url")
        }
    }

    /* ---------------- helpers ---------------- */

    fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()

    fun confirm(title: String, message: String, yes: String, onYes: () -> Unit) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(yes) { _, _ -> onYes() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun barText(label: String) = TextView(this).apply {
        text = label
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        setTextColor(color(R.color.primary))
        typeface = Typeface.DEFAULT_BOLD
        setPadding(dp(12), dp(12), dp(12), dp(12))
        background = selectableBackground()
        isClickable = true
    }

    private fun selectableBackground() = obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground))
        .let { a -> a.getDrawable(0).also { a.recycle() } }

    private fun buildChrome(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(color(R.color.bg))
        }
        val bar = horizontal {
            setPadding(dp(4), dp(4), dp(4), dp(4))
            setBackgroundColor(color(R.color.surface))
        }
        backView = barText("←").apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            contentDescription = "Back"
            setOnClickListener { handleBack() }
        }
        titleView = text("", 20f, bold = true) {
            setPadding(dp(12), 0, 0, 0)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        actionsBar = horizontal { gravity = Gravity.END or Gravity.CENTER_VERTICAL }
        bar.addView(backView)
        bar.addView(titleView, LinearLayout.LayoutParams(0, WRAP, 1f))
        bar.addView(actionsBar)
        root.addView(bar, LinearLayout.LayoutParams(MATCH, WRAP))
        root.addView(divider(), LinearLayout.LayoutParams(MATCH, dp(1)))
        content = FrameLayout(this)
        root.addView(content, LinearLayout.LayoutParams(MATCH, 0, 1f))

        // Edge-to-edge: pad the whole UI by the system bars (and the keyboard when open).
        root.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                val ime = insets.getInsets(WindowInsets.Type.ime())
                v.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
            } else {
                @Suppress("DEPRECATION")
                v.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
            }
            insets
        }
        return root
    }

    /** Always-dark app: transparent bars with light icons, content drawn edge to edge. */
    private fun setupEdgeToEdge() {
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.setSystemBarsAppearance(0,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS)
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
    }

    companion object {
        private const val REQ_OPEN = 41
        private const val REQ_CREATE = 42
        private const val REQ_TREE = 43
        private const val MAX_IMPORT_BYTES = 10 * 1024 * 1024
    }
}
