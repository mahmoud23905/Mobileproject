package com.example.neuroguard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun generateHeartRate_returnsWithinExpectedRange() {
        val engine = MockSensorEngine()
        repeat(20) {
            val hr = engine.generateHeartRate()
            assertTrue(hr in 60..134)
        }
    }

    @Test
    fun generateGSR_returnsWithinExpectedRange() {
        val engine = MockSensorEngine()
        repeat(20) {
            val gsr = engine.generateGSR()
            assertTrue(gsr in 200.0f..950.0f)
        }
    }

    @Test
    fun generateSimulatedReading_matchesStressStateAndStatus() {
        val engine = MockSensorEngine()
        repeat(30) {
            val result = engine.generateSimulatedReading()
            if (result.isStressed) {
                assertEquals("High Stress (Stressed)", result.status)
                assertTrue(result.heartRate in 105..139)
                assertTrue(result.gsr in 700.0f..950.0f)
            } else {
                assertEquals("Normal", result.status)
                assertTrue(result.heartRate in 65..84)
                assertTrue(result.gsr in 200.0f..450.0f)
            }
        }
    }
}
