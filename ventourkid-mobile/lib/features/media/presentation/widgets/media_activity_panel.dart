import 'dart:async';
import 'dart:io';
import 'dart:math' as math;
import 'dart:typed_data';
import 'dart:ui' as ui;

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:geolocator/geolocator.dart';
import 'package:map4d_map/map4d_map.dart';
import 'package:path_provider/path_provider.dart';
import 'package:share_plus/share_plus.dart';

import '../../../../app/providers.dart';
import '../../../../shared/theme/app_theme.dart';
import '../../domain/entities/media_activity_record.dart';

class MediaActivityPanel extends ConsumerStatefulWidget {
  const MediaActivityPanel({super.key, required this.tourId});

  final String tourId;

  @override
  ConsumerState<MediaActivityPanel> createState() => _MediaActivityPanelState();
}

class _MediaActivityPanelState extends ConsumerState<MediaActivityPanel> {
  Timer? _timer;
  StreamSubscription<Position>? _positionSubscription;
  DateTime? _startedAt;
  Duration _elapsed = Duration.zero;
  double _distanceMeters = 0;
  List<ActivityCoordinate> _points = const [];
  List<MediaActivityRecord> _records = const [];
  String _period = 'WEEK';
  String? _error;
  bool _starting = false;
  bool _sharing = false;

  bool get _tracking => _startedAt != null;

  @override
  void initState() {
    super.initState();
    _loadHistory();
  }

  @override
  void dispose() {
    _timer?.cancel();
    _positionSubscription?.cancel();
    super.dispose();
  }

  Future<void> _loadHistory() async {
    final records = await ref
        .read(mediaActivityLocalDataSourceProvider)
        .getRecords(widget.tourId);
    if (!mounted) return;
    setState(() => _records = records);
  }

  Future<void> _startTracking() async {
    setState(() {
      _starting = true;
      _error = null;
    });
    try {
      final permissionGranted = await _ensureLocationPermission();
      if (!permissionGranted) return;

      final first = await Geolocator.getCurrentPosition(
        locationSettings: const LocationSettings(
          accuracy: LocationAccuracy.best,
        ),
      );
      final firstPoint = ActivityCoordinate(first.latitude, first.longitude);
      final startedAt = DateTime.now();

      setState(() {
        _startedAt = startedAt;
        _elapsed = Duration.zero;
        _distanceMeters = 0;
        _points = [firstPoint];
      });

      _timer = Timer.periodic(const Duration(seconds: 1), (_) {
        final startedAt = _startedAt;
        if (startedAt == null || !mounted) return;
        setState(() => _elapsed = DateTime.now().difference(startedAt));
      });

      _positionSubscription = Geolocator.getPositionStream(
        locationSettings: const LocationSettings(
          accuracy: LocationAccuracy.best,
          distanceFilter: 5,
        ),
      ).listen(_addPosition, onError: _handleLocationStreamError);
    } finally {
      if (mounted) setState(() => _starting = false);
    }
  }

  Future<bool> _ensureLocationPermission() async {
    final serviceEnabled = await Geolocator.isLocationServiceEnabled();
    if (!serviceEnabled) {
      setState(() => _error = 'Hay bat GPS de ghi lai duong di.');
      return false;
    }

    var permission = await Geolocator.checkPermission();
    if (permission == LocationPermission.denied) {
      permission = await Geolocator.requestPermission();
    }
    if (permission == LocationPermission.denied) {
      setState(() => _error = 'Can cap quyen vi tri de do quang duong.');
      return false;
    }
    if (permission == LocationPermission.deniedForever) {
      setState(
        () =>
            _error = 'Quyen vi tri dang bi khoa. Mo Settings de cap quyen lai.',
      );
      return false;
    }
    return true;
  }

  void _addPosition(Position position) {
    if (!_tracking) return;
    if (position.accuracy > 80) return;

    final next = ActivityCoordinate(position.latitude, position.longitude);
    final currentPoints = [..._points];
    final previous = currentPoints.isEmpty ? null : currentPoints.last;
    var distanceDelta = 0.0;
    if (previous != null) {
      distanceDelta = Geolocator.distanceBetween(
        previous.latitude,
        previous.longitude,
        next.latitude,
        next.longitude,
      );
      if (distanceDelta < 2) return;
    }
    currentPoints.add(next);
    setState(() {
      _points = currentPoints;
      _distanceMeters += distanceDelta;
    });
  }

  void _handleLocationStreamError(Object error) {
    if (!mounted) return;
    setState(() => _error = 'Khong doc duoc GPS on dinh. Thu lai sau.');
  }

  Future<void> _stopTracking() async {
    final startedAt = _startedAt;
    if (startedAt == null) return;

    await _positionSubscription?.cancel();
    _positionSubscription = null;
    _timer?.cancel();
    _timer = null;

    final record = MediaActivityRecord(
      id: 'activity-${DateTime.now().microsecondsSinceEpoch}',
      tourId: widget.tourId,
      startedAt: startedAt,
      endedAt: DateTime.now(),
      distanceMeters: _distanceMeters,
      points: List<ActivityCoordinate>.from(_points),
    );
    await ref.read(mediaActivityLocalDataSourceProvider).saveRecord(record);
    if (!mounted) return;
    setState(() {
      _startedAt = null;
      _elapsed = Duration.zero;
      _records = [record, ..._records];
    });
  }

  Future<void> _shareRecord(MediaActivityRecord record) async {
    setState(() => _sharing = true);
    try {
      final bytes = await _buildShareImage(record);
      final directory = await getTemporaryDirectory();
      final file = File('${directory.path}/${record.id}.png');
      await file.writeAsBytes(bytes, flush: true);
      await SharePlus.instance.share(
        ShareParams(
          files: [XFile(file.path, mimeType: 'image/png')],
          subject: 'Thanh tich di chuyen',
          text:
              'Toi vua hoan thanh ${_distanceLabel(record.distanceMeters)} trong ${_durationLabel(record.duration)}.',
        ),
      );
    } finally {
      if (mounted) setState(() => _sharing = false);
    }
  }

  Future<Uint8List> _buildShareImage(MediaActivityRecord record) async {
    const size = Size(1080, 1080);
    final recorder = ui.PictureRecorder();
    final canvas = Canvas(recorder);
    final paint = Paint()..color = const Color(0xFFF8FAFC);
    canvas.drawRect(Offset.zero & size, paint);

    final routeBounds = Rect.fromLTWH(96, 276, 888, 520);
    final cardPaint = Paint()..color = Colors.white;
    canvas.drawRRect(
      RRect.fromRectAndRadius(routeBounds, const Radius.circular(28)),
      cardPaint,
    );
    _drawRoute(canvas, routeBounds.deflate(42), record.points, 10);

    _drawText(
      canvas,
      'VentourKids Route',
      const Offset(96, 96),
      fontSize: 54,
      fontWeight: FontWeight.w800,
      color: const Color(0xFF143B48),
    );
    _drawText(
      canvas,
      _dateLabel(record.startedAt),
      const Offset(96, 168),
      fontSize: 30,
      color: const Color(0xFF60717A),
    );
    _drawMetric(
      canvas,
      'Distance',
      _distanceLabel(record.distanceMeters),
      const Offset(96, 850),
    );
    _drawMetric(
      canvas,
      'Time',
      _durationLabel(record.duration),
      const Offset(396, 850),
    );
    _drawMetric(
      canvas,
      'Pace',
      _paceLabel(record.paceSecondsPerKm),
      const Offset(696, 850),
    );

    final picture = recorder.endRecording();
    final image = await picture.toImage(
      size.width.toInt(),
      size.height.toInt(),
    );
    final byteData = await image.toByteData(format: ui.ImageByteFormat.png);
    return byteData!.buffer.asUint8List();
  }

  List<MediaActivityRecord> get _visibleRecords {
    final now = DateTime.now();
    return _records.where((record) {
      if (_period == 'MONTH') {
        return record.startedAt.year == now.year &&
            record.startedAt.month == now.month;
      }
      final weekStart = DateTime(
        now.year,
        now.month,
        now.day,
      ).subtract(Duration(days: now.weekday - DateTime.monday));
      return record.startedAt.isAfter(weekStart) ||
          _isSameDate(record.startedAt, weekStart);
    }).toList();
  }

  @override
  Widget build(BuildContext context) {
    final currentDuration = _tracking ? _elapsed : Duration.zero;
    final latestRecordPoints = _records.isEmpty
        ? const <ActivityCoordinate>[]
        : _records.first.points;
    final points = _tracking ? _points : latestRecordPoints;
    return RefreshIndicator(
      onRefresh: _loadHistory,
      child: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          _TrackerHeader(
            tracking: _tracking,
            starting: _starting,
            elapsed: currentDuration,
            distanceMeters: _distanceMeters,
            paceSecondsPerKm: _paceSeconds(_distanceMeters, currentDuration),
            onStart: _startTracking,
            onStop: _stopTracking,
          ),
          if (_error != null) ...[
            const SizedBox(height: 12),
            _InlineWarning(message: _error!),
          ],
          const SizedBox(height: 12),
          _RouteMap(points: points),
          const SizedBox(height: 16),
          _HistoryHeader(
            period: _period,
            onPeriodChanged: (value) => setState(() => _period = value),
          ),
          const SizedBox(height: 8),
          if (_visibleRecords.isEmpty)
            const _EmptyHistory()
          else
            for (final record in _visibleRecords) ...[
              _ActivityRecordTile(
                record: record,
                sharing: _sharing,
                onShare: () => _shareRecord(record),
              ),
              const SizedBox(height: 10),
            ],
        ],
      ),
    );
  }
}

class _TrackerHeader extends StatelessWidget {
  const _TrackerHeader({
    required this.tracking,
    required this.starting,
    required this.elapsed,
    required this.distanceMeters,
    required this.paceSecondsPerKm,
    required this.onStart,
    required this.onStop,
  });

  final bool tracking;
  final bool starting;
  final Duration elapsed;
  final double distanceMeters;
  final double? paceSecondsPerKm;
  final VoidCallback onStart;
  final VoidCallback onStop;

  @override
  Widget build(BuildContext context) {
    return DecoratedBox(
      decoration: BoxDecoration(
        color: AppTheme.surfaceLowest,
        border: Border.all(color: AppTheme.outlineVariant),
        borderRadius: BorderRadius.circular(8),
      ),
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                const Icon(Icons.directions_run_rounded),
                const SizedBox(width: 8),
                Expanded(
                  child: Text(
                    tracking ? 'Dang ghi GPS' : 'Nhat ky di chuyen',
                    style: Theme.of(context).textTheme.titleMedium,
                  ),
                ),
                FilledButton.icon(
                  onPressed: starting ? null : (tracking ? onStop : onStart),
                  icon: starting
                      ? const SizedBox.square(
                          dimension: 16,
                          child: CircularProgressIndicator(strokeWidth: 2),
                        )
                      : Icon(
                          tracking
                              ? Icons.stop_circle_outlined
                              : Icons.play_circle_outline_rounded,
                        ),
                  label: Text(tracking ? 'Dung' : 'Bat dau'),
                ),
              ],
            ),
            const SizedBox(height: 14),
            Row(
              children: [
                Expanded(
                  child: _MetricCard(
                    label: 'Thoi gian',
                    value: _durationLabel(elapsed),
                  ),
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: _MetricCard(
                    label: 'Quang duong',
                    value: _distanceLabel(distanceMeters),
                  ),
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: _MetricCard(
                    label: 'Pace',
                    value: _paceLabel(paceSecondsPerKm),
                  ),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}

class _MetricCard extends StatelessWidget {
  const _MetricCard({required this.label, required this.value});

  final String label;
  final String value;

  @override
  Widget build(BuildContext context) {
    return DecoratedBox(
      decoration: BoxDecoration(
        color: AppTheme.surfaceLight,
        borderRadius: BorderRadius.circular(8),
      ),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 12),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              label,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style: Theme.of(context).textTheme.labelSmall?.copyWith(
                color: AppTheme.onSurfaceVariant,
              ),
            ),
            const SizedBox(height: 4),
            FittedBox(
              fit: BoxFit.scaleDown,
              alignment: Alignment.centerLeft,
              child: Text(
                value,
                style: Theme.of(context).textTheme.titleMedium,
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _RouteMap extends StatefulWidget {
  const _RouteMap({required this.points});

  final List<ActivityCoordinate> points;

  @override
  State<_RouteMap> createState() => _RouteMapState();
}

class _RouteMapState extends State<_RouteMap> {
  MFMapViewController? _controller;

  List<MFLatLng> get _coordinates => widget.points
      .map((point) => MFLatLng(point.latitude, point.longitude))
      .toList();

  Future<void> _fitRoute() async {
    final controller = _controller;
    final points = _coordinates;
    if (controller == null || points.isEmpty) return;
    if (points.length == 1) {
      await controller.animateCamera(
        MFCameraUpdate.newLatLngZoom(points.first, 15),
      );
      return;
    }
    final minLat = points.map((point) => point.latitude).reduce(math.min);
    final maxLat = points.map((point) => point.latitude).reduce(math.max);
    final minLng = points.map((point) => point.longitude).reduce(math.min);
    final maxLng = points.map((point) => point.longitude).reduce(math.max);
    await controller.animateCamera(
      MFCameraUpdate.newLatLngBounds(
        MFLatLngBounds(
          southwest: MFLatLng(minLat, minLng),
          northeast: MFLatLng(maxLat, maxLng),
        ),
        48,
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final points = _coordinates;
    if (points.isEmpty) {
      return const AspectRatio(
        aspectRatio: 1.45,
        child: DecoratedBox(
          decoration: BoxDecoration(
            color: Color(0xFFE9EEF1),
            borderRadius: BorderRadius.all(Radius.circular(8)),
          ),
          child: Center(
            child: Icon(Icons.map_outlined, size: 48, color: Colors.black45),
          ),
        ),
      );
    }

    return ClipRRect(
      borderRadius: BorderRadius.circular(8),
      child: AspectRatio(
        aspectRatio: 1.45,
        child: MFMapView(
          key: ValueKey('${points.length}-${points.last.latitude}'),
          initialCameraPosition: MFCameraPosition(
            target: points.last,
            zoom: points.length > 1 ? 16 : 15,
          ),
          polylines: points.length > 1
              ? {
                  MFPolyline(
                    polylineId: const MFPolylineId('activity-route'),
                    points: points,
                    color: AppTheme.navy,
                    width: 5,
                  ),
                }
              : const {},
          markers: {
            MFMarker(
              markerId: const MFMarkerId('activity-start'),
              position: points.first,
              infoWindow: const MFInfoWindow(title: 'Điểm bắt đầu'),
            ),
            MFMarker(
              markerId: const MFMarkerId('activity-end'),
              position: points.last,
              infoWindow: const MFInfoWindow(title: 'Điểm kết thúc'),
            ),
          },
          buildingsEnabled: false,
          onMapCreated: (controller) {
            _controller = controller;
            _fitRoute();
          },
        ),
      ),
    );
  }
}

class _HistoryHeader extends StatelessWidget {
  const _HistoryHeader({required this.period, required this.onPeriodChanged});

  final String period;
  final ValueChanged<String> onPeriodChanged;

  @override
  Widget build(BuildContext context) {
    return Row(
      children: [
        Expanded(
          child: Text(
            'Lich su di chuyen',
            style: Theme.of(context).textTheme.titleMedium,
          ),
        ),
        SegmentedButton<String>(
          segments: const [
            ButtonSegment(value: 'WEEK', label: Text('Tuan')),
            ButtonSegment(value: 'MONTH', label: Text('Thang')),
          ],
          selected: {period},
          onSelectionChanged: (values) => onPeriodChanged(values.first),
        ),
      ],
    );
  }
}

class _ActivityRecordTile extends StatelessWidget {
  const _ActivityRecordTile({
    required this.record,
    required this.sharing,
    required this.onShare,
  });

  final MediaActivityRecord record;
  final bool sharing;
  final VoidCallback onShare;

  @override
  Widget build(BuildContext context) {
    return DecoratedBox(
      decoration: BoxDecoration(
        color: AppTheme.surfaceLowest,
        border: Border.all(color: AppTheme.outlineVariant),
        borderRadius: BorderRadius.circular(8),
      ),
      child: Padding(
        padding: const EdgeInsets.all(12),
        child: Row(
          children: [
            SizedBox(
              width: 92,
              height: 72,
              child: CustomPaint(painter: _RoutePreviewPainter(record.points)),
            ),
            const SizedBox(width: 12),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    _dateLabel(record.startedAt),
                    style: Theme.of(context).textTheme.labelLarge,
                  ),
                  const SizedBox(height: 6),
                  Text(
                    '${_distanceLabel(record.distanceMeters)} | ${_durationLabel(record.duration)} | ${_paceLabel(record.paceSecondsPerKm)}',
                    maxLines: 2,
                    overflow: TextOverflow.ellipsis,
                    style: Theme.of(context).textTheme.bodySmall?.copyWith(
                      color: AppTheme.onSurfaceVariant,
                    ),
                  ),
                ],
              ),
            ),
            IconButton.filledTonal(
              tooltip: 'Chia se thanh tich',
              onPressed: sharing ? null : onShare,
              icon: sharing
                  ? const SizedBox.square(
                      dimension: 18,
                      child: CircularProgressIndicator(strokeWidth: 2),
                    )
                  : const Icon(Icons.ios_share_rounded),
            ),
          ],
        ),
      ),
    );
  }
}

class _EmptyHistory extends StatelessWidget {
  const _EmptyHistory();

  @override
  Widget build(BuildContext context) {
    return const Padding(
      padding: EdgeInsets.symmetric(vertical: 32),
      child: Center(
        child: Text(
          'Chua co nhat ky trong khoang thoi gian nay.',
          textAlign: TextAlign.center,
        ),
      ),
    );
  }
}

class _InlineWarning extends StatelessWidget {
  const _InlineWarning({required this.message});

  final String message;

  @override
  Widget build(BuildContext context) {
    return DecoratedBox(
      decoration: BoxDecoration(
        color: const Color(0xFFFFF7E6),
        borderRadius: BorderRadius.circular(8),
        border: Border.all(color: const Color(0xFFFFD080)),
      ),
      child: Padding(
        padding: const EdgeInsets.all(12),
        child: Row(
          children: [
            const Icon(Icons.info_outline_rounded),
            const SizedBox(width: 8),
            Expanded(child: Text(message)),
          ],
        ),
      ),
    );
  }
}

class _RoutePreviewPainter extends CustomPainter {
  const _RoutePreviewPainter(this.points);

  final List<ActivityCoordinate> points;

  @override
  void paint(Canvas canvas, Size size) {
    final rect = Offset.zero & size;
    canvas.drawRRect(
      RRect.fromRectAndRadius(rect, const Radius.circular(8)),
      Paint()..color = const Color(0xFFE9EEF1),
    );
    _drawRoute(canvas, rect.deflate(10), points, 4);
  }

  @override
  bool shouldRepaint(covariant _RoutePreviewPainter oldDelegate) {
    return oldDelegate.points != points;
  }
}

double? _paceSeconds(double meters, Duration duration) {
  if (meters <= 0) return null;
  return duration.inSeconds / (meters / 1000);
}

String _durationLabel(Duration duration) {
  final hours = duration.inHours;
  final minutes = duration.inMinutes.remainder(60).toString().padLeft(2, '0');
  final seconds = duration.inSeconds.remainder(60).toString().padLeft(2, '0');
  return hours > 0 ? '$hours:$minutes:$seconds' : '$minutes:$seconds';
}

String _distanceLabel(double meters) {
  if (meters < 1000) return '${meters.round()} m';
  return '${(meters / 1000).toStringAsFixed(2)} km';
}

String _paceLabel(double? secondsPerKm) {
  if (secondsPerKm == null || secondsPerKm.isNaN || secondsPerKm.isInfinite) {
    return '-- /km';
  }
  final duration = Duration(seconds: secondsPerKm.round());
  final minutes = duration.inMinutes.toString().padLeft(2, '0');
  final seconds = duration.inSeconds.remainder(60).toString().padLeft(2, '0');
  return '$minutes:$seconds /km';
}

String _dateLabel(DateTime date) {
  final day = date.day.toString().padLeft(2, '0');
  final month = date.month.toString().padLeft(2, '0');
  final hour = date.hour.toString().padLeft(2, '0');
  final minute = date.minute.toString().padLeft(2, '0');
  return '$day/$month/${date.year} $hour:$minute';
}

bool _isSameDate(DateTime a, DateTime b) {
  return a.year == b.year && a.month == b.month && a.day == b.day;
}

void _drawRoute(
  Canvas canvas,
  Rect rect,
  List<ActivityCoordinate> points,
  double width,
) {
  if (points.length < 2) {
    canvas.drawCircle(rect.center, width * 2, Paint()..color = AppTheme.navy);
    return;
  }

  final minLat = points.map((point) => point.latitude).reduce(math.min);
  final maxLat = points.map((point) => point.latitude).reduce(math.max);
  final minLng = points.map((point) => point.longitude).reduce(math.min);
  final maxLng = points.map((point) => point.longitude).reduce(math.max);
  final latRange = math.max(maxLat - minLat, 0.00001);
  final lngRange = math.max(maxLng - minLng, 0.00001);

  Offset project(ActivityCoordinate point) {
    final x = rect.left + ((point.longitude - minLng) / lngRange) * rect.width;
    final y =
        rect.bottom - ((point.latitude - minLat) / latRange) * rect.height;
    return Offset(x, y);
  }

  final path = ui.Path()
    ..moveTo(project(points.first).dx, project(points.first).dy);
  for (final point in points.skip(1)) {
    path.lineTo(project(point).dx, project(point).dy);
  }
  canvas.drawPath(
    path,
    Paint()
      ..color = AppTheme.navy
      ..strokeWidth = width
      ..style = PaintingStyle.stroke
      ..strokeCap = StrokeCap.round
      ..strokeJoin = StrokeJoin.round,
  );
  canvas.drawCircle(
    project(points.first),
    width * 1.5,
    Paint()..color = Colors.green,
  );
  canvas.drawCircle(
    project(points.last),
    width * 1.8,
    Paint()..color = Colors.red,
  );
}

void _drawText(
  Canvas canvas,
  String text,
  Offset offset, {
  required double fontSize,
  Color color = Colors.black,
  FontWeight fontWeight = FontWeight.w500,
}) {
  final painter = TextPainter(
    text: TextSpan(
      text: text,
      style: TextStyle(
        color: color,
        fontSize: fontSize,
        fontWeight: fontWeight,
      ),
    ),
    textDirection: TextDirection.ltr,
  )..layout(maxWidth: 900);
  painter.paint(canvas, offset);
}

void _drawMetric(Canvas canvas, String label, String value, Offset offset) {
  _drawText(
    canvas,
    label,
    offset,
    fontSize: 28,
    color: const Color(0xFF60717A),
  );
  _drawText(
    canvas,
    value,
    offset + const Offset(0, 44),
    fontSize: 42,
    fontWeight: FontWeight.w800,
    color: const Color(0xFF143B48),
  );
}
