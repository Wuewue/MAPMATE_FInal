package com.mapmate.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Location
import android.os.BatteryManager
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.mapmate.data.remote.BatteryStatus
import com.mapmate.data.remote.LocationUpdateRequest
import com.mapmate.data.remote.MapMateRepository
import com.mapmate.data.remote.TransportMode
import com.mapmate.telemetry.KMotionStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class MapMateSyncCoordinator(
    private val context: Context,
    private val repository: MapMateRepository,
) {
    private val appContext = context.applicationContext
    private val locationClient = LocationServices.getFusedLocationProviderClient(appContext)

    @SuppressLint("MissingPermission")
    fun startActiveLocationSync(scope: CoroutineScope): Job {
        return scope.launch {
            while (isActive) {
                if (hasFineLocationPermission()) {
                    val cancellationTokenSource = CancellationTokenSource()
                    val location = locationClient
                        .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cancellationTokenSource.token)
                        .await()

                    if (location != null) {
                        // publish to the shared holder so refreshFeed can pass coords to the server
                        SelfLocationState.location.value = location.latitude to location.longitude

                        // UC-T4: record good fix timestamp + clear gps-lost flag
                        SelfLocationState.lastGoodFixAtMs = System.currentTimeMillis()
                        SelfLocationState.gpsLost = false

                        // motion status from the raw GPS speed (0 mps when speed not available)
                        val speedMps = if (location.hasSpeed()) location.speed else 0f
                        SelfLocationState.motionStatus = KMotionStatus.fromSpeed(speedMps)

                        repository.updateMyLocation(
                            LocationUpdateRequest(
                                lat = location.latitude,
                                lng = location.longitude,
                                accuracyMeters = location.accuracy.toDouble(),
                                speedMps = if (location.hasSpeed()) location.speed.toDouble() else null,
                                headingDegrees = if (location.hasBearing()) location.bearing.toDouble() else null,
                                transportMode = inferTransportMode(location),
                                isBackground = false,
                            ),
                        )
                    } else {
                        // null fix — check if we've been GPS-dark for > 60s
                        val lastGood = SelfLocationState.lastGoodFixAtMs
                        if (lastGood > 0L &&
                            System.currentTimeMillis() - lastGood > GPS_LOST_THRESHOLD_MS
                        ) {
                            SelfLocationState.gpsLost = true
                        }
                    }
                }

                delay(ACTIVE_LOCATION_INTERVAL_MS)
            }
        }
    }

    fun startBatterySync(scope: CoroutineScope): Job {
        return scope.launch {
            while (isActive) {
                val percent = batteryPercent()
                val status = batteryStatus()

                if (percent != null) {
                    // always update the local holder so the self-chip stays accurate
                    SelfLocationState.lastBatteryPercent = percent
                    // SRS-DI-007: skip the firebase write when the user toggled battery sharing off
                    if (SelfLocationState.batterySharingEnabled) {
                        repository.updateBatteryStatus(percent, status)
                    }
                }

                delay(BATTERY_INTERVAL_MS)
            }
        }
    }

    private fun hasFineLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun batteryPercent(): Int? {
        val batteryManager = appContext.getSystemService(BatteryManager::class.java)
        val value = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        return value.takeIf { it in 0..100 }
    }

    private fun batteryStatus(): BatteryStatus {
        val intent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val rawStatus = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val percent = batteryPercent()

        return when {
            rawStatus == BatteryManager.BATTERY_STATUS_CHARGING -> BatteryStatus.Charging
            rawStatus == BatteryManager.BATTERY_STATUS_FULL -> BatteryStatus.Full
            percent != null && percent <= 15 -> BatteryStatus.Low  // req: SRS-DI-006 threshold
            percent != null -> BatteryStatus.Normal
            else -> BatteryStatus.Unknown
        }
    }

    private fun inferTransportMode(location: Location): TransportMode {
        val speedMps = if (location.hasSpeed()) location.speed else return TransportMode.Unknown

        return when {
            speedMps < 0.7f -> TransportMode.Still
            speedMps < 2.3f -> TransportMode.Walk
            speedMps < 7.5f -> TransportMode.Bike
            speedMps < 36f -> TransportMode.Car
            else -> TransportMode.Unknown
        }
    }

    private companion object {
        const val ACTIVE_LOCATION_INTERVAL_MS = 3_000L
        const val BATTERY_INTERVAL_MS = 120_000L
        // UC-T4: flag gps-lost after 60s without a successful fix
        const val GPS_LOST_THRESHOLD_MS = 60_000L
    }
}
