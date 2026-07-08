import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:ventourkid_mobile/app/providers.dart';
import 'package:ventourkid_mobile/core/config/app_config.dart';
import 'package:ventourkid_mobile/features/tracking/data/datasources/tracking_remote_data_source.dart';
import 'package:ventourkid_mobile/features/tracking/domain/models/tracker_location_view_model.dart';
import 'package:ventourkid_mobile/features/tracking/presentation/widgets/trackasia_map_panel.dart';

final trackingRemoteDataSourceProvider = Provider<TrackingRemoteDataSource>((ref) {
  return TrackingRemoteDataSource(ref.watch(dioClientProvider));
});

class TrackingScreen extends ConsumerStatefulWidget {
  final String operationPlanId;

  const TrackingScreen({
    super.key,
    required this.operationPlanId,
  });

  @override
  ConsumerState<TrackingScreen> createState() => _TrackingScreenState();
}

class _TrackingScreenState extends ConsumerState<TrackingScreen> {
  Timer? _pollingTimer;
  bool _loading = true;
  String? _error;
  int? _lastStatusCode;
  int? _lastRawItemCount;
  List<TrackerLocationViewModel> _locations = const [];

  @override
  void initState() {
    super.initState();
    _loadLocations();
    _pollingTimer = Timer.periodic(const Duration(seconds: 10), (_) {
      _loadLocations(isBackground: true);
    });
  }

  @override
  void dispose() {
    _pollingTimer?.cancel();
    super.dispose();
  }

  Future<void> _loadLocations({bool isBackground = false}) async {
    if (!isBackground) {
      setState(() {
        _loading = true;
        _error = null;
      });
    }

    try {
      final response = await ref
          .read(trackingRemoteDataSourceProvider)
          .getVehicleLocation(widget.operationPlanId);

      final data = _responseData(response.data);
      final parsedLocations = _parseLocations(data);
      if (mounted) {
        setState(() {
          _locations = parsedLocations;
          _loading = false;
          _error = null;
          _lastStatusCode = response.statusCode;
          _lastRawItemCount = data is List ? data.length : null;
        });
      }
    } catch (e) {
      if (mounted) {
        setState(() {
          _error = e.toString();
          _loading = false;
        });
      }
    }
  }

  Object? _responseData(Object? response) {
    if (response is Map<String, dynamic> && response.containsKey('data')) {
      return response['data'];
    }
    return response;
  }

  List<TrackerLocationViewModel> _parseLocations(Object? data) {
    if (data is! List) {
      return const [];
    }
    return data
        .whereType<Map>()
        .map((item) => Map<String, dynamic>.from(item))
        .map(TrackerLocationViewModel.fromJson)
        .toList(growable: false);
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('Theo doi hanh trinh'),
        actions: [
          IconButton(
            icon: const Icon(Icons.refresh),
            onPressed: () => _loadLocations(isBackground: false),
            tooltip: 'Lam moi vi tri',
          ),
        ],
      ),
      body: Stack(
        children: [
          if (_locations.isNotEmpty)
            Positioned.fill(
              child: TrackAsiaMapPanel(locations: _locations),
            )
          else if (!_loading && _error == null)
            Center(
              child: Padding(
                padding: const EdgeInsets.all(24),
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    const Icon(Icons.location_off_outlined, size: 44),
                    const SizedBox(height: 12),
                    const Text(
                      'Hien tai chua co du lieu vi tri cho chuyen di nay.',
                      textAlign: TextAlign.center,
                    ),
                    const SizedBox(height: 12),
                    Text(
                      'Plan: ${widget.operationPlanId}\n'
                      'API: ${AppConfig.apiBaseUrl}\n'
                      'HTTP: ${_lastStatusCode ?? '-'} | Items: ${_lastRawItemCount ?? 0}',
                      textAlign: TextAlign.center,
                      style: Theme.of(context).textTheme.bodySmall,
                    ),
                  ],
                ),
              ),
            ),
          if (_loading)
            const Positioned(
              top: 0,
              left: 0,
              right: 0,
              child: LinearProgressIndicator(),
            ),
          if (_error != null)
            Positioned(
              bottom: 20,
              left: 20,
              right: 20,
              child: Card(
                color: Theme.of(context).colorScheme.errorContainer,
                child: Padding(
                  padding: const EdgeInsets.all(12),
                  child: Text(
                    'Loi tai vi tri: $_error',
                    style: TextStyle(
                      color: Theme.of(context).colorScheme.onErrorContainer,
                    ),
                  ),
                ),
              ),
            ),
        ],
      ),
    );
  }
}
