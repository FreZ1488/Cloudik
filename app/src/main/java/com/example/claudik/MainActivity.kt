package com.example.claudik

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.*

class MainActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val p = (resources.displayMetrics.density * 20).toInt()
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(p, p, p, p) }
        val title = TextView(this).apply { text = "Клодик на экране"; textSize = 22f }
        val key = EditText(this).apply {
            hint = "API-ключ (sk-ant-...)"
            setText(getSharedPreferences("p", 0).getString("key", ""))
            setSingleLine()
        }
        val start = Button(this).apply { text = "Сохранить ключ и запустить" }
        val stop = Button(this).apply { text = "Остановить Клодика" }
        root.addView(title); root.addView(key); root.addView(start); root.addView(stop)
        setContentView(root)

        start.setOnClickListener {
            getSharedPreferences("p", 0).edit().putString("key", key.text.toString().trim()).apply()
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Разрешите «Поверх других приложений», вернитесь и нажмите снова", Toast.LENGTH_LONG).show()
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                return@setOnClickListener
            }
            if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
            startForegroundService(Intent(this, BubbleService::class.java))
            Toast.makeText(this, "Клодик запущен!", Toast.LENGTH_SHORT).show()
        }
        stop.setOnClickListener { stopService(Intent(this, BubbleService::class.java)) }
    }
}
