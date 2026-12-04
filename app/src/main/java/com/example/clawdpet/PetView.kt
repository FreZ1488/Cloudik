package com.example.clawdpet

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

interface PetHost {
    fun pos(): IntArray
    fun move(x: Int, y: Int)
    fun screenW(): Int
    fun screenH(): Int
    fun savePos()
}

class PetView(
    context: Context,
    private val px: Int,
    private val spr: Sprite,
    private val gravityOn: Boolean,
    private val host: PetHost
) : View(context) {

    private enum class Mood { IDLE, SLEEP, DRAG, PET, WALK, EAT, HANG, SPIN }

    private class Particle(var x: Float, var y: Float, val vy: Float, var life: Int, val heart: Boolean)
    private class Food(var x: Float, var y: Float, var vy: Float, val color: Int) {
        var landed = false
    }
    private class Flying(var x: Float, var y: Float, var vx: Float, var vy: Float, val color: Int, var life: Int)
    private class Poop(val cx: Float)

    companion object {
        private val FOOD_COLORS = intArrayOf(
            0xFF4FA8E8.toInt(), 0xFF6FD08C.toInt(), 0xFFEE85AE.toInt(), 0xFFFFC94D.toInt()
        )
        private const val SLEEP_MS = 60_000L
        private const val TICK = 33L

        private val HEART = arrayOf(
            ".XX.XX.", "XXXXXXX", "XXXXXXX", ".XXXXX.", "..XXX..", "...X..."
        )
        private val POOP = arrayOf(
            "....X....", "...XXo...", "..XXXXX..", ".XXXXXXo.",
            ".XwkXwkX.", "XXXXXXXXo", "XXXXXXXXX"
        )

        private val PHRASES: Map<String, List<String>> = mapOf(
            "hello" to listOf("Привет!", "Я Clawd!", "О, это ты!", "Пинг! Это я", "Я проснулся… вроде бы"),
            "idle" to listOf(
                "Чем помочь?", "Хм…", "Думаю…", "Можно я тут посижу?", "Ты молодец!",
                "Не забудь попить воды", "Пип-пип!", "*оглядывается*", "Пишу код… шучу",
                "Я бы стал программистом, но у меня лапки",
                "Ctrl+C, Ctrl+V — вот и весь мой талант",
                "Я не баг, я фича",
                "Как думаешь, у пикселей есть мечты?",
                "Ты сегодня уже улыбался?",
                "Осанка! Выпрями спину",
                "Мне снилось, что я квадрат… а я и есть квадрат",
                "Подкинь мне кнопку, а?",
                "Скучно… давай что-нибудь натворим",
                "Мой любимый цвет — #D97757",
                "Я — 14 на 10 пикселей чистого обаяния",
                "Не трогай мой пиксель!",
                "Как дела у человечества?",
                "Если что, я всё вижу *прищуривается*",
                "Телефон — мой домик, а ты — хозяин",
                "Тут уютно, мне нравится"
            ),
            "night" to listOf(
                "Ты вообще спать собираешься?", "Ночь на дворе, а мы тут сидим",
                "Экран светит мне в глаза…", "Пора баиньки, человек",
                "Ещё одно видео и спать, да?"
            ),
            "ny" to listOf(
                "До Нового года рукой подать!", "Хочу ёлочку из пикселей",
                "Мандаринку бы сейчас", "Дед Мороз, я хорошо себя вёл!",
                "Новый год — время чудес… и багов"
            ),
            "tap" to listOf("Ой!", "Эй!", "Чего?", "Я тут!", "Хи!", "Бип!", "Щёлк!", "Ай, щекотно"),
            "annoyed" to listOf(
                "Хватит тыкать!", "Щекотно же!", "Ну всё, обиделся", "Эй, полегче!",
                "У меня от тебя пиксели разбегаются"
            ),
            "pet" to listOf(
                "Мрр…", "Ещё!", "Приятно ♥", "Хи-хи", "Лучший день!",
                "Правее… нет, левее…", "Я сейчас растаю", "Ты мой любимый человек"
            ),
            "drag" to listOf("Ааа!", "Куда мы?", "Поставь меня!", "Я не умею летать!", "Это похищение!"),
            "drop" to listOf("Фух!", "Тут нормально", "Новое место!", "Приземлился!", "Тут вид получше"),
            "throw" to listOf("Уиии!", "Я лечу!", "Ваааа!", "Гоу-гоу-гоу!", "Я птица! Квадратная!"),
            "land_hard" to listOf("Ай!", "Больно!", "Ох, мои пиксели", "Это было смело", "Мягкая посадка… нет"),
            "slide" to listOf("Вииии!", "Я съезжаю!", "Держите меня!", "Наклоняешь, да?", "Ух, горка!"),
            "shake" to listOf("Землетрясение!", "Аааа!", "Хватит трясти!", "Я не коктейль!", "Шейк-шейк!"),
            "dizzy" to listOf("Голова кружится…", "@_@", "Где я?", "Сколько пальцев?", "Звёздочки… красивые"),
            "jump" to listOf("Хоп!", "Йе!", "Ура!", "Банзай!", "Выше, выше!"),
            "hang" to listOf("Ловлю сигнал!", "Висеть — моё призвание", "Я не упаду… наверное", "Подтягиваюсь!"),
            "release" to listOf("Сорвался!", "Ух!", "Отпустил… и лечу"),
            "wake" to listOf("А? Что?", "Я не спал!", "*зевает*", "Пять минуточек…", "Это была не дрёма, а перезагрузка"),
            "sleepy" to listOf("Глазки слипаются…", "Посплю чуть-чуть…", "Зззз…"),
            "feed" to listOf("Кнопочки! Ура!", "Что-то вкусное падает!", "Обед подан!"),
            "eat" to listOf(
                "Ням!", "Хрум-хрум", "Вкусная кнопка", "*жуёт*", "Ммм, пиксели",
                "Кнопка с хрустящей корочкой", "Добавки!"
            ),
            "poop" to listOf("Ой… переел", "Кажется, я перестарался", "Пардон!", "Это был лишний пиксель"),
            "poop_clean" to listOf("Фух, чисто!", "Спасибо, что убрал", "Ты лучший уборщик!", "Больше так не буду… наверное"),
            "spit" to listOf("Ладно, отдаю!", "Тьфу!", "Ой, простите", "Забирай…", "Не бей!", "Ик!"),
            "battery_low" to listOf(
                "Заряд на нуле… я тоже проголодался", "Кормите телефон! Срочно!",
                "Батарейка плачет, и я тоже"
            ),
            "charge_on" to listOf("Ммм, электричество!", "Заряжаемся!", "Энергия пошла!"),
            "charge_off" to listOf("Отключили… а было вкусно", "Ну вот, я только вошёл во вкус"),
            "full" to listOf("Я наелся!", "Больше не лезет…")
        )
    }

    private val dens = resources.displayMetrics.density
    private val handler = Handler(Looper.getMainLooper())
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val dt = TICK / 1000f

    private val gw = spr.body[0].length
    private val gh = spr.body.size + spr.legsA.size
    private val petW = gw * px
    private val petH = gh * px
    private val viewW = max(petW, (140 * dens).toInt())
    private val sideInset = (viewW - petW) / 2
    private val topPad = (48 * dens).toInt()
    private val bottomPad = 4 * px
    private val viewH = topPad + petH + bottomPad
    private val groundY = (topPad + petH).toFloat()
    private val itemSize = 14 * dens
    private val statusH: Int = run {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        if (id > 0) resources.getDimensionPixelSize(id) else (24 * dens).toInt()
    }

    private val spritePaint = Paint()
    private val heartPaint = Paint().apply { color = 0xFFFF5C7A.toInt() }
    private val shadow = Paint().apply { color = 0xFF000000.toInt(); isAntiAlias = true }
    private val bubble = Paint().apply { color = 0xFFFFFFFF.toInt(); isAntiAlias = true }
    private val foodPaint = Paint().apply { isAntiAlias = true }
    private val poopPaint = Paint()
    private val textPaint = Paint().apply {
        color = 0xFF1A1A1A.toInt()
        isAntiAlias = true
        textAlign = Paint.Align.CENTER
    }
    private val zPaint = Paint().apply {
        color = 0xFF8FA3BF.toInt()
        isAntiAlias = true
        isFakeBoldText = true
    }
    private val rect = RectF()
    private val tail = Path()

    // состояние
    private var mood = Mood.IDLE
    private var t = 0
    private var blink = 0
    private var nextBlink = 60
    private var hopH = 0f
    private var hopV = 0f
    private var speech: String? = null
    private var speechUntil = 0L
    private var lastSaid = ""
    private var lastActive = System.currentTimeMillis()
    private var nextPhrase = System.currentTimeMillis() + 6000
    private var nextWander = System.currentTimeMillis() + 8000
    private var nextSlideSay = 0L
    private var lastLandSay = 0L
    private var nextBattery = 0L
    private var lastCharging: Boolean? = null
    private var lowSaid = false
    private var walkTarget = 0f

    // физика
    private var fx = 0f
    private var fy = 0f
    private var vx = 0f
    private var vy = 0f
    private var gx = 0f
    private var gy = 0f
    private var onFloor = false
    private var spin = 0f
    private var spinUntil = 0L
    private var hangUntil = 0L
    private var lastMX = Int.MIN_VALUE
    private var lastMY = Int.MIN_VALUE
    private var lastSpike = 0L
    private val spikes = ArrayList<Long>()
    private var sensorManager: SensorManager? = null

    // еда
    private val foods = ArrayList<Food>()
    private val flying = ArrayList<Flying>()
    private val poops = ArrayList<Poop>()
    private var eatFood: Food? = null
    private var eatTimer = 0
    private var leanDir = 1
    private var stomach = 0
    private var poopAt = 0L

    private val particles = ArrayList<Particle>()
    private val taps = ArrayList<Long>()

    // касания
    private var dragging = false
    private var petting = false
    private var consumed = false
    private var downX = 0f
    private var downY = 0f
    private var startX = 0f
    private var startY = 0f
    private var lastX = 0f
    private var dir = 0
    private var strokes = 0
    private val hist = ArrayList<DoubleArray>()

    private val gd = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean = true

        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            onTap()
            return true
        }

        override fun onDoubleTap(e: MotionEvent): Boolean {
            hop(true)
            say(pick("jump"))
            return true
        }

        override fun onLongPress(e: MotionEvent) {
            if (!dragging) {
                petting = true
                mood = Mood.PET
                vx = 0f
                vy = 0f
                say(pick("pet"))
                spawnHeart()
            }
        }
    })

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(e: SensorEvent) {
            val x = e.values[0]
            val y = e.values[1]
            val z = e.values[2]
            gx += 0.15f * ((-x).coerceIn(-9.81f, 9.81f) - gx)
            gy += 0.15f * (y.coerceIn(-9.81f, 9.81f) - gy)
            val dev = abs(sqrt(x * x + y * y + z * z) - 9.81f)
            val now = System.currentTimeMillis()
            if (dev > 13f && now - lastSpike > 180) {
                lastSpike = now
                spikes.removeAll { now - it > 1200 }
                spikes.add(now)
                onSpike(spikes.size)
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    }

    private val loop = object : Runnable {
        override fun run() {
            step()
            invalidate()
            handler.postDelayed(this, TICK)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        val p = host.pos()
        fx = p[0].toFloat()
        fy = p[1].toFloat()
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        sensorManager = sm
        sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            sm.registerListener(sensorListener, it, SensorManager.SENSOR_DELAY_GAME)
        }
        say(pick("hello"), 3000)
        handler.post(loop)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        handler.removeCallbacksAndMessages(null)
        sensorManager?.unregisterListener(sensorListener)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(viewW, viewH)
    }

    // ---------- публичное ----------

    fun feed() {
        wake()
        val n = Random.nextInt(1, 4)
        for (i in 0 until n) {
            if (foods.size >= 6) break
            val left = Random.nextBoolean()
            val cx = (if (left) sideInset / 2f else viewW - sideInset / 2f) + Random.nextInt(-8, 9) * dens
            foods.add(Food(cx, -itemSize * (1 + i * 2), 0f, FOOD_COLORS.random()))
        }
        say(pick("feed"))
    }

    // ---------- поведение ----------

    private fun pick(key: String): String {
        val list = spr.phrases[key] ?: PHRASES.getValue(key)
        var s = list.random()
        if (list.size > 1 && s == lastSaid) s = list.random()
        lastSaid = s
        return s
    }

    private fun idlePhrase(): String {
        val cal = Calendar.getInstance()
        val h = cal.get(Calendar.HOUR_OF_DAY)
        val month = cal.get(Calendar.MONTH)
        val r = Random.nextInt(100)
        val newYear = month == Calendar.DECEMBER ||
            (month == Calendar.JANUARY && cal.get(Calendar.DAY_OF_MONTH) <= 10)
        return when {
            h in 0..4 && r < 40 -> pick("night")
            newYear && r in 40..59 -> pick("ny")
            else -> pick("idle")
        }
    }

    private fun say(text: String, ms: Long = 2500) {
        speech = text
        speechUntil = System.currentTimeMillis() + ms
    }

    private fun hop(big: Boolean = false) {
        if (gravityOn && onFloor) {
            vy = -(if (big) 330f else 230f) * dens
            onFloor = false
        } else if (hopH == 0f) {
            hopV = 110f * dens
        }
    }

    private fun wake() {
        lastActive = System.currentTimeMillis()
        when (mood) {
            Mood.SLEEP -> {
                mood = Mood.IDLE
                say(pick("wake"))
            }
            Mood.WALK -> mood = Mood.IDLE
            Mood.EAT -> {
                mood = Mood.IDLE
                eatFood = null
            }
            Mood.HANG -> {
                mood = Mood.IDLE
                vy = 60f * dens
            }
            else -> {}
        }
    }

    private fun onTap() {
        if (stomach > 0) {
            spit()
            return
        }
        val now = System.currentTimeMillis()
        taps.removeAll { now - it > 3000 }
        taps.add(now)
        if (taps.size >= 5) {
            say(pick("annoyed"))
            taps.clear()
        } else {
            say(pick("tap"))
            hop()
        }
    }

    private fun spit() {
        stomach--
        val sign = if (Random.nextBoolean()) 1 else -1
        flying.add(
            Flying(
                viewW / 2f, topPad + 4.5f * px,
                sign * Random.nextInt(150, 300) * dens,
                -Random.nextInt(250, 400) * dens,
                FOOD_COLORS.random(), 45
            )
        )
        say(pick("spit"))
        hop()
    }

    private fun spawnHeart() {
        particles.add(
            Particle(
                viewW / 2f + Random.nextInt(-petW / 3, petW / 3 + 1),
                topPad.toFloat() - hopH, -45f * dens, 42, true
            )
        )
    }

    private fun spawnZ() {
        particles.add(Particle(viewW / 2f + petW / 3f, topPad.toFloat(), -22f * dens, 68, false))
    }

    private fun startWalk() {
        val minX = -sideInset.toFloat()
        val maxX = (host.screenW() - viewW + sideInset).toFloat()
        if (maxX <= minX) return
        walkTarget = minX + Random.nextFloat() * (maxX - minX)
        mood = Mood.WALK
    }

    private fun startSpin() {
        val now = System.currentTimeMillis()
        if (mood != Mood.SPIN) say(pick("shake"), 2000)
        mood = Mood.SPIN
        eatFood = null
        spinUntil = now + 2200
        vx = (if (Random.nextBoolean()) 1 else -1) * Random.nextInt(250, 600) * dens
        vy = -Random.nextInt(250, 450) * dens
        lastActive = now
    }

    private fun onSpike(n: Int) {
        lastActive = System.currentTimeMillis()
        if (mood == Mood.DRAG || mood == Mood.PET) return
        if (n >= 3) {
            startSpin()
        } else if (mood != Mood.SPIN) {
            if (mood == Mood.SLEEP || mood == Mood.HANG) wake()
            if (gravityOn) {
                vy = -380f * dens
                onFloor = false
            } else {
                hop(true)
            }
            say(pick("jump"))
        }
    }

    private fun checkBattery() {
        val i = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val pct = if (level >= 0 && scale > 0) level * 100 / scale else 100
        val quiet = mood == Mood.SLEEP || mood == Mood.HANG
        val last = lastCharging
        if (last != null && last != charging && !quiet) {
            say(pick(if (charging) "charge_on" else "charge_off"), 3500)
        }
        lastCharging = charging
        if (pct <= 15 && !charging) {
            if (!lowSaid && !quiet) {
                say(pick("battery_low"), 4000)
                lowSaid = true
            }
        } else if (pct > 20) {
            lowSaid = false
        }
    }

    private fun push() {
        val ix = fx.toInt()
        val iy = fy.toInt()
        if (ix != lastMX || iy != lastMY) {
            lastMX = ix
            lastMY = iy
            host.move(ix, iy)
        }
    }

    private fun physics(now: Long) {
        if (mood == Mood.DRAG || mood == Mood.PET) return
        val minX = -sideInset.toFloat()
        val minY = (-topPad + statusH).toFloat()
        val maxX = (host.screenW() - viewW + sideInset).toFloat()
        val maxY = (host.screenH() - viewH + bottomPad).toFloat()
        if (maxX <= minX || maxY <= minY) return

        if (mood == Mood.HANG) {
            fy = minY
            vx = 0f
            vy = 0f
            if (now > hangUntil || (gravityOn && gy > 3f)) {
                mood = Mood.IDLE
                vy = 60f * dens
                say(pick("release"))
            }
            push()
            return
        }

        if (gravityOn) {
            val ax = if (abs(gx) < 1f) 0f else gx
            val ay = if (abs(gy) < 1f) 0f else gy
            val k = 60f * dens
            vx += ax * k * dt
            vy += ay * k * dt
        }
        val drag = if (gravityOn) 0.5f else 3f
        vx -= vx * drag * dt
        vy -= vy * drag * dt
        fx += vx * dt
        fy += vy * dt

        if (fx < minX) {
            fx = minX
            vx = -vx * 0.5f
        } else if (fx > maxX) {
            fx = maxX
            vx = -vx * 0.5f
        }

        if (fy <= minY) {
            fy = minY
            if (mood != Mood.SPIN && (vy < -300f * dens || (gravityOn && gy < -3f))) {
                vx = 0f
                vy = 0f
                mood = Mood.HANG
                hangUntil = now + Random.nextLong(6000, 12000)
            } else {
                vy = abs(vy) * 0.4f
            }
        }

        onFloor = false
        if (fy >= maxY) {
            fy = maxY
            val impact = vy
            if (impact > 650f * dens && now - lastLandSay > 3000) {
                say(pick("land_hard"))
            
