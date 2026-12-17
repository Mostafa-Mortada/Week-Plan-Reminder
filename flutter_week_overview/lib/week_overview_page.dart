import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

class WeekOverviewPage extends StatelessWidget {
  const WeekOverviewPage({super.key});

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        leading: const BackButton(onPressed: SystemNavigator.pop),
        title: const Text('Week Overview'),
      ),
    );
  }
}
