package com.mapmate.ui.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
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

// when true, HomeScreen and NavigateScreen render OsmMap instead of StylizedMapCanvas
const val USE_OSM = true

// real interactive osm map hosted in a composable via AndroidView
// friends: list of friends to pin (precision-filtered, same data as StylizedMapCanvas gets)
// routeLatLng: raw decoded lat/lng pairs for the active route; null = no route
// selfLatLng: device's own location; null = not known yet
// recenterTick: bumped by the FAB to animate the camera back to the user's location
// onFriendClick: called with the friend id when a friend marker is tapped
// content: overlay slot so map chips can still layer on top (same BoxScope pattern as StylizedMapCanvas)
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

    // keep the MapView instance across recompositions; recreated only when the context changes
    val mapView = remember(ctx) {
        MapView(ctx).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            // start centered on HUST (Hanoi) at a comfortable city zoom
            controller.setZoom(14.0)
            controller.setCenter(GeoPoint(21.0045, 105.8430))
            setUseDataConnection(true)
        }
    }

    // hook into the compose lifecycle so the map's tile loading + location tracking starts/stops cleanly
    DisposableEffect(mapView) {
        mapView.onResume()
        onDispose {
            mapView.onPause()
            mapView.onDetach()
        }
    }

    // guard: only auto-fit once (the first time we get a non-empty friends list)
    val autoFitDone = remember { mutableStateOf(false) }
    val selfMarkerCache = remember { mutableMapOf<SelfMarkerKey, Bitmap>() }

    // auto-zoom to fit all friend markers + self on first load
    LaunchedEffect(friends) {
        if (!autoFitDone.value && friends.isNotEmpty()) {
            autoFitDone.value = true
            val points = mutableListOf<GeoPoint>()

            // include each visible friend
            friends.forEach { f ->
                val lat = f.renderLat ?: return@forEach
                val lng = f.renderLng ?: return@forEach
                if (f.precision != Precision.HIDDEN) points += GeoPoint(lat, lng)
            }

            // include self if known
            val self = SelfLocationState.location.value
            if (self != null) points += GeoPoint(self.first, self.second)

            if (points.size >= 2) {
                val bbox = BoundingBox.fromGeoPoints(points)
                // clamp zoom: zoomToBoundingBox will pick the right level; we cap with setZoom after
                mapView.zoomToBoundingBox(bbox, false, 120)
                // clamp: don't zoom in beyond 17 (too close) or out past 11 (too far)
                val clamped = mapView.zoomLevelDouble.coerceIn(11.0, 17.0)
                mapView.controller.setZoom(clamped)
            } else if (points.size == 1) {
                // only one visible marker: center at a comfortable zoom
                mapView.controller.setZoom(15.0)
                mapView.controller.setCenter(points.first())
            }
        }
    }

    // when the recenter FAB is tapped (tick increments), animate to the user's location at close zoom
    LaunchedEffect(recenterTick) {
        if (recenterTick > 0) {
            val loc = SelfLocationState.location.value
            val target = if (loc != null) GeoPoint(loc.first, loc.second)
                         else GeoPoint(21.0045, 105.8430)  // fallback: HUST center
            mapView.controller.setZoom(16.5)
            mapView.controller.animateTo(target)
        }
    }

    Box(modifier) {
        AndroidView(
            factory = { mapView },
            update = { mv ->
                val res = mv.resources
                // rebuild overlays fresh each recompose cycle
                mv.overlays.clear()

                // ---- friend markers ----
                friends.forEach { f ->
                    val lat = f.renderLat ?: return@forEach
                    val lng = f.renderLng ?: return@forEach
                    if (f.precision == Precision.HIDDEN) return@forEach

                    // blur circle for APPROXIMATE friends — semi-transparent accent fill
                    if (f.precision == Precision.APPROXIMATE && f.blurRadiusMeters != null) {
                        val circle = Polygon().apply {
                            points = Polygon.pointsAsCircle(
                                GeoPoint(lat, lng),
                                f.blurRadiusMeters.toDouble()
                            )
                            // 0x207C4DFF = ~12% alpha accent fill
                            fillColor  = 0x207C4DFF.toInt()
                            // 0x8C7C4DFF = ~55% alpha accent stroke
                            strokeColor = 0x8C7C4DFF.toInt()
                            strokeWidth = 2f
                            title = f.name
                        }
                        mv.overlays.add(circle)
                    }

                    // custom circle-avatar marker: name label above a filled circle with initials
                    val fillColor = friendAvatarColor(f.initials)
                    val markerBmp = buildAvatarMarker(
                        name = f.name,
                        initials = f.initials,
                        fillColor = fillColor,
                        isFrozen = f.precision == Precision.FROZEN,
                    )
                    val pin = Marker(mv).apply {
                        position = GeoPoint(lat, lng)
                        title = f.name
                        // store the friend id so the click listener can pass it up
                        id = f.id
                        icon = BitmapDrawable(res, markerBmp)
                        setInfoWindow(null)
                        // anchor at bottom-center of the bitmap so the circle sits on the coord
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        // fire onFriendClick when a marker is tapped; return true to consume the event
                        if (onFriendClick != null) {
                            setOnMarkerClickListener { marker, map ->
                                // zoom in + lift this friend into the centre of the visible upper
                                // half so the popup card (which covers the lower half) doesn't hide them
                                focusOnFriend(map, marker.position)
                                onFriendClick(marker.id)
                                true
                            }
                        }
                    }
                    mv.overlays.add(pin)
                }

                // ---- self marker: custom avatar + battery tag, no default location dot ----
                if (selfLatLng != null) {
                    val selfPoint = GeoPoint(selfLatLng.first, selfLatLng.second)

                    // Subtle visibility halo, brand-tinted so it does not look like the stock dot.
                    val accuracy = Polygon().apply {
                        points = Polygon.pointsAsCircle(selfPoint, 140.0)
                        fillColor = 0x207C3AED.toInt()
                        strokeColor = 0x667C3AED.toInt()
                        strokeWidth = 2f
                    }
                    mv.overlays.add(accuracy)

                    // The custom marker sits on top of the halo.
                    val selfKey = SelfMarkerKey(
                        initials = normalizeInitials(selfInitials),
                        batteryPercent = selfBatteryPercent.coerceIn(0, 100),
                    )
                    val selfBmp = selfMarkerCache.getOrPut(selfKey) {
                        buildSelfMarker(
                            initials = selfKey.initials,
                            batteryPercent = selfKey.batteryPercent,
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

                // ---- route polyline ----
                if (!routeLatLng.isNullOrEmpty()) {
                    val geoPoints = routeLatLng.map { (lat, lng) -> GeoPoint(lat, lng) }

                    val line = Polyline().apply {
                        setPoints(geoPoints)
                        // accent color #7C4DFF at full opacity
                        color = 0xFF7C4DFF.toInt()
                        width = 12f
                    }
                    mv.overlays.add(line)

                    // zoom and pan so the whole route is visible (80dp padding on all sides)
                    val bbox = BoundingBox.fromGeoPoints(geoPoints)
                    mv.zoomToBoundingBox(bbox, true, 80)
                }

                mv.invalidate()
            },
            modifier = Modifier.matchParentSize(),
        )

        // chip overlays and any other content sit on top of the AndroidView
        content()
    }
}

// ---- marker bitmap helpers ----

// small deterministic palette: 6 colors keyed by initials hash (mirrors the Compose avatarGradient palette)
private val AVATAR_COLORS_INT = listOf(
    0xFF7C3AED.toInt(),  // purple
    0xFFEC4899.toInt(),  // pink
    0xFFF59E0B.toInt(),  // amber
    0xFF10B981.toInt(),  // emerald
    0xFF3B82F6.toInt(),  // blue
    0xFFEF4444.toInt(),  // red
)

private fun friendAvatarColor(initials: String): Int =
    AVATAR_COLORS_INT[kotlin.math.abs(initials.hashCode()) % AVATAR_COLORS_INT.size]

private data class SelfMarkerKey(
    val initials: String,
    val batteryPercent: Int,
)

private fun normalizeInitials(initials: String): String =
    initials
        .trim()
        .takeIf { it.isNotBlank() }
        ?.take(3)
        ?.uppercase()
        ?: "ME"

// builds a teardrop / map-pin marker that looks like:
//   [friend name text — white, shadowed]
//   [round head: fillColor circle + thin white separator + bold PURPLE rim]
//   [purple teardrop tail tapering to a sharp tip — the tip is the exact location]
// the purple rim + tail give every marker a high-contrast outline on the light map tiles (a plain
// white ring vanished against them), the white hairline keeps each friend's own colour distinct,
// and the downward tip reads as "this precise point" rather than just a floating blob.
// the bitmap's bottom-centre (the tip) is the anchor, so it sits right on the friend's coordinate.
private fun buildAvatarMarker(
    name: String,
    initials: String,
    fillColor: Int,
    isFrozen: Boolean,
): Bitmap {
    val w = 280
    val circleR = 56f                        // avatar fill radius
    val whiteRingR = circleR + 4f            // thin white separator between purple rim and fill
    val purpleRingR = circleR + 9f           // bold brand-purple rim (the pin head outline)
    val circleCx = w / 2f
    val circleCy = 120f                      // head centre — sits in the upper part, tip below it
    // teardrop tip directly below the head; tail sides are tangent to the head circle.
    // tip distance d = 2·R gives a clean 60° tangent (cos⁻¹(R/d)=60°) and a natural pin taper.
    val tipY = circleCy + 2f * purpleRingR
    val h = (tipY + 4f).toInt()              // small bottom margin for the antialiased tip

    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)

    // --- name text above the head ---
    val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textSize = 38f          // scaled with the bigger marker — legible at map zoom
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
        // subtle shadow so text reads on any tile background
        setShadowLayer(4f, 0f, 1f, 0x99000000.toInt())
    }
    // clip the name to ~14 chars so it doesn't overflow the bitmap
    val displayName = if (name.length > 12) name.take(11) + "…" else name
    canvas.drawText(displayName, circleCx, circleCy - purpleRingR - 8f, namePaint)

    // purple paint shared by the tail + the head rim
    val purplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF7C3AED.toInt()
        style = Paint.Style.FILL
    }

    // --- purple teardrop tail: triangle from the two tangent points down to the tip ---
    // tangent angle = 60° off straight-down, so the sides meet the head circle smoothly.
    val tanRad = Math.toRadians(60.0)
    val tanDx = (purpleRingR * Math.sin(tanRad)).toFloat()
    val tanY = circleCy + (purpleRingR * Math.cos(tanRad)).toFloat()
    val tail = Path().apply {
        moveTo(circleCx - tanDx, tanY)   // left tangent point on the head
        lineTo(circleCx, tipY)           // sharp tip (the exact location)
        lineTo(circleCx + tanDx, tanY)   // right tangent point
        close()
    }
    canvas.drawPath(tail, purplePaint)

    // --- purple head rim (drawn over the tail's top so the join is seamless) ---
    canvas.drawCircle(circleCx, circleCy, purpleRingR, purplePaint)

    // --- thin white separator ring so the friend's own colour stays crisp against the purple ---
    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.FILL
    }
    canvas.drawCircle(circleCx, circleCy, whiteRingR, ringPaint)

    // --- filled avatar circle; frozen gets alpha 60% to signal stale location ---
    val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = fillColor
        alpha = if (isFrozen) 150 else 255
        style = Paint.Style.FILL
    }
    canvas.drawCircle(circleCx, circleCy, circleR, circlePaint)

    // --- initials centered inside the head ---
    val initialsPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textSize = 42f          // scaled with the bigger marker
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    // vertical centering: measure the text height and offset
    val bounds = Rect()
    initialsPaint.getTextBounds(initials, 0, initials.length, bounds)
    val textY = circleCy + bounds.height() / 2f - bounds.bottom
    canvas.drawText(initials, circleCx, textY, initialsPaint)

    return bmp
}

// Self-location marker: initials bubble + white battery/time tag.
private fun buildSelfMarker(initials: String, batteryPercent: Int): Bitmap {
    val percent = batteryPercent.coerceIn(0, 100)
    val w = 220
    val h = 172
    val cx = w / 2f
    val bubbleCy = 58f
    val bubbleR = 42f
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)

    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x33000000
        style = Paint.Style.FILL
    }
    canvas.drawOval(RectF(cx - 64f, 126f, cx + 64f, 156f), shadowPaint)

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
        color = 0xFF7C3AED.toInt()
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

    val tag = RectF(18f, 96f, w - 18f, 138f)
    canvas.drawRoundRect(RectF(tag.left, tag.top + 4f, tag.right, tag.bottom + 4f), 21f, 21f, shadowPaint)

    val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.FILL
    }
    canvas.drawRoundRect(tag, 21f, 21f, tagPaint)

    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF243045.toInt()
        textSize = 18f
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.LEFT
    }
    canvas.drawText("Just recent", tag.left + 16f, tag.top + 27f, labelPaint)

    val batteryColor = if (percent < 20) 0xFFEF4444.toInt() else 0xFF22C55E.toInt()
    val iconLeft = tag.right - 72f
    val iconTop = tag.top + 13f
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

    val fillWidth = ((percent / 100f) * 16f).coerceAtLeast(2f)
    canvas.drawRoundRect(RectF(body.left + 3f, body.top + 3f, body.left + 3f + fillWidth, body.bottom - 3f), 2f, 2f, batteryFill)

    val batteryTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = batteryColor
        textSize = 17f
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.LEFT
    }
    canvas.drawText("$percent%", body.right + 11f, tag.top + 27f, batteryTextPaint)

    return bmp
}

// ---- camera focus for a tapped friend ----
// zoom in on the friend, then settle the camera so the friend lands at ~25% from the top — the
// centre of the map area still visible above the popup card (the card covers roughly the lower
// half). pure web-mercator math (osmdroid 256px tiles), so it needs no post-layout projection pass.
private const val FRIEND_FOCUS_ZOOM = 17.0
private const val FRIEND_UPPER_LIFT = 0.25  // lift the friend up by 25% of the view height

private fun focusOnFriend(mv: MapView, point: GeoPoint) {
    val height = mv.height
    if (height <= 0) {
        // not laid out yet — just centre on the friend at the focus zoom
        mv.controller.animateTo(point, FRIEND_FOCUS_ZOOM, 700L)
        return
    }
    // world-pixel size at the target zoom, and the friend's world-pixel Y (Mercator)
    val mapSize = 256.0 * Math.pow(2.0, FRIEND_FOCUS_ZOOM)
    val latRad = Math.toRadians(point.latitude)
    val friendWorldY = mapSize * (0.5 - Math.log(Math.tan(Math.PI / 4 + latRad / 2)) / (2 * Math.PI))
    // recentre on a point this many px SOUTH of the friend -> the friend rises toward the top
    val newCenterWorldY = friendWorldY + FRIEND_UPPER_LIFT * height
    val n = Math.PI - 2 * Math.PI * newCenterWorldY / mapSize
    val newLat = Math.toDegrees(Math.atan(Math.sinh(n)))
    mv.controller.animateTo(GeoPoint(newLat, point.longitude), FRIEND_FOCUS_ZOOM, 700L)
}
