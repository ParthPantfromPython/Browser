package app.swapapps.browser

import android.app.Activity
import android.app.role.RoleManager
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONArray

class MainActivity : Activity() {
    private lateinit var address: EditText
    private lateinit var browser: WebView
    private lateinit var homePanel: ScrollView
    private lateinit var progress: ProgressBar
    private lateinit var bookmarkButton: TextView
    private lateinit var bookmarkList: LinearLayout
    private val bookmarks = mutableListOf<String>()
    private val history = mutableListOf<String>()
    private var currentUrl = ""
    private var desktopMode = false
    private var mobileUserAgent = ""
    private val page = Color.rgb(246, 247, 252)
    private val ink = Color.rgb(31, 35, 52)
    private val muted = Color.rgb(123, 127, 146)
    private val purple = Color.rgb(99, 87, 224)
    private val prefs by lazy { getSharedPreferences("swap_browser_v2", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = page
        window.navigationBarColor = page
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        loadBookmarks()
        loadHistory()
        buildScreen()
        val incoming = intent?.data
        if (incoming != null && (incoming.scheme == "http" || incoming.scheme == "https")) openUrl(incoming.toString())
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun shape(color: Int, radius: Int = 18, stroke: Int = 0) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        if (stroke != 0) setStroke(dp(1), stroke)
    }

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        includeFontPadding = true
    }

    private fun pill(value: String, filled: Boolean = false, click: () -> Unit) = TextView(this).apply {
        text = value
        textSize = 12f
        setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER
        setTextColor(if (filled) Color.WHITE else purple)
        background = shape(if (filled) purple else Color.rgb(237, 236, 255), 14)
        setPadding(dp(13), dp(10), dp(13), dp(10))
        setOnClickListener { click() }
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(17), dp(13), dp(17), dp(10))
            setBackgroundColor(page)
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        brand.addView(text("BROWSER", 12f, purple, true))
        brand.addView(text("A cleaner way to explore", 11f, muted))
        top.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(pill("Make default") { requestDefaultBrowser() })
        root.addView(top)

        val addressRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = shape(Color.WHITE, 18, Color.rgb(230, 231, 240))
            setPadding(dp(11), 0, dp(5), 0)
        }
        addressRow.addView(text("⌕", 23f, muted, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(3), 0, dp(7), 0)
        })
        address = EditText(this).apply {
            hint = "Search or enter website"
            textSize = 14f
            setTextColor(ink)
            setHintTextColor(Color.rgb(162, 165, 181))
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_GO
            background = null
            setPadding(0, dp(13), 0, dp(13))
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) { navigate(); true } else false
            }
        }
        addressRow.addView(address, LinearLayout.LayoutParams(0, -2, 1f))
        bookmarkButton = text("☆", 24f, purple, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setOnClickListener { toggleBookmark() }
        }
        addressRow.addView(bookmarkButton)
        addressRow.addView(pill("Go", true) { navigate() }.apply { setPadding(dp(15), dp(10), dp(15), dp(10)) })
        root.addView(addressRow, LinearLayout.LayoutParams(-1, dp(53)).apply { topMargin = dp(15) })

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            progressTintList = ColorStateList.valueOf(purple)
            progressBackgroundTintList = ColorStateList.valueOf(Color.rgb(230, 229, 245))
            visibility = View.GONE
        }
        root.addView(progress, LinearLayout.LayoutParams(-1, dp(3)))

        val frame = FrameLayout(this)
        homePanel = buildHome()
        browser = WebView(this).apply {
            visibility = View.GONE
            setBackgroundColor(Color.WHITE)
            mobileUserAgent = settings.userAgentString
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadsImagesAutomatically = true
            settings.safeBrowsingEnabled = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val uri = request?.url ?: return false
                    return if (uri.scheme == "http" || uri.scheme == "https") false else {
                        try { startActivity(Intent(Intent.ACTION_VIEW, uri)); true } catch (_: Exception) { true }
                    }
                }
                override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                    currentUrl = url.orEmpty()
                    address.setText(currentUrl)
                    bookmarkButton.text = if (bookmarks.contains(currentUrl)) "★" else "☆"
                    this@MainActivity.progress.visibility = View.VISIBLE
                    this@MainActivity.progress.progress = 8
                }
                override fun onPageFinished(view: WebView?, url: String?) {
                    currentUrl = url.orEmpty()
                    if (currentUrl.startsWith("http")) { history.remove(currentUrl); history.add(0, currentUrl); while (history.size > 40) history.removeAt(history.lastIndex); saveHistory() }
                    address.setText(currentUrl)
                    bookmarkButton.text = if (bookmarks.contains(currentUrl)) "★" else "☆"
                    this@MainActivity.progress.progress = 100
                    this@MainActivity.progress.postDelayed({ this@MainActivity.progress.visibility = View.GONE }, 180)
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    this@MainActivity.progress.progress = newProgress
                    this@MainActivity.progress.visibility = if (newProgress >= 100) View.GONE else View.VISIBLE
                }
            }
            setDownloadListener { url, _, _, _, _ ->
                try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                catch (_: Exception) { android.widget.Toast.makeText(this@MainActivity, "No app can open this link.", android.widget.Toast.LENGTH_SHORT).show() }
            }
        }
        frame.addView(homePanel, FrameLayout.LayoutParams(-1, -1))
        frame.addView(browser, FrameLayout.LayoutParams(-1, -1))
        root.addView(frame, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(8) })

        val dock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = shape(Color.WHITE, 20, Color.rgb(232, 233, 241))
            setPadding(dp(5), dp(7), dp(5), dp(7))
        }
        listOf("‹  Back", "›  Forward", "⌂  Home", "⋯  Menu").forEachIndexed { index, title ->
            dock.addView(text(title, 12f, if (index == 2) purple else muted, true).apply {
                gravity = Gravity.CENTER
                setPadding(dp(7), dp(9), dp(7), dp(9))
                setOnClickListener {
                    when (index) {
                        0 -> if (browser.visibility == View.VISIBLE && browser.canGoBack()) browser.goBack()
                        1 -> if (browser.visibility == View.VISIBLE && browser.canGoForward()) browser.goForward()
                        2 -> showHome()
                        3 -> showMenu()
                    }
                }
            }, LinearLayout.LayoutParams(0, -2, 1f))
        }
        root.addView(dock, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        setContentView(root)
    }

    private fun buildHome(): ScrollView {
        val scroll = ScrollView(this).apply { isFillViewport = true; clipToPadding = false }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(10), 0, dp(16))
        }
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = shape(Color.rgb(232, 231, 255), 26)
            setPadding(dp(20), dp(22), dp(20), dp(22))
        }
        hero.addView(text("THE WEB,\\nAT YOUR PACE.", 27f, ink, true))
        hero.addView(text("Search, discover and return to the things you love.", 14f, Color.rgb(83, 84, 111)).apply {
            setPadding(0, dp(10), 0, dp(17))
        })
        hero.addView(pill("Start searching  →", true) {
            address.requestFocus()
            val imm = getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
            imm.showSoftInput(address, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
        }.apply { gravity = Gravity.START })
        content.addView(hero)

        content.addView(text("QUICK ACCESS", 11f, muted, true).apply { setPadding(dp(2), dp(23), 0, dp(10)) })
        val shortcuts = listOf(
            Triple("G", "Google", "https://www.google.com"),
            Triple("▶", "YouTube", "https://m.youtube.com"),
            Triple("W", "Wikipedia", "https://www.wikipedia.org"),
            Triple("⌘", "GitHub", "https://github.com")
        )
        shortcuts.chunked(2).forEach { pair ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEach { item ->
                val tile = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = shape(Color.WHITE, 17, Color.rgb(232, 233, 241))
                    setPadding(dp(14), dp(14), dp(10), dp(14))
                    setOnClickListener { openUrl(item.third) }
                }
                tile.addView(text(item.first, 18f, purple, true).apply {
                    gravity = Gravity.CENTER
                    background = shape(Color.rgb(237, 236, 255), 12)
                    setPadding(dp(9), dp(7), dp(9), dp(7))
                })
                tile.addView(text(item.second, 13f, ink, true).apply { setPadding(dp(10), 0, 0, 0) })
                row.addView(tile, LinearLayout.LayoutParams(0, dp(62), 1f).apply {
                    marginEnd = dp(6)
                    bottomMargin = dp(8)
                })
            }
            content.addView(row)
        }

        val bookmarkHeader = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        bookmarkHeader.addView(text("BOOKMARKS", 11f, muted, true), LinearLayout.LayoutParams(0, -2, 1f))
        bookmarkHeader.addView(text("Tap a saved site to open", 10f, muted))
        content.addView(bookmarkHeader, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16); bottomMargin = dp(9) })
        bookmarkList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(bookmarkList)
        renderBookmarks()
        scroll.addView(content)
        return scroll
    }

    private fun renderBookmarks() {
        if (!::bookmarkList.isInitialized) return
        bookmarkList.removeAllViews()
        if (bookmarks.isEmpty()) {
            bookmarkList.addView(text("Your saved sites will appear here. Tap ☆ while browsing to save one.", 12f, muted).apply {
                background = shape(Color.WHITE, 16, Color.rgb(232, 233, 241))
                setPadding(dp(15), dp(16), dp(15), dp(16))
            })
            return
        }
        bookmarks.forEach { url ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = shape(Color.WHITE, 15, Color.rgb(232, 233, 241))
                setPadding(dp(13), dp(11), dp(13), dp(11))
                setOnClickListener { openUrl(url) }
                setOnLongClickListener {
                    bookmarks.remove(url)
                    saveBookmarks()
                    renderBookmarks()
                    true
                }
            }
            row.addView(text("★", 16f, purple, true))
            row.addView(text(Uri.parse(url).host ?: url, 13f, ink, true), LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(10) })
            row.addView(text("↗", 15f, muted))
            bookmarkList.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(7) })
        }
    }

    private fun navigate() {
        val value = address.text.toString().trim()
        if (value.isBlank()) return
        val target = when {
            value.startsWith("https://", true) || value.startsWith("http://", true) -> value
            value.contains(" ") || !value.contains(".") -> "https://www.google.com/search?q=" + Uri.encode(value)
            else -> "https://" + value
        }
        openUrl(target)
    }

    private fun openUrl(url: String) {
        currentUrl = url
        homePanel.visibility = View.GONE
        browser.visibility = View.VISIBLE
        browser.loadUrl(url)
    }

    private fun showHome() {
        browser.stopLoading()
        browser.visibility = View.GONE
        homePanel.visibility = View.VISIBLE
        this@MainActivity.progress.visibility = View.GONE
        address.setText("")
        currentUrl = ""
        bookmarkButton.text = "☆"
        renderBookmarks()
    }

    private fun toggleBookmark() {
        val url = if (browser.visibility == View.VISIBLE) browser.url.orEmpty() else ""
        if (url.isBlank()) {
            android.widget.Toast.makeText(this, "Open a site first to bookmark it.", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        if (bookmarks.contains(url)) {
            bookmarks.remove(url)
            android.widget.Toast.makeText(this, "Bookmark removed", android.widget.Toast.LENGTH_SHORT).show()
        } else {
            bookmarks.add(0, url)
            android.widget.Toast.makeText(this, "Bookmark saved", android.widget.Toast.LENGTH_SHORT).show()
        }
        saveBookmarks()
        bookmarkButton.text = if (bookmarks.contains(url)) "★" else "☆"
        renderBookmarks()
    }

    private fun showMenu() {
        val items = arrayOf("Reload page", "Find in page", "Desktop site", "Increase text size", "Decrease text size", "Share current page", "Browsing history", "Clear history", "Make default browser", "Clear browsing cache", "About Browser")
        android.app.AlertDialog.Builder(this)
            .setTitle("Browser menu")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> if (browser.visibility == View.VISIBLE) browser.reload()
                    1 -> findInPage()
                    2 -> toggleDesktopMode()
                    3 -> browser.settings.textZoom = (browser.settings.textZoom + 10).coerceAtMost(200)
                    4 -> browser.settings.textZoom = (browser.settings.textZoom - 10).coerceAtLeast(70)
                    5 -> shareCurrentPage()
                    6 -> showHistory()
                    7 -> { history.clear(); saveHistory(); android.widget.Toast.makeText(this, "History cleared", android.widget.Toast.LENGTH_SHORT).show() }
                    8 -> requestDefaultBrowser()
                    9 -> {
                        browser.clearCache(true)
                        android.widget.Toast.makeText(this, "Browsing cache cleared", android.widget.Toast.LENGTH_SHORT).show()
                    }
                    10 -> android.app.AlertDialog.Builder(this)
                        .setTitle("Browser")
                        .setMessage("A lightweight browser with on-device bookmarks and browsing history. Web pages use Android System WebView.")
                        .setPositiveButton("OK", null).show()
                }
            }.show()
    }



    private fun findInPage() {
        val field = EditText(this).apply { hint = "Find text on this page"; setSingleLine(true) }
        android.app.AlertDialog.Builder(this).setTitle("Find in page").setView(field)
            .setPositiveButton("Find") { _, _ -> val query = field.text.toString(); if (query.isNotBlank()) browser.findAllAsync(query) }
            .setNegativeButton("Close", null).show()
    }

    private fun toggleDesktopMode() {
        desktopMode = !desktopMode
        val settings = browser.settings
        settings.userAgentString = if (desktopMode) {
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
        } else {
            mobileUserAgent
        }
        settings.useWideViewPort = desktopMode
        settings.loadWithOverviewMode = desktopMode
        browser.reload()
        android.widget.Toast.makeText(this, if (desktopMode) "Desktop site enabled" else "Mobile site enabled", android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun shareCurrentPage() {
        val url = browser.url.orEmpty()
        if (url.isBlank()) { android.widget.Toast.makeText(this, "Open a page first.", android.widget.Toast.LENGTH_SHORT).show(); return }
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, url) }, "Share page"))
    }

    private fun showHistory() {
        if (history.isEmpty()) { android.app.AlertDialog.Builder(this).setTitle("Browsing history").setMessage("Pages you visit will appear here.").setPositiveButton("OK", null).show(); return }
        android.app.AlertDialog.Builder(this).setTitle("Browsing history")
            .setItems(history.map { Uri.parse(it).host ?: it }.toTypedArray()) { _, which -> openUrl(history[which]) }
            .setNeutralButton("Clear history") { _, _ -> history.clear(); saveHistory() }
            .setNegativeButton("Close", null).show()
    }

    private fun loadHistory() {
        history.clear()
        try { val a = JSONArray(prefs.getString("history", "[]") ?: "[]"); for (i in 0 until a.length()) history.add(a.getString(i)) } catch (_: Exception) { history.clear() }
    }

    private fun saveHistory() {
        val a = JSONArray()
        history.forEach { a.put(it) }
        prefs.edit().putString("history", a.toString()).apply()
    }

    private fun requestDefaultBrowser() {
        if (Build.VERSION.SDK_INT >= 29) {
            val manager = getSystemService(RoleManager::class.java)
            if (manager != null && manager.isRoleAvailable(RoleManager.ROLE_BROWSER)) {
                startActivity(manager.createRequestRoleIntent(RoleManager.ROLE_BROWSER))
                return
            }
        }
        android.widget.Toast.makeText(this, "Choose Browser in Android Settings → Default apps.", android.widget.Toast.LENGTH_LONG).show()
    }

    private fun loadBookmarks() {
        bookmarks.clear()
        try {
            val array = JSONArray(prefs.getString("bookmarks", "[]") ?: "[]")
            for (i in 0 until array.length()) bookmarks.add(array.getString(i))
        } catch (_: Exception) { bookmarks.clear() }
    }

    private fun saveBookmarks() {
        val array = JSONArray()
        bookmarks.forEach { array.put(it) }
        prefs.edit().putString("bookmarks", array.toString()).apply()
    }

    override fun onBackPressed() {
        if (::browser.isInitialized && browser.visibility == View.VISIBLE) {
            if (browser.canGoBack()) browser.goBack() else showHome()
        } else super.onBackPressed()
    }

    override fun onDestroy() {
        if (::browser.isInitialized) {
            browser.stopLoading()
            browser.destroy()
        }
        super.onDestroy()
    }
}