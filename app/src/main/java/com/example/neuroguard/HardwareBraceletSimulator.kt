package com.example.neuroguard

import kotlin.random.Random

class HardwareBraceletSimulator {

    enum class BraceletScenario {
        CALM,
        STRESS_SPIKE,
        TAMPER_ALERT
    }

    data class TelemetryPacket(
        val deviceId: String,
        val heartRate: Int,
        val gsr: Float,
        val status: String,
        val cloudStatus: String,
        val isStressed: Boolean,
        val batteryPercent: Int,
        val lockStatus: String,
        val note: String
    )

    private var batteryLevel = 96

    fun generatePacket(scenario: BraceletScenario): TelemetryPacket {
        if (batteryLevel > 22 && Random.nextInt(0, 3) == 0) {
            batteryLevel -= 1
        }
        return when (scenario) {
            BraceletScenario.CALM -> TelemetryPacket(
                deviceId = "ESP32-SISR-01",
                heartRate = Random.nextInt(68, 84),
                gsr = Random.nextDouble(230.0, 390.0).toFloat(),
                status = "Normal",
                cloudStatus = "Normal",
                isStressed = false,
                batteryPercent = batteryLevel,
                lockStatus = "SECURED",
                note = "ESP32 baseline normal reading"
            )
            BraceletScenario.STRESS_SPIKE -> TelemetryPacket(
                deviceId = "ESP32-SISR-01",
                heartRate = Random.nextInt(118, 138),
                gsr = Random.nextDouble(760.0, 930.0).toFloat(),
                status = "High Stress (Stressed)",
                cloudStatus = "High Stress",
                isStressed = true,
                batteryPercent = batteryLevel,
                lockStatus = "SECURED",
                note = "ESP32 high stress spike detected"
            )
            BraceletScenario.TAMPER_ALERT -> TelemetryPacket(
                deviceId = "ESP32-SISR-01",
                heartRate = Random.nextInt(128, 146),
                gsr = Random.nextDouble(840.0, 970.0).toFloat(),
                status = "High Stress (Stressed)",
                cloudStatus = "High Stress",
                isStressed = true,
                batteryPercent = batteryLevel,
                lockStatus = "TAMPER DETECTED",
                note = "CRITICAL: Bracelet anti-tamper lock breached"
            )
        }
    }
}