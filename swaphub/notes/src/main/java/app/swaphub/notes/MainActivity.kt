package app.swaphub.notes

import androidx.activity.ComponentActivity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.ColorDrawable
import android.app.Dialog
import android.view.MotionEvent
import android.view.WindowManager
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class MainActivity : ComponentActivity() {
    private data class Note(val id: String, val title: String, val body: String, val updated: Long, val pinned: Boolean, val color: Int)

    private val notes = mutableListOf<Note>()
    private var current: Note? = null
    private var titleField: EditText? = null
    private var bodyField: EditText? = null
    private var editorStatus: TextView? = null
    private var pinAction: TextView? = null
    private var writing = false
    private var oldestFirst = false
    private val ink = Color.rgb(31, 35, 52)
    private val muted = Color.rgb(119, 124, 143)
    private val purple = Color.rgb(99, 87, 224)
    private val page = Color.rgb(246, 247, 252)
    private val prefs by lazy { getSharedPreferences("swap_notes_v2", MODE_PRIVATE) }
    private val exportBackup = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> if (uri != null) writeBackup(uri) }
    private val importBackup = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) readBackup(uri) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = page
        window.navigationBarColor = page
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        oldestFirst = prefs.getBoolean("oldest_first", false)
        loadNotes()
        showHome()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun shape(color: Int, radius: Int = 20, stroke: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
            if (stroke != 0) setStroke(dp(1), stroke)
        }

    private fun label(value: String, size: Float, color: Int, bold: Boolean = false): TextView =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            includeFontPadding = true
        }

    private fun action(value: String, filled: Boolean = false, onClick: () -> Unit): TextView =
        TextView(this).apply {
            text = value
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(if (filled) Color.WHITE else purple)
            background = shape(if (filled) purple else Color.rgb(237, 236, 255), 15)
            setPadding(dp(15), dp(11), dp(15), dp(11))
            setOnClickListener { onClick() }
        }

    private fun showHome() {
        current = null
        titleField = null
        bodyField = null
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(14))
            setBackgroundColor(page)
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val brandColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        brandColumn.addView(label("NOTES", 12f, purple, true))
        brandColumn.addView(label("A little room to think", 12f, muted))
        top.addView(brandColumn, LinearLayout.LayoutParams(dp(96), -2))
        top.addView(action("+  New note", true) { openEditor(null) })
        root.addView(top)

        val scroll = ScrollView(this).apply { isFillViewport = true; clipToPadding = false }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(20), 0, dp(18))
        }
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = shape(Color.rgb(232, 231, 255), 26)
            setPadding(dp(20), dp(22), dp(20), dp(22))
        }
        hero.addView(label("YOUR THOUGHTS,\nNEATLY KEPT.", 25f, ink, true))
        hero.addView(label("Ideas, lists and little reminders — all in one calm space.", 14f, Color.rgb(82, 83, 110)).apply {
            setPadding(0, dp(10), 0, 0)
        })
        content.addView(hero)

        val search = EditText(this).apply {
            hint = "Search your notes"
            textSize = 14f
            setTextColor(ink)
            setHintTextColor(Color.rgb(157, 160, 175))
            isSingleLine = true
            background = shape(Color.WHITE, 16, Color.rgb(232, 233, 240))
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        content.addView(search, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(18) })

        val section = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(22), 0, dp(12))
        }
        val count = label("YOUR NOTES", 12f, muted, true)
        section.addView(count, LinearLayout.LayoutParams(0, -2, 1f))
        val shown = label(notes.size.toString() + " saved", 12f, muted)
        section.addView(shown)
        content.addView(section)

        val cards = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(cards)
        val empty = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = shape(Color.WHITE, 22, Color.rgb(234, 235, 242))
            setPadding(dp(20), dp(24), dp(20), dp(24))
        }
        empty.addView(label("✎", 34f, purple, true).apply { gravity = Gravity.CENTER })
        empty.addView(label("Nothing written yet", 18f, ink, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, dp(5))
        })
        empty.addView(label("Start with a thought. You can find it here later.", 13f, muted).apply { gravity = Gravity.CENTER })
        empty.addView(action("Write your first note", false) { openEditor(null) }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(16) })
        content.addView(empty, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })

        fun renderCards(query: String) {
            cards.removeAllViews()
            val filtered = notes.filter {
                query.isBlank() || it.title.contains(query, true) || it.body.contains(query, true)
            }.sortedWith(if (oldestFirst) compareByDescending<Note> { it.pinned }.thenBy { it.updated } else compareByDescending<Note> { it.pinned }.thenByDescending { it.updated })
            count.text = if (query.isBlank()) "YOUR NOTES" else "SEARCH RESULTS"
            shown.text = filtered.size.toString() + " shown"
            empty.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
            (empty.getChildAt(1) as TextView).text = if (query.isNotBlank()) "No matches found" else "Nothing written yet"
            (empty.getChildAt(2) as TextView).text = if (query.isNotBlank()) "Try another word or create a new note." else "Start with a thought. You can find it here later."
            filtered.chunked(2).forEach { pair ->
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                pair.forEach { item ->
                    row.addView(noteCard(item), LinearLayout.LayoutParams(0, dp(174), 1f).apply {
                        marginEnd = dp(7)
                        bottomMargin = dp(12)
                    })
                }
                if (pair.size == 1) row.addView(View(this), LinearLayout.LayoutParams(0, dp(174), 1f))
                cards.addView(row)
            }
        }
        renderCards("")
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count0: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count0: Int) { renderCards(s?.toString().orEmpty()) }
            override fun afterTextChanged(s: Editable?) {}
        })
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(label("PRIVATE BY DESIGN  •  SAVED ON THIS DEVICE", 10f, muted).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, 0)
        })
        setContentView(root)
        root.alpha = 0f
        root.translationY = dp(16).toFloat()
        root.animate().alpha(1f).translationY(0f).setDuration(360).setInterpolator(android.view.animation.DecelerateInterpolator()).start()
    }

    private fun noteCard(note: Note): View {
        val colors = intArrayOf(Color.rgb(235, 234, 255), Color.rgb(255, 240, 230), Color.rgb(229, 246, 238), Color.rgb(252, 235, 242))
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = shape(colors[note.color.coerceIn(0, 3)], 20)
            setPadding(dp(15), dp(14), dp(15), dp(13))
            setOnClickListener { openEditor(note) }
        }
        box.addView(label(if (note.pinned) "PINNED  •  NOTE" else "NOTE", 10f, Color.rgb(105, 99, 150), true))
        box.addView(label(note.title.ifBlank { "Untitled note" }, 17f, ink, true).apply {
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, dp(10), 0, dp(7))
        })
        box.addView(label(note.body.ifBlank { "No additional text" }, 12f, Color.rgb(89, 92, 111)).apply {
            maxLines = 3
            ellipsize = android.text.TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(-1, 0, 1f))
        box.addView(label(SimpleDateFormat("d MMM  •  h:mm a", Locale.getDefault()).format(Date(note.updated)), 10f, Color.rgb(114, 116, 137)))
        return box
    }

    private fun openEditor(note: Note?) {
        current = note ?: Note(UUID.randomUUID().toString(), "", "", System.currentTimeMillis(), false, notes.size % 4)
        writing = true
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(16))
            setBackgroundColor(page)
        }
        val toolbar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        toolbar.addView(action("‹  Notes") { closeEditor() })
        if (note != null) toolbar.addView(action("Delete") { deleteCurrent() }, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(8) })
        pinAction = action(if (current!!.pinned) "★ Pinned" else "☆ Pin") { togglePin() }
        toolbar.addView(pinAction, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(8) })
        val spacer = View(this)
        toolbar.addView(spacer, LinearLayout.LayoutParams(0, 1, 1f))
        toolbar.addView(action("Done", true) { closeEditor() })
        root.addView(toolbar)

        root.addView(label("WRITE IT DOWN", 11f, purple, true).apply { setPadding(dp(2), dp(26), 0, dp(8)) })
        titleField = EditText(this).apply {
            hint = "Note title"
            textSize = 26f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ink)
            setHintTextColor(Color.rgb(177, 179, 191))
            isSingleLine = true
            background = null
            setPadding(0, dp(5), 0, dp(12))
            setText(current!!.title)
        }
        root.addView(titleField)
        val tools = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        tools.addView(action("☐ Checklist") { insertAtCursor("☐ ") }, LinearLayout.LayoutParams(dp(96), -2).apply { marginEnd = dp(5) })
        tools.addView(action("• Bullet") { insertAtCursor("• ") }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(5) })
        tools.addView(action("Color") { cycleNoteColor() }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(5) })
        tools.addView(action("Share") { shareCurrentNote() }, LinearLayout.LayoutParams(0, -2, 1f))
        val toolScroll = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(tools)
        }
        root.addView(toolScroll, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
        root.addView(View(this).apply { setBackgroundColor(Color.rgb(226, 228, 237)) }, LinearLayout.LayoutParams(-1, dp(1)))
        bodyField = EditText(this).apply {
            hint = "Start with a sentence, a list, or anything on your mind..."
            textSize = 17f
            setTextColor(ink)
            setHintTextColor(Color.rgb(177, 179, 191))
            gravity = Gravity.TOP
            background = null
            setPadding(0, dp(18), 0, dp(10))
            setText(current!!.body)
        }
        root.addView(bodyField, LinearLayout.LayoutParams(-1, 0, 1f))
        editorStatus = label("Changes save automatically on this device", 11f, muted).apply { setPadding(0, dp(12), 0, 0) }
        root.addView(editorStatus)
        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { if (writing) saveEditor() }
            override fun afterTextChanged(s: Editable?) {}
        }
        titleField!!.addTextChangedListener(watcher)
        bodyField!!.addTextChangedListener(watcher)
        setContentView(root)
        if (note == null) {
            titleField!!.requestFocus()
            titleField!!.postDelayed({
                (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(titleField, InputMethodManager.SHOW_IMPLICIT)
            }, 180)
        }
    }

    private fun insertAtCursor(value: String) {
        val field = bodyField ?: return
        val start = field.selectionStart.coerceAtLeast(0)
        val end = field.selectionEnd.coerceAtLeast(start)
        field.text.replace(start, end, value)
        field.setSelection((start + value.length).coerceAtMost(field.text.length))
        field.requestFocus()
    }

    private fun cycleNoteColor() {
        val old = current ?: return
        current = old.copy(color = (old.color + 1) % 4, updated = System.currentTimeMillis())
        saveEditor()
        Toast.makeText(this, "Note color changed", Toast.LENGTH_SHORT).show()
    }

    private fun shareCurrentNote() {
        val title = titleField?.text?.toString().orEmpty().ifBlank { "My note" }
        val body = bodyField?.text?.toString().orEmpty()
        if (body.isBlank() && title == "My note") {
            Toast.makeText(this, "Write something before sharing.", Toast.LENGTH_SHORT).show()
            return
        }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, if (body.isBlank()) title else "$title\n\n$body")
        }
        startActivity(Intent.createChooser(send, "Share note"))
    }

    private fun saveEditor() {
        val old = current ?: return
        val title = titleField?.text?.toString().orEmpty()
        val body = bodyField?.text?.toString().orEmpty()
        val updated = old.copy(title = title, body = body, updated = System.currentTimeMillis())
        current = updated
        val index = notes.indexOfFirst { it.id == updated.id }
        if (title.isNotBlank() || body.isNotBlank()) {
            if (index >= 0) notes[index] = updated else notes.add(updated)
            persistNotes()
            val wordCount = body.trim().split(Regex("\\s+")).count { it.isNotBlank() }
            editorStatus?.text = "Saved · $wordCount words · ${body.length} characters"
        } else if (index >= 0) {
            notes.removeAt(index)
            persistNotes()
            editorStatus?.text = "Empty note — add something to keep it"
        }
    }

    private fun togglePin() {
        val old = current ?: return
        current = old.copy(pinned = !old.pinned, updated = System.currentTimeMillis())
        pinAction?.text = if (current!!.pinned) "★ Pinned" else "☆ Pin"
        saveEditor()
    }

    private fun closeEditor() {
        writing = false
        saveEditor()
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(bodyField?.windowToken, 0)
        showHome()
    }

    private fun loadNotes() {
        notes.clear()
        try {
            val array = JSONArray(prefs.getString("items", "[]") ?: "[]")
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                notes.add(Note(o.optString("id"), o.optString("title"), o.optString("body"), o.optLong("updated"), o.optBoolean("pinned"), o.optInt("color")))
            }
        } catch (_: Exception) { notes.clear() }
    }

    private fun persistNotes() {
        val array = JSONArray()
        notes.forEach { n ->
            array.put(JSONObject().apply {
                put("id", n.id); put("title", n.title); put("body", n.body)
                put("updated", n.updated); put("pinned", n.pinned); put("color", n.color)
            })
        }
        prefs.edit().putString("items", array.toString()).apply()
    }

    private fun deleteCurrent() {
        val item = current ?: return
        AlertDialog.Builder(this)
            .setTitle("Delete this note?")
            .setMessage("This note will be removed from this device.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Delete") { _, _ ->
                notes.removeAll { it.id == item.id }
                persistNotes()
                writing = false
                showHome()
            }.show()
    }


    private var swipeStartX=0f
    private var swipeStartY=0f
    override fun dispatchTouchEvent(event:MotionEvent):Boolean{
        when(event.actionMasked){
            MotionEvent.ACTION_DOWN->{swipeStartX=event.x;swipeStartY=event.y}
            MotionEvent.ACTION_UP->{val dx=event.x-swipeStartX;val dy=event.y-swipeStartY;if(swipeStartX<dp(42)&&dx>dp(105)&&kotlin.math.abs(dy)<dp(90))showSideDrawer()}
        }
        return super.dispatchTouchEvent(event)
    }
    private fun showSideDrawer(){
        val dialog=Dialog(this)
        val panel=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(22),dp(30),dp(18),dp(20));background=shape(Color.WHITE,0)}
        panel.addView(label("NOTES",12f,purple,true))
        panel.addView(label("Your workspace",22f,ink,true).apply{setPadding(0,dp(8),0,dp(22))})
        fun item(name:String,detail:String,action:()->Unit){
            val row=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;background=shape(page,16);setPadding(dp(15),dp(12),dp(12),dp(12));setOnClickListener{dialog.dismiss();action()}}
            row.addView(label(name,15f,ink,true));row.addView(label(detail,11f,muted).apply{setPadding(0,dp(4),0,0)})
            panel.addView(row,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(9)})
        }
        item("＋ New note","Create a fresh note"){openEditor(null)}
        item("Export all notes","Share a readable text copy"){exportAllNotes()}
        item("Create backup file","Save a restorable JSON backup"){exportBackup.launch("Notes-Backup-${System.currentTimeMillis()}.json")}
        item("Restore / merge backup","Import a previous Notes backup"){importBackup.launch(arrayOf("application/json", "text/*"))}
        item(if(oldestFirst)"Sort: oldest first" else "Sort: newest first","Change the note order"){oldestFirst=!oldestFirst;prefs.edit().putBoolean("oldest_first",oldestFirst).apply();showHome()}
        item("Storage information","Notes are saved locally on this device"){AlertDialog.Builder(this).setTitle("Private local storage").setMessage("Your notes are stored inside this app on this device. Use Export all notes to make a shareable backup.").setPositiveButton("OK",null).show()}
        panel.addView(View(this),LinearLayout.LayoutParams(-1,0,1f))
        panel.addView(label("Swipe right from the left edge to open",10f,muted))
        dialog.setContentView(panel);dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT));dialog.show()
        dialog.window?.setLayout(dp(300),-1);dialog.window?.setGravity(Gravity.START)
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);dialog.window?.attributes=dialog.window?.attributes?.apply{dimAmount=.48f}
    }
    private fun writeBackup(uri: Uri) {
        try {
            val payload = JSONObject().apply {
                put("format", "SwapNotesBackup")
                put("version", 1)
                put("exportedAt", System.currentTimeMillis())
                val items = JSONArray()
                notes.forEach { n ->
                    items.put(JSONObject().apply {
                        put("id", n.id); put("title", n.title); put("body", n.body)
                        put("updated", n.updated); put("pinned", n.pinned); put("color", n.color)
                    })
                }
                put("notes", items)
            }
            contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(payload.toString(2)) }
                ?: throw IllegalStateException("Could not open backup file")
            Toast.makeText(this, "Backup saved • ${notes.size} notes", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Backup failed: ${e.message ?: "storage error"}", Toast.LENGTH_LONG).show()
        }
    }

    private fun readBackup(uri: Uri) {
        try {
            val raw = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: throw IllegalStateException("Could not read selected file")
            val root = JSONObject(raw)
            if (root.optString("format") != "SwapNotesBackup") throw IllegalArgumentException("This is not a Notes backup file")
            val items = root.optJSONArray("notes") ?: throw IllegalArgumentException("Backup has no notes list")
            val incoming = mutableListOf<Note>()
            for (i in 0 until items.length()) {
                val o = items.getJSONObject(i)
                val id = o.optString("id").ifBlank { UUID.randomUUID().toString() }
                incoming.add(Note(id, o.optString("title"), o.optString("body"), o.optLong("updated", System.currentTimeMillis()), o.optBoolean("pinned"), o.optInt("color").coerceIn(0, 3)))
            }
            AlertDialog.Builder(this)
                .setTitle("Restore backup?")
                .setMessage("${incoming.size} notes found. They will be merged with your current notes. Matching IDs will be updated; other notes will be kept.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Merge backup") { _, _ ->
                    incoming.forEach { restored ->
                        val index = notes.indexOfFirst { it.id == restored.id }
                        if (index >= 0) notes[index] = restored else notes.add(restored)
                    }
                    persistNotes()
                    showHome()
                    Toast.makeText(this, "Backup merged • ${incoming.size} notes", Toast.LENGTH_LONG).show()
                }.show()
        } catch (e: Exception) {
            Toast.makeText(this, "Could not restore backup: ${e.message ?: "invalid file"}", Toast.LENGTH_LONG).show()
        }
    }

    private fun exportAllNotes(){
        if(notes.isEmpty()){Toast.makeText(this,"There are no notes to export.",Toast.LENGTH_SHORT).show();return}
        val content=notes.sortedByDescending{it.updated}.joinToString("\n\n--------------------\n\n"){n->(n.title.ifBlank{"Untitled note"}+"\n"+n.body)}
        val send=Intent(Intent.ACTION_SEND).apply{type="text/plain";putExtra(Intent.EXTRA_SUBJECT,"Notes backup");putExtra(Intent.EXTRA_TEXT,content)}
        startActivity(Intent.createChooser(send,"Export notes"))
    }

    override fun onBackPressed() {
        if (current != null) closeEditor() else super.onBackPressed()
    }
}