package com.weekplan.reminders.data.recurrence

import com.weekplan.reminders.data.model.Event
import com.weekplan.reminders.data.model.Frequency
import com.weekplan.reminders.data.model.RepeatRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

class RecurrenceTest {

    private fun event(
        id: Long = 1L,
        startDate: LocalDate = LocalDate.of(2026, 10, 19), // Monday
        startTime: LocalTime = LocalTime.of(9, 0),
        endTime: LocalTime = LocalTime.of(10, 0),
        repeatRule: RepeatRule = RepeatRule(),
    ) = Event(
        id = id,
        title = "Test",
        startDate = startDate,
        startTime = startTime,
        endTime = endTime,
        repeatRule = repeatRule,
    )

    @Test
    fun `expand returns empty list when to is before from`() {
        val ev = event(repeatRule = RepeatRule(Frequency.DAILY))
        val result = Recurrence.expand(
            ev,
            from = LocalDate.of(2026, 10, 25),
            to = LocalDate.of(2026, 10, 20),
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun `none frequency occurs only on startDate inside range`() {
        val start = LocalDate.of(2026, 10, 21)
        val ev = event(id = 7L, startDate = start, repeatRule = RepeatRule(Frequency.NONE))

        val inside = Recurrence.expand(ev, LocalDate.of(2026, 10, 19), LocalDate.of(2026, 10, 25))
        assertEquals(1, inside.size)
        assertEquals(7L, inside[0].eventId)
        assertEquals(start, inside[0].occurrenceDate)
        assertEquals(start.atTime(9, 0), inside[0].startDateTime)
        assertEquals(start.atTime(10, 0), inside[0].endDateTime)

        val onBoundaryFrom = Recurrence.expand(ev, start, LocalDate.of(2026, 10, 25))
        assertEquals(listOf(start), onBoundaryFrom.map { it.occurrenceDate })

        val onBoundaryTo = Recurrence.expand(ev, LocalDate.of(2026, 10, 19), start)
        assertEquals(listOf(start), onBoundaryTo.map { it.occurrenceDate })

        val outsideBefore = Recurrence.expand(ev, LocalDate.of(2026, 10, 22), LocalDate.of(2026, 10, 25))
        assertTrue(outsideBefore.isEmpty())

        val outsideAfter = Recurrence.expand(ev, LocalDate.of(2026, 10, 12), LocalDate.of(2026, 10, 18))
        assertTrue(outsideAfter.isEmpty())
    }

    @Test
    fun `daily frequency expands from max of from and startDate through to`() {
        val ev = event(
            startDate = LocalDate.of(2026, 10, 21),
            repeatRule = RepeatRule(Frequency.DAILY),
        )

        val midStart = Recurrence.expand(ev, LocalDate.of(2026, 10, 19), LocalDate.of(2026, 10, 23))
        assertEquals(
            listOf(
                LocalDate.of(2026, 10, 21),
                LocalDate.of(2026, 10, 22),
                LocalDate.of(2026, 10, 23),
            ),
            midStart.map { it.occurrenceDate },
        )

        val startedEarlier = Recurrence.expand(ev, LocalDate.of(2026, 10, 24), LocalDate.of(2026, 10, 25))
        assertEquals(
            listOf(LocalDate.of(2026, 10, 24), LocalDate.of(2026, 10, 25)),
            startedEarlier.map { it.occurrenceDate },
        )

        val startsAfterRange = Recurrence.expand(ev, LocalDate.of(2026, 10, 18), LocalDate.of(2026, 10, 20))
        assertTrue(startsAfterRange.isEmpty())
    }

    @Test
    fun `weekly with empty weekdays falls back to startDate dayOfWeek`() {
        val wednesday = LocalDate.of(2026, 10, 21)
        val ev = event(startDate = wednesday, repeatRule = RepeatRule(Frequency.WEEKLY))

        val result = Recurrence.expand(ev, LocalDate.of(2026, 10, 19), LocalDate.of(2026, 11, 1))
        assertEquals(
            listOf(
                LocalDate.of(2026, 10, 21),
                LocalDate.of(2026, 10, 28),
            ),
            result.map { it.occurrenceDate },
        )
    }

    @Test
    fun `weekly with explicit weekdays matches selected days on or after startDate`() {
        val wednesday = LocalDate.of(2026, 10, 21)
        val ev = event(
            startDate = wednesday,
            repeatRule = RepeatRule(
                Frequency.WEEKLY,
                setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
            ),
        )

        // Monday Oct 19 is skipped because startDate is Wednesday Oct 21.
        val result = Recurrence.expand(ev, LocalDate.of(2026, 10, 19), LocalDate.of(2026, 10, 28))
        assertEquals(
            listOf(
                LocalDate.of(2026, 10, 21),
                LocalDate.of(2026, 10, 23),
                LocalDate.of(2026, 10, 26),
                LocalDate.of(2026, 10, 28),
            ),
            result.map { it.occurrenceDate },
        )
    }
}
