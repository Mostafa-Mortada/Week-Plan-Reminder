package com.weekplan.reminders.planner

import androidx.lifecycle.SavedStateHandle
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.LocalDate
import java.time.LocalTime

@OptIn(ExperimentalCoroutinesApi::class)
class PlannerViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Mock
    private lateinit var repository: EventRepository

    private lateinit var closeable: AutoCloseable
    private lateinit var changes: MutableSharedFlow<Unit>
    private var currentDay = LocalDate.of(2026, 10, 21) // Wednesday, weekStart = 2026-10-17 (Saturday)
    private val weekStart = LocalDate.of(2026, 10, 17)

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

    private fun sampleOccurrence(date: LocalDate = currentDay): OccurrenceWithEvent {
        val event = Event(1L, "Lecture", date, LocalTime.of(10, 0), LocalTime.of(11, 0))
        return OccurrenceWithEvent(event, EventOccurrence(1L, date, date.atTime(10, 0), date.atTime(11, 0)))
    }

    @Test
    fun `initial load queries current week and transitions from LOADING to CONTENT`() = runTest(mainDispatcherRule.testDispatcher) {
        whenever(repository.getOccurrences(weekStart, weekStart.plusDays(6))).thenReturn(listOf(sampleOccurrence()))

        val vm = PlannerViewModel(repository, today = { currentDay })
        assertEquals(PlannerStatus.LOADING, vm.state.value.status)

        runCurrent()
        assertEquals(PlannerStatus.CONTENT, vm.state.value.status)
        assertEquals(weekStart, vm.state.value.weekStart)
        assertTrue(vm.state.value.rows.any { it is PlannerRow.Event })
        verify(repository).getOccurrences(weekStart, weekStart.plusDays(6))
    }

    @Test
    fun `repository failure transitions to ERROR and retry recovers`() = runTest(mainDispatcherRule.testDispatcher) {
        whenever(repository.getOccurrences(any(), any()))
            .thenThrow(RuntimeException("db error"))
            .thenReturn(emptyList())

        val vm = PlannerViewModel(repository, today = { currentDay })
        runCurrent()
        assertEquals(PlannerStatus.ERROR, vm.state.value.status)

        vm.retry()
        assertEquals(PlannerStatus.LOADING, vm.state.value.status)
        runCurrent()
        assertEquals(PlannerStatus.CONTENT, vm.state.value.status)
    }

    @Test
    fun `week navigation updates SavedStateHandle and skips redundant showToday`() = runTest(mainDispatcherRule.testDispatcher) {
        whenever(repository.getOccurrences(any(), any())).thenReturn(emptyList())
        val savedState = SavedStateHandle()

        val vm = PlannerViewModel(repository, today = { currentDay }, savedState = savedState)
        runCurrent()

        // Already on this week -> showToday should be a no-op
        vm.showToday()
        runCurrent()
        verify(repository, times(1)).getOccurrences(any(), any())

        vm.showNextWeek()
        runCurrent()
        val nextStart = weekStart.plusWeeks(1)
        assertEquals(nextStart, vm.state.value.weekStart)
        assertEquals(nextStart.toString(), savedState.get<String>("week_start"))
        verify(repository).getOccurrences(nextStart, nextStart.plusDays(6))

        vm.showPreviousWeek()
        runCurrent()
        assertEquals(weekStart, vm.state.value.weekStart)
        assertEquals(weekStart.toString(), savedState.get<String>("week_start"))
    }

    @Test
    fun `restores weekStart from SavedStateHandle`() = runTest(mainDispatcherRule.testDispatcher) {
        val savedStart = LocalDate.of(2026, 10, 31)
        whenever(repository.getOccurrences(savedStart, savedStart.plusDays(6))).thenReturn(emptyList())
        val savedState = SavedStateHandle(mapOf("week_start" to savedStart.toString()))

        val vm = PlannerViewModel(repository, today = { currentDay }, savedState = savedState)
        runCurrent()

        assertEquals(savedStart, vm.state.value.weekStart)
        verify(repository).getOccurrences(savedStart, savedStart.plusDays(6))
    }

    @Test
    fun `repository changes and onResume date advance reload without skeleton`() = runTest(mainDispatcherRule.testDispatcher) {
        whenever(repository.getOccurrences(any(), any())).thenReturn(emptyList())
        val vm = PlannerViewModel(repository, today = { currentDay })
        runCurrent()

        changes.emit(Unit)
        runCurrent()
        assertEquals(PlannerStatus.CONTENT, vm.state.value.status)
        verify(repository, times(2)).getOccurrences(weekStart, weekStart.plusDays(6))

        // Same day -> onResume does not reload
        vm.onResume()
        runCurrent()
        verify(repository, times(2)).getOccurrences(weekStart, weekStart.plusDays(6))

        // Next day -> onResume reloads
        currentDay = currentDay.plusDays(1)
        vm.onResume()
        runCurrent()
        verify(repository, times(3)).getOccurrences(weekStart, weekStart.plusDays(6))
    }
}
