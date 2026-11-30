package app.swaphub.calculator
import android.app.Activity
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.*
import android.widget.*
import org.json.JSONArray
import kotlin.math.*

class GraphActivity:Activity(){
 private val colors=intArrayOf(Color.rgb(99,87,224),Color.rgb(225,91,91),Color.rgb(35,157,125),Color.rgb(225,153,48),Color.rgb(56,132,204),Color.rgb(157,92,190),Color.rgb(42,154,170),Color.rgb(190,118,72),Color.rgb(116,142,71),Color.rgb(90,105,170))
 private val formulas=mutableListOf<String>()
 private lateinit var plot:Plot
 private lateinit var rows:LinearLayout
 private lateinit var lineCount:TextView
 private var degrees=false
 private val prefs by lazy{getSharedPreferences("graph_workspace",0)}
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);window.statusBarColor=Color.rgb(246,247,252);window.navigationBarColor=Color.rgb(246,247,252)
  val a=try{JSONArray(prefs.getString("equations","[\"sin(x)\"]"))}catch(_:Exception){JSONArray().put("sin(x)")};for(i in 0 until a.length())formulas.add(a.optString(i));if(formulas.isEmpty())formulas.add("sin(x)");ui()}
 private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()
 private fun label(s:String,n:Float,c:Int,b:Boolean=false)=TextView(this).apply{text=s;textSize=n;setTextColor(c);gravity=Gravity.CENTER;if(b)setTypeface(typeface,1)}
 private fun button(s:String,f:()->Unit)=label(s,13f,Color.rgb(99,87,224),true).apply{setPadding(dp(13),dp(9),dp(13),dp(9));background=GradientDrawable().apply{setColor(Color.rgb(237,236,255));cornerRadius=dp(13).toFloat()};setOnClickListener{f()}}
 private fun ui(){
  val root=LinearLayout(this).apply{orientation=1;setPadding(dp(14),dp(12),dp(14),dp(9));setBackgroundColor(Color.rgb(246,247,252))}
  val head=LinearLayout(this).apply{orientation=0;gravity=Gravity.CENTER_VERTICAL};head.addView(button("‹ Calculator"){finish()});head.addView(label("GRAPHING",12f,Color.rgb(99,87,224),true),LinearLayout.LayoutParams(0,-2,1f));head.addView(button("RAD / DEG"){degrees=!degrees;plot.invalidate()});root.addView(head)
  root.addView(label("Every active line is plotted together • pinch to zoom • drag to pan • tap to trace",11f,Color.GRAY).apply{gravity=Gravity.START;setPadding(0,dp(8),0,dp(5))})
  lineCount=label("1 LINE ON GRAPH",10f,Color.rgb(99,87,224),true).apply{gravity=Gravity.START;setPadding(0,0,0,dp(6))};root.addView(lineCount)
  plot=Plot();root.addView(plot,LinearLayout.LayoutParams(-1,0,1f))
  val actions=LinearLayout(this).apply{orientation=0};actions.addView(button("+ Line"){add("x^2")});actions.addView(button("Reset view"){plot.reset()});actions.addView(button("Clear"){formulas.clear();add("sin(x)")});root.addView(actions)
  val scroll=ScrollView(this);rows=LinearLayout(this).apply{orientation=1};scroll.addView(rows);root.addView(scroll,LinearLayout.LayoutParams(-1,dp(154)));setContentView(root);root.alpha=0f;root.translationY=dp(16).toFloat();root.animate().alpha(1f).translationY(0f).setDuration(380).setInterpolator(android.view.animation.DecelerateInterpolator()).start();render()
 }
 private fun save(){val a=JSONArray();formulas.forEach{a.put(it)};prefs.edit().putString("equations",a.toString()).apply();if(::plot.isInitialized)plot.invalidate()}
 private fun add(s:String){formulas.add(s);save();render()}
 private fun render(){rows.removeAllViews();lineCount.text=formulas.count{it.isNotBlank()}.toString()+" LINES ON GRAPH  •  ALL VISIBLE";formulas.forEachIndexed{idx,value->val row=LinearLayout(this).apply{orientation=0;gravity=Gravity.CENTER_VERTICAL};row.addView(label("●",18f,colors[idx%colors.size],true),LinearLayout.LayoutParams(dp(27),dp(48)));val edit=EditText(this).apply{setSingleLine();textSize=14f;hint="e.g. sin(x), x^2";setText(value);setPadding(dp(10),0,dp(10),0);background=GradientDrawable().apply{setColor(Color.WHITE);cornerRadius=dp(10).toFloat()};addTextChangedListener(object:android.text.TextWatcher{override fun beforeTextChanged(s:CharSequence?,st:Int,c:Int,a:Int){};override fun onTextChanged(s:CharSequence?,st:Int,b:Int,c:Int){formulas[idx]=s.toString();save()};override fun afterTextChanged(s:android.text.Editable?){}})};row.addView(edit,LinearLayout.LayoutParams(0,dp(44),1f));row.addView(button("×"){if(formulas.size>1)formulas.removeAt(idx) else formulas[0]="";save();render()});rows.addView(row)}}
 private inner class Plot:View(this@GraphActivity){
  private val grid=Paint(3).apply{color=Color.rgb(230,232,241);strokeWidth=1f};private val axes=Paint(3).apply{color=Color.DKGRAY;strokeWidth=2f};private val labels=Paint(3).apply{color=Color.GRAY;textSize=dp(10).toFloat()};private val curve=Paint(3).apply{style=Paint.Style.STROKE;strokeWidth=dp(2).toFloat();strokeCap=Paint.Cap.ROUND};private var scale=dp(44).toFloat();private var ox=0f;private var oy=0f;private var traceX:Float?=null;private var lx=0f;private var ly=0f;private var moving=false
  private val pinch=ScaleGestureDetector(context,object:ScaleGestureDetector.SimpleOnScaleGestureListener(){override fun onScale(d:ScaleGestureDetector):Boolean{scale=(scale*d.scaleFactor).coerceIn(dp(12).toFloat(),dp(160).toFloat());invalidate();return true}})
  fun reset(){scale=dp(44).toFloat();ox=width/2f;oy=height/2f;traceX=null;invalidate()}
  override fun onSizeChanged(w:Int,h:Int,ow:Int,oh:Int){if(ox==0f){ox=w/2f;oy=h/2f}}
  override fun onDraw(c:Canvas){super.onDraw(c);c.drawColor(Color.WHITE);var xx=ox%scale;while(xx<width){c.drawLine(xx,0f,xx,height.toFloat(),grid);xx+=scale};xx=ox%scale-scale;while(xx>0){c.drawLine(xx,0f,xx,height.toFloat(),grid);xx-=scale};var yy=oy%scale;while(yy<height){c.drawLine(0f,yy,width.toFloat(),yy,grid);yy+=scale};yy=oy%scale-scale;while(yy>0){c.drawLine(0f,yy,width.toFloat(),yy,grid);yy-=scale};c.drawLine(0f,oy,width.toFloat(),oy,axes);c.drawLine(ox,0f,ox,height.toFloat(),axes)
   for(n in -20..20){val px=ox+n*scale;val py=oy-n*scale;if(px in 0f..width.toFloat())c.drawText(n.toString(),px+3,oy+dp(13),labels);if(n!=0&&py in 0f..height.toFloat())c.drawText(n.toString(),ox+dp(4),py-3,labels)}
   formulas.forEachIndexed{idx,e->if(e.isNotBlank()){curve.color=colors[idx%colors.size];val p=Path();var start=false;for(px in 0..width step 2){val xv=(px-ox)/scale;val v=try{Eval(e,xv.toDouble(),degrees).parse()}catch(_:Exception){Double.NaN};val py=oy-(v*scale).toFloat();if(v.isFinite()&&py.isFinite()&&abs(py)<height*4){if(!start){p.moveTo(px.toFloat(),py);start=true}else p.lineTo(px.toFloat(),py)}else start=false};c.drawPath(p,curve)}}
   traceX?.let{tx->val px=ox+tx*scale;c.drawLine(px,0f,px,height.toFloat(),axes);c.drawText("x="+("%.2f".format(tx)),dp(8).toFloat(),dp(18).toFloat(),labels);formulas.forEachIndexed{i,e->try{val v=Eval(e,tx.toDouble(),degrees).parse();if(v.isFinite())c.drawCircle(px,oy-(v*scale).toFloat(),dp(4).toFloat(),Paint(3).apply{color=colors[i%colors.size]})}catch(_:Exception){}}}
  }
  override fun onTouchEvent(e:MotionEvent):Boolean{pinch.onTouchEvent(e);when(e.actionMasked){MotionEvent.ACTION_DOWN->{lx=e.x;ly=e.y;moving=true;return true};MotionEvent.ACTION_POINTER_DOWN->moving=false;MotionEvent.ACTION_MOVE->{if(e.pointerCount==1&&moving){val dx=e.x-lx;val dy=e.y-ly;if(abs(dx)+abs(dy)>dp(3)){ox+=dx;oy+=dy;lx=e.x;ly=e.y;traceX=null;invalidate()}}};MotionEvent.ACTION_UP->{if(abs(e.x-lx)<dp(5)&&abs(e.y-ly)<dp(5)){traceX=(e.x-ox)/scale;invalidate()};moving=false}};return true}
 }
 private class Eval(private val s:String,private val x:Double,private val deg:Boolean){var i=0;fun ws(){while(i<s.length&&s[i].isWhitespace())i++};fun p()=if(i<s.length)s[i] else '\u0000';fun parse():Double{val v=expr();ws();if(i<s.length)throw IllegalArgumentException();return v}
  fun expr():Double{var v=term();while(true){ws();when(p()){ '+'->{i++;v+=term()};'-'->{i++;v-=term()};else->return v}}}
  fun term():Double{var v=unary();while(true){ws();when(p()){ '*'->{i++;v*=unary()};'/'->{i++;val d=unary();if(d==0.0)throw ArithmeticException();v/=d};'(',in 'a'..'z',in 'A'..'Z'->v*=unary();else->return v}}}
  fun power():Double{val v=primary();ws();return if(p()=='^'){i++;v.pow(unary())}else v}
  fun unary():Double{ws();return when(p()){ '+'->{i++;unary()};'-'->{i++;-unary()};else->power()}}
  fun primary():Double{ws();if(p()=='('){i++;val v=expr();ws();if(p()!=')')throw IllegalArgumentException();i++;return v};if(p().isDigit()||p()=='.'){val st=i;while(p().isDigit()||p()=='.')i++;return s.substring(st,i).toDouble()};if(p().isLetter()){val st=i;while(p().isLetter())i++;val n=s.substring(st,i).lowercase();if(n=="x")return x;if(n=="pi")return Math.PI;if(n=="e")return Math.E;ws();if(p()!='(')throw IllegalArgumentException();i++;val a=expr();ws();if(p()!=')')throw IllegalArgumentException();i++;val q=if(deg)Math.toRadians(a)else a;return when(n){"sin"->sin(q);"cos"->cos(q);"tan"->tan(q);"sqrt"->sqrt(a);"abs"->abs(a);"ln"->ln(a);"log"->log10(a);"exp"->exp(a);"asin"->if(deg)Math.toDegrees(asin(a))else asin(a);"acos"->if(deg)Math.toDegrees(acos(a))else acos(a);"atan"->if(deg)Math.toDegrees(atan(a))else atan(a);else->throw IllegalArgumentException()}};throw IllegalArgumentException()}
 }
}
