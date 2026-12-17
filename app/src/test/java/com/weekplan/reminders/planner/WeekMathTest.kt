package com.weekplan.reminders.planner

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class WeekMathTest {

    @Test
    fun `weekStartOf returns Monday for Monday, midweek, Sunday, and leap day`() {
        assertEquals(LocalDate.of(2026, 10, 19), WeekMath.weekStartOf(LocalDate.of(2026, 10, 19))) // Mon
        assertEquals(LocalDate.of(2026, 10, 19), WeekMath.weekStartOf(LocalDate.of(2026, 10, 21))) // Wed
        assertEquals(LocalDate.of(2026, 10, 19), WeekMath.weekStartOf(LocalDate.of(2026, 10, 25))) // Sun
        assertEquals(LocalDate.of(2024, 2, 26), WeekMath.weekStartOf(LocalDate.of(2024, 2, 29))) // Leap day (Thu)
    }

    @Test
    fun `weekDays returns 7 consecutive days starting at weekStart`() {
        val start = LocalDate.of(2026, 12, 28)
        val days = WeekMath.weekDays(start)
        assertEquals(7, days.size)
        assertEquals(start, days.first())
        assertEquals(LocalDate.of(2027, 1, 3), days.last())
    }

    @Test
    fun `weekOffset computes signed week difference including across year boundary`() {
        val today = LocalDate.of(2026, 12, 30) // Wed of week 2026-12-28
        assertEquals(0, WeekMath.weekOffset(LocalDate.of(2026, 12, 28), today))
        assertEquals(1, WeekMath.weekOffset(LocalDate.of(2027, 1, 4), today))
        assertEquals(-1, WeekMath.weekOffset(LocalDate.of(2026, 12, 21), today))
    }

    @Test
    fun `formatWeekRange formats same month, cross month, and cross year`() {
        assertEquals(
            "Oct 19 – 25, 2026",
            WeekMath.formatWeekRange(LocalDate.of(2026, 10, 19), Locale.US),
        )
        assertEquals(
            "Oct 26 – Nov 1, 2026",
            WeekMath.formatWeekRange(LocalDate.of(2026, 10, 26), Locale.US),
        )
        assertEquals(
            "Dec 28, 2026 – Jan 3, 2027",
            WeekMath.formatWeekRange(LocalDate.of(2026, 12, 28), Locale.US),
        )
    }
}
