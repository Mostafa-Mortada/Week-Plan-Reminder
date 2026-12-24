package com.weekplan.reminders.planner

import com.weekplan.reminders.data.model.Event
import com.weekplan.reminders.data.model.EventOccurrence
import com.weekplan.reminders.data.model.OccurrenceWithEvent
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class PlannerRowsTest {

    private val weekStart = LocalDate.of(2026, 10, 17) // Saturday

    private fun occurrence(
        id: Long,
        title: String,
        date: LocalDate = weekStart,
        start: LocalTime,
        end: LocalTime,
    ): OccurrenceWithEvent {
        val event = Event(
            id = id,
            title = title,
            startDate = date,
            startTime = start,
            endTime = end,
        )
        return OccurrenceWithEvent(
            event = event,
            occurrence = EventOccurrence(
                eventId = id,
                occurrenceDate = date,
                startDateTime = date.atTime(start),
                endDateTime = date.atTime(end),
            ),
        )
    }

    @Test
    fun `build loading returns 5 skeleton rows and null todayRowIndex`() {
        val state = PlannerRows.build(weekStart, weekStart, PlannerStatus.LOADING)
        assertEquals(PlannerStatus.LOADING, state.status)
        assertEquals(PlannerRows.SKELETON_COUNT, state.rows.size)
        assertTrue(state.rows.all { it is PlannerRow.Skeleton })
        assertNull(state.todayRowIndex)
    }

    @Test
    fun `build error returns single Error row`() {
        val state = PlannerRows.build(weekStart, weekStart, PlannerStatus.ERROR)
        assertEquals(PlannerStatus.ERROR, state.status)
        assertEquals(listOf(PlannerRow.Error), state.rows)
        assertNull(state.todayRowIndex)
    }

    @Test
    fun `build empty content adds WeekEmpty with today when today is in week and weekStart otherwise`() {
        val todayInWeek = LocalDate.of(2026, 10, 21)
        val inWeekState = PlannerRows.build(weekStart, todayInWeek, PlannerStatus.CONTENT)
        assertEquals(0, inWeekState.weekOffset)
        assertEquals(PlannerRow.WeekEmpty(todayInWeek), inWeekState.rows.first())
        // 1 WeekEmpty + 7 * (DayHeader + EmptyDay) = 15 rows
        assertEquals(15, inWeekState.rows.size)
        // WeekEmpty (0), Sat hdr (1), Sat empty (2), Sun (3,4), Mon (5,6), Tue (7,8), Wed hdr (9)
        assertEquals(9, inWeekState.todayRowIndex)

        val todayOutside = LocalDate.of(2026, 10, 12)
        val outWeekState = PlannerRows.build(weekStart, todayOutside, PlannerStatus.CONTENT)
        assertEquals(1, outWeekState.weekOffset)
        assertEquals(PlannerRow.WeekEmpty(weekStart), outWeekState.rows.first())
        assertNull(outWeekState.todayRowIndex)
    }

    @Test
    fun `build filters out-of-week occurrences and sorts stably within each day`() {
        val outOfWeek = occurrence(99L, "Outside", date = weekStart.minusDays(1), LocalTime.of(9, 0), LocalTime.of(10, 0))
        val b = occurrence(2L, "Beta", date = weekStart, LocalTime.of(9, 0), LocalTime.of(10, 0))
        val a = occurrence(3L, "alpha", date = weekStart, LocalTime.of(9, 0), LocalTime.of(10, 0))
        val shorter = occurrence(4L, "Short", date = weekStart, LocalTime.of(9, 0), LocalTime.of(9, 30))
        val earlier = occurrence(1L, "Early", date = weekStart, LocalTime.of(8, 0), LocalTime.of(9, 0))

        val state = PlannerRows.build(
            weekStart = weekStart,
            today = weekStart,
            status = PlannerStatus.CONTENT,
            occurrences = listOf(outOfWeek, b, a, shorter, earlier),
        )

        val saturdayEvents = state.rows.filterIsInstance<PlannerRow.Event>()
        assertEquals(listOf(1L, 4L, 3L, 2L), saturdayEvents.map { it.item.event.id })
        // Early (8-9) touches Short (9-9:30) so Early does not overlap; Short, alpha, Beta all start at 9:00 so they overlap.
        assertEquals(listOf(false, true, true, true), saturdayEvents.map { it.overlaps })
    }

    @Test
    fun `overlapping detects partial, nested, and chained overlaps while ignoring touching events`() {
        val touching = listOf(
            occurrence(1, "A", start = LocalTime.of(8, 0), end = LocalTime.of(9, 0)),
            occurrence(2, "B", start = LocalTime.of(9, 0), end = LocalTime.of(10, 0)),
            occurrence(3, "C", start = LocalTime.of(10, 0), end = LocalTime.of(11, 0)),
        )
        assertArrayEquals(booleanArrayOf(false, false, false), PlannerRows.overlapping(touching))

        val mixed = listOf(
            occurrence(1, "Outer", start = LocalTime.of(9, 0), end = LocalTime.of(12, 0)),
            occurrence(2, "Nested", start = LocalTime.of(9, 30), end = LocalTime.of(10, 0)),
            occurrence(3, "Partial", start = LocalTime.of(11, 0), end = LocalTime.of(13, 0)),
            occurrence(4, "Separate", start = LocalTime.of(13, 0), end = LocalTime.of(14, 0)),
        )
        assertArrayEquals(booleanArrayOf(true, true, true, false), PlannerRows.overlapping(mixed))
    }
}
