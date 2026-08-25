import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../theme/app_theme.dart';
import 'brand_logo.dart';

/// Branded cold-start screen.
///
/// Design (ui-ux-pro-max): Soft UI Evolution + Travel/Tourism sky palette —
/// high-contrast ink on soft sky, brand-first hierarchy, reduced-motion safe,
/// 200–400ms ease-out entrances. Keep a stable [Key] at the call site so the
/// progress animation and logo are not remounted (avoids flicker).
class AppBootstrapSplash extends StatefulWidget {
  const AppBootstrapSplash({
    super.key,
    this.message = 'Đang mở hành trình của bạn…',
  });

  final String message;

  /// Travel sky tokens — shared with [AuthSkyBackground] / native launch.
  static const skyTop = Color(0xFFF0F9FF);
  static const skyMid = Color(0xFFE0F2FE);
  static const skyDeep = Color(0xFFBAE6FD);
  static const sea = Color(0xFF38BDF8);
  static const inkSoft = Color(0xFF0C4A6E);
  static const brandAccent = Color(0xFFF97316);

  @override
  State<AppBootstrapSplash> createState() => _AppBootstrapSplashState();
}

class _AppBootstrapSplashState extends State<AppBootstrapSplash>
    with TickerProviderStateMixin {
  late final AnimationController _enter;
  late final AnimationController _bar;
  late final Animation<double> _logoScale;
  late final Animation<double> _logoOpacity;
  late final Animation<double> _copyOpacity;
  late final Animation<Offset> _copySlide;

  @override
  void initState() {
    super.initState();
    _enter = AnimationController(
      vsync: this,
      duration: const Duration(milliseconds: 720),
    );
    _bar = AnimationController(
      vsync: this,
      duration: const Duration(milliseconds: 1600),
    );

    _logoScale = Tween<double>(begin: 0.92, end: 1).animate(
      CurvedAnimation(
        parent: _enter,
        curve: const Interval(0.0, 0.55, curve: Curves.easeOutCubic),
      ),
    );
    _logoOpacity = Tween<double>(begin: 0, end: 1).animate(
      CurvedAnimation(
        parent: _enter,
        curve: const Interval(0.0, 0.45, curve: Curves.easeOut),
      ),
    );
    _copyOpacity = Tween<double>(begin: 0, end: 1).animate(
      CurvedAnimation(
        parent: _enter,
        curve: const Interval(0.35, 0.85, curve: Curves.easeOut),
      ),
    );
    _copySlide = Tween<Offset>(
      begin: const Offset(0, 0.12),
      end: Offset.zero,
    ).animate(
      CurvedAnimation(
        parent: _enter,
        curve: const Interval(0.35, 0.9, curve: Curves.easeOutCubic),
      ),
    );

    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      final reduceMotion = MediaQuery.disableAnimationsOf(context);
      if (reduceMotion) {
        _enter.value = 1;
      } else {
        _enter.forward();
        _bar.repeat();
      }
    });
  }

  @override
  void dispose() {
    _enter.dispose();
    _bar.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final reduceMotion = MediaQuery.disableAnimationsOf(context);
    final textTheme = Theme.of(context).textTheme;

    return AnnotatedRegion<SystemUiOverlayStyle>(
      value: SystemUiOverlayStyle.dark.copyWith(
        statusBarColor: Colors.transparent,
        systemNavigationBarColor: AppBootstrapSplash.skyTop,
        systemNavigationBarIconBrightness: Brightness.dark,
      ),
      child: Semantics(
        label: 'VentourKids, đang khởi động ứng dụng',
        child: Scaffold(
          body: Stack(
            fit: StackFit.expand,
            children: [
              const _SplashSkyBackdrop(),
              SafeArea(
                child: Padding(
                  padding: const EdgeInsets.symmetric(horizontal: 28),
                  child: Column(
                    children: [
                      const Spacer(flex: 3),
                      AnimatedBuilder(
                        animation: _enter,
                        builder: (context, child) {
                          return Opacity(
                            opacity: _logoOpacity.value,
                            child: Transform.scale(
                              scale: _logoScale.value,
                              child: child,
                            ),
                          );
                        },
                        child: const _BrandMark(),
                      ),
                      const SizedBox(height: 22),
                      SlideTransition(
                        position: _copySlide,
                        child: FadeTransition(
                          opacity: _copyOpacity,
                          child: Column(
                            children: [
                              Text(
                                'VentourKids',
                                textAlign: TextAlign.center,
                                style: textTheme.headlineSmall?.copyWith(
                                  color: AppBootstrapSplash.inkSoft,
                                  fontWeight: FontWeight.w800,
                                  letterSpacing: -0.4,
                                  height: 1.15,
                                ),
                              ),
                              const SizedBox(height: 8),
                              Text(
                                'An toàn trên mọi hành trình',
                                textAlign: TextAlign.center,
                                style: textTheme.bodyMedium?.copyWith(
                                  color: AppBootstrapSplash.inkSoft.withValues(
                                    alpha: 0.78,
                                  ),
                                  height: 1.4,
                                  fontWeight: FontWeight.w600,
                                  fontSize: 15,
                                ),
                              ),
                            ],
                          ),
                        ),
                      ),
                      const Spacer(flex: 2),
                      FadeTransition(
                        opacity: _copyOpacity,
                        child: Column(
                          children: [
                            RepaintBoundary(
                              child: ClipRRect(
                                borderRadius: BorderRadius.circular(999),
                                child: SizedBox(
                                  height: 5,
                                  width: double.infinity,
                                  child: reduceMotion
                                      ? const _StaticProgressBar()
                                      : AnimatedBuilder(
                                          animation: _bar,
                                          builder: (context, _) {
                                            final t = Curves.easeInOut
                                                .transform(_bar.value);
                                            final start = (t * 1.35) - 0.35;
                                            final end = start + 0.38;
                                            return CustomPaint(
                                              painter: _BarPainter(
                                                start: start.clamp(0.0, 1.0),
                                                end: end.clamp(0.0, 1.0),
                                                track: AppTheme.primary
                                                    .withValues(alpha: 0.16),
                                                fill: AppTheme.primary,
                                                accent:
                                                    AppBootstrapSplash.brandAccent,
                                              ),
                                              size: const Size(
                                                double.infinity,
                                                5,
                                              ),
                                            );
                                          },
                                        ),
                                ),
                              ),
                            ),
                            const SizedBox(height: 14),
                            Text(
                              widget.message,
                              textAlign: TextAlign.center,
                              style: textTheme.bodySmall?.copyWith(
                                color: AppBootstrapSplash.inkSoft.withValues(
                                  alpha: 0.72,
                                ),
                                fontWeight: FontWeight.w600,
                                fontSize: 13,
                              ),
                            ),
                          ],
                        ),
                      ),
                      const Spacer(flex: 1),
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

class _SplashSkyBackdrop extends StatelessWidget {
  const _SplashSkyBackdrop();

  @override
  Widget build(BuildContext context) {
    return const Stack(
      fit: StackFit.expand,
      children: [
        DecoratedBox(
          decoration: BoxDecoration(
            gradient: LinearGradient(
              begin: Alignment.topCenter,
              end: Alignment.bottomCenter,
              colors: [
                AppBootstrapSplash.skyTop,
                AppBootstrapSplash.skyMid,
                AppBootstrapSplash.skyDeep,
                Color(0xFF7DD3FC),
              ],
              stops: [0.0, 0.38, 0.72, 1.0],
            ),
          ),
        ),
        // Soft light fields — atmosphere without clutter (Soft UI Evolution).
        Positioned(
          top: -56,
          right: -40,
          child: _GlowOrb(
            diameter: 200,
            color: Color(0xA3FFFFFF),
          ),
        ),
        Positioned(
          top: 96,
          left: -72,
          child: _GlowOrb(
            diameter: 170,
            color: Color(0x332563EB),
          ),
        ),
        Positioned(
          bottom: 120,
          right: -48,
          child: _GlowOrb(
            diameter: 220,
            color: Color(0x3328BDF8),
          ),
        ),
        Positioned(
          bottom: -28,
          left: 24,
          child: _GlowOrb(
            diameter: 140,
            color: Color(0x33F97316),
          ),
        ),
      ],
    );
  }
}

class _GlowOrb extends StatelessWidget {
  const _GlowOrb({required this.diameter, required this.color});

  final double diameter;
  final Color color;

  @override
  Widget build(BuildContext context) {
    return IgnorePointer(
      child: Container(
        width: diameter,
        height: diameter,
        decoration: BoxDecoration(
          shape: BoxShape.circle,
          gradient: RadialGradient(
            colors: [
              color,
              color.withValues(alpha: 0),
            ],
          ),
        ),
      ),
    );
  }
}

/// Soft elevated brand plate — Soft UI Evolution (clear depth, WCAG-friendly).
class _BrandMark extends StatelessWidget {
  const _BrandMark();

  @override
  Widget build(BuildContext context) {
    return Container(
      width: 168,
      height: 168,
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: Colors.white,
        borderRadius: BorderRadius.circular(36),
        border: Border.all(
          color: Colors.white.withValues(alpha: 0.9),
          width: 1.5,
        ),
        boxShadow: [
          BoxShadow(
            color: AppTheme.primary.withValues(alpha: 0.14),
            blurRadius: 32,
            offset: const Offset(0, 14),
          ),
          BoxShadow(
            color: Colors.white.withValues(alpha: 0.7),
            blurRadius: 8,
            offset: const Offset(0, -2),
          ),
        ],
      ),
      child: const ClipRRect(
        borderRadius: BorderRadius.all(Radius.circular(24)),
        child: BrandLogo(size: 140),
      ),
    );
  }
}

class _StaticProgressBar extends StatelessWidget {
  const _StaticProgressBar();

  @override
  Widget build(BuildContext context) {
    return CustomPaint(
      painter: _BarPainter(
        start: 0.15,
        end: 0.55,
        track: AppTheme.primary.withValues(alpha: 0.16),
        fill: AppTheme.primary,
        accent: AppBootstrapSplash.brandAccent,
      ),
      size: const Size(double.infinity, 5),
    );
  }
}

class _BarPainter extends CustomPainter {
  _BarPainter({
    required this.start,
    required this.end,
    required this.track,
    required this.fill,
    required this.accent,
  });

  final double start;
  final double end;
  final Color track;
  final Color fill;
  final Color accent;

  @override
  void paint(Canvas canvas, Size size) {
    final trackPaint = Paint()
      ..color = track
      ..style = PaintingStyle.fill;
    final radius = Radius.circular(size.height);
    canvas.drawRRect(
      RRect.fromRectAndRadius(Offset.zero & size, radius),
      trackPaint,
    );
    if (end <= start) return;
    final left = size.width * start;
    final right = size.width * end;
    final rect = Rect.fromLTRB(left, 0, right, size.height);
    final fillPaint = Paint()
      ..shader = LinearGradient(
        colors: [fill, Color.lerp(fill, accent, 0.55) ?? accent],
      ).createShader(rect)
      ..style = PaintingStyle.fill;
    canvas.drawRRect(
      RRect.fromRectAndRadius(rect, radius),
      fillPaint,
    );
  }

  @override
  bool shouldRepaint(covariant _BarPainter oldDelegate) =>
      oldDelegate.start != start ||
      oldDelegate.end != end ||
      oldDelegate.fill != fill ||
      oldDelegate.accent != accent;
}

/// Lightweight placeholder matching splash sky — no logo remount flicker.
class AppBootstrapHold extends StatelessWidget {
  const AppBootstrapHold({super.key});

  @override
  Widget build(BuildContext context) {
    return const ColoredBox(
      color: AppBootstrapSplash.skyTop,
      child: SizedBox.expand(),
    );
  }
}
