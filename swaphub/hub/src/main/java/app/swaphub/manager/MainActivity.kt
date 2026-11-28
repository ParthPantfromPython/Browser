package app.swaphub.manager

import android.app.Activity
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.*
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

private const val BG = "#0B1020"
private const val PANEL = "#151F32"
private const val LIME = "#A5F36C"
private const val WHITE = "#F4F7FB"
private const val MUTED = "#9AA9BE"

data class AppChoice(
    val category: String, val name: String, val packageName: String,
    val description: String, val url: String, val emoji: String
)

class MainActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("swaphub", MODE_PRIVATE) }
    private var choices = offlineChoices()
    private var filter = "all"
    private var query = ""
    private var synced = false
    private lateinit var list: LinearLayout
    private lateinit var tabs: LinearLayout
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.parseColor(BG)
        window.navigationBarColor = Color.parseColor(BG)
        val scroll = ScrollView(this).apply { setBackgroundColor(Color.parseColor(BG)) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(22), dp(18), dp(30))
        }
        scroll.addView(root)
        setContentView(scroll)

        root.addView(txt("SWAPHUB  /  APP CHOICES", 12, LIME, true))
        root.addView(txt("Your phone.\nYour choice.", 32, WHITE, true).apply {
            setPadding(0, dp(12), 0, dp(6))
        })
        root.addView(txt("One category. More choices. Replace apps on your terms.", 14, MUTED))
        root.addView(gap(18))

        val search = EditText(this).apply {
            hint = "Search apps or categories"
            setHintTextColor(Color.parseColor(MUTED))
            setTextColor(Color.parseColor(WHITE))
            textSize = 15f
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = rounded(PANEL)
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    query = s.toString().trim()
                    render()
                }
                override fun afterTextChanged(s: android.text.Editable?) = Unit
            })
        }
        root.addView(search, LinearLayout.LayoutParams(-1, dp(50)))
        root.addView(gap(16))
        root.addView(txt("CATEGORIES", 11, MUTED, true))
        val horizontal = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(8), 0, dp(8)) }
        horizontal.addView(tabs)
        root.addView(horizontal)
        root.addView(txt("AVAILABLE ALTERNATIVES", 11, MUTED, true))
        status = txt("Showing offline catalogue", 12, MUTED).apply { setPadding(0, dp(6), 0, dp(8)) }
        root.addView(status)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(list)
        root.addView(gap(18))
        root.addView(txt("Install opens the app store. Uninstall is always confirmed by Android. Protected factory apps may only offer an App info screen. Choosing an app here saves your preference; Android's system default is changed only through an Android-approved prompt.", 11, MUTED))
        drawTabs()
        render()
        syncCatalog()
    }

    override fun onResume() {
        super.onResume()
        if (::list.isInitialized) render()
    }

    private fun syncCatalog() {
        worker.execute {
            try {
                val base = BuildConfig.SUPABASE_URL
                val categories = fetch("$base/rest/v1/swaphub_categories?select=slug&is_active=eq.true")
                val appRows = fetch("$base/rest/v1/swaphub_apps?select=category_slug,name,package_name,description,source_url,icon_emoji&is_active=eq.true&order=sort_order.asc")
                val valid = (0 until categories.length()).map { categories.getJSONObject(it).optString("slug") }.toSet()
                val fresh = (0 until appRows.length()).map { i ->
                    val o = appRows.getJSONObject(i)
                    AppChoice(o.optString("category_slug"), o.optString("name"), o.optString("package_name"),
                        o.optString("description"), o.optString("source_url"), o.optString("icon_emoji", "📱"))
                }.filter { it.category in valid }
                if (fresh.isNotEmpty()) {
                    choices = fresh
                    synced = true
                }
            } catch (_: Exception) { synced = false }
            main.post { drawTabs(); render() }
        }
    }

    private fun fetch(address: String): JSONArray {
        val c = URL(address).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 7000
            c.readTimeout = 7000
            c.setRequestProperty("apikey", BuildConfig.SUPABASE_KEY)
            c.setRequestProperty("Accept", "application/json")
            if (c.responseCode !in 200..299) error("Catalogue unavailable")
            return JSONArray(c.inputStream.bufferedReader().use { it.readText() })
        } finally { c.disconnect() }
    }

    private fun categories() = listOf(
        "all" to "✨ All", "browser" to "🌐 Browser", "gallery" to "🖼️ Gallery",
        "music" to "🎵 Music", "notes" to "📝 Notes", "calculator" to "🧮 Calculator",
        "files" to "📁 Files", "calendar" to "🗓️ Calendar", "clock" to "⏰ Clock", "camera" to "📷 Camera"
    )

    private fun drawTabs() {
        if (!::tabs.isInitialized) return
        tabs.removeAllViews()
        categories().forEach { pair ->
            val b = Button(this).apply {
                text = pair.second
                isAllCaps = false
                textSize = 11f
                setTextColor(Color.parseColor(if (filter == pair.first) BG else WHITE))
                background = rounded(if (filter == pair.first) LIME else PANEL)
                setPadding(dp(10), 0, dp(10), 0)
                minHeight = dp(38)
                minimumHeight = dp(38)
                setOnClickListener { filter = pair.first; drawTabs(); render() }
            }
            tabs.addView(b, LinearLayout.LayoutParams(-2, dp(38)).apply { marginEnd = dp(7) })
        }
    }

    private fun render() {
        if (!::list.isInitialized) return
        list.removeAllViews()
        val q = query.lowercase()
        val visible = choices.filter {
            (filter == "all" || it.category == filter) &&
                (q.isBlank() || it.name.lowercase().contains(q) ||
                    it.description.lowercase().contains(q) || it.category.contains(q))
        }
        status.text = visible.size.toString() + " choices  •  " + if (synced) "Synced with Supabase" else "Offline catalogue"
        visible.forEachIndexed { index, app ->
            list.addView(card(app))
            if (index < visible.lastIndex) list.addView(gap(9))
        }
        if (visible.isEmpty()) list.addView(txt("No matching apps found.", 14, MUTED))
    }

    private fun card(app: AppChoice): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(PANEL)
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        row.addView(txt(app.emoji, 26, WHITE).apply {
            gravity = Gravity.CENTER
            background = rounded("#24334C")
            setPadding(dp(9), dp(8), dp(9), dp(8))
        }, LinearLayout.LayoutParams(dp(54), dp(54)))
        val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0) }
        info.addView(txt(app.name, 16, WHITE, true))
        info.addView(txt(app.category.replaceFirstChar { it.uppercase() }, 11, LIME, true))
        info.addView(txt(app.description, 12, MUTED))
        row.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
        box.addView(row)

        val installed = installed(app.packageName)
        val chosen = prefs.getString("choice_" + app.category, "") == app.packageName
        box.addView(txt(
            if (chosen && installed != null) "✓ INSTALLED • YOUR CHOICE" else if (installed != null) "● INSTALLED" else "AVAILABLE TO INSTALL",
            10, if (installed != null) LIME else MUTED, true
        ).apply { setPadding(0, dp(11), 0, dp(7)) })

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        if (installed == null) {
            actions.addView(action("Install", true) { openStore(app) }, LinearLayout.LayoutParams(0, dp(42), 1f))
        } else {
            actions.addView(action("Open", true) { openApp(app) }, LinearLayout.LayoutParams(0, dp(42), 1f))
            actions.addView(gapWidth(7))
            val system = (installed.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
                (installed.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
            actions.addView(action(if (system) "Manage" else "Uninstall", false) {
                if (system) appSettings(app) else uninstall(app)
            }, LinearLayout.LayoutParams(0, dp(42), 1f))
            if (!chosen) {
                actions.addView(gapWidth(7))
                actions.addView(action("Choose", false) {
                    prefs.edit().putString("choice_" + app.category, app.packageName).apply()
                    Toast.makeText(this, "Choice saved in SwapHub.", Toast.LENGTH_SHORT).show()
                    render()
                }, LinearLayout.LayoutParams(0, dp(42), 1f))
            }
        }
        box.addView(actions)
        if (installed != null && app.category == "browser") {
            box.addView(action("Set as Android default browser", false) { browserRole() },
                LinearLayout.LayoutParams(-1, dp(42)).apply { topMargin = dp(8) })
        }
        return box
    }

    private fun installed(pkg: String): ApplicationInfo? = try {
        if (Build.VERSION.SDK_INT >= 33) packageManager.getApplicationInfo(
            pkg, android.content.pm.PackageManager.ApplicationInfoFlags.of(0)
        ) else {
            @Suppress("DEPRECATION")
            packageManager.getApplicationInfo(pkg, 0)
        }
    } catch (_: Exception) { null }

    private fun openApp(app: AppChoice) {
        val i = packageManager.getLaunchIntentForPackage(app.packageName)
        if (i != null) startActivity(i) else appSettings(app)
    }

    private fun openStore(app: AppChoice) {
        val uri = Uri.parse("market://details?id=" + app.packageName)
        try { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
        catch (_: Exception) { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(app.url))) }
    }

    private fun uninstall(app: AppChoice) {
        startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:" + app.packageName)))
    }

    private fun appSettings(app: AppChoice) {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + app.packageName)))
    }

    private fun browserRole() {
        if (Build.VERSION.SDK_INT >= 29) {
            val manager = getSystemService(RoleManager::class.java)
            if (manager != null && manager.isRoleAvailable(RoleManager.ROLE_BROWSER)) {
                startActivity(manager.createRequestRoleIntent(RoleManager.ROLE_BROWSER))
            } else Toast.makeText(this, "Choose a browser in Android Default apps settings.", Toast.LENGTH_LONG).show()
        } else Toast.makeText(this, "Use Android Default apps settings to change the browser.", Toast.LENGTH_LONG).show()
    }

    private fun action(title: String, primary: Boolean, click: () -> Unit) = Button(this).apply {
        text = title
        isAllCaps = false
        textSize = 11f
        setTextColor(Color.parseColor(if (primary) BG else WHITE))
        background = rounded(if (primary) LIME else "#26344A")
        minHeight = dp(42)
        minimumHeight = dp(42)
        setPadding(dp(4), 0, dp(4), 0)
        setOnClickListener { try { click() } catch (_: Exception) {
            Toast.makeText(this@MainActivity, "Android could not complete that action.", Toast.LENGTH_SHORT).show()
        } }
    }

    private fun txt(s: String, size: Int, color: String, bold: Boolean = false) = TextView(this).apply {
        text = s
        textSize = size.toFloat()
        setTextColor(Color.parseColor(color))
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }
    private fun rounded(color: String) = GradientDrawable().apply {
        setColor(Color.parseColor(color))
        cornerRadius = dp(15).toFloat()
    }
    private fun gap(h: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(h)) }
    private fun gapWidth(w: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(dp(w), 1) }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun offlineChoices() = listOf(
        AppChoice("browser","Brave Browser","com.brave.browser","Private browser with tracker protection.","https://play.google.com/store/apps/details?id=com.brave.browser","🦁"),
        AppChoice("browser","Firefox","org.mozilla.firefox","Browser with extensions and privacy controls.","https://play.google.com/store/apps/details?id=org.mozilla.firefox","🦊"),
        AppChoice("browser","DuckDuckGo Browser","com.duckduckgo.mobile.android","Private searching and browsing.","https://play.google.com/store/apps/details?id=com.duckduckgo.mobile.android","🦆"),
        AppChoice("gallery","Google Photos","com.google.android.apps.photos","Photo and video library.","https://play.google.com/store/apps/details?id=com.google.android.apps.photos","🌄"),
        AppChoice("gallery","Aves Gallery","deckers.thibault.aves","Gallery for local media.","https://play.google.com/store/apps/details?id=deckers.thibault.aves","🖼️"),
        AppChoice("gallery","Fossify Gallery","org.fossify.gallery","Local photo and video gallery.","https://play.google.com/store/apps/details?id=org.fossify.gallery","🌅"),
        AppChoice("music","VLC","org.videolan.vlc","Local audio and video player.","https://play.google.com/store/apps/details?id=org.videolan.vlc","🟠"),
        AppChoice("music","Musicolet","in.krosbits.musicolet","Offline music player.","https://play.google.com/store/apps/details?id=in.krosbits.musicolet","🎧"),
        AppChoice("music","Spotify","com.spotify.music","Music and podcast streaming.","https://play.google.com/store/apps/details?id=com.spotify.music","🎶"),
        AppChoice("notes","Google Keep","com.google.android.keep","Quick notes and checklists.","https://play.google.com/store/apps/details?id=com.google.android.keep","🟨"),
        AppChoice("notes","Markor","net.gsantner.markor","Markdown and open-format notes.","https://play.google.com/store/apps/details?id=net.gsantner.markor","📒"),
        AppChoice("notes","Obsidian","md.obsidian","Linked notes and personal knowledge base.","https://play.google.com/store/apps/details?id=md.obsidian","💎"),
        AppChoice("calculator","Google Calculator","com.google.android.calculator","Everyday calculator.","https://play.google.com/store/apps/details?id=com.google.android.calculator","➗"),
        AppChoice("calculator","Calculator++","org.solovyev.android.calculator","Scientific calculator.","https://play.google.com/store/apps/details?id=org.solovyev.android.calculator","🧮"),
        AppChoice("calculator","Fossify Calculator","org.fossify.math","Simple calculator.","https://play.google.com/store/apps/details?id=org.fossify.math","🔢"),
        AppChoice("files","Files by Google","com.google.android.apps.nbu.files","File browser and cleaner.","https://play.google.com/store/apps/details?id=com.google.android.apps.nbu.files","📂"),
        AppChoice("files","Material Files","me.zhanghai.android.files","File manager.","https://play.google.com/store/apps/details?id=me.zhanghai.android.files","🗃️"),
        AppChoice("files","Amaze File Manager","com.amaze.filemanager","Open-source file manager.","https://play.google.com/store/apps/details?id=com.amaze.filemanager","🗂️"),
        AppChoice("calendar","Google Calendar","com.google.android.calendar","Calendar and schedule.","https://play.google.com/store/apps/details?id=com.google.android.calendar","📅"),
        AppChoice("calendar","Etar","ws.xsoh.etar","Open-source calendar.","https://play.google.com/store/apps/details?id=ws.xsoh.etar","🗓️"),
        AppChoice("calendar","Fossify Calendar","org.fossify.calendar","Simple calendar.","https://play.google.com/store/apps/details?id=org.fossify.calendar","📆"),
        AppChoice("clock","Google Clock","com.google.android.deskclock","Alarms and timers.","https://play.google.com/store/apps/details?id=com.google.android.deskclock","⏱️"),
        AppChoice("clock","Fossify Clock","org.fossify.clock","Alternative clock.","https://play.google.com/store/apps/details?id=org.fossify.clock","🕰️"),
        AppChoice("camera","Open Camera","net.sourceforge.opencamera","Camera with manual controls.","https://play.google.com/store/apps/details?id=net.sourceforge.opencamera","📷"),
        AppChoice("camera","HedgeCam 2","com.caddish_hedgehog.hedgecam2","Camera with extra controls.","https://play.google.com/store/apps/details?id=com.caddish_hedgehog.hedgecam2","📸")
    )
}
