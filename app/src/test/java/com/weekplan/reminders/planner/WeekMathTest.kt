package com.weekplan.reminders.planner

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale

class WeekMathTest {

    @Test
    fun `weekStartOf returns Saturday for Saturday, midweek, Friday, and leap day`() {
        assertEquals(LocalDate.of(2026, 10, 17), WeekMath.weekStartOf(LocalDate.of(2026, 10, 17))) // Sat
        assertEquals(LocalDate.of(2026, 10, 17), WeekMath.weekStartOf(LocalDate.of(2026, 10, 21))) // Wed
        assertEquals(LocalDate.of(2026, 10, 17), WeekMath.weekStartOf(LocalDate.of(2026, 10, 23))) // Fri
        assertEquals(LocalDate.of(2024, 2, 24), WeekMath.weekStartOf(LocalDate.of(2024, 2, 29))) // Leap day (Thu)
    }

    @Test
    fun `weekdayOrder sorts Saturday through Friday`() {
        val sorted = DayOfWeek.values().sortedBy(WeekMath::weekdayOrder)
        assertEquals(
            listOf(
                DayOfWeek.SATURDAY,
                DayOfWeek.SUNDAY,
                DayOfWeek.MONDAY,
                DayOfWeek.TUESDAY,
                DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY,
                DayOfWeek.FRIDAY,
            ),
            sorted,
        )
    }

    @Test
    fun `weekDays returns 7 consecutive days starting at weekStart`() {
        val start = LocalDate.of(2026, 12, 26)
        val days = WeekMath.weekDays(start)
        assertEquals(7, days.size)
        assertEquals(start, days.first())
        assertEquals(LocalDate.of(2027, 1, 1), days.last())
    }

    @Test
    fun `weekOffset computes signed week difference including across year boundary`() {
        val today = LocalDate.of(2026, 12, 30) // Wed of week 2026-12-26
        assertEquals(0, WeekMath.weekOffset(LocalDate.of(2026, 12, 26), today))
        assertEquals(1, WeekMath.weekOffset(LocalDate.of(2027, 1, 2), today))
        assertEquals(-1, WeekMath.weekOffset(LocalDate.of(2026, 12, 19), today))
    }

    @Test
    fun `formatWeekRange formats same month, cross month, and cross year`() {
        assertEquals(
            "Oct 17 – 23, 2026",
            WeekMath.formatWeekRange(LocalDate.of(2026, 10, 17), Locale.US),
        )
        assertEquals(
            "Oct 31 – Nov 6, 2026",
            WeekMath.formatWeekRange(LocalDate.of(2026, 10, 31), Locale.US),
        )
        assertEquals(
            "Dec 26, 2026 – Jan 1, 2027",
            WeekMath.formatWeekRange(LocalDate.of(2026, 12, 26), Locale.US),
        )
    }
}
