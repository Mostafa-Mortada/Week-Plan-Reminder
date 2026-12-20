package com.weekplan.reminders.planner

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import com.weekplan.reminders.data.AppGraph
import java.time.DayOfWeek
import java.time.LocalDate
import kotlinx.coroutines.runBlocking

/** Shares read-only weekly event occurrences with the separately installed Flutter app. */
class PlannerWeekProvider : ContentProvider() {
    override fun onCreate() = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor {
        val path = uri.pathSegments
        require(path.size == 2 && path.first() == "weeks") { "Expected /weeks/<Monday>" }
        val start = LocalDate.parse(path[1])
        require(start.dayOfWeek == DayOfWeek.MONDAY) { "The week must start on Monday" }

        val occurrences = runBlocking {
            AppGraph.eventRepository.getOccurrences(start, start.plusDays(6))
        }
        return MatrixCursor(
            arrayOf("eventId", "title", "occurrenceDate", "startDateTime", "endDateTime"),
            occurrences.size,
        ).apply {
            for ((event, occurrence) in occurrences) {
                newRow()
                    .add(occurrence.eventId)
                    .add(event.title)
                    .add(occurrence.occurrenceDate.toString())
                    .add(occurrence.startDateTime.toString())
                    .add(occurrence.endDateTime.toString())
            }
        }
    }

    override fun getType(uri: Uri) = "vnd.android.cursor.dir/vnd.com.weekplan.reminders.occurrence"

    override fun insert(uri: Uri, values: ContentValues?): Uri =
        throw UnsupportedOperationException("Planner events are read-only")

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("Planner events are read-only")

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("Planner events are read-only")
}
