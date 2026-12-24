package com.weekplan.reminders.planner

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.lifecycle.lifecycleScope
import com.weekplan.reminders.data.AppGraph
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeParseException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class WeekOverviewActivity : FlutterActivity() {
    private var channel: MethodChannel? = null

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        channel = MethodChannel(flutterEngine.dartExecutor.binaryMessenger, CHANNEL).apply {
            setMethodCallHandler { call, result ->
                if (call.method != "loadWeek") {
                    result.notImplemented()
                    return@setMethodCallHandler
                }

                val weekStart = call.argument<String>("weekStart")?.let { raw ->
                    try {
                        LocalDate.parse(raw).takeIf { it.dayOfWeek == DayOfWeek.SATURDAY }
                    } catch (_: DateTimeParseException) {
                        null
                    }
                }
                if (weekStart == null) {
                    result.error("INVALID_WEEK", "No valid week was selected.", null)
                    return@setMethodCallHandler
                }

                lifecycleScope.launch {
                    try {
                        result.success(loadWeek(weekStart))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed to load the selected week", e)
                        result.error("WEEK_LOAD_FAILED", "Could not load the selected week.", null)
                    }
                }
            }
        }
    }

    override fun cleanUpFlutterEngine(flutterEngine: FlutterEngine) {
        channel?.setMethodCallHandler(null)
        channel = null
        super.cleanUpFlutterEngine(flutterEngine)
    }

    private suspend fun loadWeek(weekStart: LocalDate): List<Map<String, Any>> =
        withContext(Dispatchers.Default) {
            val occurrences = AppGraph.eventRepository.getOccurrences(weekStart, weekStart.plusDays(6))
            occurrences.map { (event, occurrence) ->
                mapOf(
                    "eventId" to occurrence.eventId,
                    "title" to event.title,
                    "occurrenceDate" to occurrence.occurrenceDate.toString(),
                    "startDateTime" to occurrence.startDateTime.toString(),
                    "endDateTime" to occurrence.endDateTime.toString(),
                )
            }
        }

    companion object {
        private const val TAG = "WeekOverviewActivity"
        private const val CHANNEL = "com.weekplan.reminders/week_overview"

        fun intent(context: Context, weekStart: LocalDate): Intent =
            Intent(context, WeekOverviewActivity::class.java)
                .putExtra("route", weekStart.toString())
    }
}
