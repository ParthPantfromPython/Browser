package app.swaphub.notes
import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.widget.*
class MainActivity : Activity() {
    private lateinit var note: EditText
    private lateinit var status: TextView
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(11,16,32); window.navigationBarColor = Color.rgb(11,16,32)
        val root = LinearLayout(this).apply { orientation=1; setPadding(22,28,22,22); setBackgroundColor(Color.rgb(11,16,32)) }
        root.addView(TextView(this).apply { text="SWAPHUB / NOTES"; textSize=12f; setTextColor(Color.rgb(165,243,108)) })
        root.addView(TextView(this).apply { text="Your thoughts,\nyour space."; textSize=29f; setTextColor(Color.WHITE); setPadding(0,16,0,8) })
        root.addView(TextView(this).apply { text="A standalone notes app. Your note stays on this device."; textSize=13f; setTextColor(Color.LTGRAY) })
        note=EditText(this).apply {
            hint="Start writing…"; setHintTextColor(Color.GRAY); setTextColor(Color.WHITE); textSize=17f
            gravity=Gravity.TOP; minLines=12; setPadding(16,16,16,16); background=rounded()
            setText(getSharedPreferences("notes",MODE_PRIVATE).getString("body",""))
            addTextChangedListener(object:TextWatcher {
                override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int) {}
                override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int) {
                    getSharedPreferences("notes",MODE_PRIVATE).edit().putString("body",s.toString()).apply()
                    status.text="Saved on this device"
                }
                override fun afterTextChanged(s:Editable?) {}
            })
        }
        root.addView(note,LinearLayout.LayoutParams(-1,0,1f).apply { topMargin=20 })
        status=TextView(this).apply { text="Saved on this device"; textSize=12f; setTextColor(Color.rgb(165,243,108)); setPadding(2,12,2,10) }
        root.addView(status)
        root.addView(Button(this).apply { text="Clear note"; isAllCaps=false; setOnClickListener { note.setText("") } },LinearLayout.LayoutParams(-1,48))
        setContentView(root)
    }
    private fun rounded()=GradientDrawable().apply { setColor(Color.rgb(21,31,50)); cornerRadius=18f }
}
