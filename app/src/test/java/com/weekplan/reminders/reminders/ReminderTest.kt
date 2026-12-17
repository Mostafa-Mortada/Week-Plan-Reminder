package com.weekplan.reminders.reminders

import com.weekplan.reminders.data.model.Event
import com.weekplan.reminders.data.model.Frequency
import com.weekplan.reminders.data.model.RepeatRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class ReminderTest {

    private val utc = ZoneId.of("UTC")

    @Test(expected = IllegalArgumentException::class)
    fun `init rejects blank eventId`() {
        Reminder("   ", "Title", LocalDate.of(2026, 10, 19), LocalTime.of(9, 0))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `init rejects blank title`() {
        Reminder("1", " ", LocalDate.of(2026, 10, 19), LocalTime.of(9, 0))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `init rejects negative offset`() {
        Reminder("1", "Title", LocalDate.of(2026, 10, 19), LocalTime.of(9, 0), offsetMinutes = -1)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `init rejects offset above 7 days`() {
        Reminder("1", "Title", LocalDate.of(2026, 10, 19), LocalTime.of(9, 0), offsetMinutes = 10_081)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `init rejects sub-second nanos`() {
        Reminder("1", "Title", LocalDate.of(2026, 10, 19), LocalTime.of(9, 0, 0, 500))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `init rejects SELECTED_WEEKDAYS with empty weekdays`() {
        Reminder(
            "1",
            "Title",
            LocalDate.of(2026, 10, 19),
            LocalTime.of(9, 0),
            frequency = RepeatFrequency.SELECTED_WEEKDAYS,
            weekdays = emptySet(),
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `init rejects non-SELECTED_WEEKDAYS with non-empty weekdays`() {
        Reminder(
            "1",
            "Title",
            LocalDate.of(2026, 10, 19),
            LocalTime.of(9, 0),
            frequency = RepeatFrequency.WEEKLY,
            weekdays = setOf(DayOfWeek.MONDAY),
        )
    }

    @Test
    fun `nextOccurrence for ONCE handles future, offset clamping, past, and lastNotifiedDate`() {
        val reminder = Reminder(
            eventId = "1",
            title = "Meeting",
            startDate = LocalDate.of(2026, 10, 20),
            eventTime = LocalTime.of(10, 0),
            offsetMinutes = 30,
            frequency = RepeatFrequency.ONCE,
            zoneId = utc,
        )

        val early = Instant.parse("2026-10-20T09:00:00Z")
        val earlyOcc = reminder.nextOccurrence(after = early)
        assertEquals(
            ReminderOccurrence(
                eventAt = Instant.parse("2026-10-20T10:00:00Z"),
                triggerAt = Instant.parse("2026-10-20T09:30:00Z"),
            ),
            earlyOcc,
        )

        // Already inside offset window -> triggerAt clamped to `after`
        val insideOffset = Instant.parse("2026-10-20T09:45:00Z")
        val clampedOcc = reminder.nextOccurrence(after = insideOffset)
        assertEquals(insideOffset, clampedOcc?.triggerAt)

        // Event already started -> null
        assertNull(reminder.nextOccurrence(after = Instant.parse("2026-10-20T10:00:00Z")))

        // Already notified for startDate -> null
        assertNull(reminder.nextOccurrence(after = early, lastNotifiedDate = LocalDate.of(2026, 10, 20)))
    }

    @Test
    fun `nextOccurrence for DAILY advances past already-started day and lastNotifiedDate`() {
        val reminder = Reminder(
            eventId = "2",
            title = "Standup",
            startDate = LocalDate.of(2026, 10, 18),
            eventTime = LocalTime.of(9, 0),
            offsetMinutes = 15,
            frequency = RepeatFrequency.DAILY,
            zoneId = utc,
        )

        val afterTodayEvent = Instant.parse("2026-10-20T09:30:00Z")
        val occ = reminder.nextOccurrence(after = afterTodayEvent)
        assertEquals(Instant.parse("2026-10-21T09:00:00Z"), occ?.eventAt)
        assertEquals(Instant.parse("2026-10-21T08:45:00Z"), occ?.triggerAt)

        val skipNotified = reminder.nextOccurrence(
            after = Instant.parse("2026-10-20T08:00:00Z"),
            lastNotifiedDate = LocalDate.of(2026, 10, 20),
        )
        assertEquals(Instant.parse("2026-10-21T09:00:00Z"), skipNotified?.eventAt)
    }

    @Test
    fun `nextOccurrence for WEEKLY and SELECTED_WEEKDAYS picks next matching weekday`() {
        val weekly = Reminder(
            eventId = "3",
            title = "Weekly",
            startDate = LocalDate.of(2026, 10, 19), // Monday
            eventTime = LocalTime.of(10, 0),
            frequency = RepeatFrequency.WEEKLY,
            zoneId = utc,
        )
        val afterMon = Instant.parse("2026-10-19T11:00:00Z")
        assertEquals(Instant.parse("2026-10-26T10:00:00Z"), weekly.nextOccurrence(afterMon)?.eventAt)

        val selected = Reminder(
            eventId = "4",
            title = "Gym",
            startDate = LocalDate.of(2026, 10, 19), // Monday
            eventTime = LocalTime.of(18, 0),
            frequency = RepeatFrequency.SELECTED_WEEKDAYS,
            weekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY),
            zoneId = utc,
        )
        // Tuesday -> Friday Oct 23
        assertEquals(
            Instant.parse("2026-10-23T18:00:00Z"),
            selected.nextOccurrence(Instant.parse("2026-10-20T12:00:00Z"))?.eventAt,
        )
        // Saturday -> wraps to Monday Oct 26
        assertEquals(
            Instant.parse("2026-10-26T18:00:00Z"),
            selected.nextOccurrence(Instant.parse("2026-10-24T12:00:00Z"))?.eventAt,
        )
    }

    @Test
    fun `isDeliverableAt enforces triggerAt lower bound and 1-hour upper bound`() {
        val occ = ReminderOccurrence(
            eventAt = Instant.parse("2026-10-20T10:00:00Z"),
            triggerAt = Instant.parse("2026-10-20T09:45:00Z"),
        )

        assertFalse(occ.isDeliverableAt(Instant.parse("2026-10-20T09:44:59Z")))
        assertTrue(occ.isDeliverableAt(Instant.parse("2026-10-20T09:45:00Z")))
        assertTrue(occ.isDeliverableAt(Instant.parse("2026-10-20T10:59:59Z")))
        assertFalse(occ.isDeliverableAt(Instant.parse("2026-10-20T11:00:00Z")))
    }

    @Test
    fun `Event toReminder maps frequencies, strips nanos, and rejects invalid reminders`() {
        val base = Event(
            id = 42L,
            title = "Focus",
            startDate = LocalDate.of(2026, 10, 19),
            startTime = LocalTime.of(9, 30, 0, 999),
            endTime = LocalTime.of(10, 30),
            reminderOffsetMinutes = 10,
        )

        assertNull(base.copy(reminderOffsetMinutes = null).toReminder())
        assertNull(base.copy(title = "  ").toReminder())
        assertNull(base.copy(reminderOffsetMinutes = -1).toReminder())
        assertNull(base.copy(reminderOffsetMinutes = 10_081).toReminder())

        val once = base.toReminder()
        assertNotNull(once)
        assertEquals("42", once!!.eventId)
        assertEquals(LocalTime.of(9, 30, 0, 0), once.eventTime)
        assertEquals(RepeatFrequency.ONCE, once.frequency)

        val daily = base.copy(repeatRule = RepeatRule(Frequency.DAILY)).toReminder()
        assertEquals(RepeatFrequency.DAILY, daily?.frequency)

        val weekly = base.copy(repeatRule = RepeatRule(Frequency.WEEKLY)).toReminder()
        assertEquals(RepeatFrequency.WEEKLY, weekly?.frequency)
        assertTrue(weekly?.weekdays?.isEmpty() == true)

        val days = setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY)
        val selected = base.copy(repeatRule = RepeatRule(Frequency.WEEKLY, days)).toReminder()
        assertEquals(RepeatFrequency.SELECTED_WEEKDAYS, selected?.frequency)
        assertEquals(days, selected?.weekdays)
    }
}
