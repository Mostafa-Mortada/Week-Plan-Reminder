import 'package:flutter_week_overview/week_data.dart';
import 'package:flutter_week_overview/week_overview_logic.dart';

WeekOccurrence _occ({
  required int id,
  required String title,
  required DateTime day,
  required int startHour,
  int startMinute = 0,
  required int endHour,
  int endMinute = 0,
}) {
  return WeekOccurrence(
    eventId: id,
    title: title,
    occurrenceDate: day,
    start: DateTime(day.year, day.month, day.day, startHour, startMinute),
    end: DateTime(day.year, day.month, day.day, endHour, endMinute),
  );
}

/// Mock busy week (Saturday to Friday) with uneven load, overlapping events, and open days.
WeekData sampleBusyWeek([DateTime? weekStart]) {
  final sat = weekStartOf(weekStart ?? DateTime.now());
  final mon = DateTime(sat.year, sat.month, sat.day + 2);
  final tue = DateTime(sat.year, sat.month, sat.day + 3);
  final wed = DateTime(sat.year, sat.month, sat.day + 4);
  final fri = DateTime(sat.year, sat.month, sat.day + 6);
  // Sunday and Thursday are intentionally free (0 events).

  return WeekData(
    weekStart: sat,
    occurrences: <WeekOccurrence>[
      _occ(
        id: 1,
        title: 'Weekly Planning Sync',
        day: sat,
        startHour: 9,
        endHour: 10,
      ),
      _occ(
        id: 2,
        title: 'Mobile Architecture Review',
        day: sat,
        startHour: 14,
        endHour: 15,
        endMinute: 30,
      ),
      _occ(
        id: 3,
        title: 'Gym & Recovery',
        day: mon,
        startHour: 10,
        startMinute: 30,
        endHour: 12,
      ),
      _occ(
        id: 4,
        title: 'Database Migration Check',
        day: tue,
        startHour: 11,
        endHour: 12,
      ),
      _occ(
        id: 5,
        title: 'Morning Standup',
        day: wed,
        startHour: 9,
        endHour: 9,
        endMinute: 30,
      ),
      _occ(
        id: 6,
        title: 'Flutter UI Workshop',
        day: wed,
        startHour: 10,
        endHour: 12,
      ),
      _occ(
        id: 7,
        title: 'Client Demo Prep',
        day: wed,
        startHour: 11,
        startMinute: 30,
        endHour: 12,
        endMinute: 30,
      ),
      _occ(id: 8, title: 'Study Session', day: wed, startHour: 18, endHour: 20),
      _occ(id: 9, title: 'Sprint Retro', day: fri, startHour: 15, endHour: 16),
    ],
  );
}

/// Mock completely free week (defaults to next week's Saturday).
WeekData sampleEmptyWeek([DateTime? weekStart]) {
  final currentSat = weekStartOf(DateTime.now());
  final sat = weekStart != null
      ? weekStartOf(weekStart)
      : DateTime(currentSat.year, currentSat.month, currentSat.day + 7);
  return WeekData(weekStart: sat, occurrences: const <WeekOccurrence>[]);
}
