package com.weekplan.reminders.dashboard

import com.weekplan.reminders.MainDispatcherRule
import com.weekplan.reminders.data.model.Event
import com.weekplan.reminders.data.model.EventOccurrence
import com.weekplan.reminders.data.model.OccurrenceWithEvent
import com.weekplan.reminders.data.repository.EventRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Mock
    private lateinit var repository: EventRepository

    private lateinit var closeable: AutoCloseable
    private lateinit var changes: MutableSharedFlow<Unit>
    private var now = LocalDateTime.of(2026, 10, 20, 10, 30)

    @Before
    fun setUp() {
        closeable = MockitoAnnotations.openMocks(this)
        changes = MutableSharedFlow(extraBufferCapacity = 1)
        whenever(repository.changes).thenReturn(changes)
    }

    @After
    fun tearDown() {
        closeable.close()
    }

    private fun occ(id: Long, title: String, date: LocalDate, start: LocalTime, end: LocalTime): OccurrenceWithEvent {
        val event = Event(id, title, date, start, end)
        return OccurrenceWithEvent(event, EventOccurrence(id, date, date.atTime(start), date.atTime(end)))
    }

    @Test
    fun `initial load resolves finished, happening now, and next up occurrences`() = runTest(mainDispatcherRule.testDispatcher) {
        val today = now.toLocalDate()
        val finished = occ(1L, "Breakfast", today, LocalTime.of(8, 0), LocalTime.of(9, 0))
        val current = occ(2L, "Lecture", today, LocalTime.of(10, 0), LocalTime.of(11, 0))
        val upcoming = occ(3L, "Lab", today, LocalTime.of(13, 0), LocalTime.of(14, 0))
        whenever(repository.getOccurrences(today, today)).thenReturn(listOf(finished, current, upcoming))

        val vm = DashboardViewModel(repository, clockNow = { now })
        assertEquals(DashboardStatus.LOADING, vm.state.value.status)

        runCurrent()
        val state = vm.state.value
        assertEquals(DashboardStatus.CONTENT, state.status)
        assertEquals(current, state.nextUp)
        assertTrue(state.isHappeningNow)
        assertEquals(setOf("1_$today"), state.finishedOccurrenceKeys)

        vm.stopScheduling()
    }

    @Test
    fun `tick updates state across event end boundary and reloads across midnight`() = runTest(mainDispatcherRule.testDispatcher) {
        val day1 = now.toLocalDate()
        val day2 = day1.plusDays(1)
        val first = occ(1L, "Morning", day1, LocalTime.of(10, 0), LocalTime.of(11, 0))
        val later = occ(2L, "Afternoon", day1, LocalTime.of(14, 0), LocalTime.of(15, 0))
        val tomorrowOcc = occ(3L, "Tomorrow", day2, LocalTime.of(9, 0), LocalTime.of(10, 0))

        whenever(repository.getOccurrences(day1, day1)).thenReturn(listOf(first, later))
        whenever(repository.getOccurrences(day2, day2)).thenReturn(listOf(tomorrowOcc))

        val vm = DashboardViewModel(repository, clockNow = { now })
        runCurrent()
        assertEquals(first, vm.state.value.nextUp)
        assertTrue(vm.state.value.isHappeningNow)

        // Advance past first event's end (11:05) -> nextUp becomes upcoming `later`
        now = LocalDateTime.of(2026, 10, 20, 11, 5)
        vm.tick()
        assertEquals(later, vm.state.value.nextUp)
        assertFalse(vm.state.value.isHappeningNow)
        assertEquals(setOf("1_$day1"), vm.state.value.finishedOccurrenceKeys)

        // Advance past all events (16:00) -> nextUp is null, both finished
        now = LocalDateTime.of(2026, 10, 20, 16, 0)
        vm.tick()
        assertNull(vm.state.value.nextUp)
        assertFalse(vm.state.value.isHappeningNow)
        assertEquals(setOf("1_$day1", "2_$day1"), vm.state.value.finishedOccurrenceKeys)

        // Cross midnight -> reloads repository for day2
        now = LocalDateTime.of(2026, 10, 21, 0, 5)
        vm.tick()
        runCurrent()
        verify(repository).getOccurrences(day2, day2)
        assertEquals(day2, vm.state.value.today)
        assertEquals(tomorrowOcc, vm.state.value.nextUp)

        vm.stopScheduling()
    }

    @Test
    fun `error state, refresh recovery, and repository changes auto-refresh`() = runTest(mainDispatcherRule.testDispatcher) {
        val today = now.toLocalDate()
        whenever(repository.getOccurrences(today, today))
            .thenThrow(RuntimeException("fail"))
            .thenReturn(emptyList())

        val vm = DashboardViewModel(repository, clockNow = { now })
        runCurrent()
        assertEquals(DashboardStatus.ERROR, vm.state.value.status)

        vm.refresh()
        runCurrent()
        assertEquals(DashboardStatus.CONTENT, vm.state.value.status)

        changes.emit(Unit)
        runCurrent()
        verify(repository, times(3)).getOccurrences(today, today)

        vm.stopScheduling()
    }
}
