package com.example.startupazs

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Point
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.view.MotionEvent
import org.osmdroid.tileprovider.MapTileProviderBasic
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.TilesOverlay
import kotlin.math.max

// ============================ СЛОИ КАРТЫ (без ключей API) ============================

enum class MapStyle { SCHEME, SATELLITE }

/** z/x/y-тайлы. Картинки @2x (512 px) - чёткий текст на экранах с высокой плотностью */
private class XyzSource(
    name: String, maxZoom: Int, urls: Array<String>, private val suffix: String,
    copyright: String, private val yFirst: Boolean
) : OnlineTileSourceBase(name, 0, maxZoom, 256, "", urls, copyright) {
    override fun getTileURLString(pMapTileIndex: Long): String {
        val z = MapTileIndex.getZoom(pMapTileIndex)
        val x = MapTileIndex.getX(pMapTileIndex)
        val y = MapTileIndex.getY(pMapTileIndex)
        return baseUrl + z + "/" + (if (yFirst) "$y/$x" else "$x/$y") + suffix
    }
}

/** Схема: Esri World Street Map (без ключа; подписи масштабируются под плотность экрана) */
internal val SchemeTiles: OnlineTileSourceBase = XyzSource(
    "EsriStreet", 19,
    arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/"),
    "", "Tiles © Esri — Esri, HERE, Garmin, © OpenStreetMap contributors", yFirst = true
)

/** Спутник: Esri World Imagery */
internal val EsriImagery: OnlineTileSourceBase = XyzSource(
    "EsriImagery", 19,
    arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/"),
    "", "Imagery © Esri, Maxar, Earthstar Geographics", yFirst = true
)

/** Подписи улиц и мест поверх спутника (прозрачные тайлы Esri) */
private val EsriRoads: OnlineTileSourceBase = XyzSource(
    "EsriRoads", 19,
    arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Transportation/MapServer/tile/"),
    "", "© Esri", yFirst = true
)
private val EsriPlaces: OnlineTileSourceBase = XyzSource(
    "EsriPlaces", 19,
    arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/"),
    "", "© Esri", yFirst = true
)

internal fun labelOverlays(ctx: Context): List<TilesOverlay> = listOf(EsriRoads, EsriPlaces).map { src ->
    TilesOverlay(MapTileProviderBasic(ctx.applicationContext, src), ctx.applicationContext).apply {
        loadingBackgroundColor = android.graphics.Color.TRANSPARENT
        loadingLineColor = android.graphics.Color.TRANSPARENT
    }
}

// ============================ ТОЧКИ НА КАРТЕ + ГРУППИРОВКА ============================

enum class PointKind(val color: Int) {
    SINOOIL(0xFFD32027.toInt()),     // наша сеть
    FUEL(0xFF455A64.toInt()),        // другие АЗС
    GAS(0xFF2E7D32.toInt()),         // АГЗС: только газ
    EV(0xFF0288D1.toInt())           // электрозарядки
}

internal class MapPoint(
    val id: Int,
    val lat: Double,
    val lon: Double,
    val kind: PointKind,
    val icon: BitmapDrawable,
    val isCharger: Boolean
)

/** Станция только с газом (АГЗС / АГНКС) */
val Station.isGasOnly: Boolean get() = fuels.isNotEmpty() && fuels.all { it.type == "Газ" }
val Station.hasGas: Boolean get() = fuels.any { it.type == "Газ" }
val Station.hasLiquidFuel: Boolean get() = fuels.any { it.type != "Газ" }
val Station.isOurBrand: Boolean get() = name.equals(BRAND, ignoreCase = true)

fun Station.pointKind(): PointKind = when {
    isOurBrand -> PointKind.SINOOIL
    isGasOnly -> PointKind.GAS
    else -> PointKind.FUEL
}

/**
 * Рисует сотни точек и объединяет близкие (на экране) в кружки с числом.
 * Нажатие на кружок приближает карту, нажатие на точку - открывает карточку.
 */
internal class ClusterOverlay(
    private val density: Float,
    private val onPoint: (MapPoint) -> Unit
) : Overlay() {
    var items: List<MapPoint> = emptyList()
    var targetId: Int? = null

    private class Cluster(var x: Float, var y: Float, val members: MutableList<MapPoint>)

    private var drawn: List<Cluster> = emptyList()
    private val pt = Point()
    private val circle = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xFFFFFFFF.toInt()
        strokeWidth = 2.5f * density
    }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33000000 }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        textSize = 13f * density
    }
    private fun bubbleRadius(n: Int) = (16f + 4f * n.toString().length) * density

    override fun draw(c: Canvas, map: MapView, shadow: Boolean) {
        if (shadow) return
        val pj = map.projection
        val w = map.width
        val h = map.height
        val margin = 80 * density
        // на крупном масштабе группировка не нужна
        val radius = if (map.zoomLevelDouble >= 15.5) 0f else 64f * density
        val r2 = radius * radius

        // жадная группировка по расстоянию на экране: точка попадает в первую группу,
        // чей "якорь" ближе radius, иначе открывает новую группу
        val result = ArrayList<Cluster>()
        val ax = ArrayList<Float>()
        val ay = ArrayList<Float>()
        var target: Cluster? = null
        for (p in items) {
            pj.toPixels(GeoPoint(p.lat, p.lon), pt)
            val x = pt.x.toFloat()
            val y = pt.y.toFloat()
            if (x < -margin || y < -margin || x > w + margin || y > h + margin) continue
            if (p.id == targetId) {
                target = Cluster(x, y, mutableListOf(p))
                continue
            }
            var idx = -1
            if (radius > 0f) {
                for (i in result.indices) {
                    val dx = ax[i] - x
                    val dy = ay[i] - y
                    if (dx * dx + dy * dy < r2) {
                        idx = i
                        break
                    }
                }
            }
            if (idx < 0) {
                result.add(Cluster(x, y, mutableListOf(p)))
                ax.add(x)
                ay.add(y)
            } else {
                val cl = result[idx]
                val k = cl.members.size
                cl.x = (cl.x * k + x) / (k + 1)
                cl.y = (cl.y * k + y) / (k + 1)
                cl.members.add(p)
            }
        }
        target?.let { result.add(it) }       // цель маршрута - всегда отдельно и поверх

        for (cl in result) {
            if (cl.members.size == 1) {
                val icon = cl.members[0].icon
                val bw = icon.bitmap.width
                val bh = icon.bitmap.height
                c.drawCircle(cl.x, cl.y + 2 * density, bw / 2f, shadowPaint)
                c.drawBitmap(icon.bitmap, cl.x - bw / 2f, cl.y - bh / 2f, null)
            } else {
                val r = bubbleRadius(cl.members.size)
                val dominant = cl.members.groupingBy { it.kind }.eachCount().maxByOrNull { it.value }!!.key
                circle.color = dominant.color
                c.drawCircle(cl.x, cl.y + 2 * density, r, shadowPaint)
                c.drawCircle(cl.x, cl.y, r, circle)
                c.drawCircle(cl.x, cl.y, r, ring)
                c.drawText(cl.members.size.toString(), cl.x, cl.y - (text.descent() + text.ascent()) / 2, text)
            }
        }
        drawn = result
    }

    override fun onSingleTapConfirmed(e: MotionEvent, map: MapView): Boolean {
        val hit = drawn.asReversed().firstOrNull { cl ->
            val r = if (cl.members.size == 1) 24f * density else bubbleRadius(cl.members.size) + 6 * density
            val dx = e.x - cl.x
            val dy = e.y - cl.y
            dx * dx + dy * dy <= r * r
        } ?: return false

        if (hit.members.size == 1) {
            onPoint(hit.members[0])
            return true
        }
        val pts = hit.members.map { GeoPoint(it.lat, it.lon) }
        val box = BoundingBox.fromGeoPoints(pts)
        val tiny = box.latitudeSpan < 0.0004 && box.longitudeSpanWithDateLine < 0.0004
        if (tiny || map.zoomLevelDouble >= map.maxZoomLevel - 0.5) {
            onPoint(hit.members[0])          // точки в одном месте: открываем первую
        } else {
            map.controller.animateTo(box.centerWithDateLine, max(map.zoomLevelDouble + 2.0, 15.6), 450L)
        }
        return true
    }
}

/** Моё местоположение: круг точности + точка (или стрелка, если едем) */
internal class UserLocationOverlay(private val density: Float) : Overlay() {
    var pos: GeoPoint? = null
    var accuracyM: Float = 0f
    var bearing: Float? = null
    var demo: Boolean = false

    private val pt = Point()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }
    private val arrow = android.graphics.Path().apply {
        val s = 11f * density
        moveTo(0f, -s)
        lineTo(s * 0.75f, s * 0.75f)
        lineTo(0f, s * 0.35f)
        lineTo(-s * 0.75f, s * 0.75f)
        close()
    }

    override fun draw(c: Canvas, map: MapView, shadow: Boolean) {
        val p = pos ?: return
        if (shadow) return
        map.projection.toPixels(p, pt)
        val x = pt.x.toFloat()
        val y = pt.y.toFloat()
        val main = if (demo) 0xFF78909C.toInt() else 0xFF1A73E8.toInt()

        if (!demo && accuracyM > 0f) {
            val r = map.projection.metersToPixels(accuracyM)
            if (r > 12 * density) {
                fill.color = 0x221A73E8
                stroke.color = 0x661A73E8
                c.drawCircle(x, y, r, fill)
                c.drawCircle(x, y, r, stroke)
            }
        }
        fill.color = 0x33000000
        c.drawCircle(x, y + 1.5f * density, 11f * density, fill)
        fill.color = 0xFFFFFFFF.toInt()
        c.drawCircle(x, y, 11f * density, fill)

        val b = bearing
        if (b != null && !demo) {
            c.save()
            c.translate(x, y)
            c.rotate(b + map.mapOrientation)
            fill.color = main
            c.drawPath(arrow, fill)
            c.restore()
        } else {
            fill.color = main
            c.drawCircle(x, y, 7.5f * density, fill)
        }
    }
}

// ============================ ЗНАЧКИ ============================

/** Круглый значок 34dp: цвет + колонка / "ГАЗ" / молния */
internal fun makePointIcon(ctx: Context, kind: PointKind, color: Int = kind.color): BitmapDrawable {
    val dp = ctx.resources.displayMetrics.density
    val size = (34 * dp).toInt()
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val s = size.toFloat()
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val white = 0xFFFFFFFF.toInt()

    p.color = white
    c.drawCircle(s / 2, s / 2, s / 2, p)
    p.color = color
    c.drawCircle(s / 2, s / 2, s / 2 - 2.5f * dp, p)
    p.color = white

    when (kind) {
        PointKind.EV -> {
            val bolt = android.graphics.Path()
            bolt.moveTo(s * 0.57f, s * 0.18f)
            bolt.lineTo(s * 0.33f, s * 0.55f)
            bolt.lineTo(s * 0.48f, s * 0.55f)
            bolt.lineTo(s * 0.43f, s * 0.82f)
            bolt.lineTo(s * 0.67f, s * 0.44f)
            bolt.lineTo(s * 0.52f, s * 0.44f)
            bolt.close()
            c.drawPath(bolt, p)
        }
        PointKind.GAS -> {
            p.textAlign = Paint.Align.CENTER
            p.typeface = Typeface.DEFAULT_BOLD
            p.textSize = s * 0.30f
            c.drawText("ГАЗ", s / 2, s / 2 - (p.descent() + p.ascent()) / 2, p)
        }
        else -> {
            c.drawRoundRect(RectF(s * 0.31f, s * 0.25f, s * 0.56f, s * 0.73f), s * 0.04f, s * 0.04f, p)
            c.drawRect(RectF(s * 0.27f, s * 0.71f, s * 0.60f, s * 0.77f), p)
            p.color = color
            c.drawRect(RectF(s * 0.35f, s * 0.31f, s * 0.52f, s * 0.44f), p)
            p.color = white
            p.style = Paint.Style.STROKE
            p.strokeWidth = s * 0.05f
            val hose = android.graphics.Path()
            hose.moveTo(s * 0.56f, s * 0.38f)
            hose.lineTo(s * 0.68f, s * 0.38f)
            hose.lineTo(s * 0.68f, s * 0.62f)
            c.drawPath(hose, p)
        }
    }
    return BitmapDrawable(ctx.resources, bmp)
}
