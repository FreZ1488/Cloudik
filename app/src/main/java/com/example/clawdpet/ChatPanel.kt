package com.example.clawdpet

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

class ChatPanel(private val ctx: Context, private val wm: WindowManager) {
    private val history = JSONArray()
    private val ui = Handler(Looper.getMainLooper())
    private val logText = StringBuilder("Привет! Напиши мне что-нибудь 👋\n\n")
    private var root: View? = null
    private var log: TextView? = null
    private var scroll: ScrollView? = null
    private val sys = "Ты Clawd — маленький пиксельный питомец, живущий на экране телефона. Отвечай коротко, тепло и по-русски, если не просят иначе."

    private fun dp(v: Int) = (v * ctx.resources.displayMetrics.density).toInt()

    fun toggle() { if (root == null) open() else close() }

    fun close() {
        root?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        root = null; log = null; scroll = null
    }

    private fun open() {
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = GradientDrawable().apply {
                setColor(0xFFFFF8F2.toInt()); cornerRadius = dp(18).toFloat(); setStroke(dp(2), 0xFFD97757.toInt())
            }
        }
        val head = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        head.addView(TextView(ctx).apply { text = "Clawd"; textSize = 18f; setTextColor(0xFFD97757.toInt()) },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(TextView(ctx).apply {
            text = "✕"; textSize = 20f; setTextColor(Color.DKGRAY); setPadding(dp(12), 0, dp(4), 0)
            setOnClickListener { close() }
        })
        val lv = TextView(ctx).apply { textSize = 15f; setTextColor(Color.BLACK); text = logText.toString() }
        val sv = ScrollView(ctx).apply { addView(lv) }
        val input = EditText(ctx).apply { hint = "Напишите…"; setTextColor(Color.BLACK); maxLines = 3 }
        val send = Button(ctx).apply { text = "➤" }
        val bottom = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        bottom.addView(input, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        bottom.addView(send, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        box.addView(head)
        box.addView(sv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        box.addView(bottom)
        send.setOnClickListener {
            val t = input.text.toString().trim()
            if (t.isNotEmpty()) { input.setText(""); ask(t) }
        }
        val lp = WindowManager.LayoutParams(
            dp(300), dp(380), WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = dp(60)
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
        root = box; log = lv; scroll = sv
        wm.addView(box, lp)
        sv.post { sv.fullScroll(View.FOCUS_DOWN) }
    }

    private fun appendLog(s: String) {
        logText.append(s)
        log?.text = logText.toString()
        scroll?.post { scroll?.fullScroll(View.FOCUS_DOWN) }
    }

    private fun ask(text: String) {
        appendLog("Вы: $text\n\n")
        history.put(JSONObject().put("role", "user").put("content", text))
        val key = ctx.getSharedPreferences("pet", Context.MODE_PRIVATE).getString("apikey", "") ?: ""
        val mark = logText.length
        appendLog("…\n\n")
        thread {
            var ok = true
            val reply = try { call(key) } catch (e: Exception) { ok = false; "Ошибка: ${e.message}" }
            ui.post {
                if (ok) history.put(JSONObject().put("role", "assistant").put("content", reply))
                else history.remove(history.length() - 1)
                logText.setLength(mark)
                appendLog("Clawd: $reply\n\n")
            }
        }
    }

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
        if (key.isEmpty()) throw Exception("введите API-ключ в настройках приложения")
        if (!key.startsWith("sk-ant")) {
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
        val body = JSONObject().put("model", "claude-sonnet-5-5").put("max_tokens", 1000)
            .put("system", sys).put("messages", history)
        val r = post("https://api.anthropic.com/v1/messages",
            mapOf("x-api-key" to key, "anthropic-version" to "2023-06-01"), body)
        return r.getJSONArray("content").getJSONObject(0).getString("text")
    }
}
