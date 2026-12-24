import 'week_data.dart';

DateTime dateOnly(DateTime d) => DateTime(d.year, d.month, d.day);

/// Returns the Saturday starting the week containing [d] (DST-safe).
DateTime weekStartOf(DateTime d) {
  final clean = dateOnly(d);
  final daysSinceSaturday = (clean.weekday + 1) % 7;
  return DateTime(clean.year, clean.month, clean.day - daysSinceSaturday);
}

/// Returns 7 consecutive calendar days starting at [weekStart] (DST-safe).
List<DateTime> weekDays(DateTime weekStart) {
  final start = dateOnly(weekStart);
  return List<DateTime>.generate(
    7,
    (i) => DateTime(start.year, start.month, start.day + i),
    growable: false,
  );
}

/// Whole-week offset relative to the week containing [today] (0 = this week).
int weekOffset(DateTime weekStart, DateTime today) {
  final start = DateTime.utc(weekStart.year, weekStart.month, weekStart.day);
  final thisStart = weekStartOf(today);
  final current = DateTime.utc(thisStart.year, thisStart.month, thisStart.day);
  return start.difference(current).inDays ~/ 7;
}

String relativeWeekLabel(int offset) {
  if (offset == 0) return 'THIS WEEK';
  if (offset == 1) return 'NEXT WEEK';
  if (offset == -1) return 'LAST WEEK';
  if (offset > 1) return 'IN $offset WEEKS';
  return '${-offset} WEEKS AGO';
}

class DaySummary {
  const DaySummary({
    required this.date,
    required this.occurrences,
    required this.overlapping,
  });

  final DateTime date;
  final List<WeekOccurrence> occurrences;
  final List<bool> overlapping;

  int get count => occurrences.length;
  bool get isEmpty => occurrences.isEmpty;
}

class WeekOverviewSummary {
  const WeekOverviewSummary({
    required this.weekStart,
    required this.days,
    required this.totalEvents,
    required this.maxDayCount,
    required this.busiestDay,
    required this.freeDayCount,
  });

  factory WeekOverviewSummary.fromWeekData(WeekData data) {
    final start = dateOnly(data.weekStart);
    final dates = weekDays(start);
    final byDate = <DateTime, List<WeekOccurrence>>{
      for (final d in dates) d: <WeekOccurrence>[],
    };

    for (final occ in data.occurrences) {
      final bucket = byDate[dateOnly(occ.occurrenceDate)];
      if (bucket != null) {
        bucket.add(occ);
      }
    }

    final daySummaries = <DaySummary>[];
    var total = 0;
    var maxCount = 0;
    var freeDays = 0;

    for (final d in dates) {
      final sorted = List<WeekOccurrence>.of(byDate[d]!)
        ..sort(_compareOccurrences);
      final overlaps = _computeOverlapping(sorted);
      final summary = DaySummary(
        date: d,
        occurrences: List<WeekOccurrence>.unmodifiable(sorted),
        overlapping: List<bool>.unmodifiable(overlaps),
      );
      daySummaries.add(summary);
      total += summary.count;
      if (summary.count > maxCount) {
        maxCount = summary.count;
      }
      if (summary.isEmpty) {
        freeDays++;
      }
    }

    DaySummary? busiest;
    if (maxCount > 0) {
      busiest = daySummaries.firstWhere((day) => day.count == maxCount);
    }

    return WeekOverviewSummary(
      weekStart: start,
      days: List<DaySummary>.unmodifiable(daySummaries),
      totalEvents: total,
      maxDayCount: maxCount,
      busiestDay: busiest,
      freeDayCount: freeDays,
    );
  }

  final DateTime weekStart;
  final List<DaySummary> days;
  final int totalEvents;
  final int maxDayCount;
  final DaySummary? busiestDay;
  final int freeDayCount;

  bool get isEmpty => totalEvents == 0;
}

/// Picks today's index (0..6) when [today] falls in [summary], otherwise Saturday (0).
int initialSelectedDayIndex(WeekOverviewSummary summary, DateTime today) {
  final target = dateOnly(today);
  for (var i = 0; i < summary.days.length; i++) {
    if (summary.days[i].date == target) {
      return i;
    }
  }
  return 0;
}

/// Matches native `PlannerRows.ORDER`: start, end, lowercase title, eventId.
int _compareOccurrences(WeekOccurrence a, WeekOccurrence b) {
  final startCmp = a.start.compareTo(b.start);
  if (startCmp != 0) return startCmp;
  final endCmp = a.end.compareTo(b.end);
  if (endCmp != 0) return endCmp;
  final titleCmp = a.title.toLowerCase().compareTo(b.title.toLowerCase());
  if (titleCmp != 0) return titleCmp;
  return a.eventId.compareTo(b.eventId);
}

/// Matches native `PlannerRows.overlapping`: touching events do not overlap.
List<bool> _computeOverlapping(List<WeekOccurrence> sorted) {
  final result = List<bool>.filled(sorted.length, false);
  for (var i = 0; i < sorted.length; i++) {
    for (var j = i + 1; j < sorted.length; j++) {
      if (!sorted[j].start.isBefore(sorted[i].end)) break;
      result[i] = true;
      result[j] = true;
    }
  }
  return result;
}

const List<String> _shortMonths = <String>[
  'Jan',
  'Feb',
  'Mar',
  'Apr',
  'May',
  'Jun',
  'Jul',
  'Aug',
  'Sep',
  'Oct',
  'Nov',
  'Dec',
];

const List<String> _shortWeekdays = <String>[
  'MON',
  'TUE',
  'WED',
  'THU',
  'FRI',
  'SAT',
  'SUN',
];

const List<String> _fullWeekdays = <String>[
  'Monday',
  'Tuesday',
  'Wednesday',
  'Thursday',
  'Friday',
  'Saturday',
  'Sunday',
];

/// Matches native `WeekMath.formatWeekRange` (e.g. "Oct 17 – 23, 2026").
String formatWeekRange(DateTime weekStart) {
  final start = dateOnly(weekStart);
  final end = DateTime(start.year, start.month, start.day + 6);
  final startMonth = _shortMonths[start.month - 1];
  final endMonth = _shortMonths[end.month - 1];

  if (start.year != end.year) {
    return '$startMonth ${start.day}, ${start.year} – $endMonth ${end.day}, ${end.year}';
  }
  if (start.month != end.month) {
    return '$startMonth ${start.day} – $endMonth ${end.day}, ${end.year}';
  }
  return '$startMonth ${start.day} – ${end.day}, ${end.year}';
}

String formatDayShort(DateTime date) => _shortWeekdays[date.weekday - 1];

String formatDayUpper(DateTime date) =>
    _fullWeekdays[date.weekday - 1].toUpperCase();

String formatMonthDay(DateTime date) =>
    '${_shortMonths[date.month - 1]} ${date.day}';

String formatDayFull(DateTime date) {
  final dayName = _fullWeekdays[date.weekday - 1];
  final monthName = _shortMonths[date.month - 1];
  return '$dayName, $monthName ${date.day}';
}

String formatTime12h(DateTime dt) {
  final hour24 = dt.hour;
  final period = hour24 >= 12 ? 'PM' : 'AM';
  final hour12 = hour24 % 12 == 0 ? 12 : hour24 % 12;
  final minute = dt.minute.toString().padLeft(2, '0');
  return '$hour12:$minute $period';
}
