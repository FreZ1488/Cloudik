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
    fun openChat()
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
        host.openChat()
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
                lastLandSay = now
            }
            vy = if (impact > 350f * dens) -impact * 0.3f else 0f
            onFloor = true
            vx -= vx * min(1f, 5f * dt)
        }
        push()
    }

    private fun step() {
        t++
        val now = System.currentTimeMillis()

        if (speech != null && now > speechUntil) speech = null

        if (blink > 0) {
            blink--
        } else if (--nextBlink <= 0) {
            blink = 4
            nextBlink = Random.nextInt(60, 150)
        }

        if (hopH > 0f || hopV > 0f) {
            hopH += hopV * dt
            hopV -= 360f * dens * dt
            if (hopH <= 0f) {
                hopH = 0f
                hopV = 0f
            }
        }

        val pit = particles.iterator()
        while (pit.hasNext()) {
            val p = pit.next()
            p.y += p.vy * dt
            p.life--
            if (p.life <= 0) pit.remove()
        }

        val fit = flying.iterator()
        while (fit.hasNext()) {
            val f = fit.next()
            f.vy += 900f * dens * dt
            f.x += f.vx * dt
            f.y += f.vy * dt
            f.life--
            if (f.life <= 0) fit.remove()
        }

        for (f in foods) {
            if (!f.landed) {
                f.vy += 900f * dens * dt
                f.y += f.vy * dt
                if (f.y >= groundY - itemSize) {
                    f.y = groundY - itemSize
                    f.landed = true
                }
            } else if (f === eatFood) {
                f.x += (viewW / 2f - f.x) * 0.06f
            }
        }

        if (poopAt != 0L && now >= poopAt) {
            poopAt = 0L
            stomach = 0
            if (spr.canPoop && poops.size < 3) {
                val cx = (if (Random.nextBoolean()) sideInset / 2f else viewW - sideInset / 2f) +
                    Random.nextInt(-6, 7) * dens
                poops.add(Poop(cx))
            }
            say(pick(if (spr.canPoop) "poop" else "full"))
        }

        if (now > nextBattery) {
            nextBattery = now + 15000
            checkBattery()
        }

        val speed = sqrt(vx * vx + vy * vy)

        when (mood) {
            Mood.IDLE -> {
                if (now - lastActive > SLEEP_MS) {
                    mood = Mood.SLEEP
                    say(pick("sleepy"))
                } else {
                    val f = foods.firstOrNull { it.landed }
                    if (f != null && (onFloor || !gravityOn) && hopH == 0f) {
                        eatFood = f
                        eatTimer = 36
                        leanDir = if (f.x < viewW / 2f) -1 else 1
                        mood = Mood.EAT
                    } else {
                        if (now > nextPhrase) {
                            say(idlePhrase())
                            nextPhrase = now + Random.nextLong(9000, 18000)
                        }
                        if (onFloor && abs(vx) > 120f * dens && now > nextSlideSay) {
                            say(pick("slide"))
                            nextSlideSay = now + 6000
                        }
                        if (now > nextWander && (onFloor || !gravityOn)) startWalk()
                    }
                }
            }
            Mood.SLEEP -> if (t % 38 == 0) spawnZ()
            Mood.PET -> if (t % 21 == 0) spawnHeart()
            Mood.WALK -> {
                val dx = walkTarget - fx
                if (abs(dx) <= 3f * dens || (gravityOn && !onFloor)) {
                    mood = Mood.IDLE
                    nextWander = now + Random.nextLong(12000, 30000)
                    host.savePos()
                } else {
                    vx = (if (dx > 0) 1 else -1) * 90f * dens
                }
            }
            Mood.EAT -> {
                eatTimer--
                if (eatTimer <= 0) {
                    eatFood?.let { foods.remove(it) }
                    eatFood = null
                    stomach++
                    say(pick("eat"))
                    if (stomach >= 5) poopAt = now + 1800
                    mood = Mood.IDLE
                }
            }
            Mood.SPIN -> {
                if (now > spinUntil) {
                    mood = Mood.IDLE
                    spin = 0f
                    say(pick("dizzy"), 3000)
                    lastActive = now
                }
            }
            Mood.HANG -> {
                if (t % 120 == 0) say(pick("hang"))
            }
            Mood.DRAG -> {}
        }

        physics(now)

        val tumble = mood == Mood.SPIN ||
            (!onFloor && speed > 1000f * dens && mood != Mood.HANG && mood != Mood.DRAG)
        spin = if (tumble) (spin + 540f * dt) % 360f else 0f
    }

    // ---------- касания ----------

    private fun hitPoop(x: Float, y: Float): Poop? {
        val cell = px * 0.4f
        val half = 4.5f * cell + 10 * dens
        return poops.firstOrNull {
            abs(x - it.cx) < half && y > groundY - 7 * cell - 10 * dens && y < groundY + bottomPad
        }
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        val action = ev.actionMasked
        if (action == MotionEvent.ACTION_DOWN) {
            val pp = hitPoop(ev.x, ev.y)
            if (pp != null) {
                poops.remove(pp)
                say(pick("poop_clean"))
                lastActive = System.currentTimeMillis()
                consumed = true
                return true
            }
            consumed = false
        }
        if (consumed) {
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) consumed = false
            return true
        }

        gd.onTouchEvent(ev)
        val minX = -sideInset.toFloat()
        val minY = (-topPad + statusH).toFloat()
        val maxX = (host.screenW() - viewW + sideInset).toFloat()
        val maxY = (host.screenH() - viewH + bottomPad).toFloat()

        when (action) {
            MotionEvent.ACTION_DOWN -> {
                wake()
                downX = ev.rawX
                downY = ev.rawY
                lastX = ev.rawX
                val p = host.pos()
                fx = p[0].toFloat()
                fy = p[1].toFloat()
                startX = fx
                startY = fy
                vx = 0f
                vy = 0f
                dragging = false
                petting = false
                dir = 0
                strokes = 0
                hist.clear()
            }
            MotionEvent.ACTION_MOVE -> {
                if (petting) {
                    val dx = ev.rawX - lastX
                    val d = if (dx > 4 * dens) 1 else if (dx < -4 * dens) -1 else 0
                    if (d != 0) {
                        if (dir != 0 && d != dir) {
                            strokes++
                            if (strokes % 2 == 0) spawnHeart()
                        }
                        dir = d
                        lastX = ev.rawX
                    }
                } else {
                    if (!dragging &&
                        (abs(ev.rawX - downX) > slop || abs(ev.rawY - downY) > slop)
                    ) {
                        dragging = true
                        mood = Mood.DRAG
                        say(pick("drag"), 3000)
                    }
                    if (dragging) {
                        fx = (startX + (ev.rawX - downX)).coerceIn(minX, max(minX, maxX))
                        fy = (startY + (ev.rawY - downY)).coerceIn(minY, max(minY, maxY))
                        push()
                        val now = System.currentTimeMillis()
                        hist.add(doubleArrayOf(now.toDouble(), fx.toDouble(), fy.toDouble()))
                        while (hist.size > 2 && now - hist[0][0] > 120) hist.removeAt(0)
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragging) {
                    host.savePos()
                    var svx = 0f
                    var svy = 0f
                    val now = System.currentTimeMillis()
                    if (hist.size >= 2) {
                        val first = hist[0]
                        val last = hist[hist.size - 1]
                        val span = (last[0] - first[0]) / 1000.0
                        if (span > 0.01 && now - last[0] < 80) {
                            svx = ((last[1] - first[1]) / span).toFloat().coerceIn(-3500f, 3500f)
                            svy = ((last[2] - first[2]) / span).toFloat().coerceIn(-3500f, 3500f)
                        }
                    }
                    vx = svx
                    vy = svy
                    mood = Mood.IDLE
                    if (sqrt(svx * svx + svy * svy) / dens > 600f) {
                        say(pick("throw"))
                    } else {
                        say(pick("drop"))
                    }
                }
                if (petting) mood = Mood.IDLE
                dragging = false
                petting = false
                lastActive = System.currentTimeMillis()
            }
        }
        return true
    }

    // ---------- рисование ----------

    private fun cellC(c: Canvas, x0: Float, y0: Float, col: Int, row: Int, color: Int) {
        spritePaint.color = color
        c.drawRect(x0 + col * px, y0 + row * px, x0 + (col + 1) * px, y0 + (row + 1) * px, spritePaint)
    }

    private fun drawFood(c: Canvas, cx: Float, top: Float, color: Int, scale: Float, alpha: Int) {
        val s = itemSize * scale
        if (spr.foodStyle == 1) {
            val w = s * 1.3f
            val h = s * 0.7f
            val l = cx - w / 2f
            val tp = top + itemSize - h
            foodPaint.color = 0xFFFFF3E0.toInt()
            foodPaint.alpha = alpha
            rect.set(l, tp, l + w, tp + h)
            c.drawRoundRect(rect, h * 0.2f, h * 0.2f, foodPaint)
            foodPaint.color = 0xFFF2B5B5.toInt()
            foodPaint.alpha = alpha
            c.drawRect(l, tp + h * 0.38f, l + w, tp + h * 0.64f, foodPaint)
            foodPaint.color = 0xFFB9794A.toInt()
            foodPaint.alpha = alpha
            c.drawRect(l + h * 0.1f, tp, l + w - h * 0.1f, tp + h * 0.18f, foodPaint)
            return
        }
        val l = cx - s / 2f
        val tp = top + (itemSize - s)
        foodPaint.color = color
        foodPaint.alpha = alpha
        rect.set(l, tp, l + s, tp + s)
        c.drawRoundRect(rect, s * 0.25f, s * 0.25f, foodPaint)
        foodPaint.color = 0xFFFFFFFF.toInt()
        foodPaint.alpha = alpha / 3
        rect.set(l + s * 0.2f, tp + s * 0.2f, l + s * 0.8f, tp + s * 0.45f)
        c.drawRoundRect(rect, s * 0.1f, s * 0.1f, foodPaint)
    }

    private fun drawPoop(c: Canvas, cx: Float) {
        val cs = px * 0.4f
        val left = cx - 4.5f * cs
        val top = groundY - 7 * cs
        for (r in POOP.indices) for (col in POOP[r].indices) {
            val colr = when (POOP[r][col]) {
                'X' -> 0xFF8A5A33.toInt()
                'o' -> 0xFFB27D4E.toInt()
                'w' -> 0xFFFFFFFF.toInt()
                'k' -> 0xFF1A1A1A.toInt()
                else -> 0
            }
            if (colr == 0) continue
            poopPaint.color = colr
            c.drawRect(left + col * cs, top + r * cs, left + (col + 1) * cs, top + (r + 1) * cs, poopPaint)
        }
    }

    override fun onDraw(c: Canvas) {
        val lean = if (mood == Mood.EAT) leanDir * px * (if ((t / 4) % 2 == 0) 1 else 2) else 0
        val x0 = ((viewW - petW) / 2 + lean).toFloat()

        // тень
        val k = 1f - min(hopH / (20f * dens), 1f) * 0.6f
        shadow.alpha = (60 * k).toInt()
        c.drawOval(x0 + petW * 0.1f, groundY - px * 0.2f, x0 + petW * 0.9f, groundY + px * 0.8f, shadow)

        // кучки и еда
        for (p in poops) drawPoop(c, p.cx)
        for (f in foods) {
            val sc = if (f === eatFood) max(0.15f, eatTimer / 36f) else 1f
            drawFood(c, f.x, f.y, f.color, sc, 255)
        }

        // питомец
        val bob = if (mood == Mood.SLEEP && (t / 22) % 2 == 1) px / 2f else 0f
        val y0 = topPad - hopH + bob
        val eyesShut = mood == Mood.SLEEP || mood == Mood.PET || blink > 0
        c.save()
        if (spin != 0f) c.rotate(spin, x0 + petW / 2f, y0 + petH / 2f)
        for (r in spr.body.indices) {
            val row = spr.body[r]
            for (col in row.indices) {
                val ch = row[col]
                if (ch == '.') continue
                if (ch == spr.eyeChar) {
                    if (eyesShut && spr.thinEyes) {
                        cellC(c, x0, y0, col, r, spr.color(spr.eyeBaseChar))
                        spritePaint.color = spr.color(spr.eyeChar)
                        c.drawRect(
                            x0 + col * px, y0 + r * px + px * 0.6f,
                            x0 + (col + 1) * px, y0 + r * px + px * 0.85f, spritePaint
                        )
                    } else if (eyesShut && r == spr.eyeTopRow) {
                        cellC(c, x0, y0, col, r, spr.color(spr.eyeBaseChar))
                    } else {
                        cellC(c, x0, y0, col, r, spr.color(spr.eyeChar))
                    }
                } else {
                    cellC(c, x0, y0, col, r, spr.color(ch))
                }
            }
        }
        if (mood == Mood.HANG) {
            for (h in spr.hangCells) cellC(c, x0, y0, h.first, h.second, spr.color(h.third))
        }
        if (mood == Mood.PET) {
            for (h in spr.cheeks) cellC(c, x0, y0, h.first, h.second, spr.cheekColor)
        }
        if (mood == Mood.EAT) {
            for (h in spr.eatClosed) cellC(c, x0, y0, h.first, h.second, spr.mouthColor)
            if ((t / 4) % 2 == 0) {
                for (h in spr.eatOpen) cellC(c, x0, y0, h.first, h.second, spr.mouthColor)
            }
        }
        val flail = !onFloor && gravityOn && mood != Mood.HANG && mood != Mood.DRAG
        val alt = (mood == Mood.WALK && (t / 6) % 2 == 1) ||
            (mood == Mood.DRAG && (t / 4) % 2 == 1) ||
            (flail && (t / 3) % 2 == 1) ||
            (mood == Mood.HANG && (t / 10) % 2 == 1)
        val legsRows = if (alt) spr.legsB else spr.legsA
        for (r in legsRows.indices) {
            val row = legsRows[r]
            for (col in row.indices) {
                val ch = row[col]
                if (ch != '.') cellC(c, x0, y0, col, spr.body.size + r, spr.color(ch))
            }
        }
        c.restore()

        // летящая еда
        for (f in flying) drawFood(c, f.x, f.y, f.color, 0.8f, min(255, f.life * 10))

        // частицы
        for (p in particles) {
            if (p.heart) {
                heartPaint.alpha = min(255, p.life * 8)
                val s = px * 0.45f
                for (r in HEART.indices) for (col in HEART[r].indices) {
                    if (HEART[r][col] == 'X') {
                        c.drawRect(p.x + col * s, p.y + r * s, p.x + (col + 1) * s, p.y + (r + 1) * s, heartPaint)
                    }
                }
            } else {
                zPaint.alpha = min(255, p.life * 6)
                zPaint.textSize = (10f + (68 - p.life) * 0.1f) * dens
                c.drawText("z", p.x, p.y, zPaint)
            }
        }

        // реплика
        val s = speech
        if (s != null && mood != Mood.HANG) {
            textPaint.textSize = 13f * dens
            while (textPaint.measureText(s) > viewW - 16 * dens && textPaint.textSize > 8 * dens) {
                textPaint.textSize = textPaint.textSize - 1f
            }
            val tw = textPaint.measureText(s)
            val padX = 8 * dens
            val padY = 6 * dens
            val h = textPaint.textSize + padY * 2
            val bottom = topPad - 6 * dens
            val top = bottom - h
            val left = (viewW - tw) / 2f - padX
            rect.set(left, top, left + tw + padX * 2, bottom)
            c.drawRoundRect(rect, 8 * dens, 8 * dens, bubble)
            val cx = viewW / 2f
            tail.reset()
            tail.moveTo(cx - 4 * dens, bottom - 1)
            tail.lineTo(cx + 4 * dens, bottom - 1)
            tail.lineTo(cx, bottom + 5 * dens)
            tail.close()
            c.drawPath(tail, bubble)
            c.drawText(s, cx, top + padY - textPaint.ascent(), textPaint)
        }
    }
}
