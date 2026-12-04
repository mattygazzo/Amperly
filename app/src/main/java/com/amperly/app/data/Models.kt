package com.amperly.app.data

import kotlinx.serialization.Serializable

/** battery-status (car-adapter v2) attributes. */
@Serializable
data class Battery(
    val timestamp: String? = null,
    val batteryLevel: Int? = null,
    val batteryAutonomy: Int? = null,
    val batteryAvailableEnergy: Double? = null,
    val batteryTemperature: Double? = null,
    val plugStatus: Int? = null,
    val chargingStatus: Double? = null,
    val chargingRemainingTime: Int? = null,
    val chargingInstantaneousPower: Double? = null,
) {
    val plugged: Boolean get() = plugStatus == 1
    val charging: Boolean get() = chargingStatus == 1.0
    val chargeState: ChargeState get() = ChargeState.from(chargingStatus)
}

enum class ChargeState(val code: Double?, val label: String) {
    NOT_CHARGING(0.0, "Not charging"),
    WAITING_PLANNED(0.1, "Waiting for scheduled charge"),
    ENDED(0.2, "Charge complete"),
    WAITING_CURRENT(0.3, "Waiting for current"),
    FLAP_OPEN(0.4, "Charging flap open"),
    CHARGING(1.0, "Charging"),
    ERROR(-1.0, "Not charging"),
    UNKNOWN(null, "Unknown");

    companion object {
        fun from(v: Double?): ChargeState = entries.firstOrNull { it.code != null && v != null && kotlin.math.abs(it.code - v) < 0.001 } ?: UNKNOWN
    }
}

@Serializable
data class Cockpit(val totalMileage: Double? = null)

@Serializable
data class CarLocation(
    val gpsLatitude: Double? = null,
    val gpsLongitude: Double? = null,
    val lastUpdateTime: String? = null,
)

@Serializable
data class HvacStatus(
    val hvacStatus: String? = null,
    val externalTemperature: Double? = null,
    val internalTemperature: Double? = null,
    val socThreshold: Int? = null,
    val lastUpdateTime: String? = null,
    val nextHvacStartDate: String? = null,
) {
    val on: Boolean get() = hvacStatus.equals("on", ignoreCase = true)
}

/** kcm ev/soc-levels: minimum level always charged to and charge target. */
@Serializable
data class SocLevels(
    val socMin: Int? = null,
    val socTarget: Int? = null,
    val lastEnergyUpdateTimestamp: String? = null,
)

@Serializable
data class ChargeSession(
    val chargeStartDate: String? = null,
    val chargeEndDate: String? = null,
    val chargeDuration: Double? = null,
    val chargeStartBatteryLevel: Int? = null,
    val chargeEndBatteryLevel: Int? = null,
    val chargeEnergyRecovered: Double? = null,
    val chargeEndStatus: String? = null,
    val chargeStartInstantaneousPower: Double? = null,
)

@Serializable
data class DaySpec(
    val startTime: String? = null,
    val duration: Int? = null,
    val readyAtTime: String? = null,
)

/** One weekly program as Kamereon stores it (times are UTC, "THH:MMZ"). */
@Serializable
data class ApiProgram(
    val id: Int,
    val activated: Boolean = false,
    val monday: DaySpec? = null,
    val tuesday: DaySpec? = null,
    val wednesday: DaySpec? = null,
    val thursday: DaySpec? = null,
    val friday: DaySpec? = null,
    val saturday: DaySpec? = null,
    val sunday: DaySpec? = null,
)

@Serializable
data class ApiScheduleSettings(
    val mode: String? = null,
    val schedules: List<ApiProgram> = emptyList(),
)

@Serializable
data class Vehicle(
    val vin: String,
    val modelCode: String = "",
    val modelLabel: String = "",
    val plate: String = "",
) {
    val modelName: String
        get() = modelLabel.lowercase().split(" ").joinToString(" ") { w -> w.split("-").joinToString("-") { p -> p.replaceFirstChar { it.uppercase() } } }
            .ifBlank { "My car" }
    val displayName: String
        get() = listOf(modelName, plate).filter { it.isNotBlank() }.joinToString(" · ")
}

/** Everything the dashboard and widget show, cached on device. */
@Serializable
data class Snapshot(
    val battery: Battery? = null,
    val cockpit: Cockpit? = null,
    val location: CarLocation? = null,
    val hvac: HvacStatus? = null,
    val soc: SocLevels? = null,
    val fetchedAt: Long = 0,
    val errors: List<String> = emptyList(),
)
