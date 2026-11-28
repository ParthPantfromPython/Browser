package app.swaphub.calculator
import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.*
class MainActivity : Activity() {
    private lateinit var a: EditText
    private lateinit var b: EditText
    private lateinit var result: TextView
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor=Color.rgb(11,16,32); window.navigationBarColor=Color.rgb(11,16,32)
        val root=LinearLayout(this).apply { orientation=1; setPadding(22,28,22,22); setBackgroundColor(Color.rgb(11,16,32)) }
        root.addView(TextView(this).apply { text="SWAPHUB / CALCULATOR"; textSize=12f; setTextColor(Color.rgb(165,243,108)) })
        root.addView(TextView(this).apply { text="The numbers\nare yours."; textSize=29f; setTextColor(Color.WHITE); setPadding(0,16,0,8) })
        a=field("First number"); b=field("Second number")
        root.addView(a,params()); root.addView(b,params())
        result=TextView(this).apply { text="Result appears here"; textSize=22f; setTextColor(Color.WHITE); gravity=Gravity.CENTER; background=rounded(); setPadding(12,22,12,22) }
        root.addView(result,LinearLayout.LayoutParams(-1,-2).apply { topMargin=18; bottomMargin=12 })
        val row=LinearLayout(this).apply { orientation=0 }
        listOf("+","−","×","÷").forEach { op ->
            row.addView(Button(this).apply {
                text=op; textSize=20f; isAllCaps=false; setOnClickListener { calculate(op) }
            },LinearLayout.LayoutParams(0,54,1f).apply { marginEnd=5 })
        }
        root.addView(row)
        root.addView(TextView(this).apply { text="Calculations happen locally on your phone."; textSize=12f; setTextColor(Color.LTGRAY); setPadding(0,18,0,0) })
        setContentView(root)
    }
    private fun field(h:String)=EditText(this).apply {
        hint=h; setHintTextColor(Color.GRAY); setTextColor(Color.WHITE); textSize=17f
        inputType=android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL or android.text.InputType.TYPE_NUMBER_FLAG_SIGNED
        setPadding(16,12,16,12); background=rounded()
    }
    private fun params()=LinearLayout.LayoutParams(-1,54).apply { topMargin=16 }
    private fun calculate(op:String) {
        val x=a.text.toString().toDoubleOrNull(); val y=b.text.toString().toDoubleOrNull()
        if(x==null||y==null) { result.text="Enter two valid numbers"; return }
        if(op=="÷"&&y==0.0) { result.text="Cannot divide by zero"; return }
        val value=when(op) { "+"->x+y; "−"->x-y; "×"->x*y; else->x/y }
        result.text=if(value.isFinite()) value.toString().removeSuffix(".0") else "Result too large"
    }
    private fun rounded()=GradientDrawable().apply { setColor(Color.rgb(21,31,50)); cornerRadius=18f }
}
