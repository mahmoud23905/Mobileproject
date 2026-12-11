package com.example.neuroguard

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import android.content.Context
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VitalDatabaseHelperTest {
    private lateinit var context: Context
    private lateinit var helper: VitalDatabaseHelper

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase("vitals.db")
        helper = VitalDatabaseHelper(context)
    }

    @After
    fun tearDown() {
        helper.close()
        context.deleteDatabase("vitals.db")
    }

    @Test
    fun insertReadingStoresOneRecord() {
        val insertedId = helper.insertReading(110, 720f, MockSensorEngine.HIGH_STRESS_STATUS)

        assertTrue(insertedId > 0)
        assertEquals(1, helper.getReadingsCount())
    }

    @Test
    fun multipleReadingsAreStored() {
        helper.insertReading(75, 350f, MockSensorEngine.NORMAL_STATUS)
        helper.insertReading(115, 800f, MockSensorEngine.HIGH_STRESS_STATUS)

        assertEquals(2, helper.getReadingsCount())
    }
}
