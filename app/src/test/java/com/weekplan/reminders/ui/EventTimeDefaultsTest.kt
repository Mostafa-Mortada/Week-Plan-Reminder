package com.weekplan.reminders.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class EventTimeDefaultsTest {

    @Test
    fun `nextHour rounds up to next whole hour for standard daytime`() {
        val now = LocalDateTime.of(2026, 10, 20, 10, 25)
        val today = now.toLocalDate()
        val result = EventTimeDefaults.nextHour(now, requestedDate = today)

        assertEquals(today, result.date)
        assertEquals(LocalTime.of(11, 0), result.start)
        assertEquals(LocalTime.of(12, 0), result.end)
    }

    @Test
    fun `nextHour caps end time at 23 59 when start is 23 00`() {
        val now = LocalDateTime.of(2026, 10, 20, 22, 15)
        val today = now.toLocalDate()
        val result = EventTimeDefaults.nextHour(now, requestedDate = today)

        assertEquals(today, result.date)
        assertEquals(LocalTime.of(23, 0), result.start)
        assertEquals(LocalTime.of(23, 59), result.end)
    }

    @Test
    fun `nextHour rolls date forward after 23 00 only when requestedDate is today`() {
        val now = LocalDateTime.of(2026, 10, 20, 23, 30)
        val today = now.toLocalDate()
        val explicitFuture = LocalDate.of(2026, 10, 25)

        val rolledToday = EventTimeDefaults.nextHour(now, requestedDate = today)
        assertEquals(LocalDate.of(2026, 10, 21), rolledToday.date)
        assertEquals(LocalTime.of(0, 0), rolledToday.start)
        assertEquals(LocalTime.of(1, 0), rolledToday.end)

        val keptExplicit = EventTimeDefaults.nextHour(now, requestedDate = explicitFuture)
        assertEquals(explicitFuture, keptExplicit.date)
        assertEquals(LocalTime.of(0, 0), keptExplicit.start)
        assertEquals(LocalTime.of(1, 0), keptExplicit.end)
    }
}
