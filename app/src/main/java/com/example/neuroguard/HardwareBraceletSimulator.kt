package com.example.neuroguard

import kotlin.math.roundToInt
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
    private var smoothBpm = 74f
    private var smoothGsr = 310f

    private fun driftValue(current: Float, target: Float, factor: Float): Float {
        return current + (target - current) * factor
    }

    fun generatePacket(scenario: BraceletScenario): TelemetryPacket {
        if (batteryLevel > 22 && Random.nextInt(0, 4) == 0) {
            batteryLevel -= 1
        }
        return when (scenario) {
            BraceletScenario.CALM -> {
                val targetBpm = Random.nextInt(68, 82).toFloat()
                val targetGsr = Random.nextDouble(240.0, 380.0).toFloat()
                smoothBpm = driftValue(smoothBpm, targetBpm, 0.55f).coerceIn(64f, 88f)
                smoothGsr = driftValue(smoothGsr, targetGsr, 0.55f).coerceIn(210f, 440f)
                TelemetryPacket(
                    deviceId = "ESP32-SISR-01",
                    heartRate = smoothBpm.roundToInt(),
                    gsr = smoothGsr,
                    status = "Normal",
                    cloudStatus = "Normal",
                    isStressed = false,
                    batteryPercent = batteryLevel,
                    lockStatus = "SECURED",
                    note = "ESP32 baseline normal reading"
                )
            }
            BraceletScenario.STRESS_SPIKE -> {
                val targetBpm = Random.nextInt(118, 138).toFloat()
                val targetGsr = Random.nextDouble(760.0, 920.0).toFloat()
                smoothBpm = driftValue(smoothBpm, targetBpm, 0.72f).coerceAtLeast(112f)
                smoothGsr = driftValue(smoothGsr, targetGsr, 0.72f).coerceAtLeast(720f)
                TelemetryPacket(
                    deviceId = "ESP32-SISR-01",
                    heartRate = smoothBpm.roundToInt(),
                    gsr = smoothGsr,
                    status = "High Stress (Stressed)",
                    cloudStatus = "High Stress",
                    isStressed = true,
                    batteryPercent = batteryLevel,
                    lockStatus = "SECURED",
                    note = "ESP32 physiological stress drift detected"
                )
            }
            BraceletScenario.TAMPER_ALERT -> {
                val targetBpm = Random.nextInt(130, 148).toFloat()
                val targetGsr = Random.nextDouble(850.0, 970.0).toFloat()
                smoothBpm = driftValue(smoothBpm, targetBpm, 0.85f).coerceAtLeast(126f)
                smoothGsr = driftValue(smoothGsr, targetGsr, 0.85f).coerceAtLeast(830f)
                TelemetryPacket(
                    deviceId = "ESP32-SISR-01",
                    heartRate = smoothBpm.roundToInt(),
                    gsr = smoothGsr,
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

    fun generateFromMotionSensor(excessAccel: Float): TelemetryPacket {
        return when {
            excessAccel >= 7.5f -> {
                val p = generatePacket(BraceletScenario.TAMPER_ALERT)
                p.copy(note = "IMU Motion Tamper (" + String.format("%.1f", excessAccel) + " m/s2)")
            }
            excessAccel >= 2.6f -> {
                val p = generatePacket(BraceletScenario.STRESS_SPIKE)
                p.copy(note = "IMU Agitation Stress (" + String.format("%.1f", excessAccel) + " m/s2)")
            }
            else -> {
                val p = generatePacket(BraceletScenario.CALM)
                p.copy(note = "IMU Calm Motion (" + String.format("%.1f", excessAccel) + " m/s2)")
            }
        }
    }
}