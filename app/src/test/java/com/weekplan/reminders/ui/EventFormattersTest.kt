package com.weekplan.reminders.ui

import android.content.Context
import com.weekplan.reminders.R
import com.weekplan.reminders.data.model.Event
import com.weekplan.reminders.data.model.Frequency
import com.weekplan.reminders.data.model.RepeatRule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.whenever
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

class EventFormattersTest {

    @Mock
    private lateinit var context: Context

    private lateinit var closeable: AutoCloseable

    @Before
    fun setUp() {
        closeable = MockitoAnnotations.openMocks(this)
        whenever(context.getString(R.string.planner_repeat_daily)).thenReturn("↻ Daily")
        whenever(context.getString(R.string.planner_repeat_weekly)).thenReturn("↻ Weekly")
        whenever(context.getString(eq(R.string.planner_repeat_days), any())).thenAnswer { inv ->
            "↻ ${inv.getArgument<String>(1)}"
        }
        whenever(context.getString(R.string.planner_reminder_at_start)).thenReturn("Reminder: at start")
        whenever(context.getString(eq(R.string.planner_reminder_before), any())).thenAnswer { inv ->
            "Reminder: ${inv.getArgument<Int>(1)} min before"
        }
    }

    @After
    fun tearDown() {
        closeable.close()
    }

    private fun event(
        repeatRule: RepeatRule = RepeatRule(),
        reminderOffsetMinutes: Int? = null,
    ) = Event(
        id = 1L,
        title = "Task",
        startDate = LocalDate.of(2026, 10, 19),
        startTime = LocalTime.of(9, 0),
        endTime = LocalTime.of(10, 0),
        reminderOffsetMinutes = reminderOffsetMinutes,
        repeatRule = repeatRule,
    )

    @Test
    fun `formatMeta returns empty when neither repeat nor reminder is set`() {
        assertEquals("", EventFormatters.formatMeta(context, event(), Locale.US))
    }

    @Test
    fun `formatMeta formats daily repeat and minutes-before reminder`() {
        val ev = event(RepeatRule(Frequency.DAILY), reminderOffsetMinutes = 15)
        assertEquals("↻ Daily · Reminder: 15 min before", ev.formatMeta(context, Locale.US))
    }

    @Test
    fun `formatMeta formats weekly without weekdays and reminder at start`() {
        val ev = event(RepeatRule(Frequency.WEEKLY), reminderOffsetMinutes = 0)
        assertEquals("↻ Weekly · Reminder: at start", ev.formatMeta(context, Locale.US))
    }

    @Test
    fun `formatMeta sorts selected weekdays Saturday to Friday`() {
        val ev = event(
            RepeatRule(
                Frequency.WEEKLY,
                setOf(DayOfWeek.FRIDAY, DayOfWeek.MONDAY, DayOfWeek.SATURDAY, DayOfWeek.WEDNESDAY),
            ),
        )
        assertEquals("↻ Sat, Mon, Wed, Fri", ev.formatMeta(context, Locale.US))
    }
}
