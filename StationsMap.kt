package com.example.startupazs

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.overlay.Polyline
import kotlin.math.cos
import kotlin.math.pow

private class MapHolder {
    var map: MapView? = null
    var cmdId = -1
    var style: MapStyle? = null
    var layersKey: Any? = null
    var itemsKey: Any? = null
    var navWasOn = false
    var cluster: ClusterOverlay? = null
    var me: UserLocationOverlay? = null
}

@Composable
fun StationsMap(
    stations: List<Station>,
    chargers: List<Charger>,
    user: GeoPoint?,
    userIsDemo: Boolean,
    userAccuracyM: Float,
    userBearing: Float?,
    style: MapStyle,
    cmd: MapCmd,
    route: List<GeoPoint>,
    routeTargetId: Int?,
    navActive: Boolean,
    navFrame: () -> NavFrame?,
    onStationClick: (Int) -> Unit,
    onChargerClick: (Int) -> Unit
) {
    val ctx = LocalContext.current
    val density = ctx.resources.displayMetrics.density
    val holder = remember { MapHolder() }
    val icons = remember { PointKind.entries.associateWith { makePointIcon(ctx, it) } }
    val targetIcons = remember { PointKind.entries.associateWith { makePointIcon(ctx, it, 0xFFF2B600.toInt()) } }
    val clickStation by rememberUpdatedState(onStationClick)
    val clickCharger by rememberUpdatedState(onChargerClick)

    // 0 -> обычная карта, 1 -> режим навигации (наклон камеры)
    val k by animateFloatAsState(if (navActive) 1f else 0f, tween(700), label = "tilt")

    // жизненный цикл карты (пауза/возврат) - экономит батарею и убирает лаги
    DisposableEffect(Unit) {
        val owner = ctx as? LifecycleOwner
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_RESUME -> holder.map?.onResume()
                Lifecycle.Event.ON_PAUSE -> holder.map?.onPause()
                else -> {}
            }
        }
        owner?.lifecycle?.addObserver(obs)
        onDispose {
            owner?.lifecycle?.removeObserver(obs)
            holder.map?.onDetach()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFFEDEAE4))
            .clipToBounds()
    ) {
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    rotationX = 55f * k
                    val sc = 1f + 0.9f * k
                    scaleX = sc
                    scaleY = sc
                    cameraDistance = 16f * density
                    transformOrigin = TransformOrigin(0.5f, 0.62f)
                },
            factory = { c ->
                MapView(c).apply {
                    isTilesScaledToDpi = true          // крупные, читаемые подписи на любом экране
                    setMultiTouchControls(true)
                    zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
                    isHorizontalMapRepetitionEnabled = false
                    isVerticalMapRepetitionEnabled = false
                    minZoomLevel = 9.0
                    maxZoomLevel = 19.0
                    controller.setZoom(if (cmd.center != null) 14.0 else 12.5)
                    controller.setCenter(cmd.center ?: user ?: DEMO_CENTER)
                    holder.cluster = ClusterOverlay(density) { p ->
                        if (p.isCharger) clickCharger(p.id) else clickStation(p.id)
                    }
                    holder.me = UserLocationOverlay(density)
                    holder.map = this
                }
            },
            update = { map ->
                val nav = navFrame()
                val navOn = navActive && nav != null

                // ---- 0. подложка: схема или спутник ----
                if (holder.style != style) {
                    holder.style = style
                    map.setTileSource(if (style == MapStyle.SATELLITE) EsriImagery else SchemeTiles)
                    holder.layersKey = null
                }

                // ---- 1. команды карте (перелёт / показ маршрута целиком) ----
                if (holder.cmdId != cmd.id) {
                    holder.cmdId = cmd.id
                    if (!navOn) {
                        val box = cmd.box
                        val center = cmd.center
                        if (box != null) {
                            if (map.width > 0 && map.height > 0) {
                                map.zoomToBoundingBox(box, true, 140)
                            } else {
                                map.addOnFirstLayoutListener { _, _, _, _, _ ->
                                    map.zoomToBoundingBox(box, false, 140)
                                }
                            }
                        } else if (center != null) {
                            val z = cmd.zoom
                            if (z != null) map.controller.animateTo(center, z, 600L)
                            else map.controller.animateTo(center)
                        }
                    }
                }

                // ---- 2. слои пересоздаём ТОЛЬКО когда изменился маршрут / подложка / режим ----
                val layersKey = listOf<Any?>(style, System.identityHashCode(route), navOn)
                if (holder.layersKey != layersKey) {
                    holder.layersKey = layersKey
                    map.overlays.clear()
                    if (style == MapStyle.SATELLITE) map.overlays.addAll(labelOverlays(map.context))

                    if (route.size >= 2) {
                        val casing = Polyline(map).apply {
                            setPoints(route)
                            setInfoWindow(null)
                            outlinePaint.color = 0xFF0D47A1.toInt()
                            outlinePaint.strokeWidth = 7f * density
                            outlinePaint.strokeCap = android.graphics.Paint.Cap.ROUND
                        }
                        val line = Polyline(map).apply {
                            setPoints(route)
                            setInfoWindow(null)
                            outlinePaint.color = 0xFF2979FF.toInt()
                            outlinePaint.strokeWidth = 4.5f * density
                            outlinePaint.strokeCap = android.graphics.Paint.Cap.ROUND
                        }
                        map.overlays.add(casing)
                        map.overlays.add(line)
                        map.overlays.add(ArrowsOverlay(routeArrows(route), density))
                    }
                    map.overlays.add(holder.cluster)
                    map.overlays.add(holder.me)
                    map.overlays.add(CopyrightOverlay(map.context).apply { setTextSize(10) })
                }

                // ---- 3. точки: АЗС, АГЗС, ЭЗС (обновляются при каждой синхронизации) ----
                val itemsKey = listOf<Any?>(System.identityHashCode(stations), System.identityHashCode(chargers), routeTargetId)
                if (holder.itemsKey != itemsKey) {
                    holder.itemsKey = itemsKey
                    val pts = ArrayList<MapPoint>(stations.size + chargers.size)
                    stations.forEach { s ->
                        val kind = s.pointKind()
                        val icon = if (s.id == routeTargetId) targetIcons.getValue(kind) else icons.getValue(kind)
                        pts.add(MapPoint(s.id, s.lat, s.lon, kind, icon, isCharger = false))
                    }
                    chargers.forEach { ch ->
                        val icon = if (ch.id == routeTargetId) targetIcons.getValue(PointKind.EV) else icons.getValue(PointKind.EV)
                        pts.add(MapPoint(ch.id, ch.lat, ch.lon, PointKind.EV, icon, isCharger = true))
                    }
                    holder.cluster?.items = pts
                    holder.cluster?.targetId = routeTargetId
                }

                // ---- 4. "Вы здесь" (во время навигации вместо точки рисуется машинка) ----
                holder.me?.apply {
                    pos = if (navOn) null else user
                    demo = userIsDemo
                    accuracyM = userAccuracyM
                    bearing = userBearing
                }

                // ---- 5. камера от 3-го лица ----
                if (navOn) {
                    val n = nav!!
                    if (!holder.navWasOn) {
                        holder.navWasOn = true
                        map.controller.setZoom(17.0)
                        map.setMultiTouchControls(false)
                        map.setOnTouchListener { _, _ -> true }
                    }
                    map.setMapOrientation((-n.bearing).toFloat())
                    val mpp = 156543.03392 * cos(Math.toRadians(n.pos.latitude)) / 2.0.pow(map.zoomLevelDouble)
                    val ahead = 0.12 * map.height * mpp
                    map.controller.setCenter(offsetPoint(n.pos, n.bearing, ahead))
                } else if (holder.navWasOn) {
                    holder.navWasOn = false
                    map.setMapOrientation(0f)
                    map.setOnTouchListener(null)
                    map.setMultiTouchControls(true)
                    if (route.size >= 2) {
                        map.zoomToBoundingBox(BoundingBox.fromGeoPoints(route), false, 140)
                    }
                }
                map.invalidate()
            }
        )
    }
}
