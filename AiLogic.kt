package com.example.startupazs

import org.osmdroid.util.GeoPoint
import java.util.Locale
import kotlin.math.roundToInt

/* Чистая логика ИИ: подбор АЗС и разбор текста запроса (без состояния) */

private fun norm(v: Double, lo: Double, hi: Double): Double =
    if (hi - lo < 1e-9) 0.0 else (v - lo) / (hi - lo)

/** Веса критериев: [цена с дорогой, расстояние, рейтинг, очередь] */
internal fun goalWeights(goal: Goal): DoubleArray = when (goal) {
    Goal.NEAREST -> doubleArrayOf(0.05, 0.85, 0.05, 0.05)
    Goal.CHEAPEST -> doubleArrayOf(0.80, 0.10, 0.05, 0.05)
    Goal.TOP_RATED -> doubleArrayOf(0.10, 0.10, 0.75, 0.05)
    Goal.BEST -> doubleArrayOf(0.35, 0.30, 0.20, 0.15)
}

fun buildRecommendations(
    stations: List<Station>,
    user: GeoPoint,
    fuelName: String,
    liters: Int,
    goal: Goal,
    consumption: Double = 8.0
): List<Rec> {
    val raw = stations.filter { it.isOpen }.mapNotNull { s ->
        val f = s.fuels.firstOrNull { it.name == fuelName && it.stock >= liters }
            ?: return@mapNotNull null
        val d = distanceKm(user.latitude, user.longitude, s.lat, s.lon)
        Rec(
            station = s, fuel = f, distKm = d, liters = liters,
            fuelCost = f.pricePerUnit * liters,
            tripCost = ((liters + d * 2 * consumption / 100.0) * f.pricePerUnit).roundToInt(),
            score = 0.0
        )
    }
    if (raw.isEmpty()) return emptyList()

    val tMin = raw.minOf { it.tripCost.toDouble() }
    val tMax = raw.maxOf { it.tripCost.toDouble() }
    val dMin = raw.minOf { it.distKm }
    val dMax = raw.maxOf { it.distKm }
    val rMin = raw.minOf { it.station.rating }
    val rMax = raw.maxOf { it.station.rating }
    val qMin = raw.minOf { it.station.queueLength.toDouble() }
    val qMax = raw.maxOf { it.station.queueLength.toDouble() }

    val w = goalWeights(goal)

    return raw.map { r ->
        val p = norm(r.tripCost.toDouble(), tMin, tMax)
        val d = norm(r.distKm, dMin, dMax)
        val rt = norm(rMax - r.station.rating, 0.0, rMax - rMin)
        val q = norm(r.station.queueLength.toDouble(), qMin, qMax)
        r.copy(score = w[0] * p + w[1] * d + w[2] * rt + w[3] * q)
    }.sortedBy { it.score }
}

// ----- разбор запроса (NLU, без интернета) -----

internal fun detectFuel(lower: String): String? {
    val tokens = Regex("[\\p{L}\\p{N}]+").findAll(lower).map { it.value }.toList()
    return when {
        "100" in tokens -> "АИ-100"
        "98" in tokens -> "АИ-98"
        "95" in tokens -> "АИ-95"
        "92" in tokens -> "АИ-92"
        tokens.any { it == "дт" || it.startsWith("дизел") || it.startsWith("солярк") } -> "ДТ"
        tokens.any { it == "газ" || it == "газа" || it == "газу" || it.startsWith("пропан") } -> "Газ"
        else -> null
    }
}

internal fun detectLiters(lower: String): Int? =
    Regex("(\\d{1,3})\\s*(литр\\p{L}*|л)(?!\\p{L})").find(lower)
        ?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1, 100)

/** Сумма в тенге: «на 5000 тг», «5 000 ₸» */
internal fun detectMoney(lower: String): Int? {
    val t = lower.replace(Regex("(?<=\\d)\\s(?=\\d{3}\\s*(тг|тенге|₸|тнг))"), "")
    return Regex("(\\d{3,6})\\s*(тг|тенге|₸|тнг)").find(t)?.groupValues?.get(1)?.toIntOrNull()
}

internal fun detectGoalOrNull(lower: String): Goal? {
    val cheap = has(lower, "дешев", "недорог", "выгод", "эконом", "цена", "цены", "подешевле")
    val near = has(lower, "ближ", "рядом", "недалек", "поблизост")
    val top = has(lower, "рейтинг", "качеств", "отзыв")
    return when {
        cheap && near -> Goal.BEST
        cheap -> Goal.CHEAPEST
        near -> Goal.NEAREST
        top -> Goal.TOP_RATED
        has(lower, "оптимальн", "лучш") -> Goal.BEST
        else -> null
    }
}

internal fun detectIntent(l: String): AiIntent = when {
    has(l, "спасибо", "благодар", "рахмет", "thanks") -> AiIntent.THANKS
    l.length <= 28 && (l.startsWith("привет") || l.startsWith("здравствуй") || l.startsWith("добрый") ||
            l.startsWith("доброе") || l.startsWith("салем") || l.startsWith("сәлем") ||
            l.startsWith("hello") || l == "hi" || l == "хай") -> AiIntent.GREETING
    has(l, "как дела", "как ты", "как жизнь") -> AiIntent.HOWAREYOU
    has(l, "шутк", "анекдот", "рассмеши") -> AiIntent.JOKE
    has(l, "что умеешь", "что ты умеешь", "что можешь", "помощь", "кто ты", "как пользоваться", "/help") -> AiIntent.HELP
    has(l, "моя машина", "мою машину", "мой авто", "мой автомоб", "госномер", "мой номер", "мои данные",
        "кто я", "как меня зовут", "мой профиль", "расход топлива", "расход машины", "расход авто") -> AiIntent.MY_CAR
    has(l, "почему", "объясни", "обоснуй") -> AiIntent.WHY
    has(l, "заряд", "электро", "эзс", "tesla", "тесла") -> AiIntent.CHARGER
    has(l, "хватит", "запас хода", "на сколько км", "сколько проеду", "проеду") -> AiIntent.RANGE
    detectMoney(l) != null ||
            (has(l, "сколько") && has(l, "стоит", "заплач", "выйдет", "обойд", "заправить")) -> AiIntent.COST
    has(l, "талон", "мой билет", "моя очередь", "статус очереди") -> AiIntent.TICKET
    has(l, "бонус", "балл", "мои очки", "уровень", "кэшбэк") -> AiIntent.BONUS
    has(l, "плюшк", "подарк", "акци", "скидк", "промокод") -> AiIntent.PERKS
    has(l, "потратил", "расход", "траты", "статистик", "сколько я", "мои заправки", "история") -> AiIntent.SPENDING
    has(l, "избранн", "любимая", "любимые") -> AiIntent.FAVORITES
    has(l, "средн", "почём", "почем", "прайс", "стоимость", "цены на", "цена на", "какие цены") -> AiIntent.PRICES
    has(l, "очеред", "загружен", "без очеред", "народу") -> AiIntent.QUEUE
    has(l, "маршрут", "навигац", "поехали", "отвези", "проложи", "как добраться") -> AiIntent.ROUTE
    else -> AiIntent.UNKNOWN
}

/** Намерения, к которым можно вернуться уточнением («а подешевле?») */
internal val FOLLOWABLE = setOf(
    AiIntent.RECOMMEND, AiIntent.COST, AiIntent.PRICES, AiIntent.QUEUE, AiIntent.RANGE
)

private val RESERVED_WORDS = setOf("улица", "проспект", "алматы", "мкр", "район")

/** Ищет АЗС, упомянутые по улице/району («на Абая», «в Аксае», «на Саина») */
internal fun findStations(lower: String, all: List<Station>): List<Station> {
    val tokens = Regex("[\\p{L}\\-]{4,}").findAll(lower).map { it.value }.toList()
    if (tokens.isEmpty()) return emptyList()
    return all.filter { s ->
        val words = Regex("[\\p{L}\\-]{4,}").findAll(s.address.lowercase(Locale("ru")))
            .map { it.value }.filter { it !in RESERVED_WORDS }.toList()
        words.any { w ->
            val stem = w.dropLast(1)
            tokens.any { t -> t.startsWith(stem) }
        }
    }
}

internal fun welcomeMsg(name: String?): ChatMsg = ChatMsg(
    false,
    (if (name != null) "${timeGreeting()}, $name! " else "Привет! ") +
            "Я ИИ-помощник сети $BRAND. Помню ход разговора, поэтому можно уточнять: " +
            "«а подешевле?», «а на 50 литров?», «покажи ещё», «почему эта?». " +
            "Подбираю АЗС и электрозарядки, считаю стоимость и запас хода, слежу за талоном, " +
            "бонусами и расходами. Выберите топливо и объём ниже или просто напишите вопрос."
)
