package app.swapapps.clock

import android.app.Activity
import android.content.Intent
import android.provider.AlarmClock
import android.graphics.Color
import android.os.Bundle
import android.os.CountDownTimer
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.Button
import android.widget.Chronometer
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity:Activity() {
    private lateinit var time:TextView
    private lateinit var stopwatch:Chronometer
    private lateinit var timerStatus:TextView
    private lateinit var seconds:EditText
    private val handler=Handler(Looper.getMainLooper())
    private var countdown:CountDownTimer?=null
    private val tick=object:Runnable {
        override fun run() {
            if(::time.isInitialized) time.text=SimpleDateFormat("HH:mm:ss",Locale.getDefault()).format(Date())
            handler.postDelayed(this,1000)
        }
    }

    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor=Color.rgb(11,16,32); window.navigationBarColor=Color.rgb(11,16,32)
        val root=LinearLayout(this).apply { orientation=1; setPadding(22,28,22,22); setBackgroundColor(Color.rgb(11,16,32)) }
        root.addView(TextView(this).apply { text="SWAP CLOCK"; textSize=13f; setTextColor(Color.rgb(165,243,108)) })
        time=TextView(this).apply { textSize=42f; setTextColor(Color.WHITE); gravity=Gravity.CENTER; setPadding(0,30,0,8) }
        root.addView(time,LinearLayout.LayoutParams(-1,-2))
        root.addView(TextView(this).apply { text="Stopwatch"; textSize=16f; setTextColor(Color.WHITE); setPadding(0,20,0,4) })
        stopwatch=Chronometer(this).apply { textSize=24f; setTextColor(Color.rgb(165,243,108)) }
        root.addView(stopwatch)
        val watchButtons=LinearLayout(this).apply { orientation=0 }
        watchButtons.addView(Button(this).apply { text="Start"; setOnClickListener { stopwatch.start() } })
        watchButtons.addView(Button(this).apply { text="Stop"; setOnClickListener { stopwatch.stop() } })
        watchButtons.addView(Button(this).apply { text="Reset"; setOnClickListener { stopwatch.stop(); stopwatch.base=android.os.SystemClock.elapsedRealtime() } })
        root.addView(watchButtons)
        root.addView(TextView(this).apply { text="Countdown timer (seconds)"; textSize=16f; setTextColor(Color.WHITE); setPadding(0,20,0,4) })
        seconds=EditText(this).apply { hint="e.g. 300"; inputType=android.text.InputType.TYPE_CLASS_NUMBER; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY) }
        root.addView(seconds,LinearLayout.LayoutParams(-1,50))
        timerStatus=TextView(this).apply { text="Timer ready"; textSize=15f; setTextColor(Color.rgb(165,243,108)); setPadding(0,8,0,8) }
        root.addView(timerStatus)
        val timerButtons=LinearLayout(this).apply { orientation=0 }
        timerButtons.addView(Button(this).apply { text="Start"; setOnClickListener { startTimer() } })
        timerButtons.addView(Button(this).apply { text="Cancel"; setOnClickListener { countdown?.cancel(); timerStatus.text="Timer cancelled" } })
        root.addView(timerButtons)
        root.addView(Button(this).apply { text="Set an alarm"; isAllCaps=false; setOnClickListener { setAlarm() } },LinearLayout.LayoutParams(-1,50).apply { topMargin=18 })
        setContentView(root)
        tick.run()
    }

    private fun startTimer() {
        val amount=seconds.text.toString().toLongOrNull()
        if(amount==null||amount<=0) { timerStatus.text="Enter seconds greater than zero"; return }
        countdown?.cancel()
        countdown=object:CountDownTimer(amount*1000,1000) {
            override fun onTick(ms:Long) { timerStatus.text="Time remaining: "+(ms/1000)+" seconds" }
            override fun onFinish() { timerStatus.text="Time is up!" }
        }.start()
    }

    private fun setAlarm() {
        try { startActivity(Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_SKIP_UI,false)) }
        catch (_:Exception) { timerStatus.text="No alarm app is available." }
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        countdown?.cancel()
        super.onDestroy()
    }
}
