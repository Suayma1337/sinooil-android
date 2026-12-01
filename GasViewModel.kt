package com.example.startupazs

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class GasViewModel : ViewModel() {

    // ----- данные (приходят с сервера, до этого - демо) -----
    var stations by mutableStateOf(demoStations())
        private set
    var chargers by mutableStateOf(demoChargers())
        private set
    var ticket by mutableStateOf<Ticket?>(null)
        private set
    var selectedId by mutableStateOf<Int?>(null)
    var selectedChargerId by mutableStateOf<Int?>(null)

    var cards by mutableStateOf(demoCards())
        private set
    var history by mutableStateOf<List<HistoryItem>>(emptyList())
        private set
    var perks by mutableStateOf(demoPerks())     // потом приходят из базы (таблица perks)
        private set
    var redeemMessage by mutableStateOf<String?>(null)

    // ----- авторизация и хранилище -----
    var user by mutableStateOf<UserProfile?>(null)
        private set
    var favorites by mutableStateOf<Set<Int>>(emptySet())
        private set
    var email by mutableStateOf("")
        private set
    var cars by mutableStateOf<List<Car>>(emptyList())          // таблица cars
        private set
    var bonusAccount by mutableStateOf<BonusAccount?>(null)    // таблица bonus_accounts
        private set
    var fuelStats by mutableStateOf<FuelStats?>(null)          // итоги из fuel_logs
        private set
    var carLoading by mutableStateOf(false)
        private set
    private var prefs: SharedPreferences? = null

    // ----- связь с сервером -----
    var authLoading by mutableStateOf(false)
        private set
    var authError by mutableStateOf<String?>(null)
        private set
    var online by mutableStateOf(true)
        private set
    var toastMessage by mutableStateOf<String?>(null)
    private var syncJob: Job? = null
    private var version = 0        // растёт при каждом нашем действии: устаревший ответ синхронизации отбрасывается

    // ----- местоположение -----
    var userLocation by mutableStateOf<GeoPoint?>(null)
        private set
    var locationDemo by mutableStateOf(false)
        private set
    var mapCmd by mutableStateOf(MapCmd(0))
        private set
    var userAccuracyM by mutableStateOf(0f)        // радиус точности GPS, м (0 - неизвестно)
        private set
    var userBearing by mutableStateOf<Float?>(null) // куда едем (только в движении)
        private set
    private var lastFixMs = 0L

    // ----- вид карты -----
    var mapStyle by mutableStateOf(MapStyle.SCHEME)
    var mapFilter by mutableStateOf(MapFilter.ALL)

    // ----- маршрут -----
    var routePoints by mutableStateOf<List<GeoPoint>>(emptyList())
        private set
    var routeInfo by mutableStateOf<String?>(null)
        private set
    var routeLoading by mutableStateOf(false)
        private set
    var routeTargetId by mutableStateOf<Int?>(null)
        private set
    private var navSteps: List<NavStep> = emptyList()
    private var cum = DoubleArray(0)

    // ----- навигация (вид от 3-го лица) -----
    var navActive by mutableStateOf(false)
        private set
    var navReal by mutableStateOf(false)      // true - реальный GPS, false - демо-поездка
        private set
    var navFrame by mutableStateOf<NavFrame?>(null)
        private set
    private var navJob: Job? = null

    val canUseRealGps: Boolean
        get() = userLocation != null && !locationDemo

    // ----- оценка после заправки -----
    var ratingStationId by mutableStateOf<Int?>(null)

    // ----- ИИ-чат -----
    private val assistant by lazy { AiAssistant(this) }
    var messages by mutableStateOf(listOf(welcomeMsg(null)))
        private set
    var isThinking by mutableStateOf(false)
        private set
    var isReplying by mutableStateOf(false)
        private set
    var aiFuel by mutableStateOf("Газ")
    var aiLiters by mutableStateOf(30)

    val selectedStation: Station?
        get() = stations.firstOrNull { it.id == selectedId }

    val selectedCharger: Charger?
        get() = chargers.firstOrNull { it.id == selectedChargerId }

    val locationLabel: String
        get() = when {
            userLocation == null -> "Определяем ваше местоположение…"
            locationDemo -> "Демо-режим: местоположение - центр Алматы"
            userAccuracyM > 0f -> "Вы на карте · точность ±${userAccuracyM.roundToInt()} м"
            else -> "Ваше местоположение определено"
        }

    // ---------- сервер: синхронизация ----------

    private fun startSync() {
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            while (isActive) {
                syncOnce()
                delay(5000)
            }
        }
    }

    /** Забирает с сервера всё сразу: АЗС, зарядки, талон, историю, избранное, бонусы */
    private suspend fun syncOnce() {
        val v = version
        try {
            val s = withContext(Dispatchers.IO) { Api.snapshot() }
            if (v != version) return            // за время запроса пользователь что-то сделал - ответ устарел
            stations = s.stations
            chargers = s.chargers
            ticket = s.ticket
            history = s.history
            favorites = s.favorites
            setPoints(s.points)
            s.me?.let { applyProfile(it) }
            if (s.perks.isNotEmpty()) perks = s.perks
            online = true
        } catch (e: ApiException) {
            if (e.code == 401) {
                doLogout()
                toastMessage = "Сессия истекла, войдите заново"
            } else {
                online = false
            }
        } catch (e: Exception) {
            online = false
        }
    }

    private fun setPoints(p: Int) {
        cards = cards.map { if (it.brand == BRAND) it.copy(points = p) else it }
    }

    // ---------- авторизация ----------

    /** Загружает сохранённый профиль и токены. Безопасно вызывать много раз. */
    fun attachStorage(ctx: Context) {
        if (prefs != null) return
        val p = ctx.getSharedPreferences("azs_user", Context.MODE_PRIVATE)
        prefs = p
        // Api сам обновляет токен, когда он истёк, и просит сохранить новые
        Api.onTokens = { t, r ->
            prefs?.edit()?.putString("token", t)?.putString("refresh", r)?.apply()
        }
        val iin = p.getString("iin", null)
        val token = p.getString("token", null)
        val refresh = p.getString("refresh", null)
        // Старая сессия (до Supabase) не имеет refresh-токена - просим войти заново
        if (iin != null && token != null && refresh != null) {
            val u = UserProfile(
                iin, p.getString("name", "") ?: "", p.getString("plate", "") ?: "",
                p.getString("car", "") ?: ""
            )
            Api.token = token
            Api.refreshToken = refresh
            user = u
            messages = listOf(welcomeMsg(firstNameOf(u)))
            startSync()
        }
    }

    /** Вход по email и паролю */
    fun signIn(email: String, password: String) =
        authCall { Api.login(email.trim(), password) }

    /** Регистрация: email + пароль + профиль */
    fun register(email: String, password: String, profile: UserProfile) =
        authCall { Api.register(email.trim(), password, profile) }

    private fun authCall(block: () -> AuthResult) {
        if (authLoading) return
        authLoading = true
        authError = null
        viewModelScope.launch {
            try {
                val r = withContext(Dispatchers.IO) { block() }
                finishAuth(r)
            } catch (e: ApiException) {
                authError = e.message
            } catch (e: Exception) {
                authError = "Ошибка: ${e.message}"
            }
            authLoading = false
        }
    }

    private fun finishAuth(r: AuthResult) {
        Api.token = r.token
        Api.refreshToken = r.refreshToken
        prefs?.edit()
            ?.putString("iin", r.user.iin)
            ?.putString("token", r.token)
            ?.putString("refresh", r.refreshToken)
            ?.apply()
        version++
        favorites = r.profile.favorites
        applyProfile(r.profile)
        messages = listOf(welcomeMsg(firstNameOf(r.user)))
        startSync()
    }

    /** Профиль из базы -> экран: личные данные, основная машина, все машины, бонусный счёт, итоги */
    private fun applyProfile(b: ProfileBundle) {
        user = b.user
        email = b.email
        cars = b.cars
        bonusAccount = b.bonus
        fuelStats = b.stats
        setPoints(b.bonus?.balance ?: b.points)
        prefs?.edit()
            ?.putString("name", b.user.name)
            ?.putString("plate", b.user.plate)
            ?.putString("car", b.user.carMake)
            ?.apply()
    }

    // ---------- машины ----------

    private fun carCall(onOk: () -> Unit = {}, block: () -> ProfileBundle) {
        if (carLoading) return
        carLoading = true
        viewModelScope.launch {
            try {
                val b = withContext(Dispatchers.IO) { block() }
                version++
                applyProfile(b)
                onOk()
            } catch (e: ApiException) {
                toastMessage = e.message
            } catch (e: Exception) {
                toastMessage = "Ошибка: ${e.message}"
            }
            carLoading = false
        }
    }

    fun addCar(plate: String, make: String, model: String, year: Int?, primary: Boolean, onOk: () -> Unit) =
        carCall(onOk) { Api.addCar(plate, make, model, year, primary) }

    fun setPrimaryCar(id: Long) = carCall { Api.setPrimaryCar(id) }

    fun deleteCar(id: Long) = carCall { Api.deleteCar(id) }

    /** Сохранение изменений профиля (вкладка «Профиль») */
    fun updateProfile(p: UserProfile, onOk: () -> Unit = {}) {
        if (authLoading) return
        authLoading = true
        authError = null
        viewModelScope.launch {
            try {
                val b = withContext(Dispatchers.IO) { Api.updateProfile(p) }
                version++
                applyProfile(b)
                onOk()
            } catch (e: ApiException) {
                authError = e.message
            } catch (e: Exception) {
                authError = "Ошибка: ${e.message}"
            }
            authLoading = false
        }
    }

    fun logout() {
        viewModelScope.launch {
            val t = ticket
            if (t != null) {
                try {
                    withContext(Dispatchers.IO) { Api.cancelTicket(t.id) }
                } catch (e: Exception) {
                }
            }
            withContext(Dispatchers.IO) { Api.signOut() }
            doLogout()
        }
    }

    private fun doLogout() {
        syncJob?.cancel()
        syncJob = null
        Api.token = null
        Api.refreshToken = null
        clearRoute()
        selectedId = null
        selectedChargerId = null
        prefs?.edit()?.remove("iin")?.remove("name")?.remove("plate")?.remove("car")?.remove("token")?.remove("refresh")?.apply()
        user = null
        email = ""
        cars = emptyList()
        bonusAccount = null
        fuelStats = null
        ticket = null
        history = emptyList()
        favorites = emptySet()
        setPoints(0)
        authError = null
        assistant.reset()
        messages = listOf(welcomeMsg(null))
    }

    // ---------- избранное ----------

    fun toggleFavorite(id: Int) {
        version++
        favorites = if (id in favorites) favorites - id else favorites + id      // сразу показываем
        viewModelScope.launch {
            try {
                val fav = withContext(Dispatchers.IO) { Api.toggleFavorite(id) }
                version++
                favorites = fav
            } catch (e: ApiException) {
                toastMessage = e.message
                favorites = if (id in favorites) favorites - id else favorites + id   // откат
            }
        }
    }

    // ---------- местоположение ----------

    /** Далеко от Алматы (эмулятор, другой город) - показываем демо-точку в центре */
    private fun outsideAlmaty(lat: Double, lon: Double) =
        distanceKm(lat, lon, DEMO_CENTER.latitude, DEMO_CENTER.longitude) > 100

    fun onLocation(lat: Double, lon: Double) {
        if (outsideAlmaty(lat, lon)) setLocation(DEMO_CENTER, true) else setLocation(GeoPoint(lat, lon), false)
    }

    /** Постоянные обновления GPS/сети, пока открыта карта. Камеру двигает только первое реальное определение. */
    fun onLocationUpdate(lat: Double, lon: Double, accuracyM: Float, bearing: Float?) {
        if (navActive) return
        if (outsideAlmaty(lat, lon)) {
            useDemoLocation()
            return
        }
        val now = System.currentTimeMillis()
        // грубая точка от сети не должна "перебивать" свежую точную точку GPS
        if (userAccuracyM > 0f && accuracyM > userAccuracyM * 3 && now - lastFixMs < 15_000) return
        lastFixMs = now
        userAccuracyM = accuracyM
        userBearing = bearing
        val first = userLocation == null || locationDemo
        if (first) setLocation(GeoPoint(lat, lon), false) else userLocation = GeoPoint(lat, lon)
    }

    fun useDemoLocation() {
        if (userLocation == null) setLocation(DEMO_CENTER, true)
    }

    private fun setLocation(p: GeoPoint, demo: Boolean) {
        userLocation = p
        locationDemo = demo
        focusOn(p)
    }

    fun focusOn(p: GeoPoint) {
        mapCmd = MapCmd(mapCmd.id + 1, center = p)
    }

    fun centerOnUser() {
        userLocation?.let { mapCmd = MapCmd(mapCmd.id + 1, center = it, zoom = if (locationDemo) 14.0 else 16.5) }
    }

    fun distanceTo(s: Station): Double? =
        userLocation?.let { distanceKm(it.latitude, it.longitude, s.lat, s.lon) }

    fun distanceTo(c: Charger): Double? =
        userLocation?.let { distanceKm(it.latitude, it.longitude, c.lat, c.lon) }

    // ---------- маршрут ----------

    fun routeTo(station: Station, announce: Boolean = false, navigate: Boolean = false) =
        buildRoute(
            Dest(station.id, "${station.name}, ${station.address}", station.lat, station.lon),
            announce, navigate
        )

    fun routeTo(c: Charger, announce: Boolean = false, navigate: Boolean = false) =
        buildRoute(Dest(c.id, "${c.name}, ${c.address}", c.lat, c.lon), announce, navigate)

    /** Строим маршрут. navigate=true -> показываем маршрут целиком, затем включаем навигацию от 3-го лица */
    private fun buildRoute(dest: Dest, announce: Boolean, navigate: Boolean) {
        endNavigation()
        val from = userLocation ?: DEMO_CENTER
        val to = GeoPoint(dest.lat, dest.lon)
        routeTargetId = dest.id
        routePoints = emptyList()
        routeLoading = true
        routeInfo = "Строим маршрут до ${dest.title}…"
        viewModelScope.launch {
            val (res, err) = fetchRoute(from, to)
            if (routeTargetId != dest.id) return@launch
            val pts: List<GeoPoint>
            val text: String
            if (res != null) {
                pts = res.points
                navSteps = res.steps
                text = "${dest.title}\n${kmText(res.km)} · ~${res.minutes.roundToInt()} мин"
            } else {
                pts = straightRoute(from, to)
                navSteps = listOf(NavStep(to, "arrive", "", "", pts.size - 1))
                val d = distanceKm(from.latitude, from.longitude, to.latitude, to.longitude)
                text = "${dest.title}\nПо прямой ${kmText(d)}. Дорожный маршрут не получен: $err"
            }
            cum = buildCum(pts)
            routePoints = pts
            routeInfo = text
            routeLoading = false
            mapCmd = MapCmd(mapCmd.id + 1, box = BoundingBox.fromGeoPoints(pts))
            if (announce) {
                messages = messages + ChatMsg(
                    false,
                    "Маршрут построен.\n$text\nНажмите «Маршрут» на карточке или «Поехали» на карте - включится навигация."
                )
            }
            if (navigate) {
                delay(1800)
                if (routeTargetId == dest.id && !navActive) startNavigation()
            }
        }
    }

    fun clearRoute() {
        endNavigation()
        routePoints = emptyList()
        routeInfo = null
        routeLoading = false
        routeTargetId = null
        navSteps = emptyList()
    }

    // ---------- навигация ----------

    fun startNavigation() {
        if (routePoints.size < 2) return
        navJob?.cancel()
        navActive = true
        if (canUseRealGps) {
            navReal = true
            navFrame = NavFrame(
                userLocation!!, bearingDeg(routePoints[0], routePoints[1]), 0, cum.last()
            )
        } else {
            navReal = false
            runSimulation()
        }
    }

    fun endNavigation() {
        navJob?.cancel()
        navJob = null
        navActive = false
        navFrame = null
    }

    fun setNavMode(real: Boolean) {
        if (!navActive) return
        if (real && canUseRealGps) {
            navJob?.cancel()
            navReal = true
        } else {
            navReal = false
            runSimulation()
        }
    }

    /** Демо-поездка: машинка едет по линии маршрута, камера сзади */
    private fun runSimulation() {
        navJob?.cancel()
        if (routePoints.size < 2) return
        navJob = viewModelScope.launch {
            val total = cum.last()
            var d = 0.0
            var br = bearingDeg(routePoints[0], routePoints[1])
            while (isActive) {
                val (pos, idx) = posAt(d)
                val look = posAt(d + 35.0).first
                if (look.latitude != pos.latitude || look.longitude != pos.longitude) {
                    br = smoothAngle(br, bearingDeg(pos, look), 0.35)
                }
                navFrame = NavFrame(pos, br, idx, max(0.0, total - d))
                if (d >= total) break
                delay(100)
                d += SIM_SPEED_MPS * 0.1
            }
        }
    }

    private fun posAt(dist: Double): Pair<GeoPoint, Int> {
        val pts = routePoints
        val dd = dist.coerceIn(0.0, cum.last())
        var i = java.util.Arrays.binarySearch(cum, dd)
        if (i < 0) i = -i - 2
        i = i.coerceIn(0, pts.size - 2)
        val segLen = cum[i + 1] - cum[i]
        val f = if (segLen < 1e-6) 0.0 else (dd - cum[i]) / segLen
        val a = pts[i]
        val b = pts[i + 1]
        return GeoPoint(
            a.latitude + (b.latitude - a.latitude) * f,
            a.longitude + (b.longitude - a.longitude) * f
        ) to i
    }

    /** Реальный GPS во время навигации */
    fun onNavLocation(lat: Double, lon: Double, gpsBearing: Float?) {
        if (!navActive || !navReal || routePoints.size < 2) return
        val cur = navFrame?.idx ?: 0
        var best = cur
        var bd = Double.MAX_VALUE
        for (i in cur until min(routePoints.size, cur + 300)) {
            val d = distanceKm(lat, lon, routePoints[i].latitude, routePoints[i].longitude)
            if (d < bd) {
                bd = d
                best = i
            }
        }
        val br = gpsBearing?.toDouble()
            ?: bearingDeg(routePoints[best], routePoints[min(best + 1, routePoints.size - 1)])
        navFrame = NavFrame(GeoPoint(lat, lon), br, best, max(0.0, cum.last() - cum[best]))
    }

    fun nextStep(f: NavFrame): NavStep? = navSteps.firstOrNull { it.routeIdx > f.idx }

    // ---------- талоны (всё через сервер) ----------

    fun takeTicket(station: Station, fuel: Fuel, amount: Int, onDone: (Boolean) -> Unit) {
        if (ticket != null || amount <= 0 || amount > fuel.stock) {
            onDone(false)
            return
        }
        version++
        viewModelScope.launch {
            try {
                val t = withContext(Dispatchers.IO) { Api.takeTicket(station.id, fuel.name, amount) }
                version++
                ticket = t
                onDone(true)
                syncOnce()
            } catch (e: ApiException) {
                toastMessage = e.message
                onDone(false)
            }
        }
    }

    fun cancelTicket() {
        val t = ticket ?: return
        version++
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { Api.cancelTicket(t.id) }
                version++
                ticket = null
            } catch (e: ApiException) {
                toastMessage = e.message
            }
            syncOnce()
        }
    }

    fun finishTicket() {
        val t = ticket ?: return
        version++
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { Api.finishTicket(t.id) }
                version++
                ratingStationId = t.stationId
                ticket = null
            } catch (e: ApiException) {
                toastMessage = e.message
            }
            syncOnce()
        }
    }

    fun rateStation(id: Int, stars: Int) {
        ratingStationId = null
        version++
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { Api.rate(id, stars) }
            } catch (e: ApiException) {
                toastMessage = e.message
            }
            syncOnce()
        }
    }

    fun redeem(perk: Perk) {
        version++
        viewModelScope.launch {
            try {
                val (code, pts) = withContext(Dispatchers.IO) { Api.redeem(perk.title) }
                version++
                setPoints(pts)
                redeemMessage = "${perk.title}\nКод: $code\nПокажите код на кассе ${perk.brand}"
            } catch (e: ApiException) {
                toastMessage = e.message
            }
        }
    }

    // ---------- ИИ-помощник (вся логика - в AiAssistant) ----------

    fun ask(text: String) {
        val q = text.trim()
        if (q.isEmpty() || isReplying) return
        // проверка мониторинга (только debug/staging): настоящий крэш, который должен появиться в Sentry
        if (BuildConfig.DEBUG_TOOLS && q == "/crash") {
            throw IllegalStateException("Sinooil test crash: проверка Sentry и mapping.txt")
        }
        messages = messages + ChatMsg(true, q)
        isReplying = true
        isThinking = true
        viewModelScope.launch {
            // «думает» 0.45-0.95 с; запрос к ИИ-сервису идёт в это же время, а не сверху
            val started = System.currentTimeMillis()
            val reply = try {
                assistant.answer(q)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AiReply(ChatMsg(false, "Что-то пошло не так. Попробуйте переформулировать вопрос."))
            }
            val wait = (450..950).random() - (System.currentTimeMillis() - started)
            if (wait > 0) delay(wait)
            val full = reply.msg
            isThinking = false
            messages = messages + full.copy(text = full.text.take(4), recs = emptyList())
            var i = 4
            while (i < full.text.length) {
                i = min(full.text.length, i + 5)
                messages = messages.dropLast(1) + full.copy(text = full.text.substring(0, i), recs = emptyList())
                delay(14)
            }
            messages = messages.dropLast(1) + full
            isReplying = false
            reply.route?.let { routeTo(it, announce = true) }
        }
    }
}
