package app.swaphub.calculator

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.math.BigDecimal
import kotlin.math.*

class ScientificActivity : Activity() {
    private var expression = ""
    private var degrees = true
    private lateinit var input: TextView
    private lateinit var output: TextView
    private lateinit var angle: TextView
    private lateinit var fraction: TextView
    private var fractionMode = false
    private var pendingClosures = 0
    private val bg = Color.rgb(246,247,252)
    private val ink = Color.rgb(31,35,52)
    private val muted = Color.rgb(126,130,148)
    private val accent = Color.rgb(99,87,224)
    private val prefs by lazy { getSharedPreferences("swap_calc_v2", MODE_PRIVATE) }
    private fun dp(v:Int) = (v * resources.displayMetrics.density).toInt()
    private fun shape(color:Int, radius:Int=17) = GradientDrawable().apply { setColor(color); cornerRadius=dp(radius).toFloat() }
    private fun label(s:String, size:Float, color:Int, bold:Boolean=false) = TextView(this).apply {
        text=s; textSize=size; setTextColor(color); gravity=Gravity.CENTER
        if(bold) setTypeface(typeface,Typeface.BOLD)
    }
    private fun button(s:String, onClick:()->Unit) = label(s,17f,ink,true).apply {
        background=shape(Color.WHITE); elevation=dp(1).toFloat()
        setOnTouchListener { v,e -> when(e.action){MotionEvent.ACTION_DOWN->v.animate().scaleX(.94f).scaleY(.94f).setDuration(65).start();MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL->v.animate().scaleX(1f).scaleY(1f).setDuration(130).start()};false }
        setOnClickListener { onClick() }
    }
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        degrees=prefs.getBoolean("degrees",true)
        window.statusBarColor=bg; window.navigationBarColor=bg
        window.decorView.systemUiVisibility=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        val root=LinearLayout(this).apply{orientation=1;setPadding(dp(17),dp(13),dp(17),dp(12));setBackgroundColor(bg)}
        val top=LinearLayout(this).apply{orientation=0;gravity=Gravity.CENTER_VERTICAL}
        top.addView(button("‹") { finish() },LinearLayout.LayoutParams(dp(48),dp(45)))
        val heading=LinearLayout(this).apply{orientation=1;setPadding(dp(12),0,0,0)}
        heading.addView(label("SCIENTIFIC",12f,accent,true).apply{gravity=Gravity.START})
        heading.addView(label("Advanced mathematics",12f,muted).apply{gravity=Gravity.START})
        top.addView(heading,LinearLayout.LayoutParams(0,-2,1f))
        angle=button(if(degrees)"DEG" else "RAD"){degrees=!degrees;prefs.edit().putBoolean("degrees",degrees).apply();angle.text=if(degrees)"DEG" else "RAD";refresh()}
        top.addView(angle,LinearLayout.LayoutParams(dp(64),dp(44)))
        fraction=button("DEC"){fractionMode=!fractionMode;fraction.text=if(fractionMode)"FRAC" else "DEC";refresh()}
        top.addView(fraction,LinearLayout.LayoutParams(dp(64),dp(44)).apply{marginStart=dp(6)})
        root.addView(top)
        val display=LinearLayout(this).apply{orientation=1;gravity=Gravity.BOTTOM or Gravity.END;background=shape(Color.WHITE,24);setPadding(dp(18),dp(16),dp(18),dp(16))}
        input=label(" ",18f,muted).apply{gravity=Gravity.END;maxLines=2}
        output=label("0",38f,ink,true).apply{gravity=Gravity.END;maxLines=1;setOnClickListener{copy()}}
        display.addView(input);display.addView(output,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(8)})
        root.addView(display,LinearLayout.LayoutParams(-1,0,0.9f).apply{topMargin=dp(10);bottomMargin=dp(8)})
        val hint=label("TRIGONOMETRY  •  LOGARITHMS  •  POWERS  •  FACTORIALS",9f,muted,true)
        root.addView(hint,LinearLayout.LayoutParams(-1,dp(24)))
        val keys=listOf(
            listOf("sin","cos","tan","asin","acos"),
            listOf("atan","ln","log","exp","√"),
            listOf("∛","abs","floor","ceil","!"),
            listOf("π","e","τ","φ","xʸ"),
            listOf("(",")","DEL","AC","÷"),
            listOf("7","8","9","%","×"),
            listOf("4","5","6","1/x","−"),
            listOf("1","2","3","x²","+"),
            listOf("±","0",".","Ans","=")
        )
        val scroll=ScrollView(this).apply{isFillViewport=false}
        val pad=LinearLayout(this).apply{orientation=1}
        keys.forEach { rowKeys ->
            val row=LinearLayout(this).apply{orientation=0}
            rowKeys.forEach { key ->
                val b=button(key){press(key)}
                if(key=="="){b.setTextColor(Color.WHITE);b.background=shape(accent)}
                else if(key in listOf("÷","×","−","+","xʸ","%")){b.setTextColor(accent);b.background=shape(Color.rgb(232,230,255))}
                else if(key in listOf("sin","cos","tan","asin","acos","atan","ln","log","exp","√","∛","abs","floor","ceil","!","π","e","τ","φ","1/x","x²")){b.setTextColor(Color.rgb(194,89,85));b.background=shape(Color.rgb(255,237,235))}
                row.addView(b,LinearLayout.LayoutParams(0,dp(54),1f).apply{marginEnd=dp(4);bottomMargin=dp(5)})
            }
            pad.addView(row)
        }
        scroll.addView(pad);root.addView(scroll,LinearLayout.LayoutParams(-1,0,3.2f))
        setContentView(root)
        root.alpha=0f;root.translationY=dp(18).toFloat()
        root.animate().alpha(1f).translationY(0f).setDuration(380).setInterpolator(android.view.animation.DecelerateInterpolator()).start()
        refresh()
    }
    private fun press(k:String){
        when(k){
            "AC"->{expression="";pendingClosures=0}
            "DEL"->if(expression.isNotEmpty()){
                if(pendingClosures>0){
                    val end=expression.length-pendingClosures
                    if(end>0){expression=expression.removeRange(end-1,end)}
                }else expression=expression.dropLast(1)
            }
            "="->{val value=try{Parser(expression,degrees).parse()}catch(_:Exception){null};if(value==null||!value.isFinite()){output.text="Invalid expression";return};expression=format(value);pendingClosures=0}
            "±"->if(expression.isNotBlank())expression=if(expression.startsWith("-"))expression.drop(1) else "-($expression)" else expression="-"
            "sin","cos","tan","asin","acos","atan","ln","log","exp","abs","floor","ceil"->insertFunction(k)
            "√"->insertFunction("sqrt")
            "∛"->insertFunction("cbrt")
            "π"->insertInside("pi")
            "e"->insertInside("e")
            "τ"->insertInside("tau")
            "φ"->insertInside("phi")
            "xʸ"->insertInside("^")
            "x²"->if(expression.isNotBlank())expression="($expression)^2"
            "1/x"->if(expression.isNotBlank())expression="1/($expression)"
            "Ans"->{val last=prefs.getString("sci_answer","")?:"";if(last.isNotBlank())insertInside(last)}
            ")"->{if(pendingClosures>0){val at=expression.length-pendingClosures;expression=expression.removeRange(at,at+1);pendingClosures--}else expression+=")"}
            "÷","×","+","−"->{closePending();if(expression.isNotEmpty()&&expression.last() in listOf('+','−','×','÷'))expression=expression.dropLast(1)+k else expression+=k}
            else->insertInside(k)
        }
        if(k=="="){val v=try{Parser(expression,degrees).parse()}catch(_:Exception){null};if(v!=null&&v.isFinite())prefs.edit().putString("sci_answer",format(v)).apply()}
        refresh()
    }
    private fun insertFunction(name:String){insertInside("$name()");pendingClosures++}
    private fun insertInside(value:String){val at=(expression.length-pendingClosures).coerceAtLeast(0);expression=expression.substring(0,at)+value+expression.substring(at)}
    private fun closePending(){pendingClosures=0}
    private fun refresh(){
        input.text=expression.ifBlank{" "}
        val v=if(expression.isBlank())null else try{Parser(expression,degrees).parse()}catch(_:Exception){null}
        output.text=if(expression.isBlank())"0" else if(v!=null&&v.isFinite())(if(fractionMode)formatFraction(v) else format(v)) else " "
    }
    private fun formatFraction(value:Double):String{
        val inverseAngle=Regex("(asin|acos|atan)\\(").containsMatchIn(expression)
        val target=if(inverseAngle&&!degrees)value/PI else value
        var bestN=target.roundToInt();var bestD=1;var bestError=abs(target-bestN)
        for(d in 1..10000){val n=(target*d).roundToInt();val err=abs(target-n.toDouble()/d);if(err<bestError){bestError=err;bestN=n;bestD=d};if(err<1e-10)break}
        val g=gcd(abs(bestN),bestD);val n=bestN/g;val d=bestD/g
        val core=if(d==1)n.toString() else "$n/$d"
        return when{inverseAngle&&!degrees->if(d==1)"${n}π" else "${n}π/$d";inverseAngle&&degrees->"$core°";else->core}
    }
    private fun gcd(a0:Int,b0:Int):Int{var a=a0;var b=b0;while(b!=0){val t=a%b;a=b;b=t};return if(a==0)1 else a}
    private fun format(v:Double)=try{BigDecimal.valueOf(v).stripTrailingZeros().toPlainString().take(20)}catch(_:Exception){v.toString()}
    private fun copy(){val v=output.text.toString();if(v.isBlank())return;(getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Scientific result",v));Toast.makeText(this,"Answer copied",Toast.LENGTH_SHORT).show()}
    private class Parser(private val s:String,private val deg:Boolean){
        private var i=0
        fun parse():Double{val v=expr();ws();if(i!=s.length)throw IllegalArgumentException();return v}
        private fun expr():Double{var v=term();while(true){ws();v=when(p()){ '+' ->{i++;v+term()};'-','−'->{i++;v-term()};else->return v}}}
        private fun term():Double{var v=unary();while(true){ws();v=when(p()){ '*','×'->{i++;v*unary()};'/','÷'->{i++;val d=unary();if(d==0.0)throw ArithmeticException();v/d};'('->v*unary();in 'a'..'z'->v*unary();else->return v}}}
        private fun unary():Double{ws();return when(p()){ '+' ->{i++;unary()};'-','−'->{i++;-unary()};else->power()}}
        private fun power():Double{var v=postfix();ws();if(p()=='^'){i++;v=v.pow(unary())};return v}
        private fun postfix():Double{var v=primary();while(true){ws();when(p()){'%'->{i++;v/=100.0};'!'->{i++;if(v<0||v>170||v%1.0!=0.0)throw ArithmeticException();var n=1.0;for(k in 2..v.toInt())n*=k.toDouble();v=n};else->return v}}}
        private fun primary():Double{ws();if(p()=='('){i++;val v=expr();ws();if(p()!=')')throw IllegalArgumentException();i++;return v}
            if(p()?.isLetter()==true){val st=i;while(p()?.isLetter()==true)i++;val n=s.substring(st,i).lowercase();if(n=="pi")return PI;if(n=="e")return E;if(n=="tau")return 2*PI;if(n=="phi")return (1+sqrt(5.0))/2
                ws();if(p()!='(')throw IllegalArgumentException();i++;val a=expr();ws();if(p()!=')')throw IllegalArgumentException();i++;val r=if(deg)Math.toRadians(a)else a
                return when(n){"sin"->sin(r);"cos"->cos(r);"tan"->tan(r);"asin"->if(deg)Math.toDegrees(asin(a))else asin(a);"acos"->if(deg)Math.toDegrees(acos(a))else acos(a);"atan"->if(deg)Math.toDegrees(atan(a))else atan(a);"ln"->ln(a);"log"->log10(a);"exp"->exp(a);"sqrt"->sqrt(a);"cbrt"->cbrt(a);"abs"->abs(a);"floor"->floor(a);"ceil"->ceil(a);else->throw IllegalArgumentException()}}
            val st=i;while(i<s.length&&(s[i].isDigit()||s[i]=='.'))i++;if(st==i)throw IllegalArgumentException();return s.substring(st,i).toDouble()}
        private fun p():Char?=if(i<s.length)s[i]else null
        private fun ws(){while(i<s.length&&s[i].isWhitespace())i++}
    }
}
