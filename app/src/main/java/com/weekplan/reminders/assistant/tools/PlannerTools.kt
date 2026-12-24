package com.weekplan.reminders.assistant.tools

import com.weekplan.reminders.assistant.ActionConfirmer
import com.weekplan.reminders.assistant.PendingAction
import com.weekplan.reminders.assistant.PendingKind
import com.weekplan.reminders.assistant.llm.ToolCall
import com.weekplan.reminders.assistant.llm.ToolSpec
import com.weekplan.reminders.assistant.llm.enumParam
import com.weekplan.reminders.assistant.llm.integerParam
import com.weekplan.reminders.assistant.llm.objectSchema
import com.weekplan.reminders.assistant.llm.stringParam
import com.weekplan.reminders.data.model.Event
import com.weekplan.reminders.data.model.Frequency
import com.weekplan.reminders.data.model.RepeatRule
import com.weekplan.reminders.data.repository.EventRepository
import com.weekplan.reminders.planner.WeekMath
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * The schedule tools the model can call. Every tool returns JSON text; failures come back as
 * {"error": "..."} so the model can fix its arguments. Edits and deletes ask [confirmer] first.
 */
class PlannerTools(
    private val repository: EventRepository,
    private val confirmer: ActionConfirmer,
) {

    val specs: List<ToolSpec> = listOf(
        ToolSpec(
            name = "list_events",
            description = "Lists the user's events, including repeating ones, from one day to another (inclusive). " +
                "Use it for any question about what is planned, and to find an event_id before changing an event.",
            parameters = objectSchema(
                listOf("from_date"),
                "from_date" to stringParam("First day, format YYYY-MM-DD."),
                "to_date" to stringParam(
                    "Last day, format YYYY-MM-DD. Defaults to from_date. At most $MAX_RANGE_DAYS days after from_date.",
                ),
            ),
        ),
        ToolSpec(
            name = "find_free_time",
            description = "Finds the free gaps on one day, between events. Use it for 'am I free' or 'when can I' questions.",
            parameters = objectSchema(
                listOf("date"),
                "date" to stringParam("The day, format YYYY-MM-DD."),
                "min_minutes" to integerParam("Smallest gap worth reporting, in minutes. Default 30."),
                "day_start" to stringParam("Start of the window, 24-hour HH:mm. Default 08:00."),
                "day_end" to stringParam("End of the window, 24-hour HH:mm. Default 22:00."),
            ),
        ),
        ToolSpec(
            name = "create_event",
            description = "Adds a new event to the planner. It is saved immediately. The result lists any events it overlaps with.",
            parameters = objectSchema(
                listOf("title", "date", "start_time"),
                "title" to stringParam("Event title, exactly as the user wrote it. Max $TITLE_MAX characters."),
                "date" to stringParam("The day of the event, or its first day if it repeats. YYYY-MM-DD."),
                "start_time" to stringParam("Start, 24-hour HH:mm."),
                "end_time" to stringParam(
                    "End, 24-hour HH:mm, later than start_time on the same day. Default: one hour after the start.",
                ),
                "notes" to stringParam("Optional notes."),
                "reminder_minutes_before" to integerParam(
                    "Minutes before the start to remind the user. 0 = at the start, -1 = no reminder. " +
                        "Leave out to use the user's default.",
                ),
                "repeat" to enumParam("How the event repeats. Default none.", listOf("none", "daily", "weekly")),
                "weekdays" to stringParam("Required when repeat is weekly. Comma separated, for example MON,WED,FRI."),
            ),
        ),
        ToolSpec(
            name = "update_event",
            description = "Changes an existing event. Only pass the fields that change. The user must confirm first. " +
                "For a repeating event the change applies to every repeat. If you change start_time without end_time, " +
                "the event keeps its length.",
            parameters = objectSchema(
                listOf("event_id"),
                "event_id" to integerParam("The event_id from list_events. Never guess it."),
                "title" to stringParam("New title."),
                "date" to stringParam("New day (or new first day if it repeats). YYYY-MM-DD."),
                "start_time" to stringParam("New start, 24-hour HH:mm."),
                "end_time" to stringParam("New end, 24-hour HH:mm."),
                "notes" to stringParam("New notes. Empty text clears them."),
                "reminder_minutes_before" to integerParam("New reminder. 0 = at the start, -1 = no reminder."),
                "repeat" to enumParam("New repeat rule.", listOf("none", "daily", "weekly")),
                "weekdays" to stringParam("Weekdays for a weekly event, for example MON,WED."),
            ),
        ),
        ToolSpec(
            name = "delete_event",
            description = "Deletes an event. The user must confirm first. For a repeating event every repeat is deleted.",
            parameters = objectSchema(
                listOf("event_id"),
                "event_id" to integerParam("The event_id from list_events. Never guess it."),
            ),
        ),
    )

    suspend fun execute(call: ToolCall): String = try {
        val args = JSONObject(call.arguments)
        when (call.name) {
            "list_events" -> listEvents(args)
            "find_free_time" -> findFreeTime(args)
            "create_event" -> createEvent(args)
            "update_event" -> updateEvent(args)
            "delete_event" -> deleteEvent(args)
            else -> throw ToolInputException("Unknown tool: ${call.name}")
        }.toString()
    } catch (e: CancellationException) {
        throw e
    } catch (e: ToolInputException) {
        errorJson(e.message.orEmpty())
    } catch (e: JSONException) {
        errorJson("Arguments must be a JSON object.")
    } catch (e: Exception) {
        errorJson("The schedule could not be read or changed.")
    }

    // ---- Read tools -------------------------------------------------------------------------

    private suspend fun listEvents(args: JSONObject): JSONObject {
        val from = args.requiredDate("from_date")
        val to = args.date("to_date") ?: from
        if (to.isBefore(from)) throw ToolInputException("to_date is before from_date.")
        if (ChronoUnit.DAYS.between(from, to) > MAX_RANGE_DAYS) {
            throw ToolInputException("Range too long. Ask for at most $MAX_RANGE_DAYS days at a time.")
        }

        val all = repository.getOccurrences(from, to)
        val events = JSONArray()
        all.take(MAX_EVENTS).forEach { events.put(it.event.toJson(it.occurrence.occurrenceDate)) }
        return JSONObject()
            .put("count", all.size)
            .put("truncated", all.size > MAX_EVENTS)
            .put("events", events)
    }

    private suspend fun findFreeTime(args: JSONObject): JSONObject {
        val date = args.requiredDate("date")
        val minMinutes = (args.int("min_minutes") ?: 30).coerceIn(5, MINUTES_PER_DAY)
        val windowStart = args.time("day_start") ?: LocalTime.of(8, 0)
        val windowEnd = args.time("day_end") ?: LocalTime.of(22, 0)
        if (!windowStart.isBefore(windowEnd)) throw ToolInputException("day_start must be before day_end.")

        val startMin = windowStart.minuteOfDay()
        val endMin = windowEnd.minuteOfDay()

        val busy = repository.getOccurrences(date, date).map {
            val s = it.occurrence.startDateTime.toLocalTime().minuteOfDay()
            val e = it.occurrence.endDateTime.toLocalTime().minuteOfDay()
            // An end at or before the start means the event runs past midnight.
            s to (if (e > s) e else MINUTES_PER_DAY)
        }.sortedBy { it.first }

        val free = JSONArray()
        fun addGap(from: Int, to: Int) {
            if (to - from >= minMinutes) {
                free.put(
                    JSONObject().put("start", formatMinutes(from)).put("end", formatMinutes(to)).put("minutes", to - from),
                )
            }
        }

        var cursor = startMin
        for ((s, e) in busy) {
            if (cursor >= endMin) break
            if (e <= cursor) continue
            if (s > cursor) addGap(cursor, minOf(s, endMin))
            cursor = maxOf(cursor, e)
        }
        if (cursor < endMin) addGap(cursor, endMin)

        return JSONObject()
            .put("date", date.toString())
            .put("weekday", date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH))
            .put("window", "${formatMinutes(startMin)}-${formatMinutes(endMin)}")
            .put("events_that_day", busy.size)
            .put("free", free)
    }

    // ---- Write tools ------------------------------------------------------------------------

    private suspend fun createEvent(args: JSONObject): JSONObject {
        val start = args.requiredTime("start_time")
        val event = Event(
            title = args.requiredText("title"),
            startDate = args.requiredDate("date"),
            startTime = start,
            endTime = args.time("end_time") ?: defaultEnd(start),
            notes = args.text("notes").orEmpty(),
            // Same rule as the event form: no reminder given means the default from Settings.
            reminderOffsetMinutes = if (args.hasValue("reminder_minutes_before")) {
                args.reminderMinutes()
            } else {
                repository.getSettings().defaultReminderOffsetMinutes
            },
            repeatRule = parseRepeat(args, RepeatRule()),
        )
        validate(event)

        val saved = event.copy(id = repository.createEvent(event))
        return JSONObject()
            .put("status", "created")
            .put("event", saved.toJson())
            .put("overlaps_with", overlapsWith(saved))
    }

    private suspend fun updateEvent(args: JSONObject): JSONObject {
        val old = loadEvent(args)

        val newStart = args.time("start_time")
        val newEnd = args.time("end_time")
        val endTime = when {
            newEnd != null -> newEnd
            newStart != null -> {
                // Moving the start keeps the length, so "move it to 4" does what people expect.
                val shifted = newStart.plus(Duration.between(old.startTime, old.endTime))
                if (!shifted.isAfter(newStart)) {
                    throw ToolInputException("Keeping the same length would run past midnight. Pass end_time too.")
                }
                shifted
            }
            else -> old.endTime
        }

        val updated = old.copy(
            title = args.text("title")?.also {
                if (it.isEmpty()) throw ToolInputException("title cannot be empty.")
            } ?: old.title,
            startDate = args.date("date") ?: old.startDate,
            startTime = newStart ?: old.startTime,
            endTime = endTime,
            notes = args.text("notes") ?: old.notes,
            reminderOffsetMinutes = if (args.hasValue("reminder_minutes_before")) {
                args.reminderMinutes()
            } else {
                old.reminderOffsetMinutes
            },
            repeatRule = parseRepeat(args, old.repeatRule),
        )
        if (updated == old) throw ToolInputException("Nothing would change. Those values are already set.")
        validate(updated)

        val approved = confirmer.confirm(PendingAction(PendingKind.UPDATE, old.title, describeChanges(old, updated)))
        if (!approved) return declined()

        try {
            repository.updateEvent(updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalStateException) {
            throw ToolInputException("That event no longer exists.")
        }
        return JSONObject()
            .put("status", "updated")
            .put("event", updated.toJson())
            .put("overlaps_with", overlapsWith(updated))
    }

    private suspend fun deleteEvent(args: JSONObject): JSONObject {
        val event = loadEvent(args)

        val details = buildList {
            add("${event.startDate} ${timeRange(event)}")
            if (event.repeatRule.frequency != Frequency.NONE) {
                add("Repeats ${describeRepeat(event.repeatRule)}. Every repeat will be deleted.")
            }
        }
        if (!confirmer.confirm(PendingAction(PendingKind.DELETE, event.title, details))) return declined()

        try {
            repository.deleteEvent(event.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalStateException) {
            throw ToolInputException("That event no longer exists.")
        }
        return JSONObject()
            .put("status", "deleted")
            .put("event_id", event.id)
            .put("title", event.title)
    }

    private fun declined(): JSONObject = JSONObject()
        .put("status", "cancelled")
        .put("message", "The user declined this change. Nothing was changed.")

    private suspend fun loadEvent(args: JSONObject): Event {
        val id = args.long("event_id")
            ?: throw ToolInputException("event_id is required. Call list_events first to find it.")
        return repository.getEvent(id)
            ?: throw ToolInputException("No event with id $id. Call list_events to find the right one.")
    }

    /** Same rules as the event form, so the assistant cannot save what the form would reject. */
    private fun validate(event: Event) {
        if (event.title.isBlank()) throw ToolInputException("title is required.")
        if (event.title.length > TITLE_MAX) throw ToolInputException("title is too long (max $TITLE_MAX characters).")
        if (event.notes.length > NOTES_MAX) throw ToolInputException("notes are too long (max $NOTES_MAX characters).")
        if (!event.endTime.isAfter(event.startTime)) {
            throw ToolInputException("end_time must be after start_time on the same day. Events cannot run past midnight.")
        }
        event.reminderOffsetMinutes?.let {
            if (it !in 0..MAX_REMINDER_MINUTES) {
                throw ToolInputException("reminder_minutes_before must be between 0 and $MAX_REMINDER_MINUTES, or -1 for none.")
            }
        }
        if (event.repeatRule.frequency == Frequency.WEEKLY && event.repeatRule.weekdays.isEmpty()) {
            throw ToolInputException("weekdays is required for a weekly event, for example MON,WED.")
        }
    }

    private suspend fun overlapsWith(event: Event): JSONArray {
        val titles = JSONArray()
        repository.getOccurrences(event.startDate, event.startDate)
            .filter {
                it.event.id != event.id &&
                    it.occurrence.startDateTime.toLocalTime().isBefore(event.endTime) &&
                    it.occurrence.endDateTime.toLocalTime().isAfter(event.startTime)
            }
            .forEach { titles.put(it.event.title) }
        return titles
    }

    private fun parseRepeat(args: JSONObject, current: RepeatRule): RepeatRule {
        val frequencyText = args.text("repeat")
        val daysText = args.text("weekdays")
        if (frequencyText == null && daysText == null) return current

        val frequency = when (frequencyText?.lowercase(Locale.ENGLISH)) {
            null -> current.frequency
            "none" -> Frequency.NONE
            "daily" -> Frequency.DAILY
            "weekly" -> Frequency.WEEKLY
            else -> throw ToolInputException("repeat must be none, daily or weekly.")
        }
        if (daysText != null && frequency != Frequency.WEEKLY) {
            throw ToolInputException("weekdays only applies when repeat is weekly.")
        }
        val weekdays = when {
            frequency != Frequency.WEEKLY -> emptySet()
            daysText != null -> parseWeekdays(daysText)
            else -> current.weekdays
        }
        return RepeatRule(frequency, weekdays)
    }

    private fun parseWeekdays(text: String): Set<DayOfWeek> =
        text.split(',', ' ', ';').map { it.trim() }.filter { it.isNotEmpty() }.mapTo(linkedSetOf()) { token ->
            val prefix = token.uppercase(Locale.ENGLISH).take(3)
            DayOfWeek.values().firstOrNull { it.name.startsWith(prefix) }
                ?: throw ToolInputException("Unknown weekday \"$token\". Use SAT, SUN, MON, TUE, WED, THU, FRI.")
        }

    // ---- Describing events ------------------------------------------------------------------

    private fun defaultEnd(start: LocalTime): LocalTime =
        if (start.hour == 23) LocalTime.of(23, 59) else start.plusHours(1)

    private fun Event.toJson(date: LocalDate = startDate): JSONObject {
        val json = JSONObject()
            .put("event_id", id)
            .put("title", title)
            .put("date", date.toString())
            .put("weekday", date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH))
            .put("start", startTime.format(TIME))
            .put("end", endTime.format(TIME))
            .put("repeats", describeRepeat(repeatRule))
            .put("reminder_minutes_before", reminderOffsetMinutes ?: JSONObject.NULL)
        if (notes.isNotBlank()) json.put("notes", notes.take(200))
        return json
    }

    private fun describeRepeat(rule: RepeatRule): String = when (rule.frequency) {
        Frequency.NONE -> "none"
        Frequency.DAILY -> "daily"
        Frequency.WEEKLY ->
            if (rule.weekdays.isEmpty()) "weekly"
            else "weekly on " + rule.weekdays.sortedBy(WeekMath::weekdayOrder).joinToString(",") { it.name.take(3) }
    }

    private fun describeReminder(minutes: Int?): String = when (minutes) {
        null -> "none"
        0 -> "at start"
        else -> "$minutes min before"
    }

    private fun timeRange(event: Event): String = "${event.startTime.format(TIME)}–${event.endTime.format(TIME)}"

    private fun describeChanges(old: Event, new: Event): List<String> = buildList {
        if (old.title != new.title) add("Title: ${old.title} → ${new.title}")
        if (old.startDate != new.startDate) add("Date: ${old.startDate} → ${new.startDate}")
        if (old.startTime != new.startTime || old.endTime != new.endTime) {
            add("Time: ${timeRange(old)} → ${timeRange(new)}")
        }
        if (old.notes != new.notes) add("Notes: ${new.notes.take(60).ifEmpty { "(cleared)" }}")
        if (old.reminderOffsetMinutes != new.reminderOffsetMinutes) {
            add("Reminder: ${describeReminder(old.reminderOffsetMinutes)} → ${describeReminder(new.reminderOffsetMinutes)}")
        }
        if (old.repeatRule != new.repeatRule) {
            add("Repeat: ${describeRepeat(old.repeatRule)} → ${describeRepeat(new.repeatRule)}")
        }
        if (old.repeatRule.frequency != Frequency.NONE) add("Applies to every repeat of this event.")
    }

    // ---- Argument parsing -------------------------------------------------------------------

    private fun JSONObject.hasValue(key: String): Boolean = has(key) && !isNull(key)

    private fun JSONObject.text(key: String): String? = if (hasValue(key)) getString(key).trim() else null

    private fun JSONObject.requiredText(key: String): String =
        text(key)?.takeIf { it.isNotEmpty() } ?: throw ToolInputException("$key is required.")

    private fun JSONObject.int(key: String): Int? {
        if (!hasValue(key)) return null
        return try {
            getInt(key)
        } catch (e: JSONException) {
            throw ToolInputException("$key must be a whole number.")
        }
    }

    private fun JSONObject.long(key: String): Long? {
        if (!hasValue(key)) return null
        return try {
            getLong(key)
        } catch (e: JSONException) {
            throw ToolInputException("$key must be a whole number.")
        }
    }

    /** -1 (or any negative number) means "no reminder". */
    private fun JSONObject.reminderMinutes(): Int? = int("reminder_minutes_before")?.takeIf { it >= 0 }

    private fun JSONObject.date(key: String): LocalDate? {
        val text = text(key) ?: return null
        return try {
            LocalDate.parse(text)
        } catch (e: DateTimeParseException) {
            throw ToolInputException("$key must look like 2026-12-17, got \"$text\".")
        }
    }

    private fun JSONObject.requiredDate(key: String): LocalDate =
        date(key) ?: throw ToolInputException("$key is required (YYYY-MM-DD).")

    private fun JSONObject.time(key: String): LocalTime? {
        val text = text(key) ?: return null
        return try {
            LocalTime.parse(text, FLEXIBLE_TIME)
        } catch (e: DateTimeParseException) {
            throw ToolInputException("$key must look like 18:30, got \"$text\".")
        }
    }

    private fun JSONObject.requiredTime(key: String): LocalTime =
        time(key) ?: throw ToolInputException("$key is required (HH:mm, 24-hour).")

    private fun LocalTime.minuteOfDay(): Int = hour * 60 + minute

    private fun formatMinutes(minutes: Int): String = "%02d:%02d".format(minutes / 60, minutes % 60)

    private fun errorJson(message: String): String = JSONObject().put("error", message).toString()

    private class ToolInputException(message: String) : Exception(message)

    private companion object {
        const val MAX_RANGE_DAYS = 31L
        const val MAX_EVENTS = 50
        const val MINUTES_PER_DAY = 24 * 60

        // Keep in sync with res/values/integers.xml and the event form.
        const val TITLE_MAX = 100
        const val NOTES_MAX = 2000
        const val MAX_REMINDER_MINUTES = 10_080

        val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
        val FLEXIBLE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("H:mm")
    }
}