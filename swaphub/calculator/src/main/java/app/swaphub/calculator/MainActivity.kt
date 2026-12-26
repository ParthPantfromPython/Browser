package app.swaphub.calculator

import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.graphics.drawable.ColorDrawable
import android.view.WindowManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray
import java.math.BigDecimal
import java.util.Locale
import kotlin.math.*

class MainActivity : Activity() {
    private var expression = ""
    private lateinit var expressionView: TextView
    private lateinit var resultView: TextView
    private lateinit var historyView: TextView
    private val history = mutableListOf<String>()
    private var memory = 0.0
    private var lastAnswer = "0"
    private var angleDegrees = true
    private lateinit var angleButton: TextView
    private val page = Color.rgb(246, 247, 252)
    private val ink = Color.rgb(31, 35, 52)
    private val muted = Color.rgb(126, 130, 148)
    private val purple = Color.rgb(99, 87, 224)
    private val prefs by lazy { getSharedPreferences("swap_calc_v2", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = page
        window.navigationBarColor = page
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        loadHistory()
        angleDegrees = prefs.getBoolean("degrees", true)
        memory = java.lang.Double.longBitsToDouble(prefs.getLong("memory", 0L))
        lastAnswer = prefs.getString("last_answer", "0") ?: "0"
        buildScreen()
        refresh()
    }

    private var drawerTouchX = 0f
    private var drawerTouchY = 0f

    override fun dispatchTouchEvent(event: android.view.MotionEvent): Boolean {
        when (event.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> { drawerTouchX = event.x; drawerTouchY = event.y }
            android.view.MotionEvent.ACTION_UP -> {
                val dx = event.x - drawerTouchX
                val dy = event.y - drawerTouchY
                if (drawerTouchX > resources.displayMetrics.widthPixels - dp(28) && dx < -dp(90) && abs(dy) < dp(85)) showSideDrawer()
            }
        }
        return super.dispatchTouchEvent(event)
    }

    private fun showSideDrawer() {
        val dialog = Dialog(this)
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(28), dp(16), dp(18))
            background = shape(Color.WHITE, 0)
        }
        panel.addView(text("CALCULATOR", 12f, purple, true))
        panel.addView(text("Quick workspace", 22f, ink, true).apply { setPadding(0, dp(7), 0, dp(18)) })
        fun item(title: String, detail: String, action: () -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = shape(page, 15)
                setPadding(dp(14), dp(12), dp(12), dp(12))
                setOnClickListener { dialog.dismiss(); action() }
            }
            row.addView(text(title, 15f, ink, true))
            row.addView(text(detail, 11f, muted).apply { setPadding(0, dp(3), 0, 0) })
            panel.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        }
        item("Scientific calculator", "Trigonometry, powers and advanced functions") { startActivity(Intent(this, ScientificActivity::class.java)) }
        item("Graphing workspace", "Plot equations and explore curves") { startActivity(Intent(this, GraphActivity::class.java)) }
        item("Percentage tools", "Discounts, tax, change and interest") { startActivity(Intent(this, PercentageActivity::class.java)) }
        item("Unit converter", "Convert length, mass, temperature and more") { startActivity(Intent(this, UnitConverterActivity::class.java)) }
        item("Calculation history", "Reuse, edit, copy or share an earlier result") { showHistory() }
        item("Paste expression", "Insert a maths expression from your clipboard") {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val raw = try { clipboard.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty() } catch (_: Exception) { "" }
            val safe = raw.take(120).filter { it.isLetterOrDigit() || it in "()+-−×÷*/.^%! " }
            if (safe.isBlank()) android.widget.Toast.makeText(this, "No usable expression found in clipboard", android.widget.Toast.LENGTH_SHORT).show()
            else { expression = safe; refresh() }
        }
        panel.addView(View(this), LinearLayout.LayoutParams(-1, 0, 1f))
        panel.addView(text("Swipe left from the right edge to open", 10f, muted))
        dialog.setContentView(panel)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.show()
        dialog.window?.setLayout(dp(300), -1)
        dialog.window?.setGravity(Gravity.END)
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        dialog.window?.attributes = dialog.window?.attributes?.apply { dimAmount = .48f }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun shape(color: Int, radius: Int = 18, stroke: Int = 0) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        if (stroke != 0) setStroke(dp(1), stroke)
    }

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        includeFontPadding = true
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(8))
            setBackgroundColor(page)
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        brand.addView(text("CALCULATOR", 12f, purple, true))
        brand.addView(text("Simple maths. Clear answers.", 12f, muted))
        top.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(top)
        val shortcuts = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(
            "Scientific" to { startActivity(android.content.Intent(this, ScientificActivity::class.java)) },
            "% Tools" to { startActivity(android.content.Intent(this, PercentageActivity::class.java)) },
            "Graph" to { startActivity(android.content.Intent(this, GraphActivity::class.java)) },
            "Ans" to { insertAnswer() },
            "Convert" to { startActivity(android.content.Intent(this, UnitConverterActivity::class.java)) },
            "History" to { showHistory() }
        ).forEach { (name, action) -> shortcuts.addView(chip(name, action), LinearLayout.LayoutParams(-2, dp(42)).apply { marginEnd = dp(7) }) }
        val shortcutScroll = android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(shortcuts) }
        root.addView(shortcutScroll, LinearLayout.LayoutParams(-1, dp(44)).apply { topMargin = dp(3) })

        val display = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.BOTTOM or Gravity.END
            background = shape(Color.WHITE, 26, Color.rgb(233, 234, 242))
            setPadding(dp(20), dp(18), dp(20), dp(18))
        }
        expressionView = text(" ", 18f, muted).apply {
            gravity = Gravity.END
            maxLines = 2
        }
        resultView = text("0", 40f, ink, true).apply {
            gravity = Gravity.END
            maxLines = 1
            setOnClickListener { copyResult() }
            setOnLongClickListener { copyResult(); true }
        }
        display.addView(expressionView)
        display.addView(resultView, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(7) })
        display.addView(text("TAP ANSWER TO COPY", 9f, muted, true).apply {
            gravity = Gravity.END
            setPadding(0, dp(5), 0, 0)
        })
        root.addView(display, LinearLayout.LayoutParams(-1, 0, 1f).apply {
            topMargin = dp(9)
            bottomMargin = dp(8)
        })

        val memoryRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("MC", "MR", "M+", "M−").forEach { key ->
            memoryRow.addView(chip(key) { memoryPress(key) }, LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginEnd = dp(5) })
        }
        root.addView(memoryRow, LinearLayout.LayoutParams(-1, dp(44)))
        val keys = listOf(
            listOf("(", ")", "π", "x²"),
            listOf("AC", "DEL", "%", "÷"),
            listOf("7", "8", "9", "×"),
            listOf("4", "5", "6", "−"),
            listOf("1", "2", "3", "+"),
            listOf("±", "0", ".", "=")
        )
        keys.forEach { rowKeys ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            rowKeys.forEach { key ->
                val view = keyView(key)
                row.addView(view, LinearLayout.LayoutParams(0, 0, 1f).apply {
                    height = dp(66)
                    marginEnd = dp(5)
                    bottomMargin = dp(5)
                })
            }
            root.addView(row, LinearLayout.LayoutParams(-1, dp(72)))
        }

        historyView = text("Your calculations stay on this phone.", 11f, muted).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(1), 0, 0)
        }
        root.addView(historyView)
        setContentView(root)
        root.alpha = 0f
        root.translationY = dp(14).toFloat()
        root.animate().alpha(1f).translationY(0f).setDuration(360).setInterpolator(android.view.animation.DecelerateInterpolator()).start()
    }

    private fun chip(value: String, onClick: () -> Unit) = TextView(this).apply {
        text = value
        textSize = 12f
        setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER
        setTextColor(purple)
        background = shape(Color.rgb(237, 236, 255), 14)
        setPadding(dp(16), dp(10), dp(16), dp(10))
        setOnTouchListener { view, event -> when (event.action) { android.view.MotionEvent.ACTION_DOWN -> view.animate().scaleX(.96f).scaleY(.96f).setDuration(75).start(); android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> view.animate().scaleX(1f).scaleY(1f).setDuration(125).start() }; false }
        setOnClickListener { performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK); onClick() }
    }

    private fun keyView(key: String): TextView {
        val operator = key in listOf("÷", "×", "−", "+", "%", "xʸ")
        val special = key in listOf("AC", "DEL", "±") || key in listOf("sin", "cos", "tan", "asin", "acos", "atan", "√", "∛", "ln", "log", "abs", "1/x", "!", "e", "10ˣ", "eˣ")
        val fill = when {
            key == "=" -> purple
            operator -> Color.rgb(232, 230, 255)
            special -> Color.rgb(255, 237, 235)
            else -> Color.WHITE
        }
        val fore = when {
            key == "=" -> Color.WHITE
            operator -> purple
            special -> Color.rgb(194, 89, 85)
            else -> ink
        }
        return TextView(this).apply {
            text = key
            textSize = if (key.length > 2) 14f else 20f
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(fore)
            background = shape(fill, 18)
            elevation = dp(1).toFloat()
            setOnTouchListener { view, event -> when (event.action) { android.view.MotionEvent.ACTION_DOWN -> view.animate().scaleX(.94f).scaleY(.94f).setDuration(65).start(); android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> view.animate().scaleX(1f).scaleY(1f).setDuration(130).start() }; false }
            contentDescription = "Calculator key $key"
            setOnClickListener { performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP); press(key) }
        }
    }


    private fun memoryPress(key: String) {
        val value = try { if (expression.isBlank()) 0.0 else Parser(expression, angleDegrees).parse() } catch (_: Exception) { 0.0 }
        when (key) {
            "MC" -> memory = 0.0
            "MR" -> {
                val recalled = format(memory)
                expression = if (expression.isBlank()) recalled else {
                    val last = expression.last()
                    if (last.isDigit() || last == ')' || last == '.') expression + "×" + recalled else expression + recalled
                }
            }
            "M+" -> memory += value
            "M−" -> memory -= value
        }
        prefs.edit().putLong("memory", java.lang.Double.doubleToRawLongBits(memory)).apply()
        refresh()
        val message = if (key == "MC") "Memory cleared" else if (key == "MR") "Memory recalled" else "Memory updated"
        android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun press(key: String) {
        when (key) {
            "AC" -> expression = ""
            "DEL" -> if (expression.isNotEmpty()) expression = expression.dropLast(1)
            "=" -> {
                val result = try { Parser(expression, angleDegrees).parse() } catch (_: Exception) { null }
                if (result == null || !result.isFinite()) {
                    resultView.text = "Check expression"
                    return
                }
                val answer = format(result)
                if (expression.isNotBlank()) {
                    history.add(0, expression + " = " + answer)
                    while (history.size > 12) history.removeAt(history.lastIndex)
                    saveHistory()
                }
                expression = answer
                lastAnswer = answer
                prefs.edit().putString("last_answer", answer).apply()
            }
            "±" -> toggleSign()
            "(" -> expression += "("
            ")" -> if (expression.count { it == '(' } > expression.count { it == ')' } && (expression.lastOrNull()?.isDigit() == true || expression.lastOrNull() == ')')) expression += ")"
            "π" -> expression += "pi"
            "e" -> expression += "e"
            "sin", "cos", "tan", "asin", "acos", "atan", "ln", "log", "abs", "exp", "floor", "ceil" -> expression += key + "("
            "√" -> expression += "sqrt("
            "∛" -> expression += "cbrt("
            "xʸ" -> expression += "^"
            "x³" -> if (expression.isNotBlank()) expression = "($expression)^3"
            "10ˣ" -> expression += "10^("
            "eˣ" -> expression += "e^("
            "1/x" -> if (expression.isNotBlank()) expression = "1/($expression)"
            "!" -> if (expression.isNotBlank()) expression += "!"
            "x²" -> if (expression.isNotBlank()) expression = "($expression)×($expression)"
            "%" -> if (expression.lastOrNull()?.isDigit() == true || expression.lastOrNull() == '.') expression += "%"
            "." -> {
                val tail = expression.takeLastWhile { it.isDigit() || it == '.' }
                if (!tail.contains('.')) expression += if (tail.isEmpty()) "0." else "."
            }
            "÷", "×", "+", "−" -> appendOperator(key)
            else -> {
                if (expression == "0") expression = key else expression += key
            }
        }
        refresh()
    }

    private fun insertAnswer() {
        val answer = prefs.getString("last_answer", lastAnswer) ?: lastAnswer
        if (answer.isBlank()) return
        val previous = expression.lastOrNull()
        val separator = if (previous?.isDigit() == true || previous == ')' || previous == '.') "×" else ""
        expression += separator + answer
        refresh()
    }

    private fun appendOperator(op: String) {
        if (expression.isEmpty()) {
            if (op == "−") expression = op
            return
        }
        if (expression.last() in listOf('+', '−', '×', '÷', '%')) {
            expression = expression.dropLast(1) + op
        } else expression += op
    }

    private fun toggleSign() {
        if (expression.isBlank()) { expression = "−"; return }
        var start = expression.length
        while (start > 0 && (expression[start - 1].isDigit() || expression[start - 1] == '.')) start--
        if (start == expression.length) return
        val prefix = expression.substring(0, start)
        val value = expression.substring(start)
        expression = if (prefix.endsWith("−") && (prefix.length == 1 || prefix[prefix.length - 2] in listOf('+', '−', '×', '÷'))) {
            prefix.dropLast(1) + value
        } else prefix + "−" + value
    }

    private fun refresh() {
        expressionView.text = expression.ifBlank { " " }
        val preview = if (expression.isBlank()) null else try { Parser(expression, angleDegrees).parse() } catch (_: Exception) { null }
        resultView.text = if (expression.isBlank()) "0" else if (preview != null && preview.isFinite()) format(preview) else " "
        historyView.text = if (history.isEmpty()) "Your calculations stay on this phone." else "RECENT  •  " + history.first().take(28)
    }

    private fun format(value: Double): String {
        if (!value.isFinite()) return "Error"
        return try {
            val plain = BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
            if (plain.length <= 18) plain else String.format(Locale.US, "%.10g", value)
        } catch (_: Exception) { value.toString() }
    }

    private fun copyResult() {
        val value = resultView.text.toString()
        if (value.isBlank() || value == "0" || value == "Check expression") return
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Calculator result", value))
        android.widget.Toast.makeText(this, "Answer copied", android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun showHistory() {
        if (history.isEmpty()) {
            AlertDialog.Builder(this).setTitle("Recent calculations").setMessage("Your recent answers will appear here.").setPositiveButton("Close", null).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Recent calculations")
            .setItems(history.toTypedArray()) { _, which ->
                val entry = history[which]
                val originalExpression = entry.substringBeforeLast(" = ")
                val answer = entry.substringAfterLast(" = ")
                val actions = arrayOf("Use answer", "Edit expression", "Copy calculation", "Share calculation")
                AlertDialog.Builder(this)
                    .setTitle(entry)
                    .setItems(actions) { _, action ->
                        when (action) {
                            0 -> expression = answer
                            1 -> expression = originalExpression
                            2 -> {
                                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Calculation", entry))
                                android.widget.Toast.makeText(this, "Calculation copied", android.widget.Toast.LENGTH_SHORT).show()
                            }
                            3 -> {
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, entry)
                                }
                                startActivity(Intent.createChooser(send, "Share calculation"))
                            }
                        }
                        refresh()
                    }
                    .setNegativeButton("Close", null)
                    .show()
            }
            .setNeutralButton("Clear") { _, _ -> history.clear(); saveHistory(); refresh() }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun loadHistory() {
        history.clear()
        try {
            val a = JSONArray(prefs.getString("history", "[]") ?: "[]")
            for (i in 0 until a.length()) history.add(a.getString(i))
        } catch (_: Exception) { history.clear() }
    }

    private fun saveHistory() {
        val a = JSONArray()
        history.forEach { a.put(it) }
        prefs.edit().putString("history", a.toString()).apply()
    }

    private class Parser(private val source: String, private val degrees: Boolean) {
        private var index = 0
        fun parse(): Double {
            val result = expression()
            skipSpaces()
            if (index != source.length) throw IllegalArgumentException("Unexpected input")
            return result
        }
        private fun expression(): Double {
            var value = term()
            while (true) {
                skipSpaces()
                value = when (peek()) {
                    '+' -> { index++; value + term() }
                    '−', '-' -> { index++; value - term() }
                    else -> return value
                }
            }
        }
        private fun term(): Double {
            var value = unary()
            while (true) {
                skipSpaces()
                value = when (peek()) {
                    '×', '*' -> { index++; value * unary() }
                    '÷', '/' -> { index++; val d = unary(); if (d == 0.0) throw ArithmeticException("Divide by zero"); value / d }
                    '(', in 'a'..'z', in 'A'..'Z' -> value * unary()
                    else -> return value
                }
            }
        }
        private fun power(): Double {
            val base = postfix()
            skipSpaces()
            return if (peek() == '^') { index++; Math.pow(base, unary()) } else base
        }
        private fun unary(): Double {
            skipSpaces()
            return when (peek()) {
                '+' -> { index++; unary() }
                '−', '-' -> { index++; -unary() }
                else -> power()
            }
        }
        private fun postfix(): Double {
            var value = primary()
            while (true) {
                skipSpaces()
                when (peek()) {
                    '%' -> { index++; value /= 100.0 }
                    '!' -> {
                        index++
                        if (value < 0 || value > 170 || value % 1.0 != 0.0) throw ArithmeticException("Factorial needs a whole number from 0 to 170")
                        var product = 1.0
                        for (n in 2..value.toInt()) product *= n.toDouble()
                        value = product
                    }
                    else -> return value
                }
            }
        }
        private fun primary(): Double {
            skipSpaces()
            if (peek() == '(') {
                index++
                val value = expression()
                skipSpaces()
                if (peek() != ')') throw IllegalArgumentException("Missing closing bracket")
                index++
                return value
            }
            if (peek()?.isLetter() == true) {
                val start = index
                while (peek()?.isLetter() == true) index++
                val name = source.substring(start, index).lowercase()
                if (name == "e") return Math.E
                if (name == "pi") return Math.PI
                if (name == "tau") return Math.PI * 2.0
                if (name == "phi") return (1.0 + sqrt(5.0)) / 2.0
                skipSpaces()
                if (peek() != '(') throw IllegalArgumentException("Function needs brackets")
                index++
                val arg = expression()
                skipSpaces()
                if (peek() != ')') throw IllegalArgumentException("Missing closing bracket")
                index++
                val angle = if (degrees) Math.toRadians(arg) else arg
                return when (name) {
                    "sin" -> sin(angle)
                    "cos" -> cos(angle)
                    "tan" -> tan(angle)
                    "asin" -> if (degrees) Math.toDegrees(asin(arg)) else asin(arg)
                    "acos" -> if (degrees) Math.toDegrees(acos(arg)) else acos(arg)
                    "atan" -> if (degrees) Math.toDegrees(atan(arg)) else atan(arg)
                    "abs" -> abs(arg)
                    "sqrt" -> sqrt(arg)
                    "cbrt" -> cbrt(arg)
                    "ln" -> ln(arg)
                    "log" -> log10(arg)
                    "exp" -> exp(arg)
                    "floor" -> floor(arg)
                    "ceil" -> ceil(arg)
                    else -> throw IllegalArgumentException("Unknown function")
                }
            }
            val start = index
            var dots = 0
            while (index < source.length && (source[index].isDigit() || source[index] == '.')) {
                if (source[index] == '.') dots++
                if (dots > 1) throw IllegalArgumentException("Invalid decimal")
                index++
            }
            if (start == index) throw IllegalArgumentException("Number expected")
            if (index < source.length && (source[index] == 'e' || source[index] == 'E')) {
                val exponentMark = index
                index++
                if (peek() == '+' || peek() == '−' || peek() == '-') index++
                val exponentStart = index
                while (peek()?.isDigit() == true) index++
                if (exponentStart == index) index = exponentMark
            }
            return source.substring(start, index).toDouble()
        }
        private fun peek(): Char? = if (index < source.length) source[index] else null
        private fun skipSpaces() { while (index < source.length && source[index].isWhitespace()) index++ }
    }
}