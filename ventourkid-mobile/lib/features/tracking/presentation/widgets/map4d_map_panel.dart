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
    this.selectedAssignmentId,
    this.onSelectAssignment,
  });

  final List<TrackerLocationViewModel> locations;
  final List<TrackingCheckpointViewModel> checkpoints;
  final String? selectedAssignmentId;
  final ValueChanged<String>? onSelectAssignment;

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

  String _markerTitle(TrackerLocationViewModel location) => location.displayTitle;

  String _markerSnippet(TrackerLocationViewModel location) {
    final parts = <String>[location.signalStatus];
    if (location.batteryLevel != null) {
      parts.add('Pin ${location.batteryLevel}%');
    }
    if (location.isVehicleProxy && location.vehicleLabel != null) {
      parts.add('Xe ${location.vehicleLabel}');
    }
    return parts.join(' · ');
  }

  Set<MFMarker> get _markers {
    final markers = <MFMarker>{};
    final orderedCheckpoints = [...widget.checkpoints]
      ..sort((a, b) => a.sequenceNo.compareTo(b.sequenceNo));
    for (var index = 0; index < orderedCheckpoints.length; index++) {
      final checkpoint = orderedCheckpoints[index];
      if (checkpoint.latitude == null || checkpoint.longitude == null) continue;
      markers.add(MFMarker(
        markerId: MFMarkerId('checkpoint-${checkpoint.id}'),
        position: MFLatLng(checkpoint.latitude!, checkpoint.longitude!),
        zIndex: 10 + index.toDouble(),
        infoWindow: MFInfoWindow(
          title: index == 0 ? 'Trường xuất phát' : checkpoint.name,
          snippet: checkpoint.address ?? checkpoint.checkpointType,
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
          title: _markerTitle(location),
          snippet: _markerSnippet(location),
        ),
        onTap: () {
          setState(() => _selectedLocation = location);
          widget.onSelectAssignment?.call(location.assignmentId);
        },
      ));
    }
    return markers;
  }

  @override
  void didUpdateWidget(covariant Map4dMapPanel oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.locations != widget.locations ||
        oldWidget.checkpoints != widget.checkpoints) {
      WidgetsBinding.instance.addPostFrameCallback((_) => _fitAll());
    }
    if (widget.selectedAssignmentId != null &&
        widget.selectedAssignmentId != oldWidget.selectedAssignmentId) {
      TrackerLocationViewModel? match;
      for (final location in widget.locations) {
        if (location.assignmentId == widget.selectedAssignmentId) {
          match = location;
          break;
        }
      }
      if (match != null) {
        setState(() => _selectedLocation = match);
      }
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
            Icon(
              location.isStudent
                  ? Icons.person_pin_circle_outlined
                  : Icons.directions_bus_outlined,
            ),
            const SizedBox(width: 10),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                mainAxisSize: MainAxisSize.min,
                children: [
                  Text(
                    location.displayTitle,
                    style: const TextStyle(fontWeight: FontWeight.w700),
                  ),
                  Text(
                    '${location.signalStatus} · Pin ${location.batteryLevel ?? '-'}%'
                    '${location.isVehicleProxy && location.vehicleLabel != null ? ' · Xe ${location.vehicleLabel}' : ''}',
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
          const Text(
            'Map4D Mobile SDK hỗ trợ Android và iOS.',
            style: TextStyle(fontWeight: FontWeight.w700),
          ),
          const SizedBox(height: 12),
          ...checkpoints.map(
            (item) => ListTile(
              leading: const Icon(Icons.location_on_outlined),
              title: Text(item.name),
              subtitle: Text(item.address ?? item.checkpointType),
            ),
          ),
          ...locations.map(
            (item) => ListTile(
              leading: Icon(
                item.isStudent
                    ? Icons.person_pin_circle_outlined
                    : Icons.directions_bus_outlined,
              ),
              title: Text(item.displayTitle),
              subtitle: Text('${item.latitude}, ${item.longitude}'),
            ),
          ),
        ],
      ),
    );
  }
}
