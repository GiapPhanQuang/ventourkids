import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:map4d_map/map4d_map.dart';

import '../../../../shared/theme/app_theme.dart';
import '../../../../shared/widgets/app_back_leading.dart';

/// Search map for a missing-student incident. Personal-device readings are
/// discrete time-stamped dots; they are not rendered as a route.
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
  _TrailPoint? _selectedTrailPoint;

  List<_TrailPoint> get _personalTrail {
    final trail = widget.snapshot['personalTrackerTrail'] as Map?;
    final points = trail?['points'] as List? ?? const [];
    return points
        .whereType<Map>()
        .map(_trailPointFromMap)
        .whereType<_TrailPoint>()
        .toList(growable: false);
  }

  List<_CheckpointPoint> get _checkpoints {
    final checkpoints = widget.snapshot['checkpoints'] as Map?;
    final itinerary = checkpoints?['itinerary'] as List? ?? const [];
    return itinerary
        .whereType<Map>()
        .map(_checkpointFromMap)
        .whereType<_CheckpointPoint>()
        .toList(growable: false);
  }

  _TrailPoint? _trailPointFromMap(Map value) {
    final position = _pointFromMap(value);
    if (position == null) return null;
    return _TrailPoint(
      position: position,
      recordedAt: DateTime.tryParse(value['recordedAt']?.toString() ?? ''),
    );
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

  MFLatLng? get _vehicleLocation {
    final vehicle = widget.snapshot['vehicleLocation'] as Map?;
    final location = vehicle?['lastLocation'];
    return location is Map ? _pointFromMap(location) : null;
  }

  List<MFLatLng> get _allPoints => [
        ..._personalTrail.map((point) => point.position),
        ..._checkpoints.map((checkpoint) => checkpoint.position),
        if (_reporterLocation != null) _reporterLocation!,
        if (_vehicleLocation != null) _vehicleLocation!,
      ];

  Set<MFCircle> get _overlays {
    final circles = <MFCircle>{};
    final trail = _personalTrail;
    for (var index = 0; index < trail.length; index++) {
      final point = trail[index];
      final latest = index == trail.length - 1;
      circles.add(
        MFCircle(
          circleId: MFCircleId('personal-trail-$index'),
          center: point.position,
          radius: latest ? 28 : 14,
          fillColor: AppTheme.primary.withValues(alpha: latest ? 0.85 : 0.52),
          strokeColor: Colors.white,
          strokeWidth: latest ? 3 : 1,
          zIndex: latest ? 30 : 12,
          consumeTapEvents: true,
          onTap: () => setState(() => _selectedTrailPoint = point),
        ),
      );
    }
    for (var index = 0; index < _checkpoints.length; index++) {
      circles.add(
        MFCircle(
          circleId: MFCircleId('checkpoint-$index'),
          center: _checkpoints[index].position,
          radius: 34,
          fillColor: Colors.green.withValues(alpha: 0.72),
          strokeColor: Colors.white,
          strokeWidth: 3,
          zIndex: 20,
        ),
      );
    }
    final vehicle = _vehicleLocation;
    if (vehicle != null) {
      circles.add(MFCircle(
        circleId: const MFCircleId('vehicle-location-overlay'),
        center: vehicle,
        radius: 30,
        fillColor: AppTheme.accentOrange.withValues(alpha: 0.78),
        strokeColor: Colors.white,
        strokeWidth: 3,
        zIndex: 22,
      ));
    }
    final reporter = _reporterLocation;
    if (reporter != null) {
      circles.add(MFCircle(
        circleId: const MFCircleId('reporter-location-overlay'),
        center: reporter,
        radius: 24,
        fillColor: Colors.red.withValues(alpha: 0.75),
        strokeColor: Colors.white,
        strokeWidth: 3,
        zIndex: 22,
      ));
    }
    return circles;
  }

  Set<MFMarker> get _markers {
    final markers = <MFMarker>{};
    final trail = _personalTrail;
    if (trail.isNotEmpty) {
      markers.add(MFMarker(
        markerId: const MFMarkerId('student-trail-first'),
        position: trail.first.position,
        icon: MFBitmap.defaultIcon,
        infoWindow: MFInfoWindow(
          title: 'Dấu vết GPS đầu: ${_formatTime(trail.first.recordedAt)}',
        ),
      ));
      markers.add(MFMarker(
        markerId: const MFMarkerId('student-trail-latest'),
        position: trail.last.position,
        icon: MFBitmap.defaultIcon,
        infoWindow: MFInfoWindow(
          title: 'Dấu vết GPS mới nhất: ${_formatTime(trail.last.recordedAt)}',
        ),
      ));
    }
    for (var index = 0; index < _checkpoints.length; index++) {
      final checkpoint = _checkpoints[index];
      markers.add(MFMarker(
        markerId: MFMarkerId('checkpoint-$index'),
        position: checkpoint.position,
        icon: MFBitmap.defaultIcon,
        infoWindow: MFInfoWindow(
          title: 'Điểm đối chiếu: ${checkpoint.name}',
          snippet: checkpoint.kind ?? 'Lịch trình',
        ),
      ));
    }
    final reporter = _reporterLocation;
    if (reporter != null) {
      markers.add(MFMarker(
        markerId: const MFMarkerId('reporter-location'),
        position: reporter,
        icon: MFBitmap.defaultIcon,
        infoWindow: const MFInfoWindow(title: 'Vị trí người báo cáo'),
      ));
    }
    final vehicle = _vehicleLocation;
    if (vehicle != null) {
      markers.add(MFMarker(
        markerId: const MFMarkerId('vehicle-location'),
        position: vehicle,
        icon: MFBitmap.defaultIcon,
        infoWindow: const MFInfoWindow(title: 'Vị trí xe lúc báo cáo'),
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
    final trail = _personalTrail;
    final allPoints = _allPoints;
    final mapTarget = trail.isNotEmpty
        ? trail.last.position
        : (allPoints.isNotEmpty ? allPoints.last : const MFLatLng(21.0285, 105.8048));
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
            color: trail.isEmpty ? AppTheme.errorContainer : AppTheme.primarySoft,
            child: Text(
              trail.isEmpty
                  ? 'Chưa có GPS cá nhân. Các điểm xanh lá, cam và đỏ chỉ là dữ liệu đối chiếu hỗ trợ tìm kiếm.'
                  : 'Các chấm xanh là từng dấu vết GPS cá nhân theo thời gian, không phải tuyến đường. Chạm một chấm để xem thời gian ghi nhận.',
              style: Theme.of(context).textTheme.bodySmall?.copyWith(height: 1.4),
            ),
          ),
          Expanded(
            child: allPoints.isEmpty
                ? const Center(child: Text('Chưa có tọa độ nào để hiển thị trên bản đồ.'))
                : kIsWeb
                    ? _MapFallback(hasPersonalTrail: trail.isNotEmpty)
                    : Stack(
                        children: [
                          MFMapView(
                            initialCameraPosition: MFCameraPosition(
                              target: mapTarget,
                              zoom: 15,
                            ),
                            buildingsEnabled: false,
                            markers: _markers,
                            circles: _overlays,
                            polylines: const <MFPolyline>{},
                          ),
                          if (_selectedTrailPoint != null)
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
                                          'Dấu vết GPS cá nhân: ${_formatTime(_selectedTrailPoint!.recordedAt)}',
                                          style: Theme.of(context).textTheme.bodySmall,
                                        ),
                                      ),
                                      IconButton(
                                        tooltip: 'Đóng',
                                        onPressed: () => setState(() => _selectedTrailPoint = null),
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
                const _Legend(color: AppTheme.primary, label: 'Dấu vết GPS cá nhân'),
                const _Legend(color: Colors.green, label: 'Điểm đối chiếu lịch trình'),
                const _Legend(color: AppTheme.accentOrange, label: 'Vị trí xe/người báo cáo'),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _TrailPoint {
  const _TrailPoint({required this.position, required this.recordedAt});

  final MFLatLng position;
  final DateTime? recordedAt;
}

class _CheckpointPoint {
  const _CheckpointPoint({required this.position, required this.name, this.kind});

  final MFLatLng position;
  final String name;
  final String? kind;
}

class _Legend extends StatelessWidget {
  const _Legend({required this.color, required this.label});
  final Color color;
  final String label;

  @override
  Widget build(BuildContext context) => Row(
        mainAxisSize: MainAxisSize.min,
        children: [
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
  const _MapFallback({required this.hasPersonalTrail});
  final bool hasPersonalTrail;

  @override
  Widget build(BuildContext context) => Center(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Text(
            hasPersonalTrail
                ? 'Các dấu vết GPS cá nhân theo thời gian hiển thị trên ứng dụng Android/iOS.'
                : 'Chưa có dấu vết GPS cá nhân để hiển thị.',
            textAlign: TextAlign.center,
          ),
        ),
      );
}
