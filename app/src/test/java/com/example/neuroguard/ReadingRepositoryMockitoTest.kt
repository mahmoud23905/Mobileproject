package com.example.neuroguard

import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify

class ReadingRepositoryMockitoTest {

    private lateinit var dao: ReadingDao
    private lateinit var repository: ReadingRepository

    @Before
    fun setUp() {
        dao = mock(ReadingDao::class.java)
        repository = ReadingRepository(dao)
    }

    @Test
    fun addReading_callsDaoInsert() = runTest {
        val sample = Reading(id = 1, heartrate = 112, gsr = 740.0f, stresslevel = "High Stress (Stressed)")
        repository.addReading(sample)
        verify(dao).insert(sample)
    }

    @Test
    fun updateNote_callsDaoUpdateNote() = runTest {
        repository.updateNote(1, "Feeling calmer after breathing")
        verify(dao).updateNote(1, "Feeling calmer after breathing")
    }

    @Test
    fun deleteReading_callsDaoDelete() = runTest {
        val sample = Reading(id = 2, heartrate = 76, gsr = 310.0f, stresslevel = "Normal")
        repository.deleteReading(sample)
        verify(dao).delete(sample)
    }

    @Test
    fun clearAll_callsDaoDeleteAll() = runTest {
        repository.clearAll()
        verify(dao).deleteAll()
    }
}