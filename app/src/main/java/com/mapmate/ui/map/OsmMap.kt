package com.mapmate.ui.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.mapmate.demo.FriendState
import com.mapmate.location.SelfLocationState
import com.mapmate.privacy.Precision
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline

const val USE_OSM = true

@Composable
fun OsmMap(
    friends: List<FriendState>,
    routeLatLng: List<Pair<Double, Double>>?,
    selfLatLng: Pair<Double, Double>?,
    selfInitials: String = "ME",
    selfBatteryPercent: Int = 100,
    modifier: Modifier = Modifier,
    recenterTick: Int = 0,
    onFriendClick: ((String) -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val ctx = LocalContext.current

    val mapView = remember(ctx) {
        MapView(ctx).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(14.0)
            controller.setCenter(GeoPoint(21.0045, 105.8430))
            setUseDataConnection(true)
        }
    }

    DisposableEffect(mapView) {
        mapView.onResume()
        onDispose {
            mapView.onPause()
            mapView.onDetach()
        }
    }

    val selfMarkerCache = remember { mutableMapOf<SelfMarkerKey, Bitmap>() }
    val friendMarkerCache = remember { mutableMapOf<FriendMarkerKey, Bitmap>() }

    // auto-fit the map to include self + every friend who currently has a VISIBLE location.
    // keyed on the SET of located friends (their uids) plus whether self has a fix — NOT on raw
    // coordinates — so the map re-frames when a friend comes online or goes offline (e.g. a far
    // friend finally streams a location through), but does NOT yank the view on every 3s
    // position tick. the old one-shot `autoFitDone` latch fired before any friend location had
    // arrived, so far friends were never framed.
    val locatedFriendsKey = friends
        .filter { it.precision != Precision.HIDDEN && it.renderLat != null && it.renderLng != null }
        .map { it.id }
        .sorted()
        .joinToString(",")
    LaunchedEffect(locatedFriendsKey, selfLatLng != null) {
        val points = mutableListOf<GeoPoint>()

        friends.forEach { f ->
            val lat = f.renderLat ?: return@forEach
            val lng = f.renderLng ?: return@forEach
            if (f.precision != Precision.HIDDEN) points += GeoPoint(lat, lng)
        }

        selfLatLng?.let { points += GeoPoint(it.first, it.second) }

        if (points.size >= 2) {
            val bbox = BoundingBox.fromGeoPoints(points)
            mapView.zoomToBoundingBox(bbox, false, 120)
            val clamped = mapView.zoomLevelDouble.coerceIn(11.0, 17.0)
            mapView.controller.setZoom(clamped)
        } else if (points.size == 1) {
            mapView.controller.setZoom(15.0)
            mapView.controller.setCenter(points.first())
        }
    }

    LaunchedEffect(recenterTick) {
        if (recenterTick > 0) {
            val loc = SelfLocationState.location.value
            val target = if (loc != null) GeoPoint(loc.first, loc.second) else GeoPoint(21.0045, 105.8430)
            mapView.controller.setZoom(16.5)
            mapView.controller.animateTo(target)
        }
    }

    Box(modifier) {
        AndroidView(
            factory = { mapView },
            update = { mv ->
                val res = mv.resources
                mv.overlays.clear()

                friends.forEach { f ->
                    val lat = f.renderLat ?: return@forEach
                    val lng = f.renderLng ?: return@forEach
                    if (f.precision == Precision.HIDDEN) return@forEach

                    if (f.precision == Precision.APPROXIMATE && f.blurRadiusMeters != null) {
                        val circle = Polygon().apply {
                            points = Polygon.pointsAsCircle(GeoPoint(lat, lng), f.blurRadiusMeters.toDouble())
                            fillColor = 0x207C4DFF.toInt()
                            strokeColor = 0x8C7C4DFF.toInt()
                            strokeWidth = 2f
                            title = f.name
                        }
                        mv.overlays.add(circle)
                    }

                    val fillColor = friendAvatarColor(f.initials)
                    val activeLabel = activeStatusLabel(f.lastActiveAtMillis)
                    val markerKey = FriendMarkerKey(
                        name = f.name.take(12),
                        initials = normalizeInitials(f.initials),
                        fillColor = fillColor,
                        batteryPercent = f.batteryPercent.coerceIn(0, 100),
                        activeLabel = activeLabel,
                        isFrozen = f.precision == Precision.FROZEN,
                    )
                    val markerBmp = friendMarkerCache.getOrPut(markerKey) {
                        buildFriendMarker(
                            name = f.name,
                            initials = markerKey.initials,
                            fillColor = fillColor,
                            batteryPercent = markerKey.batteryPercent,
                            activeLabel = activeLabel,
                            isFrozen = markerKey.isFrozen,
                        )
                    }

                    val pin = Marker(mv).apply {
                        position = GeoPoint(lat, lng)
                        title = f.name
                        id = f.id
                        icon = BitmapDrawable(res, markerBmp)
                        setInfoWindow(null)
                        setAnchor(Marker.ANCHOR_CENTER, 0.38f)
                        if (onFriendClick != null) {
                            setOnMarkerClickListener { marker, map ->
                                focusOnFriend(map, marker.position)
                                onFriendClick(marker.id)
                                true
                            }
                        }
                    }
                    mv.overlays.add(pin)
                }

                if (selfLatLng != null) {
                    val selfPoint = GeoPoint(selfLatLng.first, selfLatLng.second)
                    val accuracy = Polygon().apply {
                        points = Polygon.pointsAsCircle(selfPoint, 140.0)
                        fillColor = 0x207C3AED.toInt()
                        strokeColor = 0x667C3AED.toInt()
                        strokeWidth = 2f
                    }
                    mv.overlays.add(accuracy)

                    val selfKey = SelfMarkerKey(
                        initials = normalizeInitials(selfInitials),
                        batteryPercent = selfBatteryPercent.coerceIn(0, 100),
                    )
                    val selfBmp = selfMarkerCache.getOrPut(selfKey) {
                        buildPresenceMarker(
                            initials = selfKey.initials,
                            batteryPercent = selfKey.batteryPercent,
                            activeLabel = "Just recent",
                            fillColor = 0xFF7C3AED.toInt(),
                            name = null,
                        )
                    }
                    val selfPin = Marker(mv).apply {
                        position = selfPoint
                        title = "You"
                        icon = BitmapDrawable(res, selfBmp)
                        setInfoWindow(null)
                        setAnchor(Marker.ANCHOR_CENTER, 0.36f)
                        setOnMarkerClickListener { _, _ -> true }
                    }
                    mv.overlays.add(selfPin)
                }

                if (!routeLatLng.isNullOrEmpty()) {
                    val geoPoints = routeLatLng.map { (lat, lng) -> GeoPoint(lat, lng) }
                    val line = Polyline().apply {
                        setPoints(geoPoints)
                        color = 0xFF7C4DFF.toInt()
                        width = 12f
                    }
                    mv.overlays.add(line)

                    val bbox = BoundingBox.fromGeoPoints(geoPoints)
                    mv.zoomToBoundingBox(bbox, true, 80)
                }

                mv.invalidate()
            },
            modifier = Modifier.matchParentSize(),
        )

        content()
    }
}

private val AVATAR_COLORS_INT = listOf(
    0xFF7C3AED.toInt(),
    0xFFEC4899.toInt(),
    0xFFF59E0B.toInt(),
    0xFF10B981.toInt(),
    0xFF3B82F6.toInt(),
    0xFFEF4444.toInt(),
)

private fun friendAvatarColor(initials: String): Int =
    AVATAR_COLORS_INT[kotlin.math.abs(initials.hashCode()) % AVATAR_COLORS_INT.size]

private data class SelfMarkerKey(
    val initials: String,
    val batteryPercent: Int,
)

private data class FriendMarkerKey(
    val name: String,
    val initials: String,
    val fillColor: Int,
    val batteryPercent: Int,
    val activeLabel: String,
    val isFrozen: Boolean,
)

private fun normalizeInitials(initials: String): String =
    initials.trim().takeIf { it.isNotBlank() }?.take(3)?.uppercase() ?: "ME"

private fun activeStatusLabel(lastActiveAtMillis: Long?): String {
    val lastActive = lastActiveAtMillis ?: return "Just recent"
    val elapsedMinutes = ((System.currentTimeMillis() - lastActive).coerceAtLeast(0L) / 60_000L).toInt()
    return when {
        elapsedMinutes < 5 -> "Just recent"
        elapsedMinutes < 60 -> "Just ${elapsedMinutes}m"
        elapsedMinutes < 24 * 60 -> "Just ${elapsedMinutes / 60}h"
        else -> "Just ${elapsedMinutes / (24 * 60)}d"
    }
}

private fun buildFriendMarker(
    name: String,
    initials: String,
    fillColor: Int,
    batteryPercent: Int,
    activeLabel: String,
    isFrozen: Boolean,
): Bitmap = buildPresenceMarker(
    initials = initials,
    batteryPercent = batteryPercent,
    activeLabel = activeLabel,
    fillColor = fillColor,
    name = name,
    isFrozen = isFrozen,
)

private fun buildPresenceMarker(
    initials: String,
    batteryPercent: Int,
    activeLabel: String,
    fillColor: Int,
    name: String?,
    isFrozen: Boolean = false,
): Bitmap {
    val percent = batteryPercent.coerceIn(0, 100)
    val hasName = !name.isNullOrBlank()
    val w = if (hasName) 240 else 220
    val h = if (hasName) 188 else 172
    val cx = w / 2f
    val bubbleCy = if (hasName) 72f else 58f
    val bubbleR = 42f
    val tagTop = if (hasName) 112f else 96f
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)

    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x33000000
        style = Paint.Style.FILL
    }
    canvas.drawOval(RectF(cx - 68f, tagTop + 30f, cx + 68f, tagTop + 58f), shadowPaint)

    if (hasName) {
        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
            setShadowLayer(4f, 0f, 1f, 0x99000000.toInt())
        }
        val displayName = if (name!!.length > 12) name.take(11) + "..." else name
        canvas.drawText(displayName, cx, 24f, namePaint)
    }

    val bubbleShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x30000000
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, bubbleCy + 4f, bubbleR + 6f, bubbleShadowPaint)

    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, bubbleCy, bubbleR + 5f, ringPaint)

    val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = fillColor
        alpha = if (isFrozen) 150 else 255
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, bubbleCy, bubbleR, bubblePaint)

    val initialsPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textSize = 30f
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    val initialsBounds = Rect()
    initialsPaint.getTextBounds(initials, 0, initials.length, initialsBounds)
    val initialsY = bubbleCy + initialsBounds.height() / 2f - initialsBounds.bottom
    canvas.drawText(initials, cx, initialsY, initialsPaint)

    drawPresenceTag(
        canvas = canvas,
        bounds = RectF(18f, tagTop, w - 18f, tagTop + 42f),
        activeLabel = activeLabel,
        batteryPercent = percent,
        shadowPaint = shadowPaint,
    )

    return bmp
}

private fun drawPresenceTag(
    canvas: Canvas,
    bounds: RectF,
    activeLabel: String,
    batteryPercent: Int,
    shadowPaint: Paint,
) {
    canvas.drawRoundRect(
        RectF(bounds.left, bounds.top + 4f, bounds.right, bounds.bottom + 4f),
        21f,
        21f,
        shadowPaint,
    )

    val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.FILL
    }
    canvas.drawRoundRect(bounds, 21f, 21f, tagPaint)

    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF243045.toInt()
        textSize = 18f
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.LEFT
    }
    canvas.drawText(activeLabel, bounds.left + 16f, bounds.top + 27f, labelPaint)

    val batteryColor = if (batteryPercent < 20) 0xFFEF4444.toInt() else 0xFF22C55E.toInt()
    val iconLeft = bounds.right - 72f
    val iconTop = bounds.top + 13f
    val batteryOutline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = batteryColor
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
    }
    val batteryFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = batteryColor
        style = Paint.Style.FILL
    }
    val body = RectF(iconLeft, iconTop, iconLeft + 22f, iconTop + 13f)
    canvas.drawRoundRect(body, 3f, 3f, batteryOutline)
    canvas.drawRoundRect(RectF(body.right + 2f, iconTop + 4f, body.right + 5f, iconTop + 9f), 1.5f, 1.5f, batteryFill)

    val fillWidth = ((batteryPercent.coerceIn(0, 100) / 100f) * 16f).coerceAtLeast(2f)
    canvas.drawRoundRect(RectF(body.left + 3f, body.top + 3f, body.left + 3f + fillWidth, body.bottom - 3f), 2f, 2f, batteryFill)

    val batteryTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = batteryColor
        textSize = 17f
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.LEFT
    }
    canvas.drawText("${batteryPercent.coerceIn(0, 100)}%", body.right + 11f, bounds.top + 27f, batteryTextPaint)
}

private const val FRIEND_FOCUS_ZOOM = 17.0
private const val FRIEND_UPPER_LIFT = 0.25

private fun focusOnFriend(mv: MapView, point: GeoPoint) {
    val height = mv.height
    if (height <= 0) {
        mv.controller.animateTo(point, FRIEND_FOCUS_ZOOM, 700L)
        return
    }

    val mapSize = 256.0 * Math.pow(2.0, FRIEND_FOCUS_ZOOM)
    val latRad = Math.toRadians(point.latitude)
    val friendWorldY = mapSize * (0.5 - Math.log(Math.tan(Math.PI / 4 + latRad / 2)) / (2 * Math.PI))
    val newCenterWorldY = friendWorldY + FRIEND_UPPER_LIFT * height
    val n = Math.PI - 2 * Math.PI * newCenterWorldY / mapSize
    val newLat = Math.toDegrees(Math.atan(Math.sinh(n)))
    mv.controller.animateTo(GeoPoint(newLat, point.longitude), FRIEND_FOCUS_ZOOM, 700L)
}
