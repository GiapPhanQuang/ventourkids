import 'package:flutter/material.dart';
import 'package:flutter_map/flutter_map.dart';
import 'package:latlong2/latlong.dart';
import 'package:ventourkid_mobile/core/config/app_config.dart';

class TrackAsiaMapPanel extends StatefulWidget {
  final Map<String, dynamic> locationData;

  const TrackAsiaMapPanel({
    super.key,
    required this.locationData,
  });

  @override
  State<TrackAsiaMapPanel> createState() => _TrackAsiaMapPanelState();
}

class _TrackAsiaMapPanelState extends State<TrackAsiaMapPanel> {
  bool _showPopup = false;

  Color _getColorForState(String state) {
    switch (state) {
      case 'ACTIVE':
        return Colors.green;
      case 'STALE':
        return Colors.amber;
      case 'OFFLINE':
        return Colors.red;
      case 'LOW_BATTERY':
        return Colors.orange;
      case 'REPLACED':
        return Colors.grey;
      case 'UNASSIGNED':
        return Colors.blueGrey;
      case 'LAST_KNOWN':
        return Colors.cyan;
      default:
        return Colors.black;
    }
  }

  @override
  Widget build(BuildContext context) {
    final lat = widget.locationData['lat'] as double?;
    final lng = widget.locationData['lng'] as double?;
    final state = widget.locationData['state'] as String? ?? 'UNKNOWN';
    final battery = widget.locationData['batteryLevel'] as int?;
    final trackerId = widget.locationData['trackerId'] as String?;
    final source = widget.locationData['sourceType'] as String?;
    final lastKnown = widget.locationData['lastKnownAt'] as String?;

    if (lat == null || lng == null) {
      return const SizedBox(
        height: 300,
        child: Center(child: Text('No location data available')),
      );
    }

    final point = LatLng(lat, lng);
    final markerColor = _getColorForState(state);

    const tileUrl = AppConfig.trackasiaTileUrlTemplate;
    if (tileUrl.isEmpty) {
      return const SizedBox(
        height: 300,
        child: Center(child: Text('TrackAsia tile URL is not configured')),
      );
    }

    return SizedBox(
      height: 300,
      child: Stack(
        children: [
          FlutterMap(
            options: MapOptions(
              initialCenter: point,
              initialZoom: 12.0,
              onTap: (_, _) => setState(() => _showPopup = false),
            ),
            children: [
              TileLayer(
                urlTemplate: tileUrl,
                userAgentPackageName: 'com.ventourkids.mobile',
              ),
              MarkerLayer(
                markers: [
                  Marker(
                    point: point,
                    width: 40,
                    height: 40,
                    child: GestureDetector(
                      onTap: () => setState(() => _showPopup = true),
                      child: Container(
                        decoration: BoxDecoration(
                          color: markerColor,
                          shape: BoxShape.circle,
                          border: Border.all(color: Colors.white, width: 2),
                          boxShadow: const [
                            BoxShadow(color: Colors.black26, blurRadius: 4),
                          ],
                        ),
                      ),
                    ),
                  ),
                ],
              ),
            ],
          ),
          if (_showPopup)
            Positioned(
              top: 20,
              left: 20,
              right: 20,
              child: Card(
                elevation: 4,
                child: Padding(
                  padding: const EdgeInsets.all(12.0),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Text('Tracker: $trackerId', style: const TextStyle(fontWeight: FontWeight.bold)),
                      const SizedBox(height: 4),
                      Text('State: $state'),
                      Text('Battery: ${battery ?? 'N/A'}%'),
                      Text('Source: ${source ?? 'N/A'}'),
                      Text('Last Known: ${lastKnown ?? 'N/A'}'),
                      Align(
                        alignment: Alignment.centerRight,
                        child: TextButton(
                          onPressed: () => setState(() => _showPopup = false),
                          child: const Text('Close'),
                        ),
                      )
                    ],
                  ),
                ),
              ),
            ),
        ],
      ),
    );
  }
}
