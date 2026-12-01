package com.example.startupazs

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.osmdroid.util.GeoPoint
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.max

private val ROUTE_SERVERS = listOf(
    "https://router.project-osrm.org/route/v1/driving/",
    "https://routing.openstreetmap.de/routed-car/route/v1/driving/"
)

private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/** Опрашивает сразу ВСЕ серверы параллельно, берёт первый ответ. Жёсткий таймаут 8 сек - экран не зависает. */
internal suspend fun fetchRoute(from: GeoPoint, to: GeoPoint): Pair<RouteResult?, String> {
    val result = CompletableDeferred<Pair<RouteResult?, String>>()
    val errors = ArrayList<String>()
    ROUTE_SERVERS.forEach { base ->
        ioScope.launch {
            val r = fetchRouteFrom(base, from, to)
            synchronized(errors) {
                if (r.first != null) {
                    result.complete(r)
                } else {
                    errors.add(r.second)
                    if (errors.size == ROUTE_SERVERS.size) {
                        result.complete(null to errors.joinToString("; "))
                    }
                }
            }
        }
    }
    return withTimeoutOrNull(8000) { result.await() }
        ?: (null to "сервер маршрутов не отвечает (таймаут)")
}

private fun fetchRouteFrom(base: String, from: GeoPoint, to: GeoPoint): Pair<RouteResult?, String> {
    return try {
        val url = URL(
            base + "${from.longitude},${from.latitude};${to.longitude},${to.latitude}" +
                    "?overview=full&geometries=geojson&steps=true"
        )
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 5000
        conn.readTimeout = 6000
        conn.setRequestProperty("User-Agent", "OnlineGasStudentApp/1.0")
        val code = conn.responseCode
        if (code != 200) return null to "сервер ответил $code"
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        val route = JSONObject(body).getJSONArray("routes").getJSONObject(0)
        val coords = route.getJSONObject("geometry").getJSONArray("coordinates")
        val pts = (0 until coords.length()).map {
            val c = coords.getJSONArray(it)
            GeoPoint(c.getDouble(1), c.getDouble(0))
        }

        val steps = ArrayList<NavStep>()
        try {
            val stepsJson = route.getJSONArray("legs").getJSONObject(0).getJSONArray("steps")
            var from0 = 0
            for (k in 0 until stepsJson.length()) {
                val st = stepsJson.getJSONObject(k)
                val man = st.getJSONObject("maneuver")
                val loc = man.getJSONArray("location")
                val gp = GeoPoint(loc.getDouble(1), loc.getDouble(0))
                var best = from0
                var bd = Double.MAX_VALUE
                for (i in from0 until pts.size) {
                    val dx = pts[i].latitude - gp.latitude
                    val dy = pts[i].longitude - gp.longitude
                    val dd = dx * dx + dy * dy
                    if (dd < bd) {
                        bd = dd
                        best = i
                    }
                }
                from0 = best
                steps.add(NavStep(gp, man.optString("type"), man.optString("modifier"), st.optString("name"), best))
            }
        } catch (e: Exception) {
        }

        RouteResult(
            pts, route.getDouble("distance") / 1000.0, route.getDouble("duration") / 60.0, steps
        ) to ""
    } catch (e: Exception) {
        null to (e.javaClass.simpleName + (e.message?.let { ": $it" } ?: ""))
    }
}

/** Запасной вариант без интернета: прямая линия, но с частыми точками */
internal fun straightRoute(a: GeoPoint, b: GeoPoint): List<GeoPoint> {
    val dM = distanceKm(a.latitude, a.longitude, b.latitude, b.longitude) * 1000.0
    val n = max(2, (dM / 25.0).toInt())
    return (0..n).map { i ->
        val f = i.toDouble() / n
        GeoPoint(a.latitude + (b.latitude - a.latitude) * f, a.longitude + (b.longitude - a.longitude) * f)
    }
}

/** Накопленное расстояние (в метрах) до каждой точки маршрута */
internal fun buildCum(pts: List<GeoPoint>): DoubleArray {
    val c = DoubleArray(pts.size)
    for (i in 1 until pts.size) {
        c[i] = c[i - 1] + distanceKm(
            pts[i - 1].latitude, pts[i - 1].longitude, pts[i].latitude, pts[i].longitude
        ) * 1000.0
    }
    return c
}

/** Белые стрелки направления вдоль маршрута (каждые ~140 м) */
internal fun routeArrows(route: List<GeoPoint>, stepM: Double = 140.0): List<Arrow> {
    val out = ArrayList<Arrow>()
    var acc = 0.0
    for (i in 0 until route.size - 1) {
        val a = route[i]
        val b = route[i + 1]
        acc += distanceKm(a.latitude, a.longitude, b.latitude, b.longitude) * 1000.0
        if (acc >= stepM) {
            out.add(Arrow(b, bearingDeg(a, b)))
            acc = 0.0
        }
    }
    return out
}

fun stepText(s: NavStep): String {
    val onStreet = if (s.name.isNotBlank()) " на ${s.name}" else ""
    return when {
        s.type == "arrive" -> "Вы прибудете на место"
        s.type == "depart" -> "Начните движение$onStreet"
        s.type == "roundabout" || s.type == "rotary" -> "Круговое движение$onStreet"
        else -> when (s.modifier) {
            "left" -> "Поверните налево$onStreet"
            "right" -> "Поверните направо$onStreet"
            "slight left" -> "Держитесь левее$onStreet"
            "slight right" -> "Держитесь правее$onStreet"
            "sharp left" -> "Резко налево$onStreet"
            "sharp right" -> "Резко направо$onStreet"
            "uturn" -> "Развернитесь"
            else -> "Прямо$onStreet"
        }
    }
}

/** Угол поворота стрелки-вверх для манёвра */
fun stepAngle(s: NavStep): Float = when (s.modifier) {
    "slight right" -> 45f
    "right" -> 90f
    "sharp right" -> 135f
    "uturn" -> 180f
    "slight left" -> -45f
    "left" -> -90f
    "sharp left" -> -135f
    else -> 0f
}
