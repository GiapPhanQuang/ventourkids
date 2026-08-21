import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:map4d_map/map4d_map.dart';

import '../../../tracking/presentation/widgets/marker_generator.dart';
import '../../../../shared/theme/app_theme.dart';
import '../../../../shared/widgets/app_back_leading.dart';

/// Search map for a missing-student incident using guide-phone GPS
/// (vehicleLocation / GUIDE_PHONE trail).
class MissingStudentSearchMapScreen extends StatefulWidget {
  const MissingStudentSearchMapScreen({
    super.key,
    required this.studentName,
    required this.snapshot,
  });

  final String studentName;
  final Map<String, dynamic> snapshot;

  @override
  State<MissingStudentSearchMapScreen> createState() =>
      _MissingStudentSearchMapScreenState();
}

class _MissingStudentSearchMapScreenState
    extends State<MissingStudentSearchMapScreen> {
  _TrailPoint? _selectedStudentLocation;
  final Map<String, MFBitmap> _dotBitmaps = {};

  @override
  void initState() {
    super.initState();
    _createDotBitmaps();
  }

  Future<void> _createDotBitmaps() async {
    final bitmaps = await Future.wait([
      createDotMarkerBitmap(Colors.red, diameter: 13),
      createDotMarkerBitmap(Colors.red, diameter: 21),
      createDotMarkerBitmap(AppTheme.primary, diameter: 17),
      createCustomMarkerBitmap(
        '',
        Icons.location_on,
        AppTheme.accentOrange,
        size: 72,
      ),
    ]);
    if (!mounted) return;
    setState(() {
      _dotBitmaps
        ..['student-trail'] = bitmaps[0]
        ..['student-latest'] = bitmaps[1]
        ..['reporter'] = bitmaps[2]
        ..['destination'] = bitmaps[3];
    });
  }

  List<_TrailPoint> get _guidePhoneTrail {
    // Prefer GUIDE_PHONE trail (may still arrive under personalTrackerTrail key).
    final trailMap = widget.snapshot['personalTrackerTrail'] as Map?;
    final trailType = trailMap?['locationType']?.toString().toUpperCase();
    final points = trailMap?['points'] as List?;
    final fromTrail = (points ?? const [])
        .whereType<Map>()
        .map(_trailPointFromMap)
        .whereType<_TrailPoint>()
        .toList(growable: false);
    if (fromTrail.isNotEmpty &&
        (trailType == null ||
            trailType == 'GUIDE_PHONE' ||
            trailType == 'TOUR_GUIDE' ||
            trailType.isEmpty)) {
      return fromTrail;
    }

    // Prefer vehicleLocation (guide-phone on the assigned vehicle).
    final vehicle = widget.snapshot['vehicleLocation'] as Map?;
    final vehicleLatest = _lastLocationPoint(vehicle);
    if (vehicleLatest != null) return [vehicleLatest];

    return const [];
  }

  _TrailPoint? _lastLocationPoint(Map? source) {
    if (source == null) return null;
    final location = source['lastLocation'];
    if (location is Map) return _trailPointFromMap(location);
    // Some payloads put lat/lng on the root.
    return _trailPointFromMap(source);
  }

  _TrailPoint? get _latestGuideLocation {
    final trail = _guidePhoneTrail;
    return trail.isEmpty ? null : trail.last;
  }

  Set<MFPolyline> get _trailPolylines {
    final trail = _guidePhoneTrail;
    if (trail.length < 2) return const <MFPolyline>{};
    return {
      MFPolyline(
        polylineId: const MFPolylineId('missing-student-gps-trail'),
        points: trail.map((point) => point.position).toList(growable: false),
        color: Colors.red.withValues(alpha: 0.72),
        width: 4,
        zIndex: 8,
      ),
    };
  }

  _CheckpointPoint? get _destinationCheckpoint {
    final checkpoints = widget.snapshot['checkpoints'] as Map?;
    final itinerary = checkpoints?['itinerary'] as List? ?? const [];
    final points = itinerary
        .whereType<Map>()
        .map(_checkpointFromMap)
        .whereType<_CheckpointPoint>()
        .toList(growable: false);
    if (points.isEmpty) return null;
    return points.lastWhere(
      (point) => point.kind?.toUpperCase() == 'DROPOFF',
      orElse: () => points.last,
    );
  }

  _TrailPoint? _trailPointFromMap(Map value) {
    final position = _pointFromMap(value);
    if (position == null) return null;
    return _TrailPoint(
      position: position,
      recordedAt: _dateTimeFromApi(value['recordedAt']),
      receivedAt: _dateTimeFromApi(value['receivedAt']),
    );
  }

  /// Incident snapshots created by older API/database configurations may store
  /// an Instant as epoch seconds or milliseconds instead of an ISO string.
  DateTime? _dateTimeFromApi(Object? value) {
    if (value is num) return _dateTimeFromEpoch(value.toDouble());
    final text = value?.toString().trim() ?? '';
    if (text.isEmpty) return null;
    final iso = DateTime.tryParse(text);
    if (iso != null) return iso;
    final epoch = double.tryParse(text);
    return epoch == null ? null : _dateTimeFromEpoch(epoch);
  }

  DateTime? _dateTimeFromEpoch(double epoch) {
    if (!epoch.isFinite || epoch <= 0) return null;
    // Ten-digit values are epoch seconds; thirteen-digit values are millis.
    final milliseconds = epoch.abs() >= 100000000000
        ? epoch.round()
        : (epoch * 1000).round();
    return DateTime.fromMillisecondsSinceEpoch(milliseconds, isUtc: true);
  }

  _CheckpointPoint? _checkpointFromMap(Map value) {
    final position = _pointFromMap(value);
    if (position == null) return null;
    return _CheckpointPoint(
      position: position,
      name: value['name']?.toString() ?? 'Điểm lịch trình',
      kind: value['kind']?.toString(),
    );
  }

  MFLatLng? _pointFromMap(Map value) {
    final latitude = _asDouble(value['latitude'] ?? value['lat']);
    final longitude = _asDouble(value['longitude'] ?? value['lng']);
    if (latitude == null || longitude == null) return null;
    return MFLatLng(latitude, longitude);
  }

  double? _asDouble(Object? value) => value is num
      ? value.toDouble()
      : double.tryParse(value?.toString() ?? '');

  MFLatLng? get _reporterLocation {
    final reporter = widget.snapshot['reporterLocation'] as Map?;
    return reporter == null ? null : _pointFromMap(reporter);
  }

  Set<MFMarker> get _markers {
    final markers = <MFMarker>{};
    final trail = _guidePhoneTrail;
    for (var index = 0; index < trail.length; index++) {
      final point = trail[index];
      final latest = index == trail.length - 1;
      markers.add(MFMarker(
        markerId: MFMarkerId('missing-student-trail-$index'),
        position: point.position,
        icon: _dotBitmaps[latest ? 'student-latest' : 'student-trail'] ??
            MFBitmap.defaultIcon,
        zIndex: latest ? 30 : 12,
        consumeTapEvents: true,
        infoWindow: MFInfoWindow(
          title: latest
              ? 'GPS HDV mới nhất: ${_formatTime(point.receivedAt ?? point.recordedAt)}'
              : 'GPS HDV gửi đến máy chủ: ${_formatTime(point.receivedAt ?? point.recordedAt)}',
        ),
        onTap: () => setState(() => _selectedStudentLocation = point),
      ));
    }
    final destination = _destinationCheckpoint;
    if (destination != null) {
      markers.add(MFMarker(
        markerId: const MFMarkerId('destination-checkpoint'),
        position: destination.position,
        icon: _dotBitmaps['destination'] ?? MFBitmap.defaultIcon,
        zIndex: 20,
        infoWindow: MFInfoWindow(
          title: 'Điểm đến: ${destination.name}',
          snippet: destination.kind ?? 'Checkpoint',
        ),
      ));
    }
    final reporter = _reporterLocation;
    if (reporter != null) {
      markers.add(MFMarker(
        markerId: const MFMarkerId('reporter-location'),
        position: reporter,
        icon: _dotBitmaps['reporter'] ?? MFBitmap.defaultIcon,
        zIndex: 22,
        infoWindow: const MFInfoWindow(title: 'Vị trí người báo cáo'),
      ));
    }
    return markers;
  }

  String _formatTime(DateTime? value) {
    if (value == null) return 'không rõ thời gian';
    final local = value.toLocal();
    return '${local.hour.toString().padLeft(2, '0')}:${local.minute.toString().padLeft(2, '0')}:${local.second.toString().padLeft(2, '0')}';
  }

  @override
  Widget build(BuildContext context) {
    final guideFix = _latestGuideLocation;
    final reporter = _reporterLocation;
    final destination = _destinationCheckpoint;
    final mapTarget = guideFix?.position ??
        reporter ??
        destination?.position ??
        const MFLatLng(21.0285, 105.8048);
    return Scaffold(
      backgroundColor: AppTheme.surfaceLight,
      appBar: AppBar(
        leading: buildAppBackLeading(context),
        title: const Text('Bản đồ tìm kiếm'),
      ),
      body: Column(
        children: [
          Container(
            width: double.infinity,
            padding: const EdgeInsets.all(16),
            color: guideFix == null
                ? AppTheme.errorContainer
                : AppTheme.primarySoft,
            child: Text(
              guideFix == null
                  ? 'Chưa có vị trí GPS điện thoại HDV (xe) được ghi nhận.'
                  : 'Các chấm đỏ là GPS điện thoại HDV trong 60 phút (theo thứ tự máy chủ nhận). Chấm xanh là người báo cáo; ghim cam là checkpoint điểm đến. Đây không phải vị trí học sinh.',
              style: Theme.of(context).textTheme.bodySmall?.copyWith(height: 1.4),
            ),
          ),
          Expanded(
            child: guideFix == null
                ? const Center(
                    child: Text('Chưa có vị trí GPS HDV để hiển thị.'),
                  )
                : kIsWeb
                    ? const _MapFallback()
                    : Stack(
                        children: [
                          MFMapView(
                            initialCameraPosition: MFCameraPosition(
                              target: mapTarget,
                              zoom: 15,
                            ),
                            buildingsEnabled: false,
                            markers: _markers,
                            circles: const <MFCircle>{},
                            polylines: _trailPolylines,
                          ),
                          if (_selectedStudentLocation != null)
                            Positioned(
                              left: 16,
                              right: 16,
                              bottom: 16,
                              child: Material(
                                elevation: 4,
                                borderRadius: BorderRadius.circular(12),
                                color: Colors.white,
                                child: Padding(
                                  padding: const EdgeInsets.all(12),
                                  child: Row(
                                    children: [
                                      const Icon(Icons.access_time, color: AppTheme.primary),
                                      const SizedBox(width: 8),
                                      Expanded(
                                        child: Text(
                                          'Máy chủ nhận lúc: ${_formatTime(_selectedStudentLocation!.receivedAt ?? _selectedStudentLocation!.recordedAt)}',
                                          style: Theme.of(context).textTheme.bodySmall,
                                        ),
                                      ),
                                      IconButton(
                                        tooltip: 'Đóng',
                                        onPressed: () => setState(() => _selectedStudentLocation = null),
                                        icon: const Icon(Icons.close),
                                      ),
                                    ],
                                  ),
                                ),
                              ),
                            ),
                        ],
                      ),
          ),
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 12, 16, 20),
            child: Wrap(
              spacing: 14,
              runSpacing: 8,
              children: [
                const _Legend(color: Colors.red, label: 'GPS điện thoại HDV (60 phút)'),
                const _Legend(color: AppTheme.primary, label: 'Vị trí người báo cáo'),
                const _Legend(
                  color: AppTheme.accentOrange,
                  label: 'Checkpoint điểm đến',
                  icon: Icons.location_on,
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _TrailPoint {
  const _TrailPoint({
    required this.position,
    required this.recordedAt,
    required this.receivedAt,
  });

  final MFLatLng position;
  final DateTime? recordedAt;
  final DateTime? receivedAt;
}

class _CheckpointPoint {
  const _CheckpointPoint({required this.position, required this.name, this.kind});

  final MFLatLng position;
  final String name;
  final String? kind;
}

class _Legend extends StatelessWidget {
  const _Legend({required this.color, required this.label, this.icon});
  final Color color;
  final String label;
  final IconData? icon;

  @override
  Widget build(BuildContext context) => Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          if (icon != null)
            Icon(icon, color: color, size: 18)
          else
            Container(
              width: 12,
              height: 12,
              decoration: BoxDecoration(color: color, shape: BoxShape.circle),
            ),
          const SizedBox(width: 6),
          Text(label, style: Theme.of(context).textTheme.labelSmall),
        ],
      );
}

class _MapFallback extends StatelessWidget {
  const _MapFallback();

  @override
  Widget build(BuildContext context) => Center(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Text(
            'Vị trí GPS mới nhất hiển thị trên ứng dụng Android/iOS.',
            textAlign: TextAlign.center,
          ),
        ),
      );
}
