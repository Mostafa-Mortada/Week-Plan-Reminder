// ignore: deprecated_member_use
import 'package:flutter/material.dart';

import 'neo_theme.dart';
import 'week_overview_page.dart';

void main() {
  runApp(const WeekOverviewApp());
}

class WeekOverviewApp extends StatelessWidget {
  const WeekOverviewApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      debugShowCheckedModeBanner: false,
      title: 'Week Overview',
      theme: ThemeData(
        useMaterial3: true,
        brightness: Brightness.light,
        scaffoldBackgroundColor: NeoColors.bg,
        fontFamily: NeoFonts.mono,
        colorScheme: const ColorScheme.light(
          primary: NeoColors.ink,
          onPrimary: NeoColors.paper,
          secondary: NeoColors.yellow,
          onSecondary: NeoColors.ink,
          surface: NeoColors.paper,
          onSurface: NeoColors.ink,
        ),
      ),
      onGenerateRoute: (settings) {
        final initialWeek = DateTime.tryParse(settings.name ?? '');
        return MaterialPageRoute<void>(
          settings: settings,
          builder: (_) => WeekOverviewPage(initialWeek: initialWeek),
        );
      },
    );
  }
}
