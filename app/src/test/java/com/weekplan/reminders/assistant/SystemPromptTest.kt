package com.weekplan.reminders.assistant

import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class SystemPromptTest {

    @Test
    fun `build injects current date, time, timezone, and 14-day calendar across year boundary`() {
        val now = ZonedDateTime.of(2026, 12, 30, 14, 5, 0, 0, ZoneId.of("Africa/Cairo"))
        val prompt = SystemPrompt.build(now)

        assertTrue(prompt.contains("Wednesday 2026-12-30, 14:05 (24-hour clock)."))
        assertTrue(prompt.contains("The user's timezone is Africa/Cairo."))
        assertTrue(prompt.contains("Wed 2026-12-30 (today)"))
        assertTrue(prompt.contains("Thu 2026-12-31 (tomorrow)"))
        assertTrue(prompt.contains("Fri 2027-01-01"))
        assertTrue(prompt.contains("Tue 2027-01-12"))
    }

    @Test
    fun `build supports English and Arabic script and forbids Franco replies`() {
        val now = ZonedDateTime.of(2026, 12, 24, 9, 0, 0, 0, ZoneId.of("Africa/Cairo"))
        val prompt = SystemPrompt.build(now)

        assertTrue(prompt.contains("Weeks run Saturday to Friday."))
        assertTrue(prompt.contains("English and Arabic"))
        assertTrue(prompt.contains("Never reply in Franco"))
        assertTrue(prompt.contains("بكرة"))
        assertTrue(prompt.contains("ASCII digits (0-9)"))
        assertTrue(prompt.contains("SAT,SUN,MON,TUE,WED,THU,FRI"))
    }

    @Test
    fun `build labels weeks and enforces verbatim earliest upcoming date rules`() {
        val now = ZonedDateTime.of(2026, 12, 24, 8, 50, 0, 0, ZoneId.of("Africa/Cairo"))
        val prompt = SystemPrompt.build(now)

        assertTrue(prompt.contains("Thu 2026-12-24 (today)"))
        assertTrue(prompt.contains("Fri 2026-12-25 (tomorrow)"))
        assertTrue(prompt.contains("Sat 2026-12-26 (next week)"))
        assertTrue(prompt.contains("Tue 2026-12-29 (next week)"))
        assertTrue(prompt.contains("Fri 2027-01-01 (next week)"))
        assertTrue(prompt.contains("Sat 2027-01-02 (in 2 weeks)"))
        assertTrue(prompt.contains("Tue 2027-01-05 (in 2 weeks)"))
        assertTrue(prompt.contains("copy the exact YYYY-MM-DD date verbatim"))
        assertTrue(prompt.contains("earliest upcoming date for that weekday"))
        assertTrue(prompt.contains("Never state a different date than the tool result returned"))
    }
}
