import 'package:flutter/services.dart';

const _weekChannel = MethodChannel('com.weekplan.reminders/week_overview');

Future<WeekData> loadPlannerWeek(DateTime weekStart) async {
  final rows = await _weekChannel.invokeListMethod<Map<Object?, Object?>>(
    'loadWeek',
    {'weekStart': weekStart.toIso8601String().split('T').first},
  );
  if (rows == null) {
    throw const FormatException('Missing planner events');
  }
  return WeekData(
    weekStart: weekStart,
    occurrences: rows.map(WeekOccurrence.fromMessage).toList(),
  );
}

Future<void> openPlannerEventDetails(
  int eventId,
  DateTime occurrenceDate,
) async {
  await _weekChannel.invokeMethod<void>('openEventDetails', {
    'eventId': eventId,
    'occurrenceDate': occurrenceDate.toIso8601String().split('T').first,
  });
}

void setPlannerWeekRefreshHandler(VoidCallback? onRefresh) {
  if (onRefresh == null) {
    _weekChannel.setMethodCallHandler(null);
    return;
  }
  _weekChannel.setMethodCallHandler((call) async {
    if (call.method == 'refreshWeek') {
      onRefresh();
    }
  });
}

class WeekData {
  const WeekData({required this.weekStart, required this.occurrences});

  final DateTime weekStart;
  final List<WeekOccurrence> occurrences;
}

class WeekOccurrence {
  const WeekOccurrence({
    required this.eventId,
    required this.title,
    required this.occurrenceDate,
    required this.start,
    required this.end,
  });

  factory WeekOccurrence.fromMessage(Map<Object?, Object?> row) {
    return WeekOccurrence(
      eventId: row['eventId'] as int,
      title: row['title'] as String,
      occurrenceDate: DateTime.parse(row['occurrenceDate'] as String),
      start: DateTime.parse(row['startDateTime'] as String),
      end: DateTime.parse(row['endDateTime'] as String),
    );
  }

  final int eventId;
  final String title;
  final DateTime occurrenceDate;
  final DateTime start;
  final DateTime end;
}
