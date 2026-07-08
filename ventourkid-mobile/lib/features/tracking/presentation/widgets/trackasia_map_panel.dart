import 'package:flutter/material.dart';
import 'package:trackasia_gl/trackasia_gl.dart';
import 'package:ventourkid_mobile/core/config/app_config.dart';
import 'package:ventourkid_mobile/features/tracking/domain/models/tracker_location_view_model.dart';

class TrackAsiaMapPanel extends StatefulWidget {
  final List<TrackerLocationViewModel> locations;

  const TrackAsiaMapPanel({
    super.key,
    required this.locations,
  });

  @override
  State<TrackAsiaMapPanel> createState() => _TrackAsiaMapPanelState();
}

class _TrackAsiaMapPanelState extends State<TrackAsiaMapPanel> {
  TrackAsiaMapController? _controller;
  TrackerLocationViewModel? _selectedLocation;
  bool _styleLoaded = false;

  @override
  void didUpdateWidget(covariant TrackAsiaMapPanel oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (_styleLoaded && oldWidget.locations != widget.locations) {
      _syncMarkers();
    }
  }

  @override
  void dispose() {
    _controller?.onCircleTapped.remove(_onCircleTapped);
    super.dispose();
  }

  void _onMapCreated(TrackAsiaMapController controller) {
    _controller = controller;
    controller.onCircleTapped.add(_onCircleTapped);
  }

  Future<void> _onStyleLoaded() async {
    _styleLoaded = true;
    await _syncMarkers();
  }

  Future<void> _syncMarkers() async {
    final controller = _controller;
    if (controller == null) return;

    await controller.clearCircles();
    await controller.addCircles(
      widget.locations.map((location) {
        return CircleOptions(
          geometry: LatLng(location.latitude, location.longitude),
          circleColor: _hexForState(location.trackerState),
          circleRadius: _radiusForState(location.trackerState),
          circleOpacity: 0.95,
          circleStrokeColor: '#FFFFFF',
          circleStrokeWidth: 2,
        );
      }).toList(growable: false),
      widget.locations.map((location) {
        return {
          'assignmentId': location.assignmentId,
          'deviceId': location.deviceId,
        };
      }).toList(growable: false),
    );
  }

  void _onCircleTapped(Circle circle) {
    final data = circle.data;
    final assignmentId = data?['assignmentId']?.toString();
    final deviceId = data?['deviceId']?.toString();
    TrackerLocationViewModel? match;
    for (final location in widget.locations) {
      if (location.assignmentId == assignmentId || location.deviceId == deviceId) {
        match = location;
        break;
      }
    }
    if (match == null) return;
    setState(() => _selectedLocation = match);
  }

  @override
  Widget build(BuildContext context) {
    if (widget.locations.isEmpty) {
      return const SizedBox(
        height: 300,
        child: Center(child: Text('No location data available')),
      );
    }

    if (AppConfig.trackasiaStyleUrl.isEmpty) {
      return const SizedBox(
        height: 300,
        child: Center(child: Text('TrackAsia style URL is not configured')),
      );
    }

    final centerLocation = _centerLocation(widget.locations);
    final center = LatLng(centerLocation.latitude, centerLocation.longitude);

    return SizedBox.expand(
      child: Stack(
        children: [
          TrackAsiaMap(
            styleString: AppConfig.trackasiaStyleUrl,
            initialCameraPosition: CameraPosition(target: center, zoom: 12),
            onMapCreated: _onMapCreated,
            onStyleLoadedCallback: _onStyleLoaded,
            compassEnabled: true,
            rotateGesturesEnabled: true,
            scrollGesturesEnabled: true,
            tiltGesturesEnabled: true,
            zoomGesturesEnabled: true,
          ),
          if (_selectedLocation != null)
            Positioned(
              top: 20,
              left: 20,
              right: 20,
              child: _LocationPopup(
                location: _selectedLocation!,
                onClose: () => setState(() => _selectedLocation = null),
              ),
            ),
        ],
      ),
    );
  }

  TrackerLocationViewModel _centerLocation(List<TrackerLocationViewModel> locations) {
    for (final location in locations) {
      if (location.trackerState == 'ACTIVE') {
        return location;
      }
    }
    final sorted = [...locations]..sort((a, b) => b.recordedAt.compareTo(a.recordedAt));
    return sorted.first;
  }

  String _hexForState(String state) {
    switch (state) {
      case 'ACTIVE':
        return '#16A34A';
      case 'STALE':
        return '#F59E0B';
      case 'OFFLINE':
        return '#DC2626';
      case 'LOW_BATTERY':
        return '#EA580C';
      case 'REPLACED':
        return '#6B7280';
      case 'UNASSIGNED':
        return '#475569';
      case 'LAST_KNOWN':
        return '#0891B2';
      default:
        return '#111827';
    }
  }

  double _radiusForState(String state) {
    return state == 'ACTIVE' ? 10 : 9;
  }
}

class _LocationPopup extends StatelessWidget {
  const _LocationPopup({
    required this.location,
    required this.onClose,
  });

  final TrackerLocationViewModel location;
  final VoidCallback onClose;

  @override
  Widget build(BuildContext context) {
    return Card(
      elevation: 4,
      child: Padding(
        padding: const EdgeInsets.all(12),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          mainAxisSize: MainAxisSize.min,
          children: [
            Text(
              'Tracker: ${location.deviceId ?? location.assignmentId}',
              style: const TextStyle(fontWeight: FontWeight.bold),
            ),
            const SizedBox(height: 4),
            Text('State: ${location.trackerState}'),
            Text('Battery: ${location.batteryLevel ?? 'N/A'}%'),
            Text('Source: ${location.sourceType ?? 'N/A'}'),
            Text('Last Updated: ${location.recordedAt.toIso8601String()}'),
            Align(
              alignment: Alignment.centerRight,
              child: TextButton(
                onPressed: onClose,
                child: const Text('Close'),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
