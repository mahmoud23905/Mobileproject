package com.example.neuroguard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`

class MockSensorEngineTest {
    private val engine = MockSensorEngine()

    @Test
    fun generatedHeartRateStaysWithinExpectedRange() {
        repeat(500) {
            val heartRate = engine.generateHeartRate()
            assertTrue(heartRate >= MockSensorEngine.MIN_HEART_RATE)
            assertTrue(heartRate < MockSensorEngine.MAX_HEART_RATE_EXCLUSIVE)
        }
    }

    @Test
    fun generatedGsrStaysWithinExpectedRange() {
        repeat(500) {
            val gsr = engine.generateGSR()
            assertTrue(gsr >= MockSensorEngine.MIN_GSR.toFloat())
            assertTrue(gsr < MockSensorEngine.MAX_GSR_EXCLUSIVE.toFloat())
        }
    }

    @Test
    fun classifiesNormalReading() {
        assertFalse(engine.isStressed(80, 400f))
        assertEquals(MockSensorEngine.NORMAL_STATUS, engine.getStatus(80, 400f))
    }

    @Test
    fun classifiesHighHeartRateAsStress() {
        assertTrue(engine.isStressed(101, 400f))
        assertEquals(MockSensorEngine.HIGH_STRESS_STATUS, engine.getStatus(101, 400f))
    }

    @Test
    fun classifiesHighGsrAsStress() {
        assertTrue(engine.isStressed(80, 651f))
    }

    @Test
    fun mockitoCanVerifySensorEngineContract() {
        val sensor = mock(MockSensorEngine::class.java)
        `when`(sensor.generateHeartRate()).thenReturn(110)
        `when`(sensor.generateGSR()).thenReturn(700f)

        assertEquals(110, sensor.generateHeartRate())
        assertEquals(700f, sensor.generateGSR(), 0.001f)
        verify(sensor).generateHeartRate()
        verify(sensor).generateGSR()
    }
}
