package com.weekplan.reminders.assistant.tools

import com.weekplan.reminders.assistant.ActionConfirmer
import com.weekplan.reminders.assistant.PendingAction
import com.weekplan.reminders.assistant.PendingKind
import com.weekplan.reminders.assistant.llm.ToolCall
import com.weekplan.reminders.data.model.Event
import com.weekplan.reminders.data.model.EventOccurrence
import com.weekplan.reminders.data.model.Frequency
import com.weekplan.reminders.data.model.OccurrenceWithEvent
import com.weekplan.reminders.data.model.RepeatRule
import com.weekplan.reminders.data.model.Settings
import com.weekplan.reminders.data.repository.EventRepository
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

class PlannerToolsTest {

    @Mock
    private lateinit var repository: EventRepository

    @Mock
    private lateinit var confirmer: ActionConfirmer

    @InjectMocks
    private lateinit var tools: PlannerTools

    private lateinit var closeable: AutoCloseable

    private val day = LocalDate.of(2026, 12, 16)

    @Before
    fun setUp() {
        closeable = MockitoAnnotations.openMocks(this)
    }

    @After
    fun tearDown() {
        closeable.close()
    }

    private fun occ(id: Long, title: String, start: LocalTime, end: LocalTime, repeat: RepeatRule = RepeatRule()): OccurrenceWithEvent {
        val event = Event(id, title, day, start, end, repeatRule = repeat)
        return OccurrenceWithEvent(event, EventOccurrence(id, day, day.atTime(start), day.atTime(end)))
    }

    @Test
    fun `list_events defaults to_date to from_date, rejects invalid ranges, and marks truncated`() = runTest {
        whenever(repository.getOccurrences(day, day)).thenReturn(
            List(55) { i -> occ(i.toLong() + 1, "Event $i", LocalTime.of(9, 0), LocalTime.of(10, 0)) },
        )

        val result = JSONObject(tools.execute(ToolCall("1", "list_events", """{"from_date":"2026-12-16"}""")))
        assertEquals(55, result.getInt("count"))
        assertTrue(result.getBoolean("truncated"))
        assertEquals(50, result.getJSONArray("events").length())

        val badOrder = JSONObject(
            tools.execute(ToolCall("2", "list_events", """{"from_date":"2026-12-16","to_date":"2026-12-10"}""")),
        )
        assertTrue(badOrder.getString("error").contains("before"))

        val tooLong = JSONObject(
            tools.execute(ToolCall("3", "list_events", """{"from_date":"2026-12-01","to_date":"2027-01-15"}""")),
        )
        assertTrue(tooLong.getString("error").contains("Range too long"))
    }

    @Test
    fun `find_free_time computes gaps respecting min_minutes and rejects invalid window`() = runTest {
        whenever(repository.getOccurrences(day, day)).thenReturn(
            listOf(
                occ(1, "Morning", LocalTime.of(9, 0), LocalTime.of(11, 0)),
                occ(2, "Short break block", LocalTime.of(11, 20), LocalTime.of(12, 0)),
            ),
        )

        val result = JSONObject(
            tools.execute(
                ToolCall(
                    "1",
                    "find_free_time",
                    """{"date":"2026-12-16","min_minutes":30,"day_start":"08:00","day_end":"14:00"}""",
                ),
            ),
        )
        val free = result.getJSONArray("free")
        // 08:00-09:00 (60m), 11:00-11:20 (20m skipped), 12:00-14:00 (120m)
        assertEquals(2, free.length())
        assertEquals("08:00", free.getJSONObject(0).getString("start"))
        assertEquals("09:00", free.getJSONObject(0).getString("end"))
        assertEquals("12:00", free.getJSONObject(1).getString("start"))
        assertEquals("14:00", free.getJSONObject(1).getString("end"))

        val invalidWindow = JSONObject(
            tools.execute(
                ToolCall("2", "find_free_time", """{"date":"2026-12-16","day_start":"18:00","day_end":"08:00"}"""),
            ),
        )
        assertTrue(invalidWindow.getString("error").contains("day_start"))
    }

    @Test
    fun `create_event uses settings default reminder, parses repeat weekdays, and detects overlaps`() = runTest {
        whenever(repository.getSettings()).thenReturn(Settings(defaultReminderOffsetMinutes = 15))
        whenever(repository.createEvent(any())).thenReturn(10L)
        whenever(repository.getOccurrences(day, day)).thenReturn(
            listOf(occ(2L, "Existing clash", LocalTime.of(10, 30), LocalTime.of(11, 30))),
        )

        val res = JSONObject(
            tools.execute(
                ToolCall(
                    "1",
                    "create_event",
                    """{"title":"Study","date":"2026-12-16","start_time":"10:00","repeat":"weekly","weekdays":"MON,WED,FRI"}""",
                ),
            ),
        )
        assertEquals("created", res.getString("status"))
        assertEquals("Existing clash", res.getJSONArray("overlaps_with").getString(0))

        val eventCaptor = argumentCaptor<Event>()
        verify(repository).createEvent(eventCaptor.capture())
        val saved = eventCaptor.firstValue
        assertEquals(LocalTime.of(11, 0), saved.endTime)
        assertEquals(15, saved.reminderOffsetMinutes)
        assertEquals(Frequency.WEEKLY, saved.repeatRule.frequency)
        assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY), saved.repeatRule.weekdays)
    }

    @Test
    fun `create_event supports -1 for no reminder, 23h cap, and rejects invalid arguments`() = runTest {
        whenever(repository.getSettings()).thenReturn(Settings())
        whenever(repository.createEvent(any())).thenReturn(11L)
        whenever(repository.getOccurrences(day, day)).thenReturn(emptyList())

        val late = JSONObject(
            tools.execute(
                ToolCall(
                    "1",
                    "create_event",
                    """{"title":"Late","date":"2026-12-16","start_time":"23:15","reminder_minutes_before":-1}""",
                ),
            ),
        )
        assertEquals("created", late.getString("status"))
        val captor = argumentCaptor<Event>()
        verify(repository).createEvent(captor.capture())
        assertEquals(LocalTime.of(23, 59), captor.firstValue.endTime)
        assertEquals(null, captor.firstValue.reminderOffsetMinutes)

        val missingWeekdays = JSONObject(
            tools.execute(
                ToolCall("2", "create_event", """{"title":"Bad","date":"2026-12-16","start_time":"10:00","repeat":"weekly"}"""),
            ),
        )
        assertTrue(missingWeekdays.getString("error").contains("weekdays"))
    }

    @Test
    fun `update_event preserves duration, respects confirmer decline and approval`() = runTest {
        val existing = Event(5L, "Gym", day, LocalTime.of(10, 0), LocalTime.of(11, 30), reminderOffsetMinutes = 10)
        whenever(repository.getEvent(5L)).thenReturn(existing)
        whenever(repository.getOccurrences(day, day)).thenReturn(emptyList())

        // Declined
        whenever(confirmer.confirm(any())).thenReturn(false)
        val declined = JSONObject(
            tools.execute(ToolCall("1", "update_event", """{"event_id":5,"start_time":"14:00"}""")),
        )
        assertEquals("cancelled", declined.getString("status"))
        verify(repository, never()).updateEvent(any())

        // Approved
        whenever(confirmer.confirm(any())).thenReturn(true)
        val approved = JSONObject(
            tools.execute(ToolCall("2", "update_event", """{"event_id":5,"start_time":"14:00"}""")),
        )
        assertEquals("updated", approved.getString("status"))
        val updatedCaptor = argumentCaptor<Event>()
        verify(repository).updateEvent(updatedCaptor.capture())
        assertEquals(LocalTime.of(14, 0), updatedCaptor.firstValue.startTime)
        assertEquals(LocalTime.of(15, 30), updatedCaptor.firstValue.endTime)

        val actionCaptor = argumentCaptor<PendingAction>()
        verify(confirmer, times(2)).confirm(actionCaptor.capture())
        assertEquals(PendingKind.UPDATE, actionCaptor.firstValue.kind)
    }

    @Test
    fun `update_event rejects no-op and past-midnight shift`() = runTest {
        val existing = Event(5L, "Gym", day, LocalTime.of(10, 0), LocalTime.of(12, 0))
        whenever(repository.getEvent(5L)).thenReturn(existing)

        val noOp = JSONObject(tools.execute(ToolCall("1", "update_event", """{"event_id":5,"title":"Gym"}""")))
        assertTrue(noOp.getString("error").contains("Nothing would change"))

        val pastMidnight = JSONObject(tools.execute(ToolCall("2", "update_event", """{"event_id":5,"start_time":"23:00"}""")))
        assertTrue(pastMidnight.getString("error").contains("midnight"))
    }

    @Test
    fun `delete_event checks confirmation and includes repeat warning`() = runTest {
        val repeating = Event(
            9L,
            "Standup",
            day,
            LocalTime.of(9, 0),
            LocalTime.of(9, 15),
            repeatRule = RepeatRule(Frequency.DAILY),
        )
        whenever(repository.getEvent(9L)).thenReturn(repeating)

        whenever(confirmer.confirm(any())).thenReturn(false)
        val cancelled = JSONObject(tools.execute(ToolCall("1", "delete_event", """{"event_id":9}""")))
        assertEquals("cancelled", cancelled.getString("status"))
        verify(repository, never()).deleteEvent(any())

        whenever(confirmer.confirm(any())).thenReturn(true)
        val deleted = JSONObject(tools.execute(ToolCall("2", "delete_event", """{"event_id":9}""")))
        assertEquals("deleted", deleted.getString("status"))
        assertEquals(9L, deleted.getLong("event_id"))
        verify(repository).deleteEvent(9L)

        val actionCaptor = argumentCaptor<PendingAction>()
        verify(confirmer, times(2)).confirm(actionCaptor.capture())
        assertEquals(PendingKind.DELETE, actionCaptor.firstValue.kind)
        assertTrue(actionCaptor.firstValue.details.any { it.contains("Every repeat will be deleted") })
    }

    @Test
    fun `execute returns error JSON for unknown tool and malformed arguments`() = runTest {
        val unknown = JSONObject(tools.execute(ToolCall("1", "non_existent", "{}")))
        assertTrue(unknown.getString("error").contains("Unknown tool"))

        val malformed = JSONObject(tools.execute(ToolCall("2", "list_events", "not json")))
        assertFalse(malformed.getString("error").isBlank())
    }
}
