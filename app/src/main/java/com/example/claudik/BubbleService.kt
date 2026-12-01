package com.example.claudik
 
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.view.*
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread
import kotlin.math.abs
 
// Лицо Клодика: оранжевый кружок, глаза, улыбка, моргание
class FaceView(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var blink = false
    private val h = Handler(Looper.getMainLooper())
    private val loop = object : Runnable {
        override fun run() {
            blink = true; invalidate()
            h.postDelayed({ blink = false; invalidate() }, 150)
            h.postDelayed(this, 3500)
        }
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); h.postDelayed(loop, 2000) }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); h.removeCallbacksAndMessages(null) }
    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        p.style = Paint.Style.FILL; p.color = 0xFFD97757.toInt()
        c.drawCircle(w / 2, w / 2, w / 2, p)
        p.color = Color.WHITE
        if (blink) {
            p.strokeWidth = w * 0.04f; p.style = Paint.Style.STROKE
            c.drawLine(w * .27f, w * .42f, w * .43f, w * .42f, p)
            c.drawLine(w * .57f, w * .42f, w * .73f, w * .42f, p)
        } else {
            c.drawCircle(w * .35f, w * .42f, w * .09f, p)
            c.drawCircle(w * .65f, w * .42f, w * .09f, p)
            p.color = 0xFF3A2A25.toInt()
            c.drawCircle(w * .37f, w * .43f, w * .045f, p)
            c.drawCircle(w * .67f, w * .43f, w * .045f, p)
        }
        p.color = Color.WHITE; p.style = Paint.Style.STROKE; p.strokeWidth = w * .045f; p.strokeCap = Paint.Cap.ROUND
        c.drawArc(w * .32f, w * .5f, w * .68f, w * .75f, 20f, 140f, false, p)
    }
}
 
class BubbleService : Service() {
    private lateinit var wm: WindowManager
    private var bubble: View? = null
    private var panel: View? = null
    private lateinit var bp: WindowManager.LayoutParams
    private lateinit var logView: TextView
    private lateinit var scroll: ScrollView
    private val history = JSONArray()
    private val ui = Handler(Looper.getMainLooper())
 
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    override fun onBind(i: Intent?): IBinder? = null
 
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("c", "Клодик", NotificationManager.IMPORTANCE_MIN))
        val n = Notification.Builder(this, "c").setContentTitle("Клодик на экране")
            .setSmallIcon(android.R.drawable.ic_dialog_info).build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(1, n)
        if (bubble == null) createBubble()
        return START_STICKY
    }
 
    private fun createBubble() {
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val size = dp(60)
        bp = WindowManager.LayoutParams(size, size, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START; x = dp(8); y = dp(200)
        }
        val v = FaceView(this)
        var sx = 0; var sy = 0; var tx = 0f; var ty = 0f; var moved = false
        v.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = bp.x; sy = bp.y; tx = e.rawX; ty = e.rawY; moved = false }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - tx; val dy = e.rawY - ty
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    bp.x = sx + dx.toInt(); bp.y = sy + dy.toInt()
                    wm.updateViewLayout(v, bp)
                }
                MotionEvent.ACTION_UP -> if (!moved) openChat()
            }
            true
        }
        bubble = v
        wm.addView(v, bp)
    }
 
    private fun openChat() {
        bubble?.visibility = View.GONE
        if (panel != null) { panel!!.visibility = View.VISIBLE; return }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = GradientDrawable().apply { setColor(0xFFFFF8F2.toInt()); cornerRadius = dp(18).toFloat(); setStroke(dp(2), 0xFFD97757.toInt()) }
        }
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        head.addView(TextView(this).apply { text = "Клодик"; textSize = 18f; setTextColor(0xFFD97757.toInt()) },
            LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(TextView(this).apply {
            text = "✕"; textSize = 20f; setTextColor(Color.DKGRAY); setPadding(dp(12), 0, dp(4), 0)
            setOnClickListener { closeChat() }
        })
        logView = TextView(this).apply { textSize = 15f; setTextColor(Color.BLACK); text = "Привет! Я Клодик 👋\n\n" }
        scroll = ScrollView(this).apply { addView(logView) }
        val input = EditText(this).apply { hint = "Напишите…"; setTextColor(Color.BLACK); maxLines = 3 }
        val send = Button(this).apply { text = "➤" }
        val bottom = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        bottom.addView(input, LinearLayout.LayoutParams(0, -2, 1f))
        bottom.addView(send, LinearLayout.LayoutParams(-2, -2))
        root.addView(head)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(bottom)
        send.setOnClickListener {
            val t = input.text.toString().trim()
            if (t.isNotEmpty()) { input.setText(""); ask(t) }
        }
        val lp = WindowManager.LayoutParams(dp(300), dp(400), WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = dp(60)
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
        panel = root
        wm.addView(root, lp)
    }
 
    private fun closeChat() { panel?.visibility = View.GONE; bubble?.visibility = View.VISIBLE }
 
    private fun addLog(s: String) { logView.append(s); scroll.post { scroll.fullScroll(View.FOCUS_DOWN) } }
 
    private fun ask(text: String) {
        addLog("Вы: $text\n\nКлодик печатает…\n\n")
        history.put(JSONObject().put("role", "user").put("content", text))
        val key = getSharedPreferences("p", 0).getString("key", "") ?: ""
        thread {
            var ok = true
            val reply = try { call(key) } catch (e: Exception) { ok = false; "Ошибка: ${e.message}" }
            ui.post {
                if (ok) history.put(JSONObject().put("role", "assistant").put("content", reply))
                else history.remove(history.length() - 1)
                logView.text = logView.text.toString().removeSuffix("Клодик печатает…\n\n")
                addLog("Клодик: $reply\n\n")
            }
        }
    }
 
    private val sys = "Ты Клодик — маленький дружелюбный помощник, живущий на экране телефона. Отвечай коротко и по-русски, если не просят иначе."
 
    private fun post(url: String, headers: Map<String, String>, body: JSONObject): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = "POST"; c.doOutput = true
        c.connectTimeout = 15000; c.readTimeout = 60000
        c.setRequestProperty("content-type", "application/json")
        headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
        c.outputStream.use { it.write(body.toString().toByteArray()) }
        val code = c.responseCode
        val s = (if (code in 200..299) c.inputStream else c.errorStream).bufferedReader().readText()
        if (code !in 200..299) {
            val msg = try { JSONObject(s).getJSONObject("error").getString("message") } catch (e: Exception) { s.take(200) }
            throw Exception("$code $msg")
        }
        return JSONObject(s)
    }
 
    private fun call(key: String): String {
        if (key.isEmpty()) throw Exception("не введён API-ключ")
         if (!key.startsWith("sk-ant")) {
            // Google Gemini (есть бесплатный уровень)
            val contents = JSONArray()
            for (i in 0 until history.length()) {
                val m = history.getJSONObject(i)
                val role = if (m.getString("role") == "assistant") "model" else "user"
                contents.put(JSONObject().put("role", role)
                    .put("parts", JSONArray().put(JSONObject().put("text", m.getString("content")))))
            }
            val body = JSONObject()
                .put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", sys))))
                .put("contents", contents)
            val r = post("https://generativelanguage.googleapis.com/v1beta/models/gemini-flash-latest:generateContent",
                mapOf("x-goog-api-key" to key), body)
            return r.getJSONArray("candidates").getJSONObject(0).getJSONObject("content")
                .getJSONArray("parts").getJSONObject(0).getString("text")
        }
        // Anthropic (Claude)
        val body = JSONObject()
            .put("model", "claude-sonnet-5-5")
            .put("max_tokens", 1000)
            .put("system", sys)
            .put("messages", history)
        val r = post("https://api.anthropic.com/v1/messages",
            mapOf("x-api-key" to key, "anthropic-version" to "2023-06-01"), body)
        return r.getJSONArray("content").getJSONObject(0).getString("text")
    }
 
    override fun onDestroy() {
        bubble?.let { wm.removeView(it) }
        panel?.let { wm.removeView(it) }
        bubble = null; panel = null
        super.onDestroy()
    }
}
 
