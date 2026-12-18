import 'week_data.dart';
import 'week_overview_logic.dart';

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

/// Mock busy week with uneven load, overlapping events, and open days.
WeekData sampleBusyWeek([DateTime? weekStart]) {
  final mon = mondayOf(weekStart ?? DateTime.now());
  final tue = DateTime(mon.year, mon.month, mon.day + 1);
  final wed = DateTime(mon.year, mon.month, mon.day + 2);
  final fri = DateTime(mon.year, mon.month, mon.day + 4);
  final sat = DateTime(mon.year, mon.month, mon.day + 5);
  // Thursday and Sunday are intentionally free (0 events).

  return WeekData(
    weekStart: mon,
    occurrences: <WeekOccurrence>[
      _occ(
        id: 1,
        title: 'Weekly Planning Sync',
        day: mon,
        startHour: 9,
        endHour: 10,
      ),
      _occ(
        id: 2,
        title: 'Mobile Architecture Review',
        day: mon,
        startHour: 14,
        endHour: 15,
        endMinute: 30,
      ),
      _occ(
        id: 3,
        title: 'Database Migration Check',
        day: tue,
        startHour: 11,
        endHour: 12,
      ),
      _occ(
        id: 4,
        title: 'Morning Standup',
        day: wed,
        startHour: 9,
        endHour: 9,
        endMinute: 30,
      ),
      _occ(
        id: 5,
        title: 'Flutter UI Workshop',
        day: wed,
        startHour: 10,
        endHour: 12,
      ),
      _occ(
        id: 6,
        title: 'Client Demo Prep',
        day: wed,
        startHour: 11,
        startMinute: 30,
        endHour: 12,
        endMinute: 30,
      ),
      _occ(
        id: 7,
        title: 'Study Session',
        day: wed,
        startHour: 18,
        endHour: 20,
      ),
      _occ(
        id: 8,
        title: 'Sprint Retro',
        day: fri,
        startHour: 15,
        endHour: 16,
      ),
      _occ(
        id: 9,
        title: 'Gym & Recovery',
        day: sat,
        startHour: 10,
        startMinute: 30,
        endHour: 12,
      ),
    ],
  );
}

/// Mock completely free week (defaults to next week's Monday).
WeekData sampleEmptyWeek([DateTime? weekStart]) {
  final currentMon = mondayOf(DateTime.now());
  final mon = weekStart != null
      ? mondayOf(weekStart)
      : DateTime(currentMon.year, currentMon.month, currentMon.day + 7);
  return WeekData(weekStart: mon, occurrences: const <WeekOccurrence>[]);
}
