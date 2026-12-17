package com.weekplan.reminders.reminders

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class ReminderServiceTest {

    @Mock
    private lateinit var store: ReminderStore

    @Mock
    private lateinit var scheduler: ReminderScheduler

    @Mock
    private lateinit var notifications: ReminderNotifications

    private lateinit var closeable: AutoCloseable
    private var now: Instant = Instant.parse("2026-10-20T09:00:00Z")
    private lateinit var service: ReminderService

    private val utc = ZoneId.of("UTC")

    @Before
    fun setUp() {
        closeable = MockitoAnnotations.openMocks(this)
        service = ReminderService(store, scheduler, notifications) { now }
    }

    @After
    fun tearDown() {
        closeable.close()
    }

    private fun reminder(
        id: String = "1",
        startDate: LocalDate = LocalDate.of(2026, 10, 20),
        time: LocalTime = LocalTime.of(10, 0),
        offsetMinutes: Int = 15,
        frequency: RepeatFrequency = RepeatFrequency.ONCE,
    ) = Reminder(
        eventId = id,
        title = "Class",
        startDate = startDate,
        eventTime = time,
        offsetMinutes = offsetMinutes,
        frequency = frequency,
        zoneId = utc,
    )

    @Test
    fun `saveReminder schedules future occurrence when notifications enabled`() {
        val rem = reminder() // trigger at 09:45, now is 09:00
        whenever(notifications.enabled()).thenReturn(true)
        whenever(scheduler.schedule(any())).thenReturn(ScheduleStatus.EXACT)

        val status = service.saveReminder(rem)

        assertEquals(ScheduleStatus.EXACT, status)
        verify(notifications).cancel("1")
        verify(scheduler).cancel("1")
        verify(scheduler).schedule(any())
    }

    @Test
    fun `saveReminder returns NO_FUTURE_OCCURRENCE for past one-shot reminder`() {
        now = Instant.parse("2026-10-20T11:00:00Z")
        val status = service.saveReminder(reminder())

        assertEquals(ScheduleStatus.NO_FUTURE_OCCURRENCE, status)
        verify(scheduler, never()).schedule(any())
    }

    @Test
    fun `saveReminder returns NOTIFICATIONS_DISABLED when disabled`() {
        whenever(notifications.enabled()).thenReturn(false)

        val status = service.saveReminder(reminder())

        assertEquals(ScheduleStatus.NOTIFICATIONS_DISABLED, status)
        verify(scheduler, never()).schedule(any())
    }

    @Test
    fun `saveReminder notifies immediately when inside offset window and schedules next for daily`() {
        now = Instant.parse("2026-10-20T09:50:00Z") // triggerAt clamped to now (09:50 <= now)
        val daily = reminder(frequency = RepeatFrequency.DAILY)
        whenever(notifications.enabled()).thenReturn(true)
        whenever(notifications.show(any(), any())).thenReturn(true)
        whenever(scheduler.schedule(any())).thenReturn(ScheduleStatus.EXACT)

        val status = service.saveReminder(daily)

        assertEquals(ScheduleStatus.NOTIFIED, status)
        verify(notifications).show(any(), any())
        val savedCaptor = argumentCaptor<StoredReminder>()
        verify(store, times(4)).save(savedCaptor.capture())
        // Final scheduled record should have tomorrow's occurrence and today's lastNotifiedDate
        val lastSaved = savedCaptor.lastValue
        assertEquals(LocalDate.of(2026, 10, 20), lastSaved.lastNotifiedDate)
        assertEquals(Instant.parse("2026-10-21T09:45:00Z"), lastSaved.nextOccurrence?.triggerAt)
    }

    @Test
    fun `cancelReminder deletes from store and cancels scheduler and notifications`() {
        service.cancelReminder("9")

        verify(store).delete("9")
        verify(scheduler).cancel("9")
        verify(notifications).cancel("9")
    }

    @Test
    fun `deliver ignores mismatched alarmToken and delivers valid deliverable occurrence`() {
        val rem = reminder(frequency = RepeatFrequency.DAILY)
        val occ = ReminderOccurrence(
            eventAt = Instant.parse("2026-10-20T10:00:00Z"),
            triggerAt = Instant.parse("2026-10-20T09:45:00Z"),
        )
        val stored = StoredReminder(rem, alarmToken = "tok-1", nextOccurrence = occ)
        val afterNotify = stored.copy(nextOccurrence = null, lastNotifiedDate = LocalDate.of(2026, 10, 20))
        whenever(store.get("1")).thenReturn(stored, stored, afterNotify)
        whenever(notifications.enabled()).thenReturn(true)
        whenever(notifications.show(rem, occ)).thenReturn(true)
        whenever(scheduler.schedule(any())).thenReturn(ScheduleStatus.EXACT)

        now = Instant.parse("2026-10-20T09:45:00Z")

        service.deliver("1", "wrong-token")
        verify(notifications, never()).show(any(), any())

        service.deliver("1", "tok-1")
        verify(notifications).show(rem, occ)
        verify(scheduler).schedule(any())
    }

    @Test
    fun `restoreReminder notifies deliverable occurrence only when clock did not change`() {
        val rem = reminder()
        val occ = ReminderOccurrence(
            eventAt = Instant.parse("2026-10-20T10:00:00Z"),
            triggerAt = Instant.parse("2026-10-20T09:45:00Z"),
        )
        val stored = StoredReminder(rem, alarmToken = "tok-1", nextOccurrence = occ)
        val afterNotify = stored.copy(nextOccurrence = null, lastNotifiedDate = LocalDate.of(2026, 10, 20))
        whenever(store.get("1")).thenReturn(stored, stored, stored, afterNotify)
        whenever(notifications.enabled()).thenReturn(true)
        whenever(notifications.show(any(), any())).thenReturn(true)

        now = Instant.parse("2026-10-20T10:15:00Z") // past eventAt, still within 1h deliverable window

        service.restoreReminder(rem, clockChanged = true)
        verify(notifications, never()).show(any(), any())

        service.restoreReminder(rem, clockChanged = false)
        verify(notifications).show(rem, occ)
    }

    @Test
    fun `getReminder returns null when store has no entry`() {
        whenever(store.get("missing")).thenReturn(null)
        assertNull(service.getReminder("missing"))
    }
}
