package com.mapmate.location

import com.mapmate.telemetry.KMotionStatus
import kotlinx.coroutines.flow.MutableStateFlow

// the device's latest known coords, published by the sync coordinator and read by the viewmodel
// so the home feed query can ask the server for per-friend distances + nearby.
object SelfLocationState {
    val location = MutableStateFlow<Pair<Double, Double>?>(null)
    var lastBatteryPercent: Int? = null
    // SRS-DI-007: toggled by the settings switch; when false the sync loop skips firebase writes
    // volatile so the battery sync loop (different coroutine) sees the write immediately
    @Volatile var batterySharingEnabled: Boolean = true

    // UR-T7 / UC-T4 additions — read by the VM to surface the self chip

    // motion status derived from the last GPS fix speed; STILL until first fix
    @Volatile var motionStatus: KMotionStatus = KMotionStatus.STILL

    // true when no successful fix has arrived for > 60s
    @Volatile var gpsLost: Boolean = false

    // epoch-ms timestamp of the most-recent non-null fix; 0 = never received
    @Volatile var lastGoodFixAtMs: Long = 0L
}
