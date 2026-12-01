package com.example.startupazs

import android.content.Context
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.util.Consumer
import org.osmdroid.util.GeoPoint
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Центр Алматы - демо-точка, если GPS недоступен */
internal val DEMO_CENTER = GeoPoint(43.2380, 76.9450)

/** Скорость демо-поездки: 16 м/с ≈ 58 км/ч */
internal const val SIM_SPEED_MPS = 16.0

fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
    return 2 * r * asin(sqrt(a))
}

/** Азимут (куда смотреть) от точки a к точке b, градусы 0..360 */
fun bearingDeg(a: GeoPoint, b: GeoPoint): Double {
    val p1 = Math.toRadians(a.latitude)
    val p2 = Math.toRadians(b.latitude)
    val dl = Math.toRadians(b.longitude - a.longitude)
    val y = sin(dl) * cos(p2)
    val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
    return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
}

/** Точка на расстоянии meters от p в направлении bearing */
fun offsetPoint(p: GeoPoint, bearing: Double, meters: Double): GeoPoint {
    val br = Math.toRadians(bearing)
    val dLat = meters * cos(br) / 111320.0
    val dLon = meters * sin(br) / (111320.0 * cos(Math.toRadians(p.latitude)))
    return GeoPoint(p.latitude + dLat, p.longitude + dLon)
}

/** Плавный поворот угла (чтобы камера не дёргалась на поворотах) */
fun smoothAngle(cur: Double, target: Double, k: Double): Double {
    val d = ((target - cur + 540.0) % 360.0) - 180.0
    return (cur + d * k + 360.0) % 360.0
}

@Suppress("MissingPermission")
fun requestLocation(ctx: Context, onResult: (Double, Double) -> Unit, onFail: () -> Unit) {
    val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)

    var bestLat: Double? = null
    var bestLon: Double? = null
    var bestTime = 0L
    for (p in providers) {
        try {
            if (lm.isProviderEnabled(p)) {
                val l = lm.getLastKnownLocation(p)
                if (l != null && l.time >= bestTime) {
                    bestLat = l.latitude
                    bestLon = l.longitude
                    bestTime = l.time
                }
            }
        } catch (e: Exception) {
        }
    }
    if (bestLat != null && bestLon != null) {
        onResult(bestLat, bestLon)
        return
    }

    val provider = providers.firstOrNull {
        try {
            lm.isProviderEnabled(it)
        } catch (e: Exception) {
            false
        }
    }
    if (provider == null) {
        onFail()
        return
    }
    try {
        val cancel: android.os.CancellationSignal? = null
        LocationManagerCompat.getCurrentLocation(
            lm, provider, cancel, ContextCompat.getMainExecutor(ctx),
            Consumer<Location?> { loc ->
                if (loc != null) onResult(loc.latitude, loc.longitude) else onFail()
            }
        )
    } catch (e: Exception) {
        onFail()
    }
}
