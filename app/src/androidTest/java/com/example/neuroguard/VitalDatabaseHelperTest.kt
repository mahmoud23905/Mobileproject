package com.example.neuroguard

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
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

    private fun getVitalsRowCount(): Int {
        helper.readableDatabase.rawQuery("SELECT COUNT(*) FROM vitals", null).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    @Test
    fun insertReadingStoresOneRecord() {
        val insertedId = helper.insertReading(110, 720f, "High Stress (Stressed)")

        assertTrue(insertedId > 0)
        assertEquals(1, getVitalsRowCount())
    }

    @Test
    fun multipleReadingsAreStored() {
        helper.insertReading(75, 350f, "Normal")
        helper.insertReading(115, 800f, "High Stress (Stressed)")

        assertEquals(2, getVitalsRowCount())
    }
}
