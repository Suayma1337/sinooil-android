package com.example.startupazs

import android.util.Log
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.SSLException

class ApiException(val code: Int, message: String) : Exception(message)

data class AuthResult(
    val token: String,
    val refreshToken: String,
    val profile: ProfileBundle
) {
    val user: UserProfile get() = profile.user
}

data class Snapshot(
    val stations: List<Station>,
    val chargers: List<Charger>,
    val ticket: Ticket?,
    val history: List<HistoryItem>,
    val favorites: Set<Int>,
    val points: Int,
    val perks: List<Perk>,
    val me: ProfileBundle?
)

/** Ответ ИИ-сервиса (BERT на сервере): intent - имя AiIntent, label - сырой ответ модели */
data class MlIntent(
    val intent: String,
    val confidence: Double,
    val label: String,
    val lowConfidence: Boolean
)

/**
 * Клиент Supabase: приложение ходит в облако напрямую (не нужен ни Node-сервер, ни adb reverse).
 *  - вход/регистрация/обновление токена: Supabase Auth  (/auth/v1/...)
 *  - данные: функции базы (RPC) из supabase/migrations/002_app_direct.sql  (/rest/v1/rpc/...)
 * Вся логика (номер талона, цена, очередь, бонусы, рейтинг, профиль) - в триггерах базы.
 */
object Api {
    private const val TAG = "Api"

    /**
     * Необязательный ИИ-сервис (Python на компьютере, через Node-прокси и adb reverse).
     * Задаётся в build.gradle.kts: в debug - http://localhost:3000, в staging/release пусто (выключен).
     * Нет связи - чат работает на локальных правилах, остальное приложение от него не зависит.
     */
    val AI_BASE: String = BuildConfig.AI_BASE

    /** Supabase access-токен (живёт ~1 час) */
    @Volatile
    var token: String? = null

    /** Supabase refresh-токен: по нему Api сам получает новый access-токен */
    @Volatile
    var refreshToken: String? = null

    /** Вызывается, когда токены обновились: GasViewModel сохраняет их в память телефона */
    @Volatile
    var onTokens: ((String, String) -> Unit)? = null

    /** Превращает сетевую ошибку в понятное сообщение */
    private fun explain(e: IOException): String = when {
        e is SocketTimeoutException -> "Supabase не ответил вовремя. Проверьте интернет"
        e is UnknownHostException -> "Нет интернета: не удалось найти сервер Supabase"
        e is ConnectException -> "Не удалось подключиться к Supabase. Проверьте интернет"
        e is SSLException -> "Ошибка защищённого соединения. Проверьте дату и время на телефоне"
        e is SocketException && ((e.message ?: "").contains("EACCES") || (e.message ?: "").contains("EPERM")) ->
            "Нет разрешения INTERNET. Добавьте <uses-permission android:name=\"android.permission.INTERNET\"/> " +
                    "в AndroidManifest.xml"

        else -> "Сетевая ошибка: ${e.javaClass.simpleName}" + (e.message?.let { " - $it" } ?: "")
    }

    /** Ошибка Supabase (Auth или база) -> понятный текст. Тексты из триггеров (raise exception) показываем как есть. */
    private fun errorText(code: Int, body: String): String {
        val o = try {
            JSONObject(body)
        } catch (e: JSONException) {
            null
        }
        val dbCode = o?.optString("code").orEmpty()            // база: "P0001", "23505", "PGRST301" ...
        val authCode = o?.optString("error_code").orEmpty()    // Auth: "invalid_credentials" ...
        val msg = listOf("message", "msg", "error_description")
            .map { o?.optString(it).orEmpty() }.firstOrNull { it.isNotBlank() }.orEmpty()
        return when {
            dbCode == "P0001" && msg.isNotBlank() -> msg
            authCode == "invalid_credentials" -> "Неверный email или пароль"
            authCode == "user_already_exists" || authCode == "email_exists" -> "Этот email уже зарегистрирован"
            authCode == "weak_password" -> "Пароль слишком простой: минимум 6 символов"
            authCode == "email_address_invalid" || authCode == "validation_failed" -> "Неверный email"
            authCode == "email_not_confirmed" ->
                "Email не подтверждён. Откройте письмо Supabase или отключите подтверждение email в настройках проекта"
            authCode == "signup_disabled" -> "Регистрация новых пользователей отключена"
            authCode.startsWith("over_") -> "Слишком много попыток. Подождите минуту и повторите"
            msg.contains("Database error saving new user", ignoreCase = true) ->
                "Не удалось создать профиль. Проверьте ИИН и данные авто"
            dbCode == "23505" -> "Такая запись уже есть"
            code == 401 -> "Сессия истекла, войдите заново"
            code == 403 -> "Нет доступа. Войдите в аккаунт заново"
            code == 404 && dbCode == "PGRST202" ->
                "В базе нет нужной функции. Выполните миграции из supabase/migrations в SQL Editor"
            code >= 500 -> "Ошибка Supabase ($code). Попробуйте позже"
            else -> "Ошибка ($code)" + (if (msg.isNotBlank()) ": $msg" else "")
        }
    }

    /** Один HTTP-запрос к Supabase. withUser = подставить токен вошедшего пользователя. */
    private fun http(method: String, path: String, body: String?, withUser: Boolean): String {
        var c: HttpURLConnection? = null
        try {
            c = URL(SupabaseConfig.URL + path).openConnection() as HttpURLConnection
            c.requestMethod = method
            c.connectTimeout = 15000
            c.readTimeout = 30000
            c.setRequestProperty("apikey", SupabaseConfig.KEY)
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("Accept", "application/json")
            if (withUser) token?.let { c.setRequestProperty("Authorization", "Bearer $it") }
            if (body != null) {
                c.doOutput = true
                c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                Log.w(TAG, "$method $path -> HTTP $code: ${text.take(300)}")
                throw ApiException(code, errorText(code, text))
            }
            return text
        } catch (e: ApiException) {
            throw e
        } catch (e: IOException) {
            Log.e(TAG, "$method $path - сетевая ошибка", e)
            throw ApiException(0, explain(e))
        } finally {
            c?.disconnect()
        }
    }

    /** Вызов функции базы от имени пользователя. Истёк access-токен (401) - один раз обновляет и повторяет. */
    private fun rpc(fn: String, args: JSONObject = JSONObject(), retry: Boolean = true): String {
        try {
            return http("POST", "/rest/v1/rpc/$fn", args.toString(), withUser = true)
        } catch (e: ApiException) {
            if (e.code == 401 && retry && refreshToken != null && refreshSession()) {
                return rpc(fn, args, false)
            }
            throw e
        }
    }

    private fun json(text: String): JSONObject = try {
        JSONObject(text)
    } catch (e: JSONException) {
        Log.e(TAG, "Supabase вернул не JSON: ${text.take(200)}", e)
        throw ApiException(500, "Supabase вернул неожиданный ответ")
    }

    private fun auth(path: String, body: JSONObject): JSONObject =
        json(http("POST", "/auth/v1/$path", body.toString(), withUser = false))

    /** access + refresh токены из ответа Supabase Auth (null - сессии нет) */
    private fun session(o: JSONObject): Pair<String, String>? {
        val t = o.optString("access_token")
        val r = o.optString("refresh_token")
        return if (t.isNotBlank() && r.isNotBlank()) t to r else null
    }

    @Synchronized
    private fun refreshSession(): Boolean {
        val rt = refreshToken ?: return false
        return try {
            val (t, newRt) = session(auth("token?grant_type=refresh_token", JSONObject().put("refresh_token", rt)))
                ?: return false
            token = t
            refreshToken = newRt
            onTokens?.invoke(t, newRt)
            true
        } catch (e: Exception) {
            false
        }
    }

    // ---------- разбор ответов ----------

    private fun ints(a: JSONArray): Set<Int> = (0 until a.length()).map { a.getInt(it) }.toSet()

    private fun parseUser(u: JSONObject) = UserProfile(
        u.optString("iin", ""), u.optString("name", ""), u.optString("plate", ""), u.optString("carMake", "")
    )

    /** Профиль целиком (_user_json). Новые поля (cars, bonus, stats) необязательны - работает и со старой базой. */
    private fun parseBundle(u: JSONObject): ProfileBundle {
        val ca = u.optJSONArray("cars") ?: JSONArray()
        val b = u.optJSONObject("bonus")
        val st = u.optJSONObject("stats")
        return ProfileBundle(
            user = parseUser(u),
            email = u.optString("email", ""),
            cars = (0 until ca.length()).map { i ->
                val c = ca.getJSONObject(i)
                Car(
                    id = c.getLong("id"),
                    plate = c.optString("plate", ""),
                    make = c.optString("make", ""),
                    model = c.optString("model", ""),
                    year = if (c.isNull("year")) null else c.optInt("year"),
                    isPrimary = c.optBoolean("primary", false)
                )
            },
            bonus = b?.let {
                BonusAccount(it.optInt("balance"), it.optInt("earned"), it.optInt("spent"), it.optString("level", "Bronze"))
            },
            stats = st?.let { FuelStats(it.optInt("fills"), it.optInt("liters"), it.optInt("spent"), it.optInt("bonus")) },
            favorites = u.optJSONArray("favorites")?.let { ints(it) } ?: emptySet(),
            points = u.optInt("points", 0)
        )
    }

    private fun parseStation(o: JSONObject): Station {
        val fa = o.getJSONArray("fuels")
        return Station(
            id = o.getInt("_id"),
            name = o.getString("name"),
            address = o.getString("address"),
            lat = o.getDouble("lat"),
            lon = o.getDouble("lon"),
            isOpen = o.getBoolean("isOpen"),
            queueLength = o.getInt("queueLength"),
            nextTicket = o.getInt("nextTicket"),
            rating = o.getDouble("rating"),
            reviews = o.getInt("reviews"),
            fuels = (0 until fa.length()).map { j ->
                val f = fa.getJSONObject(j)
                Fuel(
                    f.getString("name"), f.getString("type"),
                    f.getInt("pricePerUnit"), f.optString("unit", "л"), f.getInt("stock")
                )
            }
        )
    }

    private fun parseCharger(o: JSONObject) = Charger(
        id = o.getInt("_id"),
        name = o.getString("name"),
        address = o.getString("address"),
        lat = o.getDouble("lat"),
        lon = o.getDouble("lon"),
        powerKw = o.getInt("powerKw"),
        connectors = o.getString("connectors"),
        pricePerKwh = o.getInt("pricePerKwh"),
        freePorts = o.getInt("freePorts"),
        totalPorts = o.getInt("totalPorts")
    )

    private fun parseTicket(o: JSONObject) = Ticket(
        number = o.getInt("number"),
        stationId = o.getInt("stationId"),
        stationName = o.getString("stationName"),
        fuelName = o.getString("fuelName"),
        amount = o.getInt("amount"),
        unit = o.optString("unit", "л"),
        totalPrice = o.getInt("totalPrice"),
        ahead = o.getInt("ahead"),
        plate = o.optString("plate", ""),
        carMake = o.optString("carMake", ""),
        id = o.getString("id")
    )

    private fun parseHistory(o: JSONObject) = HistoryItem(
        date = o.getString("date"),
        stationName = o.getString("stationName"),
        fuelName = o.getString("fuelName"),
        amount = o.getInt("amount"),
        unit = o.optString("unit", "л"),
        total = o.getInt("total"),
        done = o.getBoolean("done"),
        bonus = o.getInt("bonus")
    )

    private fun parsePerk(o: JSONObject) = Perk(
        brand = o.optString("brand", BRAND),
        title = o.getString("title"),
        description = o.optString("description", ""),
        cost = o.getInt("cost")
    )

    /** Сессия получена -> профиль, избранное и бонусы из базы */
    private fun authResult(s: Pair<String, String>): AuthResult {
        val (t, r) = s
        token = t
        refreshToken = r
        try {
            return AuthResult(t, r, parseBundle(json(rpc("app_me", retry = false))))
        } catch (e: Exception) {
            token = null
            refreshToken = null
            throw e
        }
    }

    // ---------- методы ----------

    /** Вход по email и паролю (Supabase Auth) */
    fun login(email: String, password: String): AuthResult {
        val o = auth(
            "token?grant_type=password",
            JSONObject().put("email", email.trim().lowercase()).put("password", password)
        )
        return authResult(session(o) ?: throw ApiException(500, "Supabase не вернул сессию"))
    }

    /**
     * Регистрация: email + пароль + анкета. Анкета уходит в user_metadata,
     * профиль в таблице profiles создаёт триггер on_auth_user_created.
     */
    fun register(email: String, password: String, p: UserProfile): AuthResult {
        val mail = email.trim().lowercase()
        if (password.length < 6) throw ApiException(400, "Пароль: минимум 6 символов")
        if (!isValidIin(p.iin)) throw ApiException(400, "Неверный ИИН")

        val free = http(
            "POST", "/rest/v1/rpc/iin_available", JSONObject().put("p_iin", p.iin).toString(), withUser = false
        ).trim() == "true"
        if (!free) throw ApiException(409, "Этот ИИН уже зарегистрирован")

        val meta = JSONObject().put("iin", p.iin).put("name", p.name.trim())
            .put("plate", p.plate).put("car_make", p.carMake.trim())
        val o = auth("signup", JSONObject().put("email", mail).put("password", password).put("data", meta))
        // если в проекте включено подтверждение email, сессии в ответе нет - пробуем войти (будет понятная ошибка)
        val s = session(o) ?: session(
            auth("token?grant_type=password", JSONObject().put("email", mail).put("password", password))
        ) ?: throw ApiException(500, "Supabase не вернул сессию")
        return authResult(s)
    }

    /** Выход: Supabase отзывает refresh-токен. Ошибки не важны - локально выходим всё равно. */
    fun signOut() {
        if (token == null) return
        try {
            http("POST", "/auth/v1/logout", "{}", withUser = true)
        } catch (e: Exception) {
            Log.w(TAG, "logout: ${e.message}")
        }
    }

    /** Изменение анкеты: имя -> профиль, госномер и марка -> основная машина (ИИН не меняется) */
    fun updateProfile(p: UserProfile): ProfileBundle =
        parseBundle(
            json(
                rpc(
                    "update_profile",
                    JSONObject().put("p_name", p.name).put("p_plate", p.plate).put("p_car_make", p.carMake)
                )
            )
        )

    /** Машины (таблица cars). Каждый вызов возвращает обновлённый профиль. */
    fun addCar(plate: String, make: String, model: String, year: Int?, primary: Boolean): ProfileBundle =
        parseBundle(
            json(
                rpc(
                    "add_car",
                    JSONObject().put("p_plate", plate).put("p_make", make)
                        .put("p_model", if (model.isBlank()) JSONObject.NULL else model.trim())
                        .put("p_year", year ?: JSONObject.NULL)
                        .put("p_primary", primary)
                )
            )
        )

    fun setPrimaryCar(id: Long): ProfileBundle =
        parseBundle(json(rpc("set_primary_car", JSONObject().put("p_id", id))))

    fun deleteCar(id: Long): ProfileBundle =
        parseBundle(json(rpc("delete_car", JSONObject().put("p_id", id))))

    /** Всё сразу: АЗС, зарядки, талон, история, избранное, бонусы, плюшки */
    fun snapshot(): Snapshot {
        val r = json(rpc("app_sync"))
        val sa = r.getJSONArray("stations")
        val ca = r.getJSONArray("chargers")
        val ha = r.getJSONArray("history")
        val pa = r.optJSONArray("perks") ?: JSONArray()
        val me = r.getJSONObject("me")
        return Snapshot(
            stations = (0 until sa.length()).map { parseStation(sa.getJSONObject(it)) },
            chargers = (0 until ca.length()).map { parseCharger(ca.getJSONObject(it)) },
            ticket = if (r.isNull("ticket")) null else parseTicket(r.getJSONObject("ticket")),
            history = (0 until ha.length()).map { parseHistory(ha.getJSONObject(it)) },
            favorites = ints(me.getJSONArray("favorites")),
            points = me.getInt("points"),
            perks = (0 until pa.length()).map { parsePerk(pa.getJSONObject(it)) },
            me = if (me.has("cars")) parseBundle(me) else null      // старая база (до 003) профиль в sync не отдаёт
        )
    }

    fun toggleFavorite(id: Int): Set<Int> =
        ints(JSONArray(rpc("toggle_favorite", JSONObject().put("p_station_id", id))))

    fun takeTicket(stationId: Int, fuelName: String, amount: Int): Ticket =
        parseTicket(
            json(
                rpc(
                    "take_ticket",
                    JSONObject().put("p_station_id", stationId).put("p_fuel_name", fuelName).put("p_amount", amount)
                )
            )
        )

    fun cancelTicket(id: String) {
        rpc("cancel_ticket", JSONObject().put("p_id", id))
    }

    fun finishTicket(id: String) {
        rpc("finish_ticket", JSONObject().put("p_id", id))
    }

    fun rate(stationId: Int, stars: Int) {
        rpc("rate_station", JSONObject().put("p_station_id", stationId).put("p_stars", stars))
    }

    /** Возвращает (код, новый баланс бонусов) */
    fun redeem(title: String): Pair<String, Int> {
        val r = json(rpc("redeem_perk", JSONObject().put("p_title", title)))
        return r.getString("code") to r.getInt("points")
    }

    /**
     * Намерение пользователя от ИИ-сервиса (POST /ai/intent). Короткие таймауты, без повторов и без токена.
     * null = ИИ недоступен - тогда AiAssistant использует локальные правила (detectIntent).
     */
    fun intent(text: String): MlIntent? {
        if (AI_BASE.isBlank()) return null
        var c: HttpURLConnection? = null
        return try {
            c = URL("$AI_BASE/ai/intent").openConnection() as HttpURLConnection
            c.requestMethod = "POST"
            c.connectTimeout = 800
            c.readTimeout = 1500
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("Accept", "application/json")
            c.doOutput = true
            c.outputStream.use { it.write(JSONObject().put("text", text).toString().toByteArray(Charsets.UTF_8)) }
            if (c.responseCode !in 200..299) {
                Log.w(TAG, "POST /ai/intent -> HTTP ${c.responseCode}")
                return null
            }
            val o = JSONObject(c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
            MlIntent(
                intent = o.getString("intent"),
                confidence = o.optDouble("confidence", 0.0),
                label = o.optString("label", ""),
                lowConfidence = o.optBoolean("lowConfidence", false)
            )
        } catch (e: Exception) {
            Log.w(TAG, "POST /ai/intent недоступен: ${e.javaClass.simpleName}")
            null
        } finally {
            c?.disconnect()
        }
    }
}
