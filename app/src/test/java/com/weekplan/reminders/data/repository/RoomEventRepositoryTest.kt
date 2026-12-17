package com.weekplan.reminders.data.repository

import com.weekplan.reminders.data.dao.EventDao
import com.weekplan.reminders.data.dao.SettingsDao
import com.weekplan.reminders.data.model.Event
import com.weekplan.reminders.data.model.Frequency
import com.weekplan.reminders.data.model.RepeatRule
import com.weekplan.reminders.data.model.Settings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.LocalDate
import java.time.LocalTime

@OptIn(ExperimentalCoroutinesApi::class)
class RoomEventRepositoryTest {

    @Mock
    private lateinit var eventDao: EventDao

    @Mock
    private lateinit var settingsDao: SettingsDao

    @InjectMocks
    private lateinit var repository: RoomEventRepository

    private lateinit var closeable: AutoCloseable

    private val sampleEvent = Event(
        id = 10L,
        title = "Study",
        startDate = LocalDate.of(2026, 10, 19),
        startTime = LocalTime.of(9, 0),
        endTime = LocalTime.of(10, 0),
    )

    @Before
    fun setUp() {
        closeable = MockitoAnnotations.openMocks(this)
    }

    @After
    fun tearDown() {
        closeable.close()
    }

    @Test
    fun `createEvent resets id to 0, inserts, returns id, and emits change`() = runTest {
        whenever(eventDao.insertEvent(any())).thenReturn(42L)
        val emitted = mutableListOf<Unit>()
        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repository.changes.collect { emitted.add(it) }
        }

        val id = repository.createEvent(sampleEvent.copy(id = 99L))

        assertEquals(42L, id)
        verify(eventDao).insertEvent(sampleEvent.copy(id = 0L))
        assertEquals(1, emitted.size)
        collectJob.cancel()
    }

    @Test(expected = IllegalArgumentException::class)
    fun `updateEvent rejects non-positive id without calling dao`() = runTest {
        try {
            repository.updateEvent(sampleEvent.copy(id = 0L))
        } finally {
            verify(eventDao, never()).updateEvent(any())
        }
    }

    @Test(expected = IllegalStateException::class)
    fun `updateEvent throws when dao updates 0 rows`() = runTest {
        whenever(eventDao.updateEvent(sampleEvent)).thenReturn(0)
        repository.updateEvent(sampleEvent)
    }

    @Test
    fun `updateEvent succeeds and emits change when dao updates 1 row`() = runTest {
        whenever(eventDao.updateEvent(sampleEvent)).thenReturn(1)
        val emitted = mutableListOf<Unit>()
        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repository.changes.collect { emitted.add(it) }
        }

        repository.updateEvent(sampleEvent)

        verify(eventDao).updateEvent(sampleEvent)
        assertEquals(1, emitted.size)
        collectJob.cancel()
    }

    @Test(expected = IllegalStateException::class)
    fun `deleteEvent throws when dao deletes 0 rows`() = runTest {
        whenever(eventDao.deleteEvent(10L)).thenReturn(0)
        repository.deleteEvent(10L)
    }

    @Test
    fun `deleteEvent succeeds and emits change when dao deletes 1 row`() = runTest {
        whenever(eventDao.deleteEvent(10L)).thenReturn(1)
        val emitted = mutableListOf<Unit>()
        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repository.changes.collect { emitted.add(it) }
        }

        repository.deleteEvent(10L)

        verify(eventDao).deleteEvent(10L)
        assertEquals(1, emitted.size)
        collectJob.cancel()
    }

    @Test
    fun `getEvent delegates to dao`() = runTest {
        whenever(eventDao.getEvent(10L)).thenReturn(sampleEvent)
        whenever(eventDao.getEvent(99L)).thenReturn(null)

        assertEquals(sampleEvent, repository.getEvent(10L))
        assertNull(repository.getEvent(99L))
    }

    @Test
    fun `getOccurrences returns empty without calling dao when to is before from`() = runTest {
        val result = repository.getOccurrences(LocalDate.of(2026, 10, 25), LocalDate.of(2026, 10, 20))

        assertTrue(result.isEmpty())
        verify(eventDao, never()).getAllEvents()
    }

    @Test
    fun `getOccurrences expands events and sorts by start, end, lowercase title, and id`() = runTest {
        val day = LocalDate.of(2026, 10, 19)
        val e1 = Event(2L, "Beta", day, LocalTime.of(9, 0), LocalTime.of(10, 0))
        val e2 = Event(3L, "alpha", day, LocalTime.of(9, 0), LocalTime.of(10, 0))
        val e3 = Event(1L, "Daily", day, LocalTime.of(8, 0), LocalTime.of(8, 30), repeatRule = RepeatRule(Frequency.DAILY))
        whenever(eventDao.getAllEvents()).thenReturn(listOf(e1, e2, e3))

        val result = repository.getOccurrences(day, day.plusDays(1))

        assertEquals(
            listOf(
                1L to day,
                3L to day,
                2L to day,
                1L to day.plusDays(1),
            ),
            result.map { it.event.id to it.occurrence.occurrenceDate },
        )
    }

    @Test
    fun `getSettings returns stored or default settings and saveSettings enforces row id`() = runTest {
        whenever(settingsDao.getSettings()).thenReturn(null)
        assertEquals(Settings(), repository.getSettings())

        val custom = Settings(id = 1, defaultReminderOffsetMinutes = 30)
        whenever(settingsDao.getSettings()).thenReturn(custom)
        assertEquals(custom, repository.getSettings())

        val emitted = mutableListOf<Unit>()
        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repository.changes.collect { emitted.add(it) }
        }
        repository.saveSettings(Settings(id = 999, defaultReminderOffsetMinutes = 5))

        verify(settingsDao).saveSettings(Settings(id = Settings.SETTINGS_ROW_ID, defaultReminderOffsetMinutes = 5))
        assertEquals(1, emitted.size)
        collectJob.cancel()
    }
}
