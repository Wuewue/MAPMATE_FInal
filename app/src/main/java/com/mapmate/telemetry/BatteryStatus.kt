package com.mapmate.telemetry

data class BatteryStatus(
    val percentage: Int,
    val isCharging: Boolean,
    val state: KBatteryState
) {
    companion object {
        fun from(percentage: Int, isCharging: Boolean): BatteryStatus {
            return BatteryStatus(
                percentage = percentage,
                isCharging = isCharging,
                state = KBatteryState.fromPercentage(percentage, isCharging)
            )
        }
    }
}

enum class KBatteryState {
    CHARGING,
    FULL,
    LOW,
    NORMAL;

    companion object {
        // req: SRS-DI-006 — LOW = 15% or lower, not charging; FULL = 100% plugged in
        fun fromPercentage(percentage: Int, isCharging: Boolean): KBatteryState = when {
            isCharging && percentage == 100 -> FULL
            isCharging                      -> CHARGING
            percentage <= 15               -> LOW
            else                            -> NORMAL
        }
    }
}