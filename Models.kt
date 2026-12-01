package com.example.startupazs

import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint

const val BRAND = "Sinooil"

data class Fuel(
    val name: String,
    val type: String,
    val pricePerUnit: Int,
    val unit: String,
    val stock: Int
)

data class Station(
    val id: Int,
    val name: String,
    val address: String,
    val lat: Double,
    val lon: Double,
    val isOpen: Boolean,
    val queueLength: Int,
    val nextTicket: Int,
    val rating: Double,
    val reviews: Int,
    val fuels: List<Fuel>
)

/** Электрозарядная станция */
data class Charger(
    val id: Int,
    val name: String,
    val address: String,
    val lat: Double,
    val lon: Double,
    val powerKw: Int,
    val connectors: String,
    val pricePerKwh: Int,
    val freePorts: Int,
    val totalPorts: Int
)

/** Профиль пользователя (авторизация) */
data class UserProfile(
    val iin: String,
    val name: String,
    val plate: String,
    val carMake: String
)

/** Машина пользователя (таблица cars). Талоны оформляются на основную. */
data class Car(
    val id: Long,
    val plate: String,
    val make: String,
    val model: String,
    val year: Int?,
    val isPrimary: Boolean
)

/** Бонусный счёт (таблица bonus_accounts) */
data class BonusAccount(val balance: Int, val earned: Int, val spent: Int, val level: String)

/** Итоги заправок (таблица fuel_logs) */
data class FuelStats(val fills: Int, val liters: Int, val spent: Int, val bonus: Int)

/** Профиль целиком, как его отдаёт база: личные данные + машины + бонусы + итоги + избранное */
data class ProfileBundle(
    val user: UserProfile,
    val email: String,
    val cars: List<Car>,
    val bonus: BonusAccount?,
    val stats: FuelStats?,
    val favorites: Set<Int>,
    val points: Int
)

data class Ticket(
    val number: Int,
    val stationId: Int,
    val stationName: String,
    val fuelName: String,
    val amount: Int,
    val unit: String,
    val totalPrice: Int,
    val ahead: Int,
    val plate: String = "",
    val carMake: String = "",
    val id: String = ""
)

data class BonusCard(val brand: String, val points: Int, val color: Long)

data class Perk(val brand: String, val title: String, val description: String, val cost: Int)

data class HistoryItem(
    val date: String,
    val stationName: String,
    val fuelName: String,
    val amount: Int,
    val unit: String,
    val total: Int,
    val done: Boolean,
    val bonus: Int
)

// ----- ИИ-помощник -----

enum class Goal { NEAREST, CHEAPEST, TOP_RATED, BEST }

data class Rec(
    val station: Station,
    val fuel: Fuel,
    val distKm: Double,
    val liters: Int,
    val fuelCost: Int,
    val tripCost: Int,
    val score: Double
)

/** Команда карте: id меняется -> карта выполняет (перелёт к точке или показ маршрута целиком) */
data class MapCmd(val id: Int, val center: GeoPoint? = null, val box: BoundingBox? = null, val zoom: Double? = null)

/** Что показывать на карте */
enum class MapFilter(val title: String) { ALL("Все"), FUEL("АЗС"), GAS("Газ"), EV("ЭЗС") }

data class ChatMsg(val fromUser: Boolean, val text: String, val recs: List<Rec> = emptyList())

/** Ответ ИИ: сообщение + (необязательно) АЗС, до которой надо построить маршрут */
class AiReply(val msg: ChatMsg, val route: Station? = null)

enum class AiIntent {
    GREETING, THANKS, HOWAREYOU, JOKE, HELP, MY_CAR, WHY, CHARGER, RANGE, COST, TICKET, BONUS,
    PERKS, SPENDING, FAVORITES, PRICES, QUEUE, ROUTE, STATION, RECOMMEND, UNKNOWN
}

// ----- маршрут и навигация -----

/** Пункт назначения (АЗС или ЭЗС) */
data class Dest(val id: Int, val title: String, val lat: Double, val lon: Double)

/** Поворот на маршруте (из OSRM) */
data class NavStep(
    val point: GeoPoint,
    val type: String,
    val modifier: String,
    val name: String,
    val routeIdx: Int
)

data class RouteResult(
    val points: List<GeoPoint>,
    val km: Double,
    val minutes: Double,
    val steps: List<NavStep>
)

/** Текущий "кадр" навигации: где машинка, куда смотрит, что осталось */
data class NavFrame(val pos: GeoPoint, val bearing: Double, val idx: Int, val remainingM: Double)

/** Стрелка направления вдоль маршрута */
internal class Arrow(val point: GeoPoint, val bearing: Double)
