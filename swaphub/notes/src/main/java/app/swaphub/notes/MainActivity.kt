package app.swaphub.notes

import androidx.activity.ComponentActivity
import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.Environment
import android.provider.OpenableColumns
import android.speech.RecognizerIntent
import android.text.Html
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import kotlin.math.min
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import androidx.core.content.FileProvider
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
    private var editorTextSize = 17f
    private val ink = Color.rgb(31, 35, 52)
    private val muted = Color.rgb(119, 124, 143)
    private val purple = Color.rgb(99, 87, 224)
    private val page = Color.rgb(246, 247, 252)
    private val prefs by lazy { getSharedPreferences("swap_notes_v2", MODE_PRIVATE) }
    private val exportBackup = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> if (uri != null) writeBackup(uri) }
    private val importBackup = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) readBackup(uri) }
    private val autoSourcePicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) importAutoSource(uri) }
    private val mediaTranscription = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = pendingMediaUri
        val name = pendingMediaName
        val transcript = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
        if (uri != null) {
            val base = "SOURCE FILE\n" + name + "\nMIME TYPE\n" + pendingMediaMime + "\nATTACHMENT URI\n" + uri.toString() + if (pendingMediaExtra.isBlank()) "" else "\n" + pendingMediaExtra
            val body = if (transcript.isNotBlank()) base + "\n\nTRANSCRIPT\n" + transcript else base + "\n\nTRANSCRIPT\nNo transcript was returned by the device speech service. The media reference is kept in this note."
            createAutoNote(name.substringBeforeLast('.', name).ifBlank { "Media notes" }, body)
        }
        pendingMediaUri = null
        pendingMediaName = ""
        pendingMediaMime = ""
        pendingMediaExtra = ""
        autoNotesStatus?.text = if (transcript.isNotBlank()) "Transcript added to your notes." else "Media attached. This device did not return a transcript."
    }
    private val meetingPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startMeetingRecording() else autoNotesStatus?.text = "Microphone permission is needed to record a meeting."
    }
    private val importExecutor = Executors.newSingleThreadExecutor()
    private var autoNotesOpen = false
    private var autoNotesStatus: TextView? = null
    private var meetingRecordButton: TextView? = null
    private var meetingRecorder: MediaRecorder? = null
    private var meetingRecording = false
    private var meetingFile: File? = null
    private var lastMeetingFile: String = ""
    private var pendingMediaUri: Uri? = null
    private var pendingMediaName = ""
    private var pendingMediaMime = ""
    private var pendingMediaExtra = ""
    private var meetingPlayer: MediaPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = page
        window.navigationBarColor = page
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        oldestFirst = prefs.getBoolean("oldest_first", false)
        editorTextSize = prefs.getFloat("editor_text_size", 17f).coerceIn(14f, 26f)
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
            setOnClickListener { performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK); onClick() }
        }

    private fun showHome() {
        autoNotesOpen = false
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
        top.addView(brandColumn, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(action("Auto Notes") { showAutoNotes() }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(6) })
        top.addView(action("+ Note", true) { chooseNoteTemplate() })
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
        val taskTotal = notes.sumOf { note -> Regex("(?m)^\\s*[☐☑]").findAll(note.body).count() }
        val taskDone = notes.sumOf { note -> Regex("(?m)^\\s*☑").findAll(note.body).count() }
        val taskCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = shape(Color.WHITE, 20, Color.rgb(232, 233, 240))
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        taskCard.addView(label("TASK PROGRESS", 10f, purple, true))
        taskCard.addView(label(if (taskTotal == 0) "No checklist tasks yet" else "$taskDone of $taskTotal tasks completed", 16f, ink, true).apply { setPadding(0, dp(5), 0, dp(3)) })
        val taskProgress = if (taskTotal == 0) 0 else (taskDone * 100 / taskTotal)
        taskCard.addView(label(if (taskTotal == 0) "Add ☐ checklist lines in any note to track progress here." else "$taskProgress% complete across all notes", 11f, muted))
        val progressTrack = android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = taskProgress
            progressTintList = android.content.res.ColorStateList.valueOf(purple)
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(Color.rgb(237, 236, 245))
        }
        taskCard.addView(progressTrack, LinearLayout.LayoutParams(-1, dp(7)).apply { topMargin = dp(10) })
        content.addView(taskCard, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })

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

    private fun chooseNoteTemplate() {
        val templates = arrayOf("Blank note", "Study notes", "Meeting notes", "To-do list")
        AlertDialog.Builder(this)
            .setTitle("Start a new note")
            .setItems(templates) { _, which ->
                val note = when (which) {
                    1 -> Note(UUID.randomUUID().toString(), "Study Notes", "TOPIC\n\nKey ideas\n• \n\nQuestions\n• \n\nRevision checklist\n☐ ", System.currentTimeMillis(), false, notes.size % 4)
                    2 -> Note(UUID.randomUUID().toString(), "Meeting Notes", "DATE\n\nAgenda\n• \n\nDiscussion\n• \n\nDecisions\n• \n\nAction items\n☐ ", System.currentTimeMillis(), false, notes.size % 4)
                    3 -> Note(UUID.randomUUID().toString(), "To-do List", "☐ \n☐ \n☐ ", System.currentTimeMillis(), false, notes.size % 4)
                    else -> null
                }
                openEditor(note)
            }
            .show()
    }

    private fun noteCard(note: Note): View {
        val colors = intArrayOf(Color.rgb(235, 234, 255), Color.rgb(255, 240, 230), Color.rgb(229, 246, 238), Color.rgb(252, 235, 242))
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = shape(colors[note.color.coerceIn(0, 3)], 20)
            setPadding(dp(15), dp(14), dp(15), dp(13))
            contentDescription = "Open note: " + note.title.ifBlank { "Untitled note" }
            setOnClickListener { performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK); openEditor(note) }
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
        if (note != null) toolbar.addView(action("Copy") { duplicateCurrent() }, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(6) })
        if (note != null) toolbar.addView(action("Delete") { deleteCurrent() }, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(6) })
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
        tools.addView(action("✓ Task") { toggleTaskAtCursor() }, LinearLayout.LayoutParams(dp(76), -2).apply { marginEnd = dp(5) })
        tools.addView(action("Heading") { insertAtCursor("\n\n— ") }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(5) })
        tools.addView(action("• Bullet") { insertAtCursor("• ") }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(5) })
        tools.addView(action("Date") { insertAtCursor(SimpleDateFormat("d MMM yyyy • h:mm a", Locale.getDefault()).format(Date())) }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(5) })
        tools.addView(action("A−") { adjustEditorTextSize(-1f) }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(5) })
        tools.addView(action("A+") { adjustEditorTextSize(1f) }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(5) })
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
            textSize = editorTextSize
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

    private fun toggleTaskAtCursor() {
        val field = bodyField ?: return
        val text = field.text
        val cursor = field.selectionStart.coerceIn(0, text.length)
        val lineStart = text.toString().lastIndexOf('\n', cursor - 1).let { if (it < 0) 0 else it + 1 }
        val nextBreak = text.toString().indexOf('\n', cursor)
        val lineEnd = if (nextBreak < 0) text.length else nextBreak
        val line = text.substring(lineStart, lineEnd)
        val updated = when {
            line.trimStart().startsWith("☐") -> line.replaceFirst("☐", "☑")
            line.trimStart().startsWith("☑") -> line.replaceFirst("☑", "☐")
            else -> "☐ " + line
        }
        text.replace(lineStart, lineEnd, updated)
        field.setSelection((lineStart + updated.length).coerceAtMost(text.length))
        field.requestFocus()
    }

    private fun adjustEditorTextSize(delta: Float) {
        editorTextSize = (editorTextSize + delta).coerceIn(14f, 26f)
        prefs.edit().putFloat("editor_text_size", editorTextSize).apply()
        bodyField?.textSize = editorTextSize
    }

    private fun duplicateCurrent() {
        saveEditor()
        val source = current ?: return
        val duplicate = source.copy(
            id = UUID.randomUUID().toString(),
            title = (source.title.ifBlank { "Untitled note" }) + " (copy)",
            updated = System.currentTimeMillis(),
            pinned = false,
            color = (source.color + 1) % 4
        )
        notes.add(duplicate)
        persistNotes()
        writing = false
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(bodyField?.windowToken, 0)
        openEditor(duplicate)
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
            val readingMinutes = if (wordCount == 0) 0 else (wordCount + 199) / 200
            editorStatus?.text = "Saved · $wordCount words · ${body.length} characters · $readingMinutes min read"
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
        item("Auto Notes","Create notes from links, PDFs, audio and video; record meetings"){showAutoNotes()}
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
        if (meetingRecording) { finishMeetingRecording(true); showHome() }
        else if (current != null) closeEditor()
        else if (autoNotesOpen) showHome()
        else super.onBackPressed()
    }

    override fun onDestroy() {
        if (meetingRecording) finishMeetingRecording(true, false)
        try { meetingPlayer?.release() } catch (_: Exception) {}
        meetingPlayer = null
        importExecutor.shutdown()
        super.onDestroy()
    }

    private fun showAutoNotes() {
        autoNotesOpen = true
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(16))
            setBackgroundColor(page)
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(action("‹ Notes") { showHome() })
        top.addView(label("AUTO NOTES", 12f, purple, true).apply { gravity = Gravity.CENTER; setPadding(dp(18), 0, 0, 0) })
        root.addView(top)
        val scroll = ScrollView(this).apply { isFillViewport = false }
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(18), 0, dp(18)) }
        content.addView(label("Turn source material into notes.", 25f, ink, true))
        content.addView(label("Paste a video or webpage link, import a PDF/audio/video file, or record a meeting. Everything you create is saved in Notes on this device.", 14f, muted).apply { setPadding(0, dp(8), 0, dp(18)) })
        val linkField = EditText(this).apply {
            hint = "Paste a video or webpage link"
            textSize = 14f
            setTextColor(ink)
            setHintTextColor(muted)
            setSingleLine(true)
            background = shape(Color.WHITE, 16, Color.rgb(232, 233, 240))
            setPadding(dp(14), dp(13), dp(14), dp(13))
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
        }
        content.addView(linkField, LinearLayout.LayoutParams(-1, dp(52)))
        content.addView(action("Create notes from link", true) {
            val link = linkField.text.toString().trim()
            if (link.isBlank()) autoNotesStatus?.text = "Paste a link first."
            else processAutoLink(link)
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(9) })
        content.addView(label("IMPORT A FILE", 11f, purple, true).apply { setPadding(0, dp(24), 0, dp(8)) })
        content.addView(action("Choose PDF / audio / video / text file") {
            autoSourcePicker.launch(arrayOf("application/pdf", "audio/*", "video/*", "text/plain", "text/*"))
        }, LinearLayout.LayoutParams(-1, -2))
        content.addView(label("MEETING RECORDER", 11f, purple, true).apply { setPadding(0, dp(24), 0, dp(8)) })
        content.addView(label("Records meeting audio first, then asks Android speech recognition to transcribe the saved audio if the installed service supports file input.", 13f, muted).apply { setPadding(0, 0, 0, dp(10)) })
        meetingRecordButton = action(if (meetingRecording) "■ Stop & save meeting" else "● Start meeting recording", !meetingRecording) {
            if (meetingRecording) finishMeetingRecording(true) else {
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startMeetingRecording()
                else meetingPermission.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
        content.addView(meetingRecordButton, LinearLayout.LayoutParams(-1, -2))
        content.addView(action("Play latest meeting recording") { playLatestMeeting() }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        autoNotesStatus = label(
            if (meetingRecording) "Recording in progress…" else "Ready. Imported text is extracted locally; audio/video transcription depends on your device's speech service.",
            12f, muted
        ).apply {
            gravity = Gravity.START
            background = shape(Color.WHITE, 16)
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }
        content.addView(autoNotesStatus, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
        content.addView(label("NOTES WORKFLOW", 11f, purple, true).apply { setPadding(0, dp(22), 0, dp(7)) })
        content.addView(label("• PDFs: extract selectable text and place it into a new note.\n• Video links: fetch public YouTube captions when available; otherwise save the link and page details.\n• Audio/video files: attach a persistent file reference and ask the installed speech service to transcribe when it supports audio-file input.\n• Meetings: save the audio first, then request a transcript from a compatible Android speech service.", 13f, muted))
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        root.alpha = 0f
        root.translationY = dp(14).toFloat()
        root.animate().alpha(1f).translationY(0f).setDuration(320).setInterpolator(android.view.animation.DecelerateInterpolator()).start()
    }

    private fun createAutoNote(title: String, body: String) {
        val note = Note(UUID.randomUUID().toString(), title.ifBlank { "Auto note" }, body, System.currentTimeMillis(), false, notes.size % 4)
        notes.add(0, note)
        persistNotes()
        Toast.makeText(this, "Auto note saved", Toast.LENGTH_SHORT).show()
    }

    private fun importAutoSource(uri: Uri) {
        try {
            try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            val mime = contentResolver.getType(uri).orEmpty()
            val name = queryDisplayName(uri)
            when {
                mime.equals("application/pdf", true) || name.endsWith(".pdf", true) -> {
                    autoNotesStatus?.text = "Extracting PDF text…"
                    importExecutor.execute {
                        try {
                            PDFBoxResourceLoader.init(applicationContext)
                            val extracted = contentResolver.openInputStream(uri)?.use { input ->
                                PDDocument.load(input).use { document -> PDFTextStripper().getText(document) }
                            }.orEmpty().take(50000)
                            val body = if (extracted.isBlank()) {
                                "SOURCE FILE\n" + name + "\n\nNo selectable text was found. This may be a scanned/image-only PDF."
                            } else autoNoteBody("PDF text", uri.toString(), extracted)
                            runOnUiThread {
                                createAutoNote(name.substringBeforeLast('.', name).ifBlank { "PDF notes" }, body)
                                autoNotesStatus?.text = if (extracted.isBlank()) "PDF imported, but it contains no selectable text." else "PDF text extracted and saved."
                            }
                        } catch (e: Exception) {
                            runOnUiThread { autoNotesStatus?.text = "Could not read this PDF: " + (e.message ?: "unsupported PDF") }
                        }
                    }
                }
                mime.startsWith("text/") || name.endsWith(".txt", true) -> {
                    importExecutor.execute {
                        try {
                            val extracted = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty().take(50000)
                            runOnUiThread {
                                createAutoNote(name.substringBeforeLast('.', name).ifBlank { "Imported notes" }, autoNoteBody("Imported text", uri.toString(), extracted))
                                autoNotesStatus?.text = "Text extracted and saved."
                            }
                        } catch (e: Exception) { runOnUiThread { autoNotesStatus?.text = "Could not read file: " + (e.message ?: "read error") } }
                    }
                }
                mime.startsWith("audio/") || mime.startsWith("video/") || name.endsWith(".mp3", true) || name.endsWith(".m4a", true) || name.endsWith(".mp4", true) || name.endsWith(".wav", true) -> {
                    pendingMediaUri = uri
                    pendingMediaName = name
                    pendingMediaMime = mime.ifBlank { "unknown" }
                    if (Build.VERSION.SDK_INT >= 31) {
                        try {
                            val speech = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(RecognizerIntent.EXTRA_AUDIO_INJECT_SOURCE, uri)
                                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            autoNotesStatus?.text = "Asking the installed speech service to transcribe the selected media…"
                            mediaTranscription.launch(speech)
                        } catch (_: Exception) {
                            createMediaAttachmentNote(uri, name, mime)
                        }
                    } else createMediaAttachmentNote(uri, name, mime)
                }
                else -> createMediaAttachmentNote(uri, name, mime)
            }
        } catch (e: Exception) {
            autoNotesStatus?.text = "Could not import this source: " + (e.message ?: "permission error")
        }
    }

    private fun createMediaAttachmentNote(uri: Uri, name: String, mime: String) {
        createAutoNote(name.substringBeforeLast('.', name).ifBlank { "Media notes" },
            "SOURCE FILE\n" + name + "\nMIME TYPE\n" + mime + "\nATTACHMENT URI\n" + uri.toString() +
            "\n\nTRANSCRIPT\nThis file is attached by reference. The installed Android speech service did not provide file transcription on this device.")
        autoNotesStatus?.text = "Media reference saved. Transcription was not available from the installed service."
    }

    private fun queryDisplayName(uri: Uri): String {
        var name = uri.lastPathSegment ?: "Imported file"
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) name = cursor.getString(index) ?: name
            }
        }
        return name
    }

    private fun autoNoteBody(kind: String, source: String, text: String): String {
        val clean = text.trim()
        val sentences = clean.replace(Regex("\\s+"), " ").split(Regex("(?<=[.!?])\\s+")).filter { it.isNotBlank() }
        val outline = sentences.take(5).joinToString("\\n") { "• " + it.take(260) }
        val outlineText = if (outline.isBlank()) "No outline could be generated from the extracted text." else outline
        return "SOURCE TYPE\\n" + kind + "\\nSOURCE REFERENCE\\n" + source +
            "\\n\\nQUICK OUTLINE\\n" + outlineText + "\\n\\nEXTRACTED CONTENT\\n" + clean
    }

    private fun processAutoLink(link: String) {
        val parsed = try { Uri.parse(link) } catch (_: Exception) { null }
        if (parsed == null || parsed.scheme !in listOf("https", "http") || parsed.host.isNullOrBlank()) {
            autoNotesStatus?.text = "Enter a valid http or https link."
            return
        }
        autoNotesStatus?.text = "Reading the link and looking for public captions…"
        importExecutor.execute {
            try {
                val videoId = Regex("(?:youtu\\.be/|youtube\\.com/(?:watch\\?v=|embed/|shorts/))([A-Za-z0-9_-]{11})").find(link)?.groupValues?.get(1)
                    ?: Regex("[?&]v=([A-Za-z0-9_-]{11})").find(link)?.groupValues?.get(1)
                val captions = if (videoId != null) fetchYouTubeCaptions(videoId) else ""
                val metadata = try { fetchPageDetails(link) } catch (_: Exception) { Pair("", "") }
                val title = metadata.first.ifBlank { if (videoId != null) "YouTube video notes" else parsed.host ?: "Link notes" }
                val body = if (captions.isNotBlank()) {
                    autoNoteBody("Video captions", link, captions)
                } else {
                    "SOURCE LINK\n" + link + "\n\nPAGE TITLE\n" + title +
                    "\n\nPAGE DESCRIPTION\n" + metadata.second +
                    "\n\nTRANSCRIPT\nNo public captions/transcript were accessible for this link. The link and page details are saved; a transcript is not fabricated."
                }
                runOnUiThread {
                    createAutoNote(title, body)
                    autoNotesStatus?.text = if (captions.isNotBlank()) "Public captions found. Transcript and outline saved." else "Link details saved. No public transcript was available."
                }
            } catch (e: Exception) {
                runOnUiThread { autoNotesStatus?.text = "Could not read link: " + (e.message ?: "network error") }
            }
        }
    }

    private fun fetchYouTubeCaptions(id: String): String {
        val languages = listOf(Locale.getDefault().language, "en", "hi").distinct()
        val endpoints = languages.flatMap { language ->
            listOf(
                "https://www.youtube.com/api/timedtext?v=" + id + "&lang=" + language + "&kind=asr&fmt=srv3",
                "https://www.youtube.com/api/timedtext?v=" + id + "&lang=" + language + "&fmt=srv3"
            )
        }
        for (endpoint in endpoints) {
            try {
                val connection = URL(endpoint).openConnection() as HttpURLConnection
                connection.connectTimeout = 9000
                connection.readTimeout = 9000
                connection.setRequestProperty("User-Agent", "Mozilla/5.0")
                val xml = connection.inputStream.bufferedReader().use { it.readText().take(200000) }
                connection.disconnect()
                val parts = Regex("<(?:text|s)[^>]*>(.*?)</(?:text|s)>", RegexOption.DOT_MATCHES_ALL).findAll(xml)
                    .map { Html.fromHtml(it.groupValues[1], Html.FROM_HTML_MODE_LEGACY).toString().trim() }
                    .filter { it.isNotBlank() }.toList()
                if (parts.isNotEmpty()) return parts.joinToString(" ").take(30000)
            } catch (_: Exception) {}
        }
        return ""
    }

    private fun fetchPageDetails(link: String): Pair<String, String> {
        val connection = URL(link).openConnection() as HttpURLConnection
        connection.connectTimeout = 9000
        connection.readTimeout = 9000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "Mozilla/5.0")
        return try {
            val html = connection.inputStream.bufferedReader().use { it.readText().take(300000) }
            val titleRaw = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(html)?.groupValues?.get(1).orEmpty()
            val descRaw = Regex("<meta[^>]+name=[\\\"']description[\\\"'][^>]+content=[\\\"'](.*?)[\\\"'][^>]*>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(html)?.groupValues?.get(1).orEmpty()
            Pair(Html.fromHtml(titleRaw, Html.FROM_HTML_MODE_LEGACY).toString().trim(), Html.fromHtml(descRaw, Html.FROM_HTML_MODE_LEGACY).toString().trim())
        } finally { connection.disconnect() }
    }

    private fun startMeetingRecording() {
        if (meetingRecording) return
        try {
            val folder = File(getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: filesDir, "Meeting Recordings")
            if (!folder.exists() && !folder.mkdirs()) throw IllegalStateException("Cannot create recording folder")
            val file = File(folder, "Meeting-" + System.currentTimeMillis() + ".m4a")
            val recorder = MediaRecorder()
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioSamplingRate(44100)
            recorder.setAudioEncodingBitRate(128000)
            recorder.setOutputFile(file.absolutePath)
            recorder.prepare()
            recorder.start()
            meetingRecorder = recorder
            meetingFile = file
            lastMeetingFile = file.absolutePath
            prefs.edit().putString("last_meeting_file", lastMeetingFile).apply()
            meetingRecording = true
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            meetingRecordButton?.text = "■ Stop & save meeting"
            meetingRecordButton?.background = shape(Color.rgb(255, 232, 232), 15)
            autoNotesStatus?.text = "Recording meeting audio. Transcription will be attempted after you stop recording."
        } catch (e: Exception) {
            meetingRecorder?.release()
            meetingRecorder = null
            autoNotesStatus?.text = "Could not start recording: " + (e.message ?: "microphone unavailable")
        }
    }

    private fun finishMeetingRecording(saveNote: Boolean, requestTranscript: Boolean = true) {
        if (!meetingRecording) return
        meetingRecording = false
        var recorderError = false
        try { meetingRecorder?.stop() } catch (_: Exception) { recorderError = true }
        try { meetingRecorder?.reset() } catch (_: Exception) {}
        try { meetingRecorder?.release() } catch (_: Exception) {}
        meetingRecorder = null
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        meetingRecordButton?.text = "● Start meeting recording"
        meetingRecordButton?.background = shape(Color.rgb(237, 236, 255), 15)
        val file = meetingFile
        if (!saveNote || file == null || !file.exists() || file.length() == 0L) {
            autoNotesStatus?.text = if (recorderError) "The recording could not be finalized." else "Recording stopped."
            return
        }
        if (requestTranscript && Build.VERSION.SDK_INT >= 31) {
            try {
                val contentUri = FileProvider.getUriForFile(this, packageName + ".files", file)
                pendingMediaUri = contentUri
                pendingMediaName = file.name
                pendingMediaMime = "audio/mp4"
                pendingMediaExtra = "MEETING AUDIO FILE PATH\\n" + file.absolutePath
                val speech = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                    putExtra(RecognizerIntent.EXTRA_AUDIO_INJECT_SOURCE, contentUri)
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                autoNotesStatus?.text = "Recording saved. Asking Android's speech service to transcribe the audio…"
                mediaTranscription.launch(speech)
                return
            } catch (_: Exception) {
                pendingMediaUri = null
                pendingMediaName = ""
                pendingMediaMime = ""
                pendingMediaExtra = ""
            }
        }
        val body = "MEETING RECORDING\\n" + Date().toString() + "\\nAUDIO FILE\\n" + file.absolutePath +
            "\\n\\nTRANSCRIPT\\nThe audio is saved. File transcription was not available from the installed speech service on this Android version."
        createAutoNote("Meeting • " + SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()).format(Date()), body)
        autoNotesStatus?.text = if (recorderError) "Recording stopped, but the file may be incomplete." else "Meeting audio saved as a note."
    }

    private fun playLatestMeeting() {
        val path = lastMeetingFile.ifBlank { prefs.getString("last_meeting_file", "").orEmpty() }
        if (path.isBlank() || !File(path).exists()) {
            autoNotesStatus?.text = "No meeting recording was found on this device."
            return
        }
        try {
            meetingPlayer?.release()
            meetingPlayer = MediaPlayer()
            meetingPlayer?.setDataSource(path)
            meetingPlayer?.setOnPreparedListener { it.start(); autoNotesStatus?.text = "Playing latest meeting recording…" }
            meetingPlayer?.setOnCompletionListener { it.release(); meetingPlayer = null; autoNotesStatus?.text = "Playback finished." }
            meetingPlayer?.prepareAsync()
        } catch (e: Exception) {
            autoNotesStatus?.text = "Could not play recording: " + (e.message ?: "playback error")
        }
    }
}