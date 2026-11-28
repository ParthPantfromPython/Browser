package app.swapapps.browser

import android.app.Activity
import android.app.role.RoleManager
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var browser: WebView
    private lateinit var address: EditText
    private lateinit var progress: ProgressBar

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(11, 16, 32)
        window.navigationBarColor = Color.rgb(11, 16, 32)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(10, 10, 10, 8)
            setBackgroundColor(Color.rgb(11, 16, 32))
        }
        val brand = TextView(this).apply {
            text = "SWAP BROWSER"
            textSize = 12f
            setTextColor(Color.rgb(165, 243, 108))
            setPadding(4, 5, 4, 9)
        }
        root.addView(brand)

        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        address = EditText(this).apply {
            hint = "Search or enter website"
            setSingleLine(true)
            textSize = 14f
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            setPadding(12, 3, 12, 3)
            setBackgroundColor(Color.rgb(30, 43, 63))
            setText("https://www.google.com")
        }
        bar.addView(address, LinearLayout.LayoutParams(0, 48, 1f))
        bar.addView(button("Go") { navigate() }, LinearLayout.LayoutParams(58, 48))
        root.addView(bar)

        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        nav.addView(button("Back") { if (browser.canGoBack()) browser.goBack() })
        nav.addView(button("Forward") { if (browser.canGoForward()) browser.goForward() })
        nav.addView(button("Reload") { browser.reload() })
        nav.addView(button("Home") { browser.loadUrl("https://www.google.com") })
        nav.addView(button("Default") { requestDefaultBrowser() })
        root.addView(nav)

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        root.addView(progress, LinearLayout.LayoutParams(-1, 3))

        browser = WebView(this).apply {
            setBackgroundColor(Color.WHITE)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadsImagesAutomatically = true
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = false
                override fun onPageFinished(view: WebView?, url: String?) {
                    address.setText(url.orEmpty())
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    this@MainActivity.progress.progress = newProgress
                    this@MainActivity.progress.visibility = if (newProgress >= 100) ProgressBar.GONE else ProgressBar.VISIBLE
                }
            }
            setDownloadListener { url, _, _, _, _ ->
                try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                catch (_: Exception) { Toast.makeText(this@MainActivity, "No app can open this download.", Toast.LENGTH_SHORT).show() }
            }
        }
        root.addView(browser, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)

        val incoming = intent?.data
        if (incoming != null && (incoming.scheme == "http" || incoming.scheme == "https")) {
            browser.loadUrl(incoming.toString())
        } else {
            browser.loadUrl("https://www.google.com")
        }
        address.setOnEditorActionListener { _, _, _ -> navigate(); true }
    }

    private fun navigate() {
        var value = address.text.toString().trim()
        if (value.isBlank()) return
        if (!value.contains("://")) {
            value = if (value.contains(" ") || !value.contains(".")) {
                "https://www.google.com/search?q=" + Uri.encode(value)
            } else "https://$value"
        }
        browser.loadUrl(value)
    }

    private fun requestDefaultBrowser() {
        if (Build.VERSION.SDK_INT >= 29) {
            val manager = getSystemService(RoleManager::class.java)
            if (manager != null && manager.isRoleAvailable(RoleManager.ROLE_BROWSER)) {
                startActivity(manager.createRequestRoleIntent(RoleManager.ROLE_BROWSER))
                return
            }
        }
        Toast.makeText(this, "Open Settings → Apps → Default apps to select Swap Browser.", Toast.LENGTH_LONG).show()
    }

    private fun button(text: String, action: () -> Unit) = Button(this).apply {
        this.text = text
        isAllCaps = false
        textSize = 11f
        setTextColor(Color.WHITE)
        setOnClickListener { action() }
    }

    override fun onBackPressed() {
        if (::browser.isInitialized && browser.canGoBack()) browser.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        if (::browser.isInitialized) browser.destroy()
        super.onDestroy()
    }
}