package com.example.startupazs

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.math.roundToInt

/** Сколько ждём ИИ-сервис, прежде чем ответить по локальным правилам */
private const val ML_TIMEOUT_MS = 1500L

/** ИИ-помощник: хранит память диалога и формирует ответы. Данные берёт из GasViewModel. */
class AiAssistant(private val vm: GasViewModel) {

    // сетевой запрос к ИИ живёт отдельно: если он завис, ответ всё равно уходит через 1.5 с
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // память диалога
    private var lastIntent: AiIntent? = null
    private var lastGoal: Goal? = null
    private var lastTop: Rec? = null
    private var lastStation: Station? = null
    private var recOffset = 0

    fun reset() {
        lastIntent = null
        lastGoal = null
        lastTop = null
        lastStation = null
        recOffset = 0
    }

    // удобные короткие обращения к данным VM
    private val stations get() = vm.stations
    private val chargers get() = vm.chargers
    private val user get() = vm.user
    private val favorites get() = vm.favorites
    private val cards get() = vm.cards
    private val perks get() = vm.perks
    private val history get() = vm.history
    private val ticket get() = vm.ticket
    private val userLocation get() = vm.userLocation
    private val locationDemo get() = vm.locationDemo
    private var aiFuel: String
        get() = vm.aiFuel
        set(v) {
            vm.aiFuel = v
        }
    private var aiLiters: Int
        get() = vm.aiLiters
        set(v) {
            vm.aiLiters = v
        }

    private fun firstName(): String? = firstNameOf(user)

    private fun openStations() = stations.filter { it.isOpen }

    private fun fuelOffers(fuel: String): List<Pair<Station, Fuel>> =
        openStations().mapNotNull { s ->
            s.fuels.firstOrNull { it.name == fuel && it.stock > 0 }?.let { s to it }
        }

    private fun consumption(): Double = estimateConsumption(user?.carMake ?: "")

    private fun consText(): String =
        user?.let { "по вашему авто ${it.carMake} ≈ ${f1(consumption())} л/100 км" } ?: "принят 8 л/100 км"

    private fun distTxt(s: Station): String =
        vm.distanceTo(s)?.let { " - ${kmText(it)}" } ?: ""

    private fun text(s: String) = AiReply(ChatMsg(false, s))

    /**
     * Понять намерение: сначала ИИ-сервис (дообученный BERT на сервере), при неудаче - локальные правила.
     * Правила работают, если сервер/ИИ недоступен, отвечает дольше 1.5 с или модель не уверена.
     */
    private suspend fun understand(q: String, lower: String): AiIntent {
        val call = io.async { Api.intent(q) }
        val ml = withTimeoutOrNull(ML_TIMEOUT_MS) { call.await() }
        if (ml == null) {
            call.cancel()
            Log.d(TAG, "intent: rules (AI unavailable or slow)")
            return detectIntent(lower)
        }
        val mlIntent = runCatching { AiIntent.valueOf(ml.intent) }.getOrNull()
        if (mlIntent == null || ml.lowConfidence) {
            Log.d(TAG, "intent: rules (AI unsure: ${ml.label} ${ml.confidence})")
            return detectIntent(lower)
        }
        Log.d(TAG, "intent: AI ${ml.intent} (${ml.label} ${ml.confidence})")
        return mlIntent
    }

    /** Главная функция: понять намерение, учесть контекст, ответить */
    suspend fun answer(q: String): AiReply {
        val lower = q.lowercase(Locale("ru"))
        val fuelQ = detectFuel(lower)
        val litersQ = detectLiters(lower)
        val goalQ = detectGoalOrNull(lower)
        val recWords = has(
            lower, "где", "ближайш", "дешев", "недорог", "рейтинг", "подбер", "посоветуй", "подскажи",
            "найди", "заправ", "азс", "оптимальн", "лучш", "рядом", "выгодн", "качеств", "эконом"
        )
        val more = has(lower, "ещё", "еще", "другой", "другую", "другие", "следующ", "не то")
        val hits = findStations(lower, stations)

        var intent = understand(q, lower)
        // модель может сказать STATION/RECOMMEND сама; адреса АЗС всё равно проверяем по базе
        if (intent == AiIntent.STATION && hits.isEmpty()) intent = AiIntent.UNKNOWN
        if ((intent == AiIntent.ROUTE || intent == AiIntent.RECOMMEND) && hits.isNotEmpty()) intent = AiIntent.STATION
        if (intent == AiIntent.UNKNOWN) {
            intent = when {
                hits.isNotEmpty() -> AiIntent.STATION
                recWords -> AiIntent.RECOMMEND
                more && lastIntent == AiIntent.RECOMMEND -> AiIntent.RECOMMEND
                (fuelQ != null || litersQ != null || goalQ != null) && lastIntent in FOLLOWABLE -> lastIntent!!
                fuelQ != null || litersQ != null -> AiIntent.RECOMMEND
                else -> AiIntent.UNKNOWN
            }
        }
        if (intent == AiIntent.RECOMMEND) {
            if (more && lastIntent == AiIntent.RECOMMEND) recOffset += 1 else recOffset = 0
        }

        val reply = when (intent) {
            AiIntent.GREETING -> replyGreeting()
            AiIntent.THANKS -> text(pick("Пожалуйста! Обращайтесь.", "Рад помочь! Если что - я рядом.", "Всегда пожалуйста. Счастливого пути!"))
            AiIntent.HOWAREYOU -> text(pick(
                "Отлично, бак полный! А у вас как? Помочь с заправкой?",
                "Всё хорошо, считаю километры и тенге. Что подобрать?"
            ))
            AiIntent.JOKE -> text(pick(
                "Заправщик спрашивает: «Вам полный?» - «Нет, я просто в гости заехал».",
                "Почему газ всегда спокоен? Потому что он умеет держать давление.",
                "Цены на топливо как лифт: вниз ехать не любят."
            ))
            AiIntent.HELP -> replyHelp()
            AiIntent.MY_CAR -> replyMyCar()
            AiIntent.WHY -> replyWhy()
            AiIntent.CHARGER -> replyCharger(lower)
            AiIntent.RANGE -> replyRange(litersQ)
            AiIntent.COST -> replyCost(lower, fuelQ, litersQ)
            AiIntent.TICKET -> replyTicket()
            AiIntent.BONUS -> replyBonus()
            AiIntent.PERKS -> replyPerks()
            AiIntent.SPENDING -> replySpending()
            AiIntent.FAVORITES -> replyFavorites()
            AiIntent.PRICES -> replyPrices(fuelQ)
            AiIntent.QUEUE -> replyQueue()
            AiIntent.ROUTE -> replyRoute()
            AiIntent.STATION -> replyStations(hits, lower, fuelQ)
            AiIntent.RECOMMEND -> replyRecommend(fuelQ, litersQ, goalQ, recWords)
            AiIntent.UNKNOWN -> replyUnknown()
        }

        if (intent in FOLLOWABLE || intent == AiIntent.STATION || intent == AiIntent.CHARGER) lastIntent = intent
        return reply
    }

    private fun replyGreeting(): AiReply {
        val nm = firstName()
        val hello = if (nm != null) "${timeGreeting()}, $nm!" else "${timeGreeting()}!"
        return text(
            hello + " " + pick(
                "Куда едем - ищем газ, бензин или зарядку?",
                "Подобрать выгодную заправку или проверить ваш талон?",
                "Чем помочь сегодня?"
            )
        )
    }

    private fun replyHelp(): AiReply = text(
        "Вот что я умею:\n" +
                "• подобрать АЗС: «где дешевле АИ-95 на 30 л», «ближайший газ», «лучшая по рейтингу»\n" +
                "• посчитать: «сколько стоит 40 л дизеля», «что можно заправить на 5000 тг», «на сколько хватит 30 л»\n" +
                "• цены и очереди: «средняя цена АИ-92», «где нет очереди»\n" +
                "• конкретная АЗС: «что на Абая», «маршрут на Саина»\n" +
                "• электрозарядки: «где быстрая зарядка»\n" +
                "• личное: «мой талон», «мои бонусы», «какие плюшки доступны», «сколько я потратил», «моя машина»\n" +
                "Можно уточнять: «а подешевле?», «покажи ещё», «почему эта?»."
    )

    private fun replyMyCar(): AiReply {
        val u = user ?: return text("Вы пока не вошли в аккаунт.")
        val c = consumption()
        return text(
            "${u.name}, ваш автомобиль: ${u.carMake}, госномер ${u.plate}. ИИН в аккаунте: ${maskIin(u.iin)}.\n" +
                    "Расчётный расход ≈ ${f1(c)} л/100 км - по нему я считаю дорогу туда-обратно до АЗС. " +
                    "На 40 л вы проедете примерно ${(40 / c * 100).roundToInt()} км."
        )
    }

    private fun replyWhy(): AiReply {
        val top = lastTop ?: return text(
            "Сначала попросите подобрать заправку, например «где дешевле газ», - потом объясню, почему выбрал именно её."
        )
        val g = lastGoal ?: Goal.BEST
        val w = goalWeights(g)
        fun pct(x: Double) = "${(x * 100).roundToInt()}%"
        return text(
            "Я оцениваю каждую АЗС по четырём критериям: стоимость поездки (заправка + дорога туда-обратно) - ${pct(w[0])}, " +
                    "расстояние - ${pct(w[1])}, рейтинг - ${pct(w[2])}, очередь - ${pct(w[3])}.\n" +
                    "${top.station.address} набрала лучший итоговый балл: ${top.fuel.pricePerUnit} ₸/л, " +
                    "${kmText(top.distKm)}, рейтинг ${ratingText(top.station.rating)}, очередь ${top.station.queueLength}.\n" +
                    "Если важнее что-то одно - напишите «дешевле», «ближе» или «по рейтингу»."
        )
    }

    private fun replyRoute(): AiReply {
        val s = lastStation
        if (s != null) {
            return AiReply(ChatMsg(false, "Строю маршрут до ${s.name}, ${s.address}…"), s)
        }
        if (vm.routePoints.size >= 2) {
            return text("Маршрут уже построен: ${vm.routeInfo ?: ""}\nНа вкладке «Карта» нажмите «Поехали».")
        }
        return text(
            "Скажите, куда ехать: например «маршрут на Абая» или сначала спросите «где дешевле газ» - " +
                    "я подберу АЗС и сразу проложу маршрут."
        )
    }

    private fun replyRecommend(fuelQ: String?, litersQ: Int?, goalQ: Goal?, recWords: Boolean): AiReply {
        val nm = firstName()
        val who = if (nm != null) "$nm, " else ""
        val fuel = fuelQ ?: aiFuel
        val liters = litersQ ?: aiLiters
        val goal = goalQ ?: (if (!recWords) lastGoal else null) ?: Goal.BEST
        aiFuel = fuel
        aiLiters = liters.coerceIn(5, 80)
        lastGoal = goal

        val origin = userLocation ?: DEMO_CENTER
        val all = buildRecommendations(stations, origin, fuel, liters, goal, consumption())

        if (all.isEmpty()) {
            val maxStock = openStations().flatMap { it.fuels }.filter { it.name == fuel }.maxOfOrNull { it.stock }
            return if (maxStock == null) {
                val avail = openStations().flatMap { it.fuels }.map { it.name }.distinct().joinToString(", ")
                text("$fuel сейчас нет ни на одной открытой АЗС Алматы. Есть: $avail.")
            } else {
                text(
                    "На $liters л $fuel хватает не везде: максимум на одной АЗС сейчас ~$maxStock л. " +
                            "Попробуйте меньший объём, например «$fuel на $maxStock л»."
                )
            }
        }

        var list = all.drop(recOffset)
        var exhausted = false
        if (list.isEmpty()) {
            recOffset = 0
            list = all
            exhausted = true
        }
        val top = list.first()
        lastTop = top
        lastStation = top.station

        val sb = StringBuilder()
        if (userLocation == null) {
            sb.append("Ваше местоположение ещё не определено, считаю от центра Алматы.\n\n")
        } else if (locationDemo) {
            sb.append("Считаю от центра Алматы (демо-режим).\n\n")
        }
        val title = when (goal) {
            Goal.NEAREST -> "самые близкие"
            Goal.CHEAPEST -> "самые выгодные по цене"
            Goal.TOP_RATED -> "с лучшим рейтингом"
            Goal.BEST -> "оптимальные (цена + расстояние + рейтинг + очередь)"
        }
        when {
            exhausted -> sb.append("Других вариантов под ваш запрос нет - показываю лучшие снова.\n\n")
            recOffset > 0 -> sb.append(pick("Хорошо, вот следующие варианты.", "Смотрим дальше.", "Окей, другие варианты:")).append("\n\n")
            else -> sb.append(
                "$who${pick("вот что подобрал", "посмотрел варианты", "прикинул цену, дорогу и очередь")} для $fuel на $liters л - $title:".cap()
            ).append("\n\n")
        }

        sb.append(if (recOffset == 0 || exhausted) "Лучший вариант: " else "Вариант: ")
        sb.append("${top.station.name}, ${top.station.address}. ")
        sb.append("${kmText(top.distKm)} от вас, ${top.fuel.pricePerUnit} ₸/л, ")
        sb.append("рейтинг ${ratingText(top.station.rating)}, ")
        sb.append("очередь ${top.station.queueLength} (~${top.station.queueLength * 3} мин).")
        if (top.station.id in favorites) sb.append(" Это ваша избранная АЗС ♥.")

        val nearest = all.minByOrNull { it.distKm }
        if (nearest != null && nearest.station.id != top.station.id && nearest.tripCost > top.tripCost) {
            val diff = nearest.tripCost - top.tripCost
            sb.append(
                "\n\nЭта АЗС дальше ближайшей (${nearest.station.address}, ${kmText(nearest.distKm)}), " +
                        "но с учётом дороги туда-обратно выходит дешевле примерно на $diff ₸."
            )
        } else if (nearest != null && nearest.station.id == top.station.id) {
            sb.append("\n\nОна же и ближайшая.")
        }
        if (top.station.queueLength >= 6) {
            sb.append("\nТам сейчас многолюдно - талон можно взять заранее в карточке АЗС.")
        }
        if (top.fuel.stock < 600) {
            sb.append("\nОстаток $fuel там небольшой (${top.fuel.stock} л) - лучше не откладывать.")
        }
        list.getOrNull(1)?.let { second ->
            val diff = second.tripCost - top.tripCost
            sb.append(
                "\n\nЗапасной вариант: ${second.station.name}, ${second.station.address} -${kmText(second.distKm)}, " +
                        "${second.fuel.pricePerUnit} ₸/л, " +
                        (if (diff >= 0) "дороже примерно на $diff ₸" else "дешевле на ${-diff} ₸") +
                        ", очередь ${second.station.queueLength}."
            )
        }
        list.drop(1).take(4).firstOrNull { it.station.id in favorites }?.let {
            sb.append("\nИз избранного в списке: ${it.station.address}.")
        }
        sb.append("\n\nСтрою маршрут до этой заправки…")
        sb.append("\n(Расход ${consText()}. Скажите «покажи ещё» или «почему эта?».)")

        return AiReply(ChatMsg(false, sb.toString(), list.take(3)), top.station)
    }

    private fun replyCost(lower: String, fuelQ: String?, litersQ: Int?): AiReply {
        val fuel = fuelQ ?: aiFuel
        val offers = fuelOffers(fuel)
        if (offers.isEmpty()) return text("$fuel сейчас нигде нет в наличии, посчитать не смогу.")
        val minP = offers.minOf { it.second.pricePerUnit }
        val maxP = offers.maxOf { it.second.pricePerUnit }
        val avgP = offers.map { it.second.pricePerUnit }.average()
        val cheapest = offers.minByOrNull { it.second.pricePerUnit }!!.first
        val money = detectMoney(lower)
        val c = consumption()
        aiFuel = fuel
        return if (money != null) {
            val lAvg = (money / avgP).roundToInt()
            val lMin = (money.toDouble() / minP).roundToInt()
            val km = (lMin / c * 100).roundToInt()
            text(
                "На $money ₸ получится примерно $lAvg л $fuel по средней цене (${avgP.roundToInt()} ₸/л). " +
                        "На самой выгодной АЗС (${cheapest.name}, ${cheapest.address}, $minP ₸/л) - около $lMin л, " +
                        "этого хватит примерно на $km км (${consText()})."
            )
        } else {
            val liters = litersQ ?: aiLiters
            aiLiters = liters.coerceIn(5, 80)
            val avgCost = (avgP * liters).roundToInt()
            text(
                "$liters л $fuel обойдутся от ${minP * liters} до ${maxP * liters} ₸, в среднем около $avgCost ₸. " +
                        "Самая выгодная цена - ${cheapest.name}, ${cheapest.address}: $minP ₸/л. " +
                        "С такой заправки вы получите около +${minP * liters / 100} бонусов, " +
                        "а хватит её примерно на ${(liters / c * 100).roundToInt()} км."
            )
        }
    }

    private fun replyPrices(fuelQ: String?): AiReply {
        val fuels = if (fuelQ != null) listOf(fuelQ) else listOf("Газ", "АИ-92", "АИ-95", "АИ-98", "ДТ")
        val sb = StringBuilder(
            if (fuelQ != null) "Цены на $fuelQ по АЗС Алматы сейчас (ориентировочно):\n"
            else "Цены по АЗС Алматы (ориентировочно, по открытым АЗС):\n"
        )
        var any = false
        fuels.forEach { f ->
            val o = fuelOffers(f)
            if (o.isNotEmpty()) {
                any = true
                val minP = o.minOf { it.second.pricePerUnit }
                val maxP = o.maxOf { it.second.pricePerUnit }
                val avg = o.map { it.second.pricePerUnit }.average().roundToInt()
                val cheap = o.minByOrNull { it.second.pricePerUnit }!!.first
                sb.append("• $f: $minP–$maxP ₸/л, в среднем $avg; дешевле всего - ${cheap.name}, ${cheap.address}\n")
            }
        }
        if (!any) return text("По этому топливу нет данных - нигде нет в наличии.")
        sb.append("\nХотите, подберу выгодный вариант с учётом дороги и очереди?")
        return text(sb.toString())
    }

    private fun replyQueue(): AiReply {
        val o = userLocation ?: DEMO_CENTER
        val list = openStations()
            .sortedWith(compareBy({ it.queueLength }, { distanceKm(o.latitude, o.longitude, it.lat, it.lon) }))
            .take(3)
        val sb = StringBuilder(pick("Где сейчас меньше всего народу:\n", "Самые свободные АЗС:\n"))
        list.forEachIndexed { i, s ->
            sb.append("${i + 1}. ${s.name}, ${s.address} - очередь ${s.queueLength} (~${s.queueLength * 3} мин)${distTxt(s)}\n")
        }
        sb.append("\nЕсли скажете топливо и объём, учту ещё цену и расстояние.")
        lastStation = list.firstOrNull()
        return text(sb.toString())
    }

    private fun replyTicket(): AiReply {
        val t = ticket ?: return text(
            "У вас пока нет талона. Откройте любую АЗС на карте и нажмите «Занять очередь», " +
                    "или спросите «где дешевле газ» - подберу заправку."
        )
        val car = if (t.plate.isNotBlank()) " Авто: ${t.carMake}, ${t.plate}." else ""
        val state = if (t.ahead == 0) "Ваша очередь - подъезжайте к колонке!"
        else "Перед вами ${t.ahead} чел., ждать ~${t.ahead * 3} мин."
        return text("Талон №${t.number}: ${t.fuelName}, ${t.amount} ${t.unit} на ${t.stationName}.$car\n$state")
    }

    private fun replyBonus(): AiReply {
        val pts = cards.sumOf { it.points }
        val tier = tierOf(pts)
        val next = when {
            pts < 200 -> "До Silver не хватает ${200 - pts} бонусов."
            pts < 500 -> "До Gold не хватает ${500 - pts} бонусов."
            else -> "Вы на максимальном уровне Gold!"
        }
        val afford = perks.filter { it.cost <= pts }.joinToString(", ") { it.title }
        return text(
            "У вас $pts бонусов, уровень $tier. $next\n" +
                    (if (afford.isNotEmpty()) "Уже можно взять: $afford." else "Пока бонусов не хватает ни на одну плюшку.") +
                    "\nНачисление: 1 бонус за каждые 100 ₸. Заправка на 8 000 ₸ даст +80."
        )
    }

    private fun replyPerks(): AiReply {
        val pts = cards.sumOf { it.points }
        val afford = perks.filter { it.cost <= pts }
        if (afford.isEmpty()) {
            val cheap = perks.minByOrNull { it.cost }!!
            return text(
                "Пока бонусов ($pts) не хватает даже на самую доступную плюшку - «${cheap.title}» за ${cheap.cost}. " +
                        "Не хватает ${cheap.cost - pts}, это примерно ${(cheap.cost - pts) * 100} ₸ заправки."
            )
        }
        val best = afford.maxByOrNull { it.cost }!!
        return text(
            "Доступно сейчас: " + afford.joinToString("; ") { "${it.title} (${it.cost})" } + ".\n" +
                    "Самая ценная из доступных - «${best.title}». Взять можно в Профиль → Плюшки."
        )
    }

    private fun replySpending(): AiReply {
        val done = history.filter { it.done }
        if (done.isEmpty()) return text("Заправок пока нет, поэтому считать нечего. После первой заправки появится статистика.")
        val spent = done.sumOf { it.total }
        val liters = done.sumOf { it.amount }
        val ym = nowString().substring(3, 10)
        val month = done.filter { it.date.length >= 10 && it.date.substring(3, 10) == ym }.sumOf { it.total }
        val topFuel = done.groupBy { it.fuelName }.maxByOrNull { e -> e.value.sumOf { it.total } }?.key
        return text(
            "Всего заправок: ${done.size}, $liters л, потрачено $spent ₸ (в среднем ${(spent.toDouble() / liters).roundToInt()} ₸/л). " +
                    "В этом месяце: $month ₸. Чаще всего вы берёте $topFuel.\n" +
                    "Графики - Профиль → Расходы."
        )
    }

    private fun replyFavorites(): AiReply {
        val favs = stations.filter { it.id in favorites }
        if (favs.isEmpty()) {
            return text("Избранных АЗС пока нет. Откройте карточку любой АЗС и нажмите ♥ - я буду учитывать её в подборе.")
        }
        val sb = StringBuilder("Ваши избранные АЗС:\n")
        favs.forEach { s ->
            val f = s.fuels.firstOrNull { it.name == aiFuel }
            sb.append("• ${s.address}${distTxt(s)}")
            if (f != null) sb.append(", ${f.name} ${f.pricePerUnit} ₸")
            if (!s.isOpen) sb.append(" (закрыта)")
            sb.append("\n")
        }
        return text(sb.toString())
    }

    private fun replyStations(hits: List<Station>, lower: String, fuelQ: String?): AiReply {
        val wantsRoute = has(lower, "маршрут", "поехали", "навигац", "отвези", "проложи", "доехать", "как добраться")
        if (hits.size > 1) {
            val sb = StringBuilder("Нашёл несколько АЗС по этому запросу:\n")
            hits.forEach { s ->
                sb.append("• ${s.address}${distTxt(s)}${if (!s.isOpen) " (закрыта)" else ""}\n")
            }
            sb.append("\nУточните, какая именно, - расскажу про цены и очередь.")
            return text(sb.toString())
        }
        val s = hits.first()
        if (!s.isOpen) {
            val alt = openStations().minByOrNull { distanceKm(s.lat, s.lon, it.lat, it.lon) }
            return text(
                "АЗС ${s.address} сейчас закрыта." +
                        (alt?.let { " Ближайшая работающая - ${it.address} (${kmText(distanceKm(s.lat, s.lon, it.lat, it.lon))} от неё)." } ?: "")
            )
        }
        lastStation = s
        val sb = StringBuilder("${s.name}, ${s.address}\n")
        sb.append("Рейтинг ${ratingText(s.rating)} (${s.reviews} отзывов), очередь ${s.queueLength} чел. (~${s.queueLength * 3} мин)")
        vm.distanceTo(s)?.let { sb.append(", ${kmText(it)} от вас") }
        sb.append(".\n")
        if (fuelQ != null && s.fuels.none { it.name == fuelQ }) sb.append("$fuelQ здесь нет. ")
        sb.append("Топливо: ").append(s.fuels.joinToString(", ") { "${it.name} ${it.pricePerUnit} ₸" }).append(".")
        if (s.id in favorites) sb.append(" ♥ в избранном.")
        return if (wantsRoute) {
            sb.append("\n\nСтрою маршрут…")
            AiReply(ChatMsg(false, sb.toString()), s)
        } else {
            sb.append("\n\nНапишите «маршрут», и я проложу дорогу.")
            AiReply(ChatMsg(false, sb.toString()))
        }
    }

    private fun replyRange(litersQ: Int?): AiReply {
        val liters = litersQ ?: aiLiters
        val c = consumption()
        val km = (liters / c * 100).roundToInt()
        return text(
            "$liters л хватит примерно на $km км (${consText()}). " +
                    "В городе с пробками расход бывает выше - закладывайте запас 10-15%."
        )
    }

    private fun replyCharger(lower: String): AiReply {
        val o = userLocation ?: DEMO_CENTER
        val fast = has(lower, "быстр", "мощн")
        val free = has(lower, "свободн")
        var list = if (fast) chargers.sortedByDescending { it.powerKw }
        else chargers.sortedBy { distanceKm(o.latitude, o.longitude, it.lat, it.lon) }
        if (free) list = list.filter { it.freePorts > 0 }.ifEmpty { list }
        list = list.take(3)
        val sb = StringBuilder(
            if (fast) "Самые мощные электрозарядки:\n" else pick("Ближайшие электрозарядки:\n", "Нашёл зарядки рядом:\n")
        )
        list.forEachIndexed { i, c ->
            val d = distanceKm(o.latitude, o.longitude, c.lat, c.lon)
            sb.append("${i + 1}. ${c.name}, ${c.address} - ${kmText(d)}, ${c.powerKw} кВт, ")
            sb.append("свободно ${c.freePorts} из ${c.totalPorts}, ~${c.pricePerKwh} ₸/кВт·ч\n")
        }
        sb.append("\nМаршрут до первой показан на вкладке «Карта» - нажмите «Поехали».")
        vm.routeTo(list.first())
        return text(sb.toString())
    }

    private companion object {
        const val TAG = "AiAssistant"
    }

    private fun replyUnknown(): AiReply {
        val examples = listOf(
            "где дешевле газ", "сколько стоит 40 л АИ-95", "где нет очереди", "где быстрая зарядка",
            "мои бонусы", "сколько я потратил", "что на Абая", "на сколько хватит 30 л"
        ).shuffled().take(3).joinToString(" / ") { "«$it»" }
        return text(
            pick("Не совсем понял вопрос.", "Хм, не уверен, что правильно понял.", "Пока не знаю, как на это ответить.") +
                    " Лучше всего я разбираюсь в заправках, ценах, очередях, бонусах и зарядках. Попробуйте: $examples."
        )
    }
}
