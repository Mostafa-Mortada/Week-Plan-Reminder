import 'dart:async';

// ignore: deprecated_member_use
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_week_overview/main.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:flutter_week_overview/week_data.dart';
import 'package:flutter_week_overview/week_overview_page.dart';

import 'sample_week_data.dart';

void main() {
  Widget wrap(Widget child) => MaterialApp(home: child);

  testWidgets('omits FLUTTER badge and refresh and renders busy week', (
    tester,
  ) async {
    await tester.pumpWidget(
      wrap(
        WeekOverviewPage(
          loadWeek: (_) async => sampleBusyWeek(DateTime(2026, 10, 17)),
          todayProvider: () => DateTime(2026, 10, 21),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('WEEK OVERVIEW'), findsOneWidget);
    expect(find.byKey(const Key('back_button')), findsOneWidget);
    expect(find.text('FLUTTER'), findsNothing);
    expect(find.byIcon(Icons.refresh), findsNothing);

    expect(find.text('Oct 17 – 23, 2026'), findsOneWidget);
    expect(find.text('WEDNESDAY'), findsOneWidget);
    expect(find.byKey(const Key('today_chip')), findsOneWidget);
    expect(find.text('Flutter UI Workshop'), findsOneWidget);
  });

  const channel = MethodChannel('com.weekplan.reminders/week_overview');

  testWidgets('opens the selected week and requests data when browsing', (
    tester,
  ) async {
    final dispatcher = tester.binding.platformDispatcher;
    dispatcher.defaultRouteNameTestValue = '2026-10-24';
    addTearDown(dispatcher.clearDefaultRouteNameTestValue);
    final messenger = tester.binding.defaultBinaryMessenger;
    final requestedWeeks = <String>[];
    Map<Object?, Object?>? openedEvent;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'openEventDetails') {
        openedEvent = call.arguments as Map<Object?, Object?>;
        return null;
      }
      expect(call.method, 'loadWeek');
      final week = call.arguments['weekStart'] as String;
      requestedWeeks.add(week);
      return [
        if (week == '2026-10-24')
          {
            'eventId': 12,
            'title': 'Saved Kotlin event',
            'occurrenceDate': week,
            'startDateTime': '${week}T10:00',
            'endDateTime': '${week}T11:00',
          },
      ];
    });
    addTearDown(() => messenger.setMockMethodCallHandler(channel, null));

    await tester.pumpWidget(const WeekOverviewApp());
    await tester.pumpAndSettle();

    expect(find.text('Oct 24 – 30, 2026'), findsOneWidget);
    expect(find.text('Saved Kotlin event'), findsOneWidget);
    expect(find.text('‹ PREV'), findsOneWidget);
    expect(find.text('TODAY'), findsOneWidget);
    expect(find.text('NEXT ›'), findsOneWidget);

    await tester.tap(find.byKey(const Key('week_next_button')));
    await tester.pumpAndSettle();
    expect(find.text('Oct 31 – Nov 6, 2026'), findsOneWidget);
    expect(find.text('FREE WEEK'), findsOneWidget);
    expect(find.text('Saved Kotlin event'), findsNothing);

    await tester.tap(find.byKey(const Key('week_prev_button')));
    await tester.pumpAndSettle();
    expect(find.text('Saved Kotlin event'), findsOneWidget);
    expect(requestedWeeks, ['2026-10-24', '2026-10-31', '2026-10-24']);

    await tester.ensureVisible(find.text('Saved Kotlin event'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Saved Kotlin event'));
    await tester.pumpAndSettle();
    expect(openedEvent, {'eventId': 12, 'occurrenceDate': '2026-10-24'});
  });

  testWidgets('shows an install message when the planner is unavailable', (
    tester,
  ) async {
    final messenger = tester.binding.defaultBinaryMessenger;
    const message = 'Install or update Week Plan Reminder to see your events.';
    messenger.setMockMethodCallHandler(channel, (_) async {
      throw PlatformException(code: 'PLANNER_UNAVAILABLE', message: message);
    });
    addTearDown(() => messenger.setMockMethodCallHandler(channel, null));

    await tester.pumpWidget(const WeekOverviewApp());
    await tester.pumpAndSettle();

    expect(find.text(message), findsOneWidget);
    expect(find.byKey(const Key('retry_button')), findsOneWidget);
    expect(find.text('FREE WEEK'), findsNothing);
  });

  testWidgets('shows loading view while future is pending', (tester) async {
    final completer = Completer<WeekData>();
    await tester.pumpWidget(
      wrap(WeekOverviewPage(loadWeek: (_) => completer.future)),
    );

    expect(find.byKey(const Key('loading_view')), findsOneWidget);
    expect(find.text('LOADING WEEK'), findsOneWidget);

    completer.complete(sampleBusyWeek(DateTime(2026, 10, 17)));
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('loading_view')), findsNothing);
    expect(find.text('Oct 17 – 23, 2026'), findsOneWidget);
  });

  testWidgets('shows error view and recovers when retry is tapped', (
    tester,
  ) async {
    var shouldFail = true;
    await tester.pumpWidget(
      wrap(
        WeekOverviewPage(
          todayProvider: () => DateTime(2026, 10, 21),
          loadWeek: (_) async {
            if (shouldFail) throw Exception('boom');
            return sampleBusyWeek(DateTime(2026, 10, 17));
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
    expect(find.text('Oct 17 – 23, 2026'), findsOneWidget);
  });

  testWidgets('renders empty week banner, 7 bars, and empty day card', (
    tester,
  ) async {
    await tester.pumpWidget(
      wrap(
        WeekOverviewPage(
          todayProvider: () => DateTime(2026, 10, 21),
          loadWeek: (_) async => sampleEmptyWeek(DateTime(2026, 10, 24)),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('empty_week_banner')), findsOneWidget);
    expect(find.text('FREE WEEK'), findsOneWidget);
    expect(find.text('0 EVENTS'), findsOneWidget);
    expect(find.text('SATURDAY'), findsOneWidget);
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
          loadWeek: (_) async => sampleBusyWeek(DateTime(2026, 10, 17)),
        ),
      ),
    );
    await tester.pumpAndSettle();

    // Initially Wednesday (today) with 4 events and 2 overlapping cards.
    expect(find.text('WEDNESDAY'), findsOneWidget);
    expect(find.text('OVERLAP'), findsNWidgets(2));

    // Tap Thursday (index 5, free day).
    await tester.tap(find.byKey(const Key('day_bar_5')));
    await tester.pumpAndSettle();
    expect(find.text('THURSDAY'), findsOneWidget);
    expect(find.byKey(const Key('empty_day_card')), findsOneWidget);

    // Tap Saturday (index 0, 2 events).
    await tester.tap(find.byKey(const Key('day_bar_0')));
    await tester.pumpAndSettle();
    expect(find.text('SATURDAY'), findsOneWidget);
    expect(find.text('Weekly Planning Sync'), findsOneWidget);
    expect(find.text('Mobile Architecture Review'), findsOneWidget);
  });

  testWidgets('selects Saturday when today is outside displayed week', (
    tester,
  ) async {
    await tester.pumpWidget(
      wrap(
        WeekOverviewPage(
          todayProvider: () => DateTime(2026, 10, 10),
          loadWeek: (_) async => sampleBusyWeek(DateTime(2026, 10, 17)),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('SATURDAY'), findsOneWidget);
    expect(find.byKey(const Key('today_chip')), findsNothing);
    expect(find.text('Weekly Planning Sync'), findsOneWidget);
  });

  testWidgets('tapping an event card invokes onOpenEvent with id and date', (
    tester,
  ) async {
    int? tappedId;
    DateTime? tappedDate;
    await tester.pumpWidget(
      wrap(
        WeekOverviewPage(
          todayProvider: () => DateTime(2026, 10, 21),
          loadWeek: (_) async => sampleBusyWeek(DateTime(2026, 10, 17)),
          onOpenEvent: (eventId, occurrenceDate) async {
            tappedId = eventId;
            tappedDate = occurrenceDate;
          },
        ),
      ),
    );
    await tester.pumpAndSettle();

    await tester.ensureVisible(find.byKey(const Key('event_card_6')));
    await tester.tap(find.byKey(const Key('event_card_6')));
    await tester.pumpAndSettle();

    expect(tappedId, 6);
    expect(tappedDate, DateTime(2026, 10, 21));
  });

  testWidgets('refreshWeek reloads data while keeping selected day', (
    tester,
  ) async {
    var loadCount = 0;
    await tester.pumpWidget(
      wrap(
        WeekOverviewPage(
          todayProvider: () => DateTime(2026, 10, 21),
          loadWeek: (weekStart) async {
            loadCount++;
            if (loadCount == 1) {
              return sampleBusyWeek(weekStart);
            }
            return WeekData(
              weekStart: weekStart,
              occurrences: [
                WeekOccurrence(
                  eventId: 42,
                  title: 'Updated Thursday Event',
                  occurrenceDate: DateTime(2026, 10, 22),
                  start: DateTime(2026, 10, 22, 10, 0),
                  end: DateTime(2026, 10, 22, 11, 0),
                ),
              ],
            );
          },
        ),
      ),
    );
    await tester.pumpAndSettle();

    // Select Thursday (index 5, initially free).
    await tester.tap(find.byKey(const Key('day_bar_5')));
    await tester.pumpAndSettle();
    expect(find.text('THURSDAY'), findsOneWidget);
    expect(find.byKey(const Key('empty_day_card')), findsOneWidget);

    // Simulate returning from EventDetailsActivity.
    final codec = const StandardMethodCodec();
    await tester.binding.defaultBinaryMessenger.handlePlatformMessage(
      channel.name,
      codec.encodeMethodCall(const MethodCall('refreshWeek')),
      (_) {},
    );
    await tester.pumpAndSettle();

    expect(loadCount, 2);
    expect(find.text('THURSDAY'), findsOneWidget);
    expect(find.text('Updated Thursday Event'), findsOneWidget);
  });
}
