import 'package:flutter_test/flutter_test.dart';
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

void main() {
  group('date and week helpers', () {
    test('weekStartOf returns Saturday of the week', () {
      expect(weekStartOf(DateTime(2026, 10, 17)), DateTime(2026, 10, 17));
      expect(weekStartOf(DateTime(2026, 10, 21, 14, 30)), DateTime(2026, 10, 17));
      expect(weekStartOf(DateTime(2026, 10, 23)), DateTime(2026, 10, 17));
    });

    test('weekDays returns 7 consecutive days starting Saturday across month and DST', () {
      final days = weekDays(DateTime(2026, 10, 31));
      expect(days.length, 7);
      expect(days.first, DateTime(2026, 10, 31));
      expect(days.last, DateTime(2026, 11, 6));
    });

    test('weekOffset and relativeWeekLabel compute expected offsets', () {
      final today = DateTime(2026, 10, 21);
      expect(weekOffset(DateTime(2026, 10, 17), today), 0);
      expect(weekOffset(DateTime(2026, 10, 24), today), 1);
      expect(weekOffset(DateTime(2026, 10, 10), today), -1);
      expect(relativeWeekLabel(0), 'THIS WEEK');
      expect(relativeWeekLabel(1), 'NEXT WEEK');
      expect(relativeWeekLabel(-1), 'LAST WEEK');
      expect(relativeWeekLabel(2), 'IN 2 WEEKS');
      expect(relativeWeekLabel(-3), '3 WEEKS AGO');
    });

    test('formatWeekRange handles same-month, cross-month, and cross-year', () {
      expect(formatWeekRange(DateTime(2026, 10, 17)), 'Oct 17 – 23, 2026');
      expect(formatWeekRange(DateTime(2026, 10, 31)), 'Oct 31 – Nov 6, 2026');
      expect(
        formatWeekRange(DateTime(2026, 12, 26)),
        'Dec 26, 2026 – Jan 1, 2027',
      );
    });

    test('formatTime12h formats midnight, morning, noon, and evening', () {
      expect(formatTime12h(DateTime(2026, 10, 19, 0, 5)), '12:05 AM');
      expect(formatTime12h(DateTime(2026, 10, 19, 9, 0)), '9:00 AM');
      expect(formatTime12h(DateTime(2026, 10, 19, 12, 0)), '12:00 PM');
      expect(formatTime12h(DateTime(2026, 10, 19, 18, 30)), '6:30 PM');
    });
  });

  group('WeekOverviewSummary', () {
    test('filters out-of-week events, sorts, and detects overlaps', () {
      final sat = DateTime(2026, 10, 17);
      final wed = DateTime(2026, 10, 21);
      final nextSat = DateTime(2026, 10, 24);

      final data = WeekData(
        weekStart: sat,
        occurrences: <WeekOccurrence>[
          _occ(id: 99, title: 'Out of week', day: nextSat, startHour: 9, endHour: 10),
          _occ(id: 3, title: 'Touching', day: wed, startHour: 12, endHour: 13),
          _occ(id: 2, title: 'Overlap B', day: wed, startHour: 11, endHour: 12),
          _occ(id: 1, title: 'Overlap A', day: wed, startHour: 10, endHour: 11, endMinute: 30),
          _occ(id: 4, title: 'Saturday Task', day: sat, startHour: 9, endHour: 10),
        ],
      );

      final summary = WeekOverviewSummary.fromWeekData(data);
      expect(summary.totalEvents, 4);
      expect(summary.maxDayCount, 3);
      expect(summary.busiestDay?.date, wed);
      expect(summary.freeDayCount, 5);
      expect(summary.isEmpty, isFalse);

      final wedSummary = summary.days[4];
      expect(
        wedSummary.occurrences.map((e) => e.title).toList(),
        <String>['Overlap A', 'Overlap B', 'Touching'],
      );
      // Overlap A (10:00-11:30) overlaps Overlap B (11:00-12:00),
      // while Touching (12:00-13:00) touches Overlap B and does NOT overlap.
      expect(wedSummary.overlapping, <bool>[true, true, false]);
    });

    test('handles empty week cleanly', () {
      final summary = WeekOverviewSummary.fromWeekData(
        WeekData(weekStart: DateTime(2026, 10, 24), occurrences: const []),
      );
      expect(summary.isEmpty, isTrue);
      expect(summary.totalEvents, 0);
      expect(summary.maxDayCount, 0);
      expect(summary.busiestDay, isNull);
      expect(summary.freeDayCount, 7);
    });

    test('initialSelectedDayIndex selects today if inside week else Saturday', () {
      final summary = WeekOverviewSummary.fromWeekData(
        WeekData(weekStart: DateTime(2026, 10, 17), occurrences: const []),
      );
      expect(initialSelectedDayIndex(summary, DateTime(2026, 10, 22)), 5);
      expect(initialSelectedDayIndex(summary, DateTime(2026, 10, 16)), 0);
      expect(initialSelectedDayIndex(summary, DateTime(2026, 10, 24)), 0);
    });
  });
}
