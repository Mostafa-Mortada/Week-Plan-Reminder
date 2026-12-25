// ignore: deprecated_member_use
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import 'neo_theme.dart';
import 'week_data.dart';
import 'week_overview_logic.dart';

class WeekOverviewPage extends StatefulWidget {
  const WeekOverviewPage({
    super.key,
    this.initialWeek,
    this.loadWeek = loadPlannerWeek,
    this.onOpenEvent = openPlannerEventDetails,
    this.todayProvider,
  });

  final DateTime? initialWeek;
  final Future<WeekData> Function(DateTime weekStart) loadWeek;
  final Future<void> Function(int eventId, DateTime occurrenceDate) onOpenEvent;
  final DateTime Function()? todayProvider;

  @override
  State<WeekOverviewPage> createState() => _WeekOverviewPageState();
}

class _WeekOverviewPageState extends State<WeekOverviewPage> {
  bool _loading = true;
  WeekOverviewSummary? _summary;
  String? _error;
  int _selectedDayIndex = 0;
  int _requestId = 0;
  late DateTime _weekStart;

  DateTime _today() => dateOnly(widget.todayProvider?.call() ?? DateTime.now());

  @override
  void initState() {
    super.initState();
    _weekStart = weekStartOf(widget.initialWeek ?? _today());
    setPlannerWeekRefreshHandler(() => _fetchWeek(preserveSelectedDay: true));
    _fetchWeek();
  }

  @override
  void dispose() {
    setPlannerWeekRefreshHandler(null);
    super.dispose();
  }

  void _showWeek(DateTime weekStart) {
    _weekStart = weekStart;
    _fetchWeek();
  }

  DateTime _weekWithOffset(int days) {
    return DateTime(_weekStart.year, _weekStart.month, _weekStart.day + days);
  }

  Future<void> _fetchWeek({bool preserveSelectedDay = false}) async {
    final requestId = ++_requestId;
    setState(() {
      _loading = true;
      _error = null;
    });

    try {
      final data = await widget.loadWeek(_weekStart);
      if (!mounted || requestId != _requestId) return;
      final summary = WeekOverviewSummary.fromWeekData(data);
      final selectedIndex = preserveSelectedDay && _summary != null
          ? _selectedDayIndex.clamp(0, summary.days.length - 1)
          : initialSelectedDayIndex(summary, _today());
      setState(() {
        _loading = false;
        _summary = summary;
        _error = null;
        _selectedDayIndex = selectedIndex;
      });
    } catch (error) {
      if (!mounted || requestId != _requestId) return;
      setState(() {
        _loading = false;
        _error = _formatErrorMessage(error);
      });
    }
  }

  String _formatErrorMessage(Object error) {
    if (error is PlatformException) {
      final message = error.message?.trim();
      if (message != null && message.isNotEmpty) return message;
    }
    return 'Could not load the selected week. Try again.';
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: NeoColors.bg,
      appBar: PreferredSize(
        preferredSize: const Size.fromHeight(66),
        child: _WeekOverviewAppBar(onBack: SystemNavigator.pop),
      ),
      body: SafeArea(
        top: false,
        child: SingleChildScrollView(
          padding: const EdgeInsets.all(16),
          child: _buildBody(),
        ),
      ),
    );
  }

  Widget _buildBody() {
    if (_loading) {
      return const _LoadingView(key: Key('loading_view'));
    }
    if (_error != null) {
      return _ErrorView(
        key: const Key('error_view'),
        message: _error!,
        onRetry: _fetchWeek,
      );
    }
    final summary = _summary;
    if (summary == null) {
      return _ErrorView(
        key: const Key('error_view'),
        message: 'No week data available.',
        onRetry: _fetchWeek,
      );
    }

    final today = _today();
    final selectedDay = summary.days[_selectedDayIndex];
    final offset = weekOffset(summary.weekStart, today);

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: <Widget>[
        _WeekSummaryCard(
          summary: summary,
          offset: offset,
          onPrevious: () => _showWeek(_weekWithOffset(-7)),
          onToday: () => _showWeek(weekStartOf(today)),
          onNext: () => _showWeek(_weekWithOffset(7)),
        ),
        if (summary.isEmpty) ...<Widget>[
          const SizedBox(height: 14),
          const _EmptyWeekBanner(key: Key('empty_week_banner')),
        ],
        const SizedBox(height: 14),
        _WeeklyBarChartCard(
          summary: summary,
          selectedDayIndex: _selectedDayIndex,
          today: today,
          onSelectDay: (index) {
            setState(() {
              _selectedDayIndex = index;
            });
          },
        ),
        const SizedBox(height: 14),
        _SelectedDaySchedule(
          day: selectedDay,
          isToday: selectedDay.date == today,
          onOpenEvent: (occ) =>
              widget.onOpenEvent(occ.eventId, occ.occurrenceDate),
        ),
      ],
    );
  }
}

class _WeekOverviewAppBar extends StatelessWidget {
  const _WeekOverviewAppBar({required this.onBack});

  final VoidCallback onBack;

  @override
  Widget build(BuildContext context) {
    return DecoratedBox(
      decoration: const BoxDecoration(
        color: NeoColors.bg,
        border: Border(bottom: BorderSide(color: NeoColors.ink, width: 2)),
      ),
      child: SafeArea(
        bottom: false,
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
          child: Row(
            children: <Widget>[
              Semantics(
                button: true,
                label: 'Back',
                child: Tooltip(
                  message: 'Back',
                  child: NeoBox(
                    key: const Key('back_button'),
                    width: 40,
                    height: 40,
                    fill: NeoColors.paper,
                    borderWidth: 2.5,
                    shadowOffset: 3,
                    onTap: onBack,
                    child: const Center(
                      child: Icon(
                        Icons.arrow_back,
                        size: 20,
                        color: NeoColors.ink,
                      ),
                    ),
                  ),
                ),
              ),
              const SizedBox(width: 12),
              const Expanded(
                child: Text(
                  'WEEK OVERVIEW',
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: TextStyle(
                    fontFamily: NeoFonts.display,
                    fontSize: 20,
                    fontWeight: FontWeight.w700,
                    letterSpacing: -0.4,
                    color: NeoColors.ink,
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _LoadingView extends StatelessWidget {
  const _LoadingView({super.key});

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: <Widget>[
        NeoBox(
          fill: NeoColors.paper,
          shadowOffset: 6,
          padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: <Widget>[
              const Row(
                children: <Widget>[
                  NeoChip(label: 'LOADING WEEK', fill: NeoColors.yellow),
                  SizedBox(width: 10),
                  Expanded(
                    child: Text(
                      'Fetching schedule...',
                      style: TextStyle(
                        fontFamily: NeoFonts.mono,
                        fontSize: 12,
                        fontWeight: FontWeight.w700,
                        color: NeoColors.ink,
                      ),
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 14),
              const _SkeletonBlock(width: 190, height: 22),
              const SizedBox(height: 12),
              const Row(
                children: <Widget>[
                  _SkeletonBlock(width: 84, height: 24),
                  SizedBox(width: 8),
                  _SkeletonBlock(width: 114, height: 24),
                ],
              ),
            ],
          ),
        ),
        const SizedBox(height: 14),
        NeoBox(
          fill: NeoColors.paper,
          shadowOffset: 6,
          padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: <Widget>[
              const _SkeletonBlock(width: 130, height: 16),
              const SizedBox(height: 14),
              SizedBox(
                height: 110,
                child: Row(
                  crossAxisAlignment: CrossAxisAlignment.end,
                  children: List<Widget>.generate(7, (index) {
                    const heights = <double>[48, 72, 98, 24, 64, 42, 24];
                    return Expanded(
                      child: Padding(
                        padding: const EdgeInsets.symmetric(horizontal: 4),
                        child: _SkeletonBlock(
                          width: double.infinity,
                          height: heights[index],
                        ),
                      ),
                    );
                  }),
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 14),
        const _SkeletonEventCard(),
        const SizedBox(height: 10),
        const _SkeletonEventCard(),
      ],
    );
  }
}

class _SkeletonBlock extends StatelessWidget {
  const _SkeletonBlock({required this.width, required this.height});

  final double width;
  final double height;

  @override
  Widget build(BuildContext context) {
    return DecoratedBox(
      decoration: BoxDecoration(
        color: NeoColors.skeleton,
        border: Border.all(color: NeoColors.ink, width: 1.5),
      ),
      child: SizedBox(width: width, height: height),
    );
  }
}

class _SkeletonEventCard extends StatelessWidget {
  const _SkeletonEventCard();

  @override
  Widget build(BuildContext context) {
    return const NeoBox(
      fill: NeoColors.paper,
      shadowOffset: 3,
      padding: EdgeInsets.all(14),
      child: Row(
        children: <Widget>[
          Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: <Widget>[
              _SkeletonBlock(width: 64, height: 14),
              SizedBox(height: 6),
              _SkeletonBlock(width: 56, height: 12),
            ],
          ),
          SizedBox(width: 14),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: <Widget>[
                _SkeletonBlock(width: double.infinity, height: 16),
                SizedBox(height: 8),
                _SkeletonBlock(width: 120, height: 12),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _ErrorView extends StatelessWidget {
  const _ErrorView({super.key, required this.message, required this.onRetry});

  final String message;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    return NeoBox(
      fill: NeoColors.pink,
      shadowOffset: 4,
      padding: const EdgeInsets.all(16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: <Widget>[
          const NeoChip(
            label: 'ERROR',
            fill: NeoColors.error,
            textColor: NeoColors.paper,
          ),
          const SizedBox(height: 12),
          const Text(
            'Unable to load week overview',
            style: TextStyle(
              fontFamily: NeoFonts.display,
              fontSize: 20,
              fontWeight: FontWeight.w700,
              letterSpacing: -0.4,
              color: NeoColors.ink,
            ),
          ),
          const SizedBox(height: 6),
          Text(
            message,
            style: const TextStyle(
              fontFamily: NeoFonts.mono,
              fontSize: 12,
              color: NeoColors.ink,
              height: 1.4,
            ),
          ),
          const SizedBox(height: 14),
          NeoBox(
            key: const Key('retry_button'),
            width: double.infinity,
            height: 48,
            fill: NeoColors.paper,
            shadowOffset: 3,
            onTap: onRetry,
            child: const Center(
              child: Text(
                'RETRY',
                style: TextStyle(
                  fontFamily: NeoFonts.mono,
                  fontSize: 12,
                  fontWeight: FontWeight.w700,
                  letterSpacing: 0.6,
                  color: NeoColors.ink,
                ),
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _WeekSummaryCard extends StatelessWidget {
  const _WeekSummaryCard({
    required this.summary,
    required this.offset,
    required this.onPrevious,
    required this.onToday,
    required this.onNext,
  });

  final WeekOverviewSummary summary;
  final int offset;
  final VoidCallback onPrevious;
  final VoidCallback onToday;
  final VoidCallback onNext;

  @override
  Widget build(BuildContext context) {
    final totalLabel = summary.totalEvents == 1
        ? '1 EVENT'
        : '${summary.totalEvents} EVENTS';

    final String freeLabel;
    if (summary.freeDayCount == 0) {
      freeLabel = 'NO FREE DAYS';
    } else if (summary.freeDayCount == 1) {
      freeLabel = '1 FREE DAY';
    } else {
      freeLabel = '${summary.freeDayCount} FREE DAYS';
    }

    final busiest = summary.busiestDay;

    return NeoBox(
      fill: NeoColors.paper,
      shadowOffset: 6,
      padding: const EdgeInsets.all(14),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: <Widget>[
          Text(
            formatWeekRange(summary.weekStart),
            style: const TextStyle(
              fontFamily: NeoFonts.display,
              fontSize: 24,
              fontWeight: FontWeight.w700,
              letterSpacing: -0.5,
              color: NeoColors.ink,
            ),
          ),
          const SizedBox(height: 10),
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: <Widget>[
              NeoChip(
                label: relativeWeekLabel(offset),
                fill: offset == 0 ? NeoColors.green : NeoColors.paper,
              ),
              NeoChip(
                label: totalLabel,
                fill: summary.isEmpty ? NeoColors.paper : NeoColors.blue,
                textColor: summary.isEmpty ? NeoColors.ink : NeoColors.paper,
              ),
              if (summary.isEmpty)
                const NeoChip(label: 'FREE WEEK', fill: NeoColors.green)
              else ...<Widget>[
                if (busiest != null)
                  NeoChip(
                    label:
                        'BUSIEST: ${formatDayShort(busiest.date)} (${busiest.count})',
                    fill: NeoColors.yellow,
                  ),
                NeoChip(
                  label: freeLabel,
                  fill: summary.freeDayCount > 0
                      ? NeoColors.green
                      : NeoColors.paper,
                ),
              ],
            ],
          ),
          const SizedBox(height: 14),
          Row(
            children: <Widget>[
              Expanded(
                child: _NeoNavButton(
                  key: const Key('week_prev_button'),
                  label: '‹ PREV',
                  semanticLabel: 'Previous week',
                  fill: NeoColors.paper,
                  onTap: onPrevious,
                ),
              ),
              const SizedBox(width: 8),
              Expanded(
                child: Opacity(
                  opacity: offset == 0 ? 0.55 : 1.0,
                  child: _NeoNavButton(
                    key: const Key('week_today_button'),
                    label: 'TODAY',
                    semanticLabel: 'Back to this week',
                    fill: offset == 0 ? NeoColors.paper : NeoColors.yellow,
                    onTap: onToday,
                  ),
                ),
              ),
              const SizedBox(width: 8),
              Expanded(
                child: _NeoNavButton(
                  key: const Key('week_next_button'),
                  label: 'NEXT ›',
                  semanticLabel: 'Next week',
                  fill: NeoColors.paper,
                  onTap: onNext,
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }
}

class _NeoNavButton extends StatelessWidget {
  const _NeoNavButton({
    super.key,
    required this.label,
    required this.semanticLabel,
    required this.fill,
    required this.onTap,
  });

  final String label;
  final String semanticLabel;
  final Color fill;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return Semantics(
      button: true,
      label: semanticLabel,
      child: Tooltip(
        message: semanticLabel,
        child: NeoBox(
          height: 48,
          fill: fill,
          borderWidth: 2.5,
          shadowOffset: 3,
          padding: const EdgeInsets.symmetric(horizontal: 8),
          onTap: onTap,
          child: Center(
            child: Text(
              label,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style: const TextStyle(
                fontFamily: NeoFonts.mono,
                fontSize: 12,
                fontWeight: FontWeight.w700,
                letterSpacing: 0.6,
                color: NeoColors.ink,
              ),
            ),
          ),
        ),
      ),
    );
  }
}

class _EmptyWeekBanner extends StatelessWidget {
  const _EmptyWeekBanner({super.key});

  @override
  Widget build(BuildContext context) {
    return const NeoBox(
      fill: NeoColors.yellow,
      shadowOffset: 4,
      padding: EdgeInsets.all(16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: <Widget>[
          Text(
            'Nothing planned this week',
            style: TextStyle(
              fontFamily: NeoFonts.display,
              fontSize: 20,
              fontWeight: FontWeight.w700,
              letterSpacing: -0.4,
              color: NeoColors.ink,
            ),
          ),
          SizedBox(height: 6),
          Text(
            'All 7 days are wide open. Tap any day below to confirm.',
            style: TextStyle(
              fontFamily: NeoFonts.mono,
              fontSize: 12,
              color: NeoColors.ink,
            ),
          ),
        ],
      ),
    );
  }
}

class _WeeklyBarChartCard extends StatelessWidget {
  const _WeeklyBarChartCard({
    required this.summary,
    required this.selectedDayIndex,
    required this.today,
    required this.onSelectDay,
  });

  final WeekOverviewSummary summary;
  final int selectedDayIndex;
  final DateTime today;
  final ValueChanged<int> onSelectDay;

  @override
  Widget build(BuildContext context) {
    return NeoBox(
      fill: NeoColors.paper,
      shadowOffset: 6,
      padding: const EdgeInsets.all(14),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: <Widget>[
          const Row(
            children: <Widget>[
              Text(
                'WEEKLY LOAD',
                style: TextStyle(
                  fontFamily: NeoFonts.display,
                  fontSize: 14,
                  fontWeight: FontWeight.w700,
                  letterSpacing: -0.1,
                  color: NeoColors.ink,
                ),
              ),
              Spacer(),
              Text(
                'TAP A DAY',
                style: TextStyle(
                  fontFamily: NeoFonts.mono,
                  fontSize: 11,
                  fontWeight: FontWeight.w700,
                  color: NeoColors.ink,
                ),
              ),
            ],
          ),
          const SizedBox(height: 12),
          Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: List<Widget>.generate(summary.days.length, (index) {
              final day = summary.days[index];
              final isSelected = index == selectedDayIndex;
              final isBusiest =
                  summary.maxDayCount > 0 && day.count == summary.maxDayCount;
              final isToday = day.date == today;

              return Expanded(
                child: _DayBarColumn(
                  key: Key('day_bar_$index'),
                  day: day,
                  maxCount: summary.maxDayCount,
                  isSelected: isSelected,
                  isBusiest: isBusiest,
                  isToday: isToday,
                  onTap: () => onSelectDay(index),
                ),
              );
            }),
          ),
        ],
      ),
    );
  }
}

class _DayBarColumn extends StatelessWidget {
  const _DayBarColumn({
    super.key,
    required this.day,
    required this.maxCount,
    required this.isSelected,
    required this.isBusiest,
    required this.isToday,
    required this.onTap,
  });

  final DaySummary day;
  final int maxCount;
  final bool isSelected;
  final bool isBusiest;
  final bool isToday;
  final VoidCallback onTap;

  static const double _trackHeight = 108;
  static const double _emptyBarHeight = 10;
  static const double _minFilledHeight = 24;
  static const double _maxFilledHeight = 104;

  @override
  Widget build(BuildContext context) {
    final double barHeight;
    if (day.count == 0 || maxCount == 0) {
      barHeight = _emptyBarHeight;
    } else {
      final ratio = day.count / maxCount;
      barHeight =
          _minFilledHeight + (ratio * (_maxFilledHeight - _minFilledHeight));
    }

    final Color barColor;
    if (day.count == 0) {
      barColor = isSelected ? NeoColors.green : NeoColors.bg;
    } else if (isSelected) {
      barColor = NeoColors.yellow;
    } else if (isBusiest) {
      barColor = NeoColors.pink;
    } else {
      barColor = NeoColors.blue;
    }

    final eventWord = day.count == 1 ? 'event' : 'events';
    final semanticLabel =
        '${formatDayFull(day.date)}, ${day.count} $eventWord${isToday ? ', today' : ''}';

    return Semantics(
      button: true,
      selected: isSelected,
      label: semanticLabel,
      child: InkWell(
        onTap: onTap,
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 2),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: <Widget>[
              Text(
                '${day.count}',
                style: TextStyle(
                  fontFamily: NeoFonts.mono,
                  fontSize: 12,
                  fontWeight: isSelected ? FontWeight.w700 : FontWeight.w500,
                  color: NeoColors.ink,
                ),
              ),
              const SizedBox(height: 6),
              SizedBox(
                height: _trackHeight,
                child: Align(
                  alignment: Alignment.bottomCenter,
                  child: Container(
                    width: double.infinity,
                    margin: const EdgeInsets.symmetric(horizontal: 3),
                    height: barHeight,
                    decoration: BoxDecoration(
                      color: barColor,
                      border: Border.all(
                        color: NeoColors.ink,
                        width: isSelected ? 3.0 : 2.0,
                      ),
                      boxShadow: isSelected
                          ? const <BoxShadow>[
                              BoxShadow(
                                color: NeoColors.ink,
                                offset: Offset(3, 3),
                                blurRadius: 0,
                              ),
                            ]
                          : null,
                    ),
                  ),
                ),
              ),
              const SizedBox(height: 6),
              Container(
                width: double.infinity,
                height: 36,
                padding: const EdgeInsets.symmetric(horizontal: 2),
                decoration: BoxDecoration(
                  color: isSelected ? NeoColors.yellow : Colors.transparent,
                  border: Border.all(
                    color: isSelected ? NeoColors.ink : Colors.transparent,
                    width: isSelected ? 2 : 0,
                  ),
                ),
                child: FittedBox(
                  fit: BoxFit.scaleDown,
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    children: <Widget>[
                      Text(
                        formatDayShort(day.date),
                        style: TextStyle(
                          fontFamily: NeoFonts.mono,
                          fontSize: 10.5,
                          fontWeight: isSelected
                              ? FontWeight.w700
                              : FontWeight.w500,
                          color: NeoColors.ink,
                        ),
                      ),
                      const SizedBox(height: 1),
                      Row(
                        mainAxisSize: MainAxisSize.min,
                        children: <Widget>[
                          Text(
                            '${day.date.day}',
                            style: TextStyle(
                              fontFamily: NeoFonts.mono,
                              fontSize: 10.5,
                              fontWeight: isSelected
                                  ? FontWeight.w700
                                  : FontWeight.w400,
                              color: NeoColors.ink,
                            ),
                          ),
                          if (isToday) ...<Widget>[
                            const SizedBox(width: 3),
                            Container(
                              width: 5,
                              height: 5,
                              decoration: const BoxDecoration(
                                color: NeoColors.ink,
                                shape: BoxShape.circle,
                              ),
                            ),
                          ],
                        ],
                      ),
                    ],
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _SelectedDaySchedule extends StatelessWidget {
  const _SelectedDaySchedule({
    required this.day,
    required this.isToday,
    required this.onOpenEvent,
  });

  final DaySummary day;
  final bool isToday;
  final ValueChanged<WeekOccurrence> onOpenEvent;

  @override
  Widget build(BuildContext context) {
    final countLabel = day.isEmpty
        ? 'FREE DAY'
        : day.count == 1
        ? '1 EVENT'
        : '${day.count} EVENTS';

    final subtitleDetail = day.isEmpty
        ? 'Free day'
        : day.count == 1
        ? '1 event'
        : '${day.count} events';

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: <Widget>[
        NeoBox(
          fill: isToday ? NeoColors.green : NeoColors.paper,
          shadowOffset: 4,
          padding: const EdgeInsets.all(12),
          child: Row(
            children: <Widget>[
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: <Widget>[
                    Wrap(
                      spacing: 8,
                      runSpacing: 4,
                      crossAxisAlignment: WrapCrossAlignment.center,
                      children: <Widget>[
                        Text(
                          formatDayUpper(day.date),
                          style: const TextStyle(
                            fontFamily: NeoFonts.display,
                            fontSize: 18,
                            fontWeight: FontWeight.w700,
                            letterSpacing: -0.4,
                            color: NeoColors.ink,
                          ),
                        ),
                        if (isToday)
                          const NeoChip(
                            key: Key('today_chip'),
                            label: 'TODAY',
                            fill: NeoColors.yellow,
                          ),
                      ],
                    ),
                    const SizedBox(height: 3),
                    Text(
                      '${formatMonthDay(day.date)} · $subtitleDetail',
                      style: const TextStyle(
                        fontFamily: NeoFonts.mono,
                        fontSize: 12,
                        color: NeoColors.ink,
                      ),
                    ),
                  ],
                ),
              ),
              const SizedBox(width: 10),
              NeoChip(
                label: countLabel,
                fill: day.isEmpty ? NeoColors.green : NeoColors.yellow,
              ),
            ],
          ),
        ),
        const SizedBox(height: 12),
        if (day.isEmpty)
          _EmptyDayCard(key: const Key('empty_day_card'), date: day.date)
        else
          ...List<Widget>.generate(day.occurrences.length, (index) {
            final occ = day.occurrences[index];
            final isOverlapping = day.overlapping[index];
            return Padding(
              padding: EdgeInsets.only(top: index == 0 ? 0 : 10),
              child: _OccurrenceCard(
                occurrence: occ,
                isOverlapping: isOverlapping,
                onTap: () => onOpenEvent(occ),
              ),
            );
          }),
      ],
    );
  }
}

class _EmptyDayCard extends StatelessWidget {
  const _EmptyDayCard({super.key, required this.date});

  final DateTime date;

  @override
  Widget build(BuildContext context) {
    return DashedNeoBox(
      child: Center(
        child: Text(
          'No events on ${formatDayFull(date)}.\nThis day is open.',
          textAlign: TextAlign.center,
          style: const TextStyle(
            fontFamily: NeoFonts.mono,
            fontSize: 12,
            color: NeoColors.ink,
            height: 1.45,
          ),
        ),
      ),
    );
  }
}

class _OccurrenceCard extends StatelessWidget {
  const _OccurrenceCard({
    required this.occurrence,
    required this.isOverlapping,
    required this.onTap,
  });

  final WeekOccurrence occurrence;
  final bool isOverlapping;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final fill = NeoColors.eventColorForId(occurrence.eventId);

    return Semantics(
      button: true,
      label: '${occurrence.title}, open details',
      child: NeoBox(
        key: Key('event_card_${occurrence.eventId}'),
        fill: fill,
        shadowOffset: 3,
        padding: const EdgeInsets.all(12),
        onTap: onTap,
        child: IntrinsicHeight(
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: <Widget>[
              SizedBox(
                width: 82,
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  mainAxisAlignment: MainAxisAlignment.center,
                  children: <Widget>[
                    Text(
                      formatTime12h(occurrence.start),
                      style: const TextStyle(
                        fontFamily: NeoFonts.mono,
                        fontSize: 13,
                        fontWeight: FontWeight.w700,
                        color: NeoColors.ink,
                      ),
                    ),
                    const SizedBox(height: 2),
                    Text(
                      '→ ${formatTime12h(occurrence.end)}',
                      style: const TextStyle(
                        fontFamily: NeoFonts.mono,
                        fontSize: 11,
                        fontWeight: FontWeight.w400,
                        color: NeoColors.ink,
                      ),
                    ),
                  ],
                ),
              ),
              const VerticalDivider(
                width: 24,
                thickness: 2,
                color: NeoColors.ink,
              ),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  mainAxisAlignment: MainAxisAlignment.center,
                  children: <Widget>[
                    if (isOverlapping) ...<Widget>[
                      const NeoChip(label: 'OVERLAP', fill: NeoColors.pink),
                      const SizedBox(height: 6),
                    ],
                    Text(
                      occurrence.title,
                      maxLines: 2,
                      overflow: TextOverflow.ellipsis,
                      style: const TextStyle(
                        fontFamily: NeoFonts.display,
                        fontSize: 16,
                        fontWeight: FontWeight.w700,
                        letterSpacing: -0.3,
                        color: NeoColors.ink,
                      ),
                    ),
                  ],
                ),
              ),
              const SizedBox(width: 6),
              const Center(
                child: Icon(
                  Icons.chevron_right,
                  size: 20,
                  color: NeoColors.ink,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
