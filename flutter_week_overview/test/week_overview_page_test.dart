import 'dart:async';

// ignore: deprecated_member_use
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:flutter_week_overview/sample_week_data.dart';
import 'package:flutter_week_overview/week_data.dart';
import 'package:flutter_week_overview/week_overview_page.dart';

void main() {
  Widget wrap(Widget child) => MaterialApp(home: child);

  testWidgets('omits FLUTTER badge and refresh and renders busy week', (
    tester,
  ) async {
    await tester.pumpWidget(
      wrap(
        WeekOverviewPage(
          loadWeek: () async => sampleBusyWeek(DateTime(2026, 10, 19)),
          todayProvider: () => DateTime(2026, 10, 21),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('WEEK OVERVIEW'), findsOneWidget);
    expect(find.byKey(const Key('back_button')), findsOneWidget);
    expect(find.text('FLUTTER'), findsNothing);
    expect(find.byIcon(Icons.refresh), findsNothing);

    expect(find.text('Oct 19 – 25, 2026'), findsOneWidget);
    expect(find.text('WEDNESDAY'), findsOneWidget);
    expect(find.text('TODAY'), findsOneWidget);
    expect(find.text('Flutter UI Workshop'), findsOneWidget);
  });

  testWidgets('default loader reads real occurrences via MethodChannel', (
    tester,
  ) async {
    const channel = MethodChannel('com.weekplan.reminders/week_overview');
    final messenger =
        TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
    messenger.setMockMethodCallHandler(channel, (call) async {
      expect(call.method, 'loadWeek');
      return <String, Object?>{
        'weekStart': '2026-10-26',
        'occurrences': <Map<String, Object?>>[
          <String, Object?>{
            'eventId': 12,
            'title': 'Recurring Team Sync',
            'occurrenceDate': '2026-10-26',
            'startDateTime': '2026-10-26T09:30:00',
            'endDateTime': '2026-10-26T10:30:00',
          },
          <String, Object?>{
            'eventId': 15,
            'title': 'Lab Demo',
            'occurrenceDate': '2026-10-28',
            'startDateTime': '2026-10-28T14:00:00',
            'endDateTime': '2026-10-28T15:00:00',
          },
        ],
      };
    });
    addTearDown(() => messenger.setMockMethodCallHandler(channel, null));

    await tester.pumpWidget(
      wrap(
        WeekOverviewPage(
          todayProvider: () => DateTime(2026, 10, 21),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('Oct 26 – Nov 1, 2026'), findsOneWidget);
    expect(find.text('NEXT WEEK'), findsOneWidget);
    expect(find.text('2 EVENTS'), findsOneWidget);
    expect(find.text('MONDAY'), findsOneWidget);
    expect(find.text('Recurring Team Sync'), findsOneWidget);

    await tester.tap(find.byKey(const Key('day_bar_2')));
    await tester.pumpAndSettle();
    expect(find.text('WEDNESDAY'), findsOneWidget);
    expect(find.text('Lab Demo'), findsOneWidget);
  });

  testWidgets('shows loading view while future is pending', (tester) async {
    final completer = Completer<WeekData>();
    await tester.pumpWidget(
      wrap(WeekOverviewPage(loadWeek: () => completer.future)),
    );

    expect(find.byKey(const Key('loading_view')), findsOneWidget);
    expect(find.text('LOADING WEEK'), findsOneWidget);

    completer.complete(sampleBusyWeek(DateTime(2026, 10, 19)));
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('loading_view')), findsNothing);
    expect(find.text('Oct 19 – 25, 2026'), findsOneWidget);
  });

  testWidgets('shows error view and recovers when retry is tapped', (
    tester,
  ) async {
    var shouldFail = true;
    await tester.pumpWidget(
      wrap(
        WeekOverviewPage(
          todayProvider: () => DateTime(2026, 10, 21),
          loadWeek: () async {
            if (shouldFail) throw Exception('boom');
            return sampleBusyWeek(DateTime(2026, 10, 19));
          },
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('error_view')), findsOneWidget);
    expect(find.text('Unable to load week overview'), findsOneWidget);

    shouldFail = false;
    await tester.tap(find.byKey(const Key('retry_button')));
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('error_view')), findsNothing);
    expect(find.text('Oct 19 – 25, 2026'), findsOneWidget);
  });

  testWidgets('renders empty week banner, 7 bars, and empty day card', (
    tester,
  ) async {
    await tester.pumpWidget(
      wrap(
        WeekOverviewPage(
          todayProvider: () => DateTime(2026, 10, 21),
          loadWeek: () async => sampleEmptyWeek(DateTime(2026, 10, 26)),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('empty_week_banner')), findsOneWidget);
    expect(find.text('FREE WEEK'), findsOneWidget);
    expect(find.text('0 EVENTS'), findsOneWidget);
    expect(find.text('MONDAY'), findsOneWidget);
    expect(find.byKey(const Key('empty_day_card')), findsOneWidget);
    for (var i = 0; i < 7; i++) {
      expect(find.byKey(Key('day_bar_$i')), findsOneWidget);
    }
  });

  testWidgets('tapping day bars switches selected schedule', (tester) async {
    await tester.pumpWidget(
      wrap(
        WeekOverviewPage(
          todayProvider: () => DateTime(2026, 10, 21),
          loadWeek: () async => sampleBusyWeek(DateTime(2026, 10, 19)),
        ),
      ),
    );
    await tester.pumpAndSettle();

    // Initially Wednesday (today) with 4 events and 2 overlapping cards.
    expect(find.text('WEDNESDAY'), findsOneWidget);
    expect(find.text('OVERLAP'), findsNWidgets(2));

    // Tap Thursday (free day).
    await tester.tap(find.byKey(const Key('day_bar_3')));
    await tester.pumpAndSettle();
    expect(find.text('THURSDAY'), findsOneWidget);
    expect(find.byKey(const Key('empty_day_card')), findsOneWidget);

    // Tap Monday (2 events).
    await tester.tap(find.byKey(const Key('day_bar_0')));
    await tester.pumpAndSettle();
    expect(find.text('MONDAY'), findsOneWidget);
    expect(find.text('Weekly Planning Sync'), findsOneWidget);
    expect(find.text('Mobile Architecture Review'), findsOneWidget);
  });

  testWidgets('selects Monday when today is outside displayed week', (
    tester,
  ) async {
    await tester.pumpWidget(
      wrap(
        WeekOverviewPage(
          todayProvider: () => DateTime(2026, 10, 10),
          loadWeek: () async => sampleBusyWeek(DateTime(2026, 10, 19)),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('MONDAY'), findsOneWidget);
    expect(find.text('TODAY'), findsNothing);
    expect(find.text('Weekly Planning Sync'), findsOneWidget);
  });
}
