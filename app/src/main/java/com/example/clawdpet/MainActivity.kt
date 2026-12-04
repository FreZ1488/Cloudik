package com.example.clawdpet

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var status: TextView
    private lateinit var toggle: Button
    private val handler = Handler(Looper.getMainLooper())
    private val rows = HashMap<String, List<Button>>()

    private fun prefs() = getSharedPreferences("pet", MODE_PRIVATE)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        }
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(48), dp(24), dp(24))
        }

        root.addView(TextView(this).apply {
            text = "Питомец"
            textSize = 32f
            setTextColor(0xFFD97757.toInt())
        })
        root.addView(TextView(this).apply {
            text = "Пиксельный питомец, который живёт поверх экрана"
            textSize = 15f
            setTextColor(0xFFCCCCCC.toInt())
            setPadding(0, 0, 0, dp(16))
        })

        status = TextView(this).apply {
            textSize = 16f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(0, dp(8), 0, dp(8))
        }
        root.addView(status)

        val keyField = EditText(this).apply {
            hint = "API-ключ (Google AIza… / AQ.… или Anthropic sk-ant-…)"
            setHintTextColor(0xFF777777.toInt())
            setTextColor(0xFFFFFFFF.toInt())
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(prefs().getString("apikey", ""))
        }
        root.addView(keyField)
        root.addView(Button(this).apply {
            text = "Сохранить ключ для чата"
            setOnClickListener {
                prefs().edit().putString("apikey", keyField.text.toString().trim()).apply()
                Toast.makeText(this@MainActivity, "Ключ сохранён", Toast.LENGTH_SHORT).show()
            }
        })

        root.addView(Button(this).apply {
            text = "1. Дать разрешение «Поверх других окон»"
            setOnClickListener {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            }
        })

        toggle = Button(this).apply {
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    Toast.makeText(this@MainActivity, "Сначала дай разрешение", Toast.LENGTH_SHORT).show()
                } else if (PetService.running) {
                    stopService(Intent(this@MainActivity, PetService::class.java))
                    handler.postDelayed({ refresh() }, 300)
                } else {
                    startForegroundService(Intent(this@MainActivity, PetService::class.java))
                    handler.postDelayed({ refresh() }, 500)
                }
            }
        }
        root.addView(toggle)

        root.addView(Button(this).apply {
            text = "Покормить питомца"
            setOnClickListener {
                if (PetService.running) {
                    startForegroundService(
                        Intent(this@MainActivity, PetService::class.java).setAction(PetService.ACTION_FEED)
                    )
                } else {
                    Toast.makeText(this@MainActivity, "Сначала запусти питомца", Toast.LENGTH_SHORT).show()
                }
            }
        })

        addRow(root, "Персонаж", listOf("Clawd", "Шуньгуань"), "character", 0)
        addRow(root, "Размер", listOf("Маленький", "Средний", "Большой"), "size", 1)
        addRow(root, "Цвет (только Clawd)", listOf("Claude", "Мятный", "Лавандовый"), "color", 0)
        addRow(root, "Гравитация", listOf("Включена", "Выключена"), "gravity", 0)

        root.addView(TextView(this).apply {
            text = "\nТап — открыть чат (если он наелся, выплюнет кнопку)\nДвойной тап — прыжок\nУдержание и водить пальцем — погладить\nПеретаскивание — перенести, резкий бросок — полёт\nНаклоняй телефон — он съезжает, подбрось — прыгнет\nПотряси — закружится голова\nЕсли подбросить к верху экрана — повиснет на руках\nКормить можно кнопкой здесь или из шторки уведомлений\nКучку убирают тапом"
            textSize = 14f
            setTextColor(0xFF999999.toInt())
        })

        setContentView(ScrollView(this).apply {
            setBackgroundColor(0xFF1A1A1A.toInt())
            addView(root)
        })
    }

    private fun addRow(root: LinearLayout, title: String, items: List<String>, key: String, def: Int) {
        root.addView(TextView(this).apply {
            text = title
            textSize = 14f
            setTextColor(0xFFCCCCCC.toInt())
            setPadding(0, (16 * resources.displayMetrics.density).toInt(), 0, 0)
        })
        val line = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val buttons = items.mapIndexed { i, name ->
            Button(this).apply {
                text = name
                isAllCaps = false
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    prefs().edit().putInt(key, i).apply()
                    refresh()
                    if (PetService.running) {
                        startForegroundService(Intent(this@MainActivity, PetService::class.java))
                    }
                }
            }
        }
        buttons.forEach { line.addView(it) }
        root.addView(line)
        rows[key + ":" + def] = buttons
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        status.text = when {
            !Settings.canDrawOverlays(this) -> "Нужно разрешение «Поверх других окон»"
            PetService.running -> "Питомец живёт на экране"
            else -> "Готово. Нажми «Запустить питомца»"
        }
        toggle.text = if (PetService.running) "Остановить питомца" else "2. Запустить питомца"
        for ((k, buttons) in rows) {
            val parts = k.split(":")
            val sel = prefs().getInt(parts[0], parts[1].toInt())
            buttons.forEachIndexed { i, b -> b.alpha = if (i == sel) 1f else 0.45f }
        }
    }
}
