import 'dart:math' as math;

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:map4d_map/map4d_map.dart';

import '../../domain/models/tracker_location_view_model.dart';

class Map4dMapPanel extends StatefulWidget {
  const Map4dMapPanel({
    super.key,
    required this.locations,
    this.checkpoints = const [],
  });

  final List<TrackerLocationViewModel> locations;
  final List<TrackingCheckpointViewModel> checkpoints;

  @override
  State<Map4dMapPanel> createState() => _Map4dMapPanelState();
}

class _Map4dMapPanelState extends State<Map4dMapPanel> {
  MFMapViewController? _controller;
  TrackerLocationViewModel? _selectedLocation;

  List<MFLatLng> get _coordinates => [
        ...widget.locations.map((item) => MFLatLng(item.latitude, item.longitude)),
        ...widget.checkpoints
            .where((item) => item.latitude != null && item.longitude != null)
            .map((item) => MFLatLng(item.latitude!, item.longitude!)),
      ];

  Set<MFMarker> get _markers {
    final markers = <MFMarker>{};
    for (var index = 0; index < widget.checkpoints.length; index++) {
      final checkpoint = widget.checkpoints[index];
      if (checkpoint.latitude == null || checkpoint.longitude == null) continue;
      markers.add(MFMarker(
        markerId: MFMarkerId('checkpoint-${checkpoint.id}'),
        position: MFLatLng(checkpoint.latitude!, checkpoint.longitude!),
        zIndex: 10 + index.toDouble(),
        infoWindow: MFInfoWindow(
          title: index == 0 ? 'Trường xuất phát' : checkpoint.name,
          snippet: checkpoint.address,
        ),
      ));
    }
    for (var index = 0; index < widget.locations.length; index++) {
      final location = widget.locations[index];
      markers.add(MFMarker(
        markerId: MFMarkerId('tracker-${location.assignmentId}'),
        position: MFLatLng(location.latitude, location.longitude),
        zIndex: 100 + index.toDouble(),
        consumeTapEvents: true,
        infoWindow: MFInfoWindow(
          title: location.targetType == 'SELECTED_STUDENT' ? 'Thiết bị học sinh' : (location.vehicleLabel ?? 'Xe chưa có thông tin'),
          snippet: '${location.signalStatus} · Pin ${location.batteryLevel ?? '-'}%',
        ),
        onTap: () => setState(() => _selectedLocation = location),
      ));
    }
    return markers;
  }

  @override
  void didUpdateWidget(covariant Map4dMapPanel oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.locations != widget.locations || oldWidget.checkpoints != widget.checkpoints) {
      WidgetsBinding.instance.addPostFrameCallback((_) => _fitAll());
    }
  }

  Future<void> _fitAll() async {
    final controller = _controller;
    final points = _coordinates;
    if (controller == null || points.isEmpty) return;
    if (points.length == 1) {
      await controller.animateCamera(MFCameraUpdate.newLatLngZoom(points.first, 15));
      return;
    }
    var minLat = points.first.latitude;
    var maxLat = points.first.latitude;
    var minLng = points.first.longitude;
    var maxLng = points.first.longitude;
    for (final point in points.skip(1)) {
      minLat = math.min(minLat, point.latitude);
      maxLat = math.max(maxLat, point.latitude);
      minLng = math.min(minLng, point.longitude);
      maxLng = math.max(maxLng, point.longitude);
    }
    await controller.animateCamera(MFCameraUpdate.newLatLngBounds(
      MFLatLngBounds(
        southwest: MFLatLng(minLat, minLng),
        northeast: MFLatLng(maxLat, maxLng),
      ),
      64,
    ));
  }

  @override
  Widget build(BuildContext context) {
    if (_coordinates.isEmpty) {
      return const Center(child: Text('Chưa có vị trí hợp lệ.'));
    }
    if (kIsWeb) {
      return _WebFallback(locations: widget.locations, checkpoints: widget.checkpoints);
    }
    final center = _coordinates.first;
    return Stack(
      children: [
        MFMapView(
          initialCameraPosition: MFCameraPosition(target: center, zoom: 13),
          markers: _markers,
          buildingsEnabled: false,
          onMapCreated: (controller) {
            _controller = controller;
            _fitAll();
          },
        ),
        Positioned(
          right: 12,
          bottom: 98,
          child: FloatingActionButton.small(
            heroTag: 'tracking-map-fit',
            onPressed: _fitAll,
            tooltip: 'Hiển thị toàn bộ điểm',
            child: const Icon(Icons.center_focus_strong),
          ),
        ),
        if (_selectedLocation != null)
          Positioned(
            left: 12,
            right: 12,
            top: 12,
            child: _LocationPanel(
              location: _selectedLocation!,
              onClose: () => setState(() => _selectedLocation = null),
            ),
          ),
      ],
    );
  }
}

class _LocationPanel extends StatelessWidget {
  const _LocationPanel({required this.location, required this.onClose});

  final TrackerLocationViewModel location;
  final VoidCallback onClose;

  @override
  Widget build(BuildContext context) {
    return Material(
      elevation: 4,
      borderRadius: BorderRadius.circular(8),
      color: Theme.of(context).colorScheme.surface,
      child: Padding(
        padding: const EdgeInsets.fromLTRB(14, 10, 6, 10),
        child: Row(
          children: [
            const Icon(Icons.directions_bus_outlined),
            const SizedBox(width: 10),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                mainAxisSize: MainAxisSize.min,
                children: [
                  Text(location.signalStatus, style: const TextStyle(fontWeight: FontWeight.w700)),
                  Text(
                    'Pin ${location.batteryLevel ?? '-'}% · '
                    '${location.speedKph?.toStringAsFixed(1) ?? '-'} km/h',
                    style: Theme.of(context).textTheme.bodySmall,
                  ),
                ],
              ),
            ),
            IconButton(onPressed: onClose, icon: const Icon(Icons.close), tooltip: 'Đóng'),
          ],
        ),
      ),
    );
  }
}

class _WebFallback extends StatelessWidget {
  const _WebFallback({required this.locations, required this.checkpoints});

  final List<TrackerLocationViewModel> locations;
  final List<TrackingCheckpointViewModel> checkpoints;

  @override
  Widget build(BuildContext context) {
    return ColoredBox(
      color: Theme.of(context).colorScheme.surfaceContainerLowest,
      child: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          const Text('Map4D Mobile SDK hỗ trợ Android và iOS.', style: TextStyle(fontWeight: FontWeight.w700)),
          const SizedBox(height: 12),
          ...checkpoints.map((item) => ListTile(
                leading: const Icon(Icons.location_on_outlined),
                title: Text(item.name),
                subtitle: Text(item.address ?? item.checkpointType),
              )),
          ...locations.map((item) => ListTile(
                leading: const Icon(Icons.directions_bus_outlined),
                title: Text(item.signalStatus),
                subtitle: Text('${item.latitude}, ${item.longitude}'),
              )),
        ],
      ),
    );
  }
}
