package app.swapapps.calendar

import android.app.Activity
import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.CalendarContract
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class MainActivity:Activity() {
    private lateinit var events:LinearLayout
    private val prefs by lazy { getSharedPreferences("events",MODE_PRIVATE) }
    private val dateFormat=SimpleDateFormat("EEE, dd MMM yyyy",Locale.getDefault())

    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor=Color.rgb(11,16,32); window.navigationBarColor=Color.rgb(11,16,32)
        val root=LinearLayout(this).apply { orientation=1; setPadding(20,26,20,20); setBackgroundColor(Color.rgb(11,16,32)) }
        root.addView(TextView(this).apply { text="SWAP CALENDAR"; textSize=13f; setTextColor(Color.rgb(165,243,108)) })
        root.addView(TextView(this).apply { text="Plan your days"; textSize=28f; setTextColor(Color.WHITE); setPadding(0,10,0,8) })
        root.addView(Button(this).apply { text="Add an event"; isAllCaps=false; setOnClickListener { addEvent() } },LinearLayout.LayoutParams(-1,52).apply { topMargin=12 })
        root.addView(Button(this).apply { text="Add event to phone calendar"; isAllCaps=false; setOnClickListener { openPhoneCalendar() } },LinearLayout.LayoutParams(-1,48).apply { topMargin=8 })
        root.addView(TextView(this).apply { text="My events"; textSize=16f; setTextColor(Color.WHITE); setPadding(0,20,0,8) })
        events=LinearLayout(this).apply { orientation=1 }
        root.addView(events,LinearLayout.LayoutParams(-1,0,1f))
        setContentView(root)
        render()
    }

    private fun addEvent() {
        val input=EditText(this).apply { hint="Event title"; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY) }
        android.app.AlertDialog.Builder(this).setTitle("New event").setView(input)
            .setPositiveButton("Choose date") { _,_ ->
                val now=Calendar.getInstance()
                DatePickerDialog(this,{ _,year,month,day ->
                    val selected=Calendar.getInstance().apply { set(year,month,day,12,0,0) }
                    val array=JSONArray(prefs.getString("items","[]"))
                    array.put(JSONObject().put("title",input.text.toString().ifBlank { "New event" }).put("time",selected.timeInMillis))
                    prefs.edit().putString("items",array.toString()).apply()
                    render()
                },now.get(Calendar.YEAR),now.get(Calendar.MONTH),now.get(Calendar.DAY_OF_MONTH)).show()
            }.setNegativeButton("Cancel",null).show()
    }

    private fun render() {
        events.removeAllViews()
        val array=JSONArray(prefs.getString("items","[]"))
        val items=(0 until array.length()).map { array.getJSONObject(it) }.sortedBy { it.optLong("time") }
        items.forEach { item ->
            val card=LinearLayout(this).apply { orientation=1; setPadding(13,12,13,12); setBackgroundColor(Color.rgb(21,31,50)) }
            card.addView(TextView(this).apply { text=item.optString("title"); textSize=15f; setTextColor(Color.WHITE) })
            card.addView(TextView(this).apply { text=dateFormat.format(item.optLong("time")); textSize=12f; setTextColor(Color.rgb(165,243,108)); setPadding(0,4,0,0) })
            events.addView(card)
            events.addView(View(this).apply { layoutParams=LinearLayout.LayoutParams(-1,8) })
        }
        if(items.isEmpty()) events.addView(TextView(this).apply { text="Your events will appear here."; textSize=13f; setTextColor(Color.LTGRAY); setPadding(0,10,0,10) })
    }

    private fun openPhoneCalendar() {
        try {
            val i=Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI)
            startActivity(i)
        } catch (_:Exception) {
            try { startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("content://com.android.calendar/time"))) } catch (_:Exception) {}
        }
    }
}
