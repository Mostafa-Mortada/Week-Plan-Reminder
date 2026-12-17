package com.weekplan.reminders.data.database

import com.weekplan.reminders.data.model.ChatRole
import com.weekplan.reminders.data.model.Frequency
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

class ConvertersTest {

    private val converters = Converters()

    @Test
    fun `localDate round-trip and null handling`() {
        val date = LocalDate.of(2026, 12, 16)
        assertEquals("2026-12-16", converters.localDateToString(date))
        assertEquals(date, converters.stringToLocalDate("2026-12-16"))
        assertNull(converters.localDateToString(null))
        assertNull(converters.stringToLocalDate(null))
    }

    @Test
    fun `localTime round-trip and null handling`() {
        val time = LocalTime.of(14, 5, 30)
        assertEquals("14:05:30", converters.localTimeToString(time))
        assertEquals(time, converters.stringToLocalTime("14:05:30"))
        assertNull(converters.localTimeToString(null))
        assertNull(converters.stringToLocalTime(null))
    }

    @Test
    fun `frequency round-trip including legacy ONCE alias`() {
        assertEquals("NONE", converters.frequencyToString(Frequency.NONE))
        assertEquals("DAILY", converters.frequencyToString(Frequency.DAILY))
        assertEquals("WEEKLY", converters.frequencyToString(Frequency.WEEKLY))
        assertNull(converters.frequencyToString(null))

        assertEquals(Frequency.NONE, converters.stringToFrequency("NONE"))
        assertEquals(Frequency.NONE, converters.stringToFrequency("ONCE"))
        assertEquals(Frequency.DAILY, converters.stringToFrequency("DAILY"))
        assertEquals(Frequency.WEEKLY, converters.stringToFrequency("WEEKLY"))
        assertNull(converters.stringToFrequency(null))
    }

    @Test
    fun `weekdays stores sorted weekday names and handles empty and null`() {
        val input = linkedSetOf(DayOfWeek.FRIDAY, DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)
        val encoded = converters.weekdaysToString(input)
        assertEquals("MONDAY,WEDNESDAY,FRIDAY", encoded)
        assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY), converters.stringToWeekdays(encoded))

        assertEquals("", converters.weekdaysToString(emptySet()))
        assertEquals(emptySet<DayOfWeek>(), converters.stringToWeekdays(""))
        assertNull(converters.weekdaysToString(null))
        assertNull(converters.stringToWeekdays(null))
    }

    @Test
    fun `chatRole round-trip and null handling`() {
        assertEquals("USER", converters.chatRoleToString(ChatRole.USER))
        assertEquals("ASSISTANT", converters.chatRoleToString(ChatRole.ASSISTANT))
        assertNull(converters.chatRoleToString(null))

        assertEquals(ChatRole.USER, converters.stringToChatRole("USER"))
        assertEquals(ChatRole.ASSISTANT, converters.stringToChatRole("ASSISTANT"))
        assertNull(converters.stringToChatRole(null))
    }
}
