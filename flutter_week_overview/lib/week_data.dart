import 'package:flutter/services.dart';

const _weekChannel = MethodChannel('com.weekplan.reminders/week_overview');

Future<WeekData> loadPlannerWeek() async {
  final response = await _weekChannel.invokeMapMethod<String, Object?>(
    'loadWeek',
  );
  if (response == null) {
    throw const FormatException('Missing week data');
  }

  final occurrences = response['occurrences'] as List<Object?>;
  return WeekData(
    weekStart: DateTime.parse(response['weekStart'] as String),
    occurrences: [
      for (final row in occurrences)
        WeekOccurrence.fromMessage(row as Map<Object?, Object?>),
    ],
  );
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
