package com.weekplan.flutter_week_overview

import android.net.Uri
import android.util.Log
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import io.flutter.plugin.common.StandardMethodCodec

class MainActivity : FlutterActivity() {
    private lateinit var plannerChannel: MethodChannel

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        val messenger = flutterEngine.dartExecutor.binaryMessenger
        plannerChannel = MethodChannel(
            messenger,
            "com.weekplan.reminders/week_overview",
            StandardMethodCodec.INSTANCE,
            messenger.makeBackgroundTaskQueue(),
        )
        plannerChannel.setMethodCallHandler { call, result ->
            when (call.method) {
                "loadWeek" -> loadWeek(call.argument<String>("weekStart"), result)
                else -> result.notImplemented()
            }
        }
    }

    override fun cleanUpFlutterEngine(flutterEngine: FlutterEngine) {
        plannerChannel.setMethodCallHandler(null)
        super.cleanUpFlutterEngine(flutterEngine)
    }

    private fun loadWeek(weekStart: String?, result: MethodChannel.Result) {
        if (weekStart == null) {
            result.error("INVALID_WEEK", "Select a week and try again.", null)
            return
        }
        val provider = packageManager.resolveContentProvider(PLANNER_AUTHORITY, 0)
        if (provider?.packageName != "com.weekplan.reminders") {
            result.error("PLANNER_UNAVAILABLE", "Install or update Week Plan Reminder to see your events.", null)
            return
        }

        val uri = Uri.Builder()
            .scheme("content")
            .authority(PLANNER_AUTHORITY)
            .appendPath("weeks")
            .appendPath(weekStart)
            .build()
        try {
            val occurrences = contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val id = cursor.getColumnIndexOrThrow("eventId")
                val title = cursor.getColumnIndexOrThrow("title")
                val date = cursor.getColumnIndexOrThrow("occurrenceDate")
                val start = cursor.getColumnIndexOrThrow("startDateTime")
                val end = cursor.getColumnIndexOrThrow("endDateTime")
                buildList {
                    while (cursor.moveToNext()) {
                        add(mapOf(
                            "eventId" to cursor.getLong(id),
                            "title" to cursor.getString(title),
                            "occurrenceDate" to cursor.getString(date),
                            "startDateTime" to cursor.getString(start),
                            "endDateTime" to cursor.getString(end),
                        ))
                    }
                }
            }
            if (occurrences == null) {
                result.error("WEEK_LOAD_FAILED", "Could not load the selected week. Try again.", null)
            } else {
                result.success(occurrences)
            }
        } catch (_: SecurityException) {
            result.error("PLANNER_ACCESS_DENIED", "Install both apps built with the same signing key.", null)
        } catch (error: Exception) {
            Log.w("WeekOverview", "Could not read the planner week", error)
            result.error("WEEK_LOAD_FAILED", "Could not load the selected week. Try again.", null)
        }
    }

    private companion object {
        const val PLANNER_AUTHORITY = "com.weekplan.reminders.planner"
    }
}
