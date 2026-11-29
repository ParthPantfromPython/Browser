package app.swaphub.calculator

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.DecimalFormat
import kotlin.math.abs
import kotlin.math.pow

class PercentageActivity:Activity(){
    private data class Mode(val name:String,val title:String,val a:String,val b:String,val c:String="",val hint:String)
    private val modes=listOf(
        Mode("Percent of","Find a percentage","Percentage (%)","Number","","What is A% of B?"),
        Mode("Percent change","Calculate percentage change","Original value","New value","","How much did it change?"),
        Mode("Increase / decrease","Adjust a value","Starting value","Percentage (%)","","Increase or decrease by a percentage."),
        Mode("Discount","Calculate sale price","Original price","Discount (%)","","See your savings and final price."),
        Mode("Tax","Add tax to a price","Price before tax","Tax (%)","","Calculate tax and total."),
        Mode("Tip & split","Split a bill","Bill amount","People","Tip (%)","Calculate tip and each person's share."),
        Mode("Simple interest","Calculate simple interest","Principal","Annual rate (%)","Time (years)","Simple interest = principal × rate × time."),
        Mode("Compound interest","Calculate compound interest","Principal","Annual rate (%)","Time (years)","Compounded annually."),
        Mode("Average","Find the average","First number","Second number","Third number","Calculate the mean of three numbers.")
    )
    private var selected=0
    private lateinit var a:EditText
    private lateinit var b:EditText
    private lateinit var c:EditText
    private lateinit var cRow:LinearLayout
    private lateinit var result:TextView
    private lateinit var detail:TextView
    private lateinit var title:TextView
    private lateinit var fieldA:TextView
    private lateinit var fieldB:TextView
    private lateinit var fieldC:TextView
    private lateinit var modeStrip:LinearLayout
    private val bg=Color.rgb(246,247,252);private val ink=Color.rgb(31,35,52);private val muted=Color.rgb(126,130,148);private val purple=Color.rgb(99,87,224)
    private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()
    private fun shape(color:Int,r:Int=17)=GradientDrawable().apply{setColor(color);cornerRadius=dp(r).toFloat()}
    private fun label(s:String,size:Float,color:Int,bold:Boolean=false)=TextView(this).apply{text=s;textSize=size;setTextColor(color);if(bold)setTypeface(typeface,Typeface.BOLD)}
    private fun input(hintText:String)=EditText(this).apply{hint=hintText;textSize=19f;setTextColor(ink);setHintTextColor(muted);isSingleLine=true;inputType=android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL or android.text.InputType.TYPE_NUMBER_FLAG_SIGNED;background=shape(Color.WHITE);setPadding(dp(15),dp(13),dp(15),dp(13))}
    private fun button(s:String,onClick:()->Unit)=TextView(this).apply{text=s;textSize=12f;setTypeface(typeface,Typeface.BOLD);gravity=Gravity.CENTER;setTextColor(purple);background=shape(Color.rgb(237,236,255),14);setPadding(dp(12),dp(11),dp(12),dp(11));setOnTouchListener{v,e->when(e.action){MotionEvent.ACTION_DOWN->v.animate().scaleX(.96f).scaleY(.96f).setDuration(65).start();MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL->v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()};false};setOnClickListener{onClick()}}
    override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);window.statusBarColor=bg;window.navigationBarColor=bg;window.decorView.systemUiVisibility=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        val root=LinearLayout(this).apply{orientation=1;setPadding(dp(17),dp(13),dp(17),dp(14));setBackgroundColor(bg)}
        val head=LinearLayout(this).apply{orientation=0;gravity=Gravity.CENTER_VERTICAL}
        head.addView(button("‹ Back"){finish()})
        head.addView(label("  PERCENTAGE & EVERYDAY TOOLS",12f,purple,true),LinearLayout.LayoutParams(0,-2,1f))
        root.addView(head)
        root.addView(label("Make everyday calculations simpler.",13f,muted).apply{setPadding(0,dp(10),0,dp(13))})
        val scroll=ScrollView(this);val content=LinearLayout(this).apply{orientation=1}
        modeStrip=LinearLayout(this).apply{orientation=0}
        val modeScroll=android.widget.HorizontalScrollView(this).apply{isHorizontalScrollBarEnabled=false;addView(modeStrip)}
        content.addView(modeScroll,LinearLayout.LayoutParams(-1,dp(49)))
        val panel=LinearLayout(this).apply{orientation=1;background=shape(Color.WHITE,23);setPadding(dp(17),dp(17),dp(17),dp(17))}
        title=label("",20f,ink,true);panel.addView(title)
        panel.addView(label("Enter your numbers. The answer updates as you type.",12f,muted).apply{setPadding(0,dp(6),0,dp(17))})
        fieldA=label("",12f,muted,true);panel.addView(fieldA);a=input("Enter value");panel.addView(a,LinearLayout.LayoutParams(-1,dp(55)).apply{topMargin=dp(6);bottomMargin=dp(12)})
        fieldB=label("",12f,muted,true);panel.addView(fieldB);b=input("Enter value");panel.addView(b,LinearLayout.LayoutParams(-1,dp(55)).apply{topMargin=dp(6);bottomMargin=dp(12)})
        cRow=LinearLayout(this).apply{orientation=1};fieldC=label("",12f,muted,true);cRow.addView(fieldC);c=input("Enter value");cRow.addView(c,LinearLayout.LayoutParams(-1,dp(55)).apply{topMargin=dp(6)});panel.addView(cRow,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(13)})
        result=label("—",32f,purple,true);panel.addView(result)
        detail=label("Your result will appear here.",13f,muted);panel.addView(detail,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(6)})
        panel.addView(button("Clear values"){a.text.clear();b.text.clear();c.text.clear();calculate()},LinearLayout.LayoutParams(-1,dp(44)).apply{topMargin=dp(18)})
        content.addView(panel,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(12)})
        val quick=LinearLayout(this).apply{orientation=1;background=shape(Color.rgb(237,236,255),20);setPadding(dp(15),dp(14),dp(15),dp(14))}
        quick.addView(label("QUICK REFERENCE",11f,purple,true))
        quick.addView(label("• 10% = divide by 10\n• 25% = one quarter\n• 50% = one half\n• 75% = three quarters",13f,ink).apply{setPadding(0,dp(9),0,0)})
        content.addView(quick,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(14)})
        scroll.addView(content);root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f));setContentView(root)
        val watcher=object:TextWatcher{override fun beforeTextChanged(s:CharSequence?,st:Int,count:Int,after:Int){};override fun onTextChanged(s:CharSequence?,st:Int,before:Int,count:Int){calculate()};override fun afterTextChanged(s:Editable?){}}
        a.addTextChangedListener(watcher);b.addTextChangedListener(watcher);c.addTextChangedListener(watcher)
        renderModes();setMode(0)
        root.alpha=0f;root.translationY=dp(16).toFloat();root.animate().alpha(1f).translationY(0f).setDuration(360).setInterpolator(android.view.animation.DecelerateInterpolator()).start()
    }
    private fun renderModes(){modeStrip.removeAllViews();modes.forEachIndexed{index,m->val chip=button(m.name){setMode(index)};modeStrip.addView(chip,LinearLayout.LayoutParams(-2,dp(41)).apply{marginEnd=dp(7)})}}
    private fun setMode(index:Int){selected=index;val m=modes[index];title.text=m.title;fieldA.text=m.a;fieldB.text=m.b;fieldC.text=m.c;cRow.visibility=if(m.c.isBlank())View.GONE else View.VISIBLE;detail.text=m.hint;calculate()}
    private fun number(e:EditText)=e.text.toString().trim().toDoubleOrNull()
    private fun money(v:Double)="₹"+DecimalFormat("#,##0.00").format(v)
    private fun calculate(){
        val x=number(a);val y=number(b);val z=number(c)
        if(x==null||y==null||(selected in 5..8&&z==null)){result.text="—";detail.text=modes[selected].hint;return}
        if(selected==5 && y==0.0){result.text="Enter at least 1 person";detail.text="The number of people must be greater than zero.";return}
        val out:Double;val note:String
        when(selected){
            0->{out=x*y/100.0;note="${x}% of ${y} = ${fmt(out)}"}
            1->{out=(y-x)/abs(x)*100.0;note=if(out>=0)"Increase of ${fmt(out)}%" else "Decrease of ${fmt(abs(out))}%"}
            2->{out=x*(1.0+y/100.0);note="${if(y>=0)"Increased" else "Adjusted"} by ${fmt(abs(y))}% • Change: ${fmt(out-x)}"}
            3->{out=x*(1.0-y/100.0);note="You save ${money(x*y/100.0)}"}
            4->{out=x*(1.0+y/100.0);note="Tax: ${money(x*y/100.0)}"}
            5->{val tip=x*(z ?: 0.0)/100.0;out=(x+tip)/y;note="Bill ${money(x)} + tip ${money(tip)} • ${fmt(y)} people"}
            6->{val interest=x*y*(z ?: 0.0)/100.0;out=x+interest;note="Interest: ${money(interest)} • Principal: ${money(x)}"}
            7->{out=x*(1.0+y/100.0).pow(z ?: 0.0);note="Interest earned: ${money(out-x)} • Compounded annually"}
            else->{out=(x+y+(z ?: 0.0))/3.0;note="Mean of ${fmt(x)}, ${fmt(y)} and ${fmt(z ?: 0.0)}"}
        }
        result.text=if(selected==1)fmt(out)+"%" else if(selected==0||selected==8)fmt(out) else money(out)
        detail.text=note+(if(selected==5)" • Each pays ${money(out)}" else "")
    }
    private fun fmt(v:Double)=DecimalFormat("#,##0.####").format(v)
}
