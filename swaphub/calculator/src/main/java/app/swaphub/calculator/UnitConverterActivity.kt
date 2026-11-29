package app.swaphub.calculator

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import java.text.DecimalFormat
import java.util.Locale
import kotlin.math.pow

class UnitConverterActivity : Activity() {
    private data class MeasureMeasureUnit(val name: String, val factor: Double = 1.0)
    private data class Category(val name: String, val units: List<MeasureUnit>)

    private val categories = listOf(
        Category("Length", listOf(MeasureUnit("Meter",1.0),MeasureUnit("Kilometer",1000.0),MeasureUnit("Centimeter",0.01),MeasureUnit("Millimeter",0.001),MeasureUnit("Mile",1609.344),MeasureUnit("Foot",0.3048),MeasureUnit("Inch",0.0254),MeasureUnit("Yard",0.9144))),
        Category("Mass", listOf(MeasureUnit("Kilogram",1.0),MeasureUnit("Gram",0.001),MeasureUnit("Milligram",0.000001),MeasureUnit("Metric tonne",1000.0),MeasureUnit("Pound",0.45359237),MeasureUnit("Ounce",0.028349523125))),
        Category("Temperature", listOf(MeasureUnit("Celsius"),MeasureUnit("Fahrenheit"),MeasureUnit("Kelvin"))),
        Category("Area", listOf(MeasureUnit("Square meter",1.0),MeasureUnit("Square kilometer",1_000_000.0),MeasureUnit("Hectare",10_000.0),MeasureUnit("Square foot",0.09290304),MeasureUnit("Acre",4046.8564224))),
        Category("Volume", listOf(MeasureUnit("Liter",1.0),MeasureUnit("Milliliter",0.001),MeasureUnit("Cubic meter",1000.0),MeasureUnit("US gallon",3.785411784),MeasureUnit("US cup",0.2365882365),MeasureUnit("US fluid ounce",0.0295735296))),
        Category("Speed", listOf(MeasureUnit("Meter/second",1.0),MeasureUnit("Kilometer/hour",1.0/3.6),MeasureUnit("Mile/hour",0.44704),MeasureUnit("Knot",0.514444))),
        Category("Time", listOf(MeasureUnit("Second",1.0),MeasureUnit("Minute",60.0),MeasureUnit("Hour",3600.0),MeasureUnit("Day",86400.0),MeasureUnit("Week",604800.0))),
        Category("Data", listOf(MeasureUnit("Byte",1.0),MeasureUnit("KB · 1024",1024.0),MeasureUnit("MB · 1024²",1024.0.pow(2)),MeasureUnit("GB · 1024³",1024.0.pow(3)),MeasureUnit("TB · 1024⁴",1024.0.pow(4))))
    )

    private lateinit var amount: EditText
    private lateinit var fromSpinner: Spinner
    private lateinit var toSpinner: Spinner
    private lateinit var result: TextView
    private lateinit var detail: TextView
    private lateinit var categoryRow: LinearLayout
    private var selectedCategory = 0
    private val bg = Color.rgb(246,247,252)
    private val ink = Color.rgb(31,35,52)
    private val muted = Color.rgb(126,130,148)
    private val accent = Color.rgb(99,87,224)

    private fun dp(v:Int) = (v * resources.displayMetrics.density).toInt()
    private fun shape(color:Int, radius:Int = 17, stroke:Int = 0) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
        if (stroke != 0) setStroke(dp(1), stroke)
    }
    private fun label(value:String, size:Float, color:Int, bold:Boolean=false) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }
    private fun action(value:String, filled:Boolean=false, onClick:()->Unit) = TextView(this).apply {
        text=value; textSize=13f; gravity=Gravity.CENTER; setTypeface(typeface,Typeface.BOLD)
        setTextColor(if(filled) Color.WHITE else accent)
        background=shape(if(filled) accent else Color.rgb(237,236,255),14)
        setPadding(dp(14),dp(12),dp(14),dp(12)); setOnClickListener{onClick()}
    }

    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor=bg
        window.navigationBarColor=bg
        window.decorView.systemUiVisibility=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        buildUi()
        renderUnits()
        calculate()
    }

    private fun buildUi() {
        val root=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(dp(18),dp(15),dp(18),dp(16))
            setBackgroundColor(bg)
        }
        val top=LinearLayout(this).apply{orientation=0;gravity=Gravity.CENTER_VERTICAL}
        top.addView(action("‹"){finish()},LinearLayout.LayoutParams(dp(48),dp(44)))
        val heading=LinearLayout(this).apply{orientation=1;setPadding(dp(12),0,0,0)}
        heading.addView(label("UNIT CONVERTER",12f,accent,true))
        heading.addView(label("Convert everyday measurements",12f,muted))
        top.addView(heading,LinearLayout.LayoutParams(0,-2,1f))
        top.addView(action("Swap"){swapUnits()},LinearLayout.LayoutParams(-2,dp(42)))
        root.addView(top)

        val scroll=HorizontalScrollView(this).apply{isHorizontalScrollBarEnabled=false}
        categoryRow=LinearLayout(this).apply{orientation=0}
        scroll.addView(categoryRow)
        root.addView(scroll,LinearLayout.LayoutParams(-1,dp(54)).apply{topMargin=dp(16)})

        root.addView(label("VALUE",10f,muted,true).apply{setPadding(dp(2),dp(13),0,dp(7))})
        amount=EditText(this).apply{
            hint="Enter a value"; textSize=25f; setTextColor(ink); setHintTextColor(muted)
            inputType=android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL or android.text.InputType.TYPE_NUMBER_FLAG_SIGNED
            background=shape(Color.WHITE,18,Color.rgb(230,231,240)); setPadding(dp(16),dp(15),dp(16),dp(15))
            setSingleLine(true)
        }
        root.addView(amount,LinearLayout.LayoutParams(-1,dp(62)))

        val unitRow=LinearLayout(this).apply{orientation=0;gravity=Gravity.CENTER_VERTICAL}
        val fromBox=LinearLayout(this).apply{orientation=1}
        fromBox.addView(label("FROM",10f,muted,true).apply{setPadding(dp(2),0,0,dp(6))})
        fromSpinner=Spinner(this)
        fromBox.addView(fromSpinner,LinearLayout.LayoutParams(-1,dp(54)))
        val toBox=LinearLayout(this).apply{orientation=1}
        toBox.addView(label("TO",10f,muted,true).apply{setPadding(dp(2),0,0,dp(6))})
        toSpinner=Spinner(this)
        toBox.addView(toSpinner,LinearLayout.LayoutParams(-1,dp(54)))
        unitRow.addView(fromBox,LinearLayout.LayoutParams(0,-2,1f).apply{marginEnd=dp(8)})
        unitRow.addView(toBox,LinearLayout.LayoutParams(0,-2,1f).apply{marginStart=dp(8)})
        root.addView(unitRow,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(18)})

        val resultCard=LinearLayout(this).apply{
            orientation=1; background=shape(Color.WHITE,22,Color.rgb(230,231,240))
            setPadding(dp(18),dp(17),dp(18),dp(18))
        }
        resultCard.addView(label("RESULT",10f,muted,true))
        result=label("0",34f,ink,true).apply{gravity=Gravity.END;maxLines=2}
        resultCard.addView(result,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(8)})
        detail=label("Choose units to see the conversion.",11f,muted).apply{gravity=Gravity.END}
        resultCard.addView(detail,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(6)})
        root.addView(resultCard,LinearLayout.LayoutParams(-1,0,1f).apply{topMargin=dp(20);bottomMargin=dp(12)})

        val footer=LinearLayout(this).apply{orientation=0;gravity=Gravity.CENTER_VERTICAL}
        footer.addView(action("Clear"){amount.setText("")},LinearLayout.LayoutParams(0,-2,1f).apply{marginEnd=dp(8)})
        footer.addView(action("Copy result",true){copyResult()},LinearLayout.LayoutParams(0,-2,1f).apply{marginStart=dp(8)})
        root.addView(footer)
        setContentView(root)

        amount.addTextChangedListener(object:TextWatcher{
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){calculate()}
            override fun afterTextChanged(s:Editable?){}
        })
        val listener=object:android.widget.AdapterView.OnItemSelectedListener{
            override fun onNothingSelected(parent:android.widget.AdapterView<*>?){}
            override fun onItemSelected(parent:android.widget.AdapterView<*>?,view:View?,position:Int,id:Long){calculate()}
        }
        fromSpinner.onItemSelectedListener=listener
        toSpinner.onItemSelectedListener=listener
    }

    private fun renderUnits() {
        categoryRow.removeAllViews()
        categories.forEachIndexed{index,category->
            val chip=action(category.name,index==selectedCategory){selectedCategory=index;renderUnits()}
            categoryRow.addView(chip,LinearLayout.LayoutParams(-2,dp(40)).apply{marginEnd=dp(7)})
        }
        val names=categories[selectedCategory].units.map{it.name}
        val adapter=ArrayAdapter(this,android.R.layout.simple_spinner_item,names).apply{
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        fromSpinner.adapter=adapter
        toSpinner.adapter=adapter
        fromSpinner.setSelection(0)
        toSpinner.setSelection(if(names.size>1)1 else 0)
        calculate()
    }

    private fun swapUnits() {
        val from=fromSpinner.selectedItemPosition
        val to=toSpinner.selectedItemPosition
        fromSpinner.setSelection(to)
        toSpinner.setSelection(from)
        calculate()
    }

    private fun convertTemperature(value:Double,from:String,to:String):Double {
        val celsius=when(from){
            "Fahrenheit"->(value-32.0)*5.0/9.0
            "Kelvin"->value-273.15
            else->value
        }
        return when(to){
            "Fahrenheit"->celsius*9.0/5.0+32.0
            "Kelvin"->celsius+273.15
            else->celsius
        }
    }

    private fun calculate() {
        if(!::amount.isInitialized || !::fromSpinner.isInitialized || fromSpinner.selectedItem==null || toSpinner.selectedItem==null)return
        val value=amount.text.toString().trim().toDoubleOrNull()
        if(value==null){result.text="—";detail.text="Enter a number to convert.";return}
        val category=categories[selectedCategory]
        val from=category.units[fromSpinner.selectedItemPosition]
        val to=category.units[toSpinner.selectedItemPosition]
        val converted=if(category.name=="Temperature")convertTemperature(value,from.name,to.name)
            else value*from.factor/to.factor
        if(!converted.isFinite()){result.text="Out of range";detail.text="Try a smaller value.";return}
        result.text=DecimalFormat("#,##0.##########").format(converted)
        detail.text="${format(value)} ${from.name} = ${format(converted)} ${to.name}"
    }

    private fun format(value:Double)=DecimalFormat("#,##0.########").format(value)

    private fun copyResult() {
        val value=result.text.toString()
        if(value.isBlank()||value=="—"||value=="Out of range")return
        val clipboard=getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Unit conversion",value))
        Toast.makeText(this,"Result copied",Toast.LENGTH_SHORT).show()
    }
}
