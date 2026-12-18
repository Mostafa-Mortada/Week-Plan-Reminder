// ignore: deprecated_member_use
import 'package:flutter/material.dart';

/// Font families bundled from the native Android app (`app/src/main/res/font/`).
abstract final class NeoFonts {
  static const String display = 'SpaceGrotesk';
  static const String mono = 'JetBrainsMono';
}

/// Palette and Neobrutalist UI primitives matching native `wp_colors.xml` and `NeoDrawable`.
abstract final class NeoColors {
  static const Color ink = Color(0xFF000000);
  static const Color paper = Color(0xFFFFFFFF);
  static const Color bg = Color(0xFFF4F4F4);
  static const Color yellow = Color(0xFFFFE600);
  static const Color green = Color(0xFF00F58A);
  static const Color blue = Color(0xFF3B82F6);
  static const Color pink = Color(0xFFFF6BD6);
  static const Color orange = Color(0xFFFF8A3D);
  static const Color purple = Color(0xFFB794F6);
  static const Color skeleton = Color(0xFFE2E2E2);
  static const Color error = Color(0xFFC62828);

  static const List<Color> eventPalette = <Color>[
    yellow,
    green,
    blue,
    pink,
    orange,
    purple,
  ];

  /// Mirrors native `EventColors.colorFor` so events keep matching colors across views.
  static Color eventColorForId(int eventId) {
    final index = eventId.abs() % eventPalette.length;
    return eventPalette[index];
  }
}

/// Flat fill, sharp square corners, solid black border, and hard offset shadow.
class NeoBox extends StatelessWidget {
  const NeoBox({
    super.key,
    required this.child,
    this.fill = NeoColors.paper,
    this.borderWidth = 3.0,
    this.shadowOffset = 4.0,
    this.padding,
    this.width,
    this.height,
    this.onTap,
  });

  final Widget child;
  final Color fill;
  final double borderWidth;
  final double shadowOffset;
  final EdgeInsetsGeometry? padding;
  final double? width;
  final double? height;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) {
    Widget content = child;
    if (padding != null) {
      content = Padding(padding: padding!, child: content);
    }

    final decoration = BoxDecoration(
      color: fill,
      border: Border.all(color: NeoColors.ink, width: borderWidth),
      boxShadow: shadowOffset > 0
          ? <BoxShadow>[
              BoxShadow(
                color: NeoColors.ink,
                offset: Offset(shadowOffset, shadowOffset),
                blurRadius: 0,
                spreadRadius: 0,
              ),
            ]
          : null,
    );

    final box = Container(
      width: width,
      height: height,
      decoration: decoration,
      child: content,
    );

    if (onTap == null) return box;

    return Material(
      color: Colors.transparent,
      child: InkWell(
        onTap: onTap,
        splashColor: NeoColors.ink.withValues(alpha: 0.08),
        highlightColor: NeoColors.ink.withValues(alpha: 0.05),
        child: box,
      ),
    );
  }
}

/// Compact uppercase bold tag matching native `WP.Text.Chip`.
class NeoChip extends StatelessWidget {
  const NeoChip({
    super.key,
    required this.label,
    this.fill = NeoColors.paper,
    this.textColor = NeoColors.ink,
    this.borderWidth = 2.0,
    this.shadowOffset = 2.0,
  });

  final String label;
  final Color fill;
  final Color textColor;
  final double borderWidth;
  final double shadowOffset;

  @override
  Widget build(BuildContext context) {
    return NeoBox(
      fill: fill,
      borderWidth: borderWidth,
      shadowOffset: shadowOffset,
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
      child: Text(
        label.toUpperCase(),
        style: TextStyle(
          fontFamily: NeoFonts.mono,
          fontSize: 10.5,
          fontWeight: FontWeight.w700,
          letterSpacing: 0.6,
          color: textColor,
          height: 1.1,
        ),
      ),
    );
  }
}

/// Dashed-border box matching native `item_empty_day.xml` (`NeoDrawable(..., dashed = true)`).
class DashedNeoBox extends StatelessWidget {
  const DashedNeoBox({
    super.key,
    required this.child,
    this.fill = NeoColors.bg,
    this.strokeWidth = 2.0,
    this.dashLength = 6.0,
    this.gapLength = 4.0,
    this.padding = const EdgeInsets.symmetric(horizontal: 14, vertical: 18),
  });

  final Widget child;
  final Color fill;
  final double strokeWidth;
  final double dashLength;
  final double gapLength;
  final EdgeInsetsGeometry padding;

  @override
  Widget build(BuildContext context) {
    return CustomPaint(
      painter: _DashedBorderPainter(
        fill: fill,
        strokeWidth: strokeWidth,
        dashLength: dashLength,
        gapLength: gapLength,
      ),
      child: Padding(padding: padding, child: child),
    );
  }
}

class _DashedBorderPainter extends CustomPainter {
  const _DashedBorderPainter({
    required this.fill,
    required this.strokeWidth,
    required this.dashLength,
    required this.gapLength,
  });

  final Color fill;
  final double strokeWidth;
  final double dashLength;
  final double gapLength;

  @override
  void paint(Canvas canvas, Size size) {
    final rect = Offset.zero & size;
    canvas.drawRect(rect, Paint()..color = fill);

    final half = strokeWidth / 2;
    final inset = Rect.fromLTRB(
      half,
      half,
      size.width - half,
      size.height - half,
    );
    final paint = Paint()
      ..color = NeoColors.ink
      ..style = PaintingStyle.stroke
      ..strokeWidth = strokeWidth;

    _drawDashedLine(canvas, inset.topLeft, inset.topRight, paint);
    _drawDashedLine(canvas, inset.topRight, inset.bottomRight, paint);
    _drawDashedLine(canvas, inset.bottomRight, inset.bottomLeft, paint);
    _drawDashedLine(canvas, inset.bottomLeft, inset.topLeft, paint);
  }

  void _drawDashedLine(Canvas canvas, Offset start, Offset end, Paint paint) {
    final delta = end - start;
    final length = delta.distance;
    if (length <= 0) return;
    final dir = delta / length;
    var distance = 0.0;
    while (distance < length) {
      final segEnd = (distance + dashLength).clamp(0.0, length);
      canvas.drawLine(
        start + dir * distance,
        start + dir * segEnd,
        paint,
      );
      distance += dashLength + gapLength;
    }
  }

  @override
  bool shouldRepaint(covariant _DashedBorderPainter oldDelegate) {
    return fill != oldDelegate.fill ||
        strokeWidth != oldDelegate.strokeWidth ||
        dashLength != oldDelegate.dashLength ||
        gapLength != oldDelegate.gapLength;
  }
}
