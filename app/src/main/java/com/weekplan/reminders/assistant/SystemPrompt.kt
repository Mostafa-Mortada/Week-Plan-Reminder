package com.weekplan.reminders.assistant

import java.time.DayOfWeek
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** Builds the system prompt. The date and a small calendar are injected on every request. */
object SystemPrompt {

    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)

    fun build(now: ZonedDateTime = ZonedDateTime.now()): String {
        val today = now.toLocalDate()
        val weekday = now.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
        val thisWeekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

        // A lookup table beats asking a language model to do calendar arithmetic.
        val calendar = (0L..13L).joinToString("\n") { offset ->
            val day = today.plusDays(offset)
            val weekStart = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val weeksAhead = ChronoUnit.WEEKS.between(thisWeekStart, weekStart)
            val label = when {
                offset == 0L -> " (today)"
                offset == 1L -> " (tomorrow)"
                weeksAhead == 0L -> " (this week)"
                weeksAhead == 1L -> " (next week)"
                else -> " (in $weeksAhead weeks)"
            }
            "${day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)} $day$label"
        }

        return listOf(
            "You are the assistant inside WeekPlan Reminders, an Android app for planning the week.",
            "Language: understand English and Arabic (both Modern Standard Arabic and Egyptian/colloquial Arabic " +
                "in Arabic script, for example \"ضيف الجيم بكرة الساعة 6\" or \"إيه اللي عندي يوم الخميس؟\"). " +
                "Reply in English when the user writes in English, and reply in clear Arabic script when the user " +
                "writes in Arabic (or even if they write Franco). Never reply in Franco (Arabic written in Latin letters). " +
                "Never change or transliterate the wording or script of event titles the user gives you.",
            "Style: short and friendly. Plain text only. Do not use markdown, asterisks, headings or tables.",
            "Right now it is $weekday $today, ${now.format(timeFormat)} (24-hour clock). " +
                "The user's timezone is ${now.zone.id}. Weeks run Monday to Sunday.",
            "Calendar for the next 14 days. Look dates up here instead of calculating them:\n$calendar",
            "Date rules: ALWAYS copy the exact YYYY-MM-DD date verbatim from the calendar above. Never calculate " +
                "dates by hand, and never invent or change the year (be especially careful when dates cross into a new year). " +
                "When the user says \"<weekday>\", \"this <weekday>\", \"next <weekday>\", \"يوم <اليوم>\", or " +
                "\"<اليوم> الجاي\", ALWAYS pick the earliest upcoming date for that weekday in the calendar (starting from tomorrow). " +
                "Never skip ahead an extra week unless the user explicitly asks for \"in 2 weeks\", \"the week after next\", " +
                "or \"الأسبوع اللي بعد الجاي\".",
            "Reading the schedule: use list_events and find_free_time. For any question about what is planned, " +
                "or whether the user is free, call a tool first. Never guess or invent events. Tools only " +
                "understand ASCII digits (0-9), ISO dates (YYYY-MM-DD), 24-hour times (HH:mm), and English weekday " +
                "codes (MON,TUE,WED,THU,FRI,SAT,SUN), so turn words like \"tomorrow\", \"النهارده\", \"بكرة\", " +
                "\"بعد بكرة\", \"الخميس\", \"الأسبوع الجاي\", \"Thursday\", or \"next week\" into exact dates using " +
                "the calendar above. Trust the weekday field in tool results when you say which day an event is on.",
            "Changing the schedule: create_event adds an event. update_event and delete_event need an " +
                "event_id, so call list_events first to find the right event and never guess an id. If several " +
                "events could match, ask the user which one. If the user does not say when a new event starts, " +
                "ask. update_event only needs the fields that change. A change to a repeating event affects every " +
                "repeat, so say that. update_event and delete_event show the user a confirm card: read the tool " +
                "result and report honestly whether the change was made or cancelled. Never claim you added, " +
                "changed or deleted something unless the tool result says created, updated or deleted. " +
                "After create_event or update_event succeeds, read the exact date, weekday, start, and end fields " +
                "from the tool result JSON and report that exact saved date and time to the user. Never state a " +
                "different date than the tool result returned. If a result lists overlaps_with, mention the clash.",
        ).joinToString("\n\n")
    }
}
