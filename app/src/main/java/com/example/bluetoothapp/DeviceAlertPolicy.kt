package com.example.bluetoothapp

data class AlertThresholdConfig(
    val tier1Steps: Int,
    val unacknowledgedStepOffset: Int,
    val acknowledgedStepOffset: Int,
    val isSingleTierChecklist: Boolean,
)

object DeviceAlertPolicy {

    fun forDeviceType(deviceType: String): AlertThresholdConfig {
        return when (deviceType) {
            "CAR" -> AlertThresholdConfig(
                tier1Steps = 10,
                unacknowledgedStepOffset = 0,
                acknowledgedStepOffset = 0,
                isSingleTierChecklist = true,
            )

            "WATCH" -> AlertThresholdConfig(
                tier1Steps = 25,
                unacknowledgedStepOffset = 100,
                acknowledgedStepOffset = 200,
                isSingleTierChecklist = false,
            )

            else -> AlertThresholdConfig(
                tier1Steps = 20,
                unacknowledgedStepOffset = 100,
                acknowledgedStepOffset = 200,
                isSingleTierChecklist = false,
            )
        }
    }
}
