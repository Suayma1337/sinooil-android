package com.example.startupazs

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay

/** Значок АЗС: цветной круг с колонкой */
internal fun makeStationIcon(ctx: Context, color: Int): BitmapDrawable {
    val dp = ctx.resources.displayMetrics.density
    val size = (42 * dp).toInt()
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val s = size.toFloat()
    val white = 0xFFFFFFFF.toInt()
    val p = Paint(Paint.ANTI_ALIAS_FLAG)

    p.style = Paint.Style.FILL
    p.color = white
    c.drawCircle(s / 2, s / 2, s / 2, p)
    p.color = color
    c.drawCircle(s / 2, s / 2, s / 2 - 3 * dp, p)

    p.color = white
    c.drawRoundRect(RectF(s * 0.30f, s * 0.24f, s * 0.56f, s * 0.74f), s * 0.04f, s * 0.04f, p)
    c.drawRect(RectF(s * 0.26f, s * 0.72f, s * 0.60f, s * 0.78f), p)
    p.color = color
    c.drawRect(RectF(s * 0.34f, s * 0.30f, s * 0.52f, s * 0.44f), p)

    p.color = white
    p.style = Paint.Style.STROKE
    p.strokeWidth = s * 0.05f
    val path = Path()
    path.moveTo(s * 0.56f, s * 0.38f)
    path.lineTo(s * 0.68f, s * 0.38f)
    path.lineTo(s * 0.68f, s * 0.62f)
    c.drawPath(path, p)

    return BitmapDrawable(ctx.resources, bmp)
}

/** Значок электрозарядки: круг с молнией */
internal fun makeChargerIcon(ctx: Context, color: Int): BitmapDrawable {
    val dp = ctx.resources.displayMetrics.density
    val size = (42 * dp).toInt()
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val s = size.toFloat()
    val white = 0xFFFFFFFF.toInt()
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.style = Paint.Style.FILL
    p.color = white
    c.drawCircle(s / 2, s / 2, s / 2, p)
    p.color = color
    c.drawCircle(s / 2, s / 2, s / 2 - 3 * dp, p)

    p.color = white
    val bolt = Path()
    bolt.moveTo(s * 0.57f, s * 0.16f)
    bolt.lineTo(s * 0.32f, s * 0.55f)
    bolt.lineTo(s * 0.48f, s * 0.55f)
    bolt.lineTo(s * 0.42f, s * 0.84f)
    bolt.lineTo(s * 0.68f, s * 0.43f)
    bolt.lineTo(s * 0.52f, s * 0.43f)
    bolt.close()
    c.drawPath(bolt, p)

    return BitmapDrawable(ctx.resources, bmp)
}

/** Синяя точка "Вы здесь" */
internal fun makeUserIcon(ctx: Context): BitmapDrawable {
    val dp = ctx.resources.displayMetrics.density
    val size = (48 * dp).toInt()
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val s = size.toFloat()
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.style = Paint.Style.FILL

    p.color = 0x442979FF.toInt()
    c.drawCircle(s / 2, s / 2, s / 2, p)
    p.color = 0xFFFFFFFF.toInt()
    c.drawCircle(s / 2, s / 2, s * 0.26f, p)
    p.color = 0xFF1565C0.toInt()
    c.drawCircle(s / 2, s / 2, s * 0.19f, p)

    return BitmapDrawable(ctx.resources, bmp)
}

/** Стрелка-"машинка" для навигации. Смотрит вверх экрана: карта сама поворачивается под курс. */
internal fun makeNavArrowIcon(ctx: Context): BitmapDrawable {
    val dp = ctx.resources.displayMetrics.density
    val size = (64 * dp).toInt()
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val s = size.toFloat()
    val p = Paint(Paint.ANTI_ALIAS_FLAG)

    p.style = Paint.Style.FILL
    p.color = 0x332979FF.toInt()
    c.drawCircle(s / 2, s / 2, s / 2, p)

    val arrow = Path()
    arrow.moveTo(s * 0.50f, s * 0.14f)
    arrow.lineTo(s * 0.76f, s * 0.80f)
    arrow.lineTo(s * 0.50f, s * 0.64f)
    arrow.lineTo(s * 0.24f, s * 0.80f)
    arrow.close()

    p.style = Paint.Style.FILL
    p.color = 0xFF1565C0.toInt()
    c.drawPath(arrow, p)
    p.style = Paint.Style.STROKE
    p.strokeWidth = 3 * dp
    p.strokeJoin = Paint.Join.ROUND
    p.color = 0xFFFFFFFF.toInt()
    c.drawPath(arrow, p)

    return BitmapDrawable(ctx.resources, bmp)
}

/** Рисует белые стрелки-шевроны вдоль маршрута. Рисует только то, что попало в экран. */
internal class ArrowsOverlay(private val arrows: List<Arrow>, density: Float) : Overlay() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.FILL
    }
    private val path = Path()
    private val pt = android.graphics.Point()

    init {
        val s = 6f * density
        path.moveTo(0f, -s)
        path.lineTo(s * 0.9f, s * 0.7f)
        path.lineTo(0f, s * 0.25f)
        path.lineTo(-s * 0.9f, s * 0.7f)
        path.close()
    }

    override fun draw(c: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow || mapView.zoomLevelDouble < 15.0) return
        val pj = mapView.projection
        val w = mapView.width
        val h = mapView.height
        val orient = mapView.mapOrientation
        for (a in arrows) {
            pj.toPixels(a.point, pt)
            if (pt.x < -40 || pt.y < -40 || pt.x > w + 40 || pt.y > h + 40) continue
            c.save()
            c.translate(pt.x.toFloat(), pt.y.toFloat())
            c.rotate((a.bearing + orient).toFloat())
            c.drawPath(path, fill)
            c.restore()
        }
    }
}
