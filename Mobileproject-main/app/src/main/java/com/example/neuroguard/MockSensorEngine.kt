package com.example.neuroguard

import kotlin.random.Random

/** Generates simulated physiological readings and classifies their stress state. */
open class MockSensorEngine {
    open fun generateHeartRate(): Int = Random.nextInt(MIN_HEART_RATE, MAX_HEART_RATE_EXCLUSIVE)

    open fun generateGSR(): Float = Random.nextDouble(MIN_GSR, MAX_GSR_EXCLUSIVE).toFloat()

    open fun isStressed(heartRate: Int, gsr: Float): Boolean =
        heartRate > STRESS_HEART_RATE_THRESHOLD || gsr > STRESS_GSR_THRESHOLD

    open fun getStatus(heartRate: Int, gsr: Float): String =
        if (isStressed(heartRate, gsr)) HIGH_STRESS_STATUS else NORMAL_STATUS

    companion object {
        const val MIN_HEART_RATE = 60
        const val MAX_HEART_RATE_EXCLUSIVE = 135
        const val MIN_GSR = 200.0
        const val MAX_GSR_EXCLUSIVE = 950.0
        const val STRESS_HEART_RATE_THRESHOLD = 100
        const val STRESS_GSR_THRESHOLD = 650f
        const val NORMAL_STATUS = "Normal"
        const val HIGH_STRESS_STATUS = "High Stress (Stressed)"
    }
}
