package com.mapmate.ui

import com.mapmate.data.remote.BatteryStatus as RemoteBattery
import com.mapmate.data.remote.MapFriend
import com.mapmate.data.remote.PrivacyMode as RemotePrivacy
import com.mapmate.data.remote.TransportMode as RemoteTransport
import com.mapmate.demo.FriendState
import com.mapmate.device.BatteryLevel
import com.mapmate.privacy.Precision
import com.mapmate.telemetry.KTransportMode

// maps the cloud-function feed (data.remote.*) onto the UI's FriendState (the same shape the seeded
// engine produced) so every existing screen renders unchanged off real firestore data.
object RealModeMapper {
    private const val CENTER_LAT = 21.0045
    private const val CENTER_LNG = 105.8430
    private const val SPAN = 0.03  // ~3km half-span around HUST

    // public normalize for use by the viewmodel when projecting decoded polyline points onto the canvas
    fun normalize(lat: Double, lng: Double): Pair<Float, Float> = Pair(normX(lng), normY(lat))

    fun friendState(f: MapFriend, nearbyIds: Set<String>): FriendState {
        val loc = f.location
        val precision = toPrecision(loc?.visibility ?: f.privacyMode, loc != null)
        // caller's outbound toward this friend (ghost-mode segment binding)
        val myPrecision = toPrecision(f.myPrivacyMode, true)
        return FriendState(
            id = f.uid,
            name = f.displayName,
            initials = f.initials,
            transport = toTransport(loc?.transportMode ?: RemoteTransport.Unknown),
            batteryPercent = f.battery.percent ?: 0,
            charging = f.battery.status == RemoteBattery.Charging,
            batteryLevel = toBatteryLevel(f.battery.status),
            precision = precision,
            renderLat = loc?.lat,
            renderLng = loc?.lng,
            blurRadiusMeters = if (precision == Precision.APPROXIMATE) 500 else null,
            mapX = loc?.lng?.let { normX(it) },
            mapY = loc?.lat?.let { normY(it) },
            distanceMeters = loc?.distanceMeters?.toInt(),
            isNearby = f.uid in nearbyIds,
            online = loc != null && !loc.isStale,
            lastActiveAtMillis = f.lastActiveAtMillis,
            streakDays = f.streakDays,
            myPrecision = myPrecision,
        )
    }

    private fun normX(lng: Double): Float =
        (((lng - (CENTER_LNG - SPAN)) / (2 * SPAN)).toFloat()).coerceIn(0.05f, 0.95f)
    private fun normY(lat: Double): Float =
        ((1.0 - (lat - (CENTER_LAT - SPAN)) / (2 * SPAN)).toFloat()).coerceIn(0.05f, 0.95f)

    private fun toTransport(t: RemoteTransport): KTransportMode = when (t) {
        RemoteTransport.Walk -> KTransportMode.WALK
        RemoteTransport.Bike -> KTransportMode.BIKE
        RemoteTransport.Car -> KTransportMode.CAR
        RemoteTransport.Ship -> KTransportMode.SHIP
        else -> KTransportMode.UNKNOWN
    }
    private fun toBatteryLevel(s: RemoteBattery): BatteryLevel = when (s) {
        RemoteBattery.Charging -> BatteryLevel.CHARGING
        RemoteBattery.Full -> BatteryLevel.FULL
        RemoteBattery.Low -> BatteryLevel.LOW
        else -> BatteryLevel.NORMAL
    }
    private fun toPrecision(p: RemotePrivacy, hasLocation: Boolean): Precision {
        if (!hasLocation) return Precision.HIDDEN
        return when (p) {
            RemotePrivacy.Precise -> Precision.EXACT
            RemotePrivacy.Blurred -> Precision.APPROXIMATE
            RemotePrivacy.Frozen -> Precision.FROZEN
            RemotePrivacy.Hidden -> Precision.HIDDEN
        }
    }
}
