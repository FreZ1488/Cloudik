package com.example.clawdpet

class Sprite(
    val body: Array<String>,
    val legsA: Array<String>,
    val legsB: Array<String>,
    private val palette: Map<Char, Int>,
    val eyeChar: Char,
    val eyeBaseChar: Char,
    val eyeTopRow: Int,
    val thinEyes: Boolean,
    val cheeks: List<Pair<Int, Int>>,
    val cheekColor: Int,
    val eatClosed: List<Pair<Int, Int>>,
    val eatOpen: List<Pair<Int, Int>>,
    val mouthColor: Int,
    val hangCells: List<Triple<Int, Int, Char>>,
    val foodStyle: Int,
    val canPoop: Boolean,
    val scale: Float,
    val phrases: Map<String, List<String>>
) {
    fun color(ch: Char): Int = palette[ch] ?: 0xFFFF00FF.toInt()
}

object Sprites {
    val CLAWD_COLORS = intArrayOf(0xFFD97757.toInt(), 0xFF4FBF98.toInt(), 0xFF9B8AEE.toInt())

    fun create(character: Int, colorIndex: Int): Sprite =
        if (character == 1) shun() else clawd(colorIndex)

    private fun clawd(ci: Int): Sprite {
        val bodyColor = CLAWD_COLORS[ci.coerceIn(0, CLAWD_COLORS.size - 1)]
        return Sprite(
            body = arrayOf(
                "..XXXXXXXXXX..",
                "..XXXXXXXXXX..",
                "..XXkXXXXkXX..",
                "..XXkXXXXkXX..",
                "XXXXXXXXXXXXXX",
                "XXXXXXXXXXXXXX",
                "..XXXXXXXXXX..",
                "..XXXXXXXXXX.."
            ),
            legsA = arrayOf("..X.X....X.X..", "..X.X....X.X.."),
            legsB = arrayOf("...X.X..X.X...", "...X.X..X.X..."),
            palette = mapOf('X' to bodyColor, 'k' to 0xFF1A1A1A.toInt()),
            eyeChar = 'k',
            eyeBaseChar = 'X',
            eyeTopRow = 2,
            thinEyes = false,
            cheeks = listOf(2 to 3, 11 to 3),
            cheekColor = 0xFFFF8FA3.toInt(),
            eatClosed = (5..8).map { it to 4 },
            eatOpen = (5..8).map { it to 5 },
            mouthColor = 0xFF1A1A1A.toInt(),
            hangCells = (0..3).flatMap { r -> listOf(0, 1, 12, 13).map { c -> Triple(c, r, 'X') } },
            foodStyle = 0,
            canPoop = true,
            scale = 1f,
            phrases = emptyMap()
        )
    }

    private fun shun(): Sprite = Sprite(
        body = arrayOf(
            "...R......R...",
            "....R....R....",
            "....HHHHHH....",
            "...HWWWWWWH...",
            "..HHHHHHHHHH..",
            "..HHRHHHHRHH..",
            "..HDSSSSSSDH..",
            "..HDSkSSkSDH..",
            "..HDSpSSpSDH..",
            "..HDSSmmSSDH..",
            ".HHDDSSSSDDHH.",
            "HHDDYYYYYYDDHH",
            "HHDDBWYYWBDDHH",
            "HHDDWWWWWWDDHH",
            "HHDDggggggDDHH",
            "HHDDWYWWYWDDHH"
        ),
        legsA = arrayOf("HHDDWS..SWDDHH", "HHDD.B..B.DDHH"),
        legsB = arrayOf("HHDDW.SS.WDDHH", "HHDD..BB..DDHH"),
        palette = mapOf(
            'H' to 0xFF8A7560.toInt(),
            'D' to 0xFF2A2232.toInt(),
            'S' to 0xFFFFE2D2.toInt(),
            'k' to 0xFF3A2A30.toInt(),
            'p' to 0xFFFF9FA0.toInt(),
            'm' to 0xFFC9605E.toInt(),
            'W' to 0xFFF6F6F8.toInt(),
            'g' to 0xFF7D8A8C.toInt(),
            'R' to 0xFFD62B2B.toInt(),
            'Y' to 0xFFF3B21E.toInt(),
            'B' to 0xFF24242A.toInt()
        ),
        eyeChar = 'k',
        eyeBaseChar = 'S',
        eyeTopRow = 7,
        thinEyes = true,
        cheeks = listOf(4 to 8, 9 to 8),
        cheekColor = 0xFFFF7F8F.toInt(),
        eatClosed = listOf(6 to 9, 7 to 9),
        eatOpen = listOf(6 to 9, 7 to 9, 6 to 10, 7 to 10),
        mouthColor = 0xFF8A2F2F.toInt(),
        hangCells = (0..1).flatMap { r -> listOf(1, 12).map { c -> Triple(c, r, 'S') } } +
            (2..9).flatMap { r -> listOf(1, 12).map { c -> Triple(c, r, 'W') } },
        foodStyle = 1,
        canPoop = false,
        scale = 0.75f,
        phrases = mapOf(
            "hello" to listOf(
                "Привет! Я Шуньгуань", "О, ты принёс сало?", "Сало на месте? Тогда и я тут"
            ),
            "idle" to listOf(
                "Я сало. Это не оскорбление, это титул", "Сало — это образ жизни",
                "Кто тут сало? Я сало!", "Мечтаю о бутерброде с салом",
                "Сало с чесноком — вот это любовь", "Чёрный хлеб, сало и покой",
                "А ты пробовал сало с горчицей?", "Сало не ждёт, сало зовёт",
                "Мои клинки точные, а сало нарезано ещё точнее",
                "Тише… слышу запах сала", "Пока ты работаешь, я сало охраняю",
                "Не называй меня «сало» вслух… ладно, называй",
                "Не забудь попить воды", "Осанка! Выпрями спину", "Ты молодец!",
                "Я бы ударила мечом, но жалко сало"
            ),
            "tap" to listOf("Ой!", "Эй, это сало, не трогать!", "Чего тыкаешь?", "Щекотно!", "Хи!"),
            "annoyed" to listOf(
                "Хватит тыкать, а то сала не получишь!", "Всё, я обиделась. Несите сало",
                "Ещё раз ткнёшь — нарежу… сало"
            ),
            "pet" to listOf(
                "Мрр… сало?", "Ещё чуть-чуть…", "Приятно ♥", "Хи-хи", "Мне хорошо, как после сала"
            ),
            "feed" to listOf("САЛО?!", "Кто сказал «сало»?!", "Это мне? Правда мне?"),
            "eat" to listOf(
                "Ням-ням, сало!", "Хрум… я счастлива", "Сало — это сила",
                "Мммм, с чесночком бы", "Ещё кусочек!"
            ),
            "full" to listOf(
                "Больше не влезет… ладно, ещё один", "Объелась салом, но не жалею",
                "Ох… теперь я точно сало"
            ),
            "spit" to listOf(
                "Возвращаю! Но неохотно", "Ладно, держи сало", "Тьфу, подавилась!",
                "Забирай, пока не передумала"
            ),
            "wake" to listOf("А? Где сало?", "Я не спала, я медитировала", "*зевает* Сало приснилось"),
            "sleepy" to listOf("Посплю… и во сне поем сала", "Спокойной ночи, сало…", "Зззз…"),
            "drag" to listOf("Ааа! Не роняй сало!", "Куда меня?", "Поставь на место!"),
            "throw" to listOf("Уиии!", "Лечу, как нарезанное сало!", "Ваааа!"),
            "dizzy" to listOf("Всё кружится… как сало на сковородке", "@_@", "Где я?"),
            "land_hard" to listOf("Ай!", "Приземлилась… на сало", "Мягкая посадка, но не для меня"),
            "hang" to listOf("Вишу, как сало на крючке", "Ловлю сигнал!", "Тут воздушно"),
            "battery_low" to listOf(
                "Заряд на нуле… как и запасы сала", "Кормите телефон! Срочно!"
            )
        )
    )
}
