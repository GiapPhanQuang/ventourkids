import 'dart:async';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:ventourkid_mobile/app/providers.dart';
import 'package:ventourkid_mobile/features/tracking/data/datasources/tracking_remote_data_source.dart';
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
  List<dynamic> _locations = const [];

  @override
  void initState() {
    super.initState();
    _loadLocations();
    // Poll every 10 seconds according to ADR-011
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
      if (mounted) {
        setState(() {
          _locations = data is List ? data : const [];
          _loading = false;
          _error = null;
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

  @override
  Widget build(BuildContext context) {
    final firstLocation = _locations.isNotEmpty && _locations.first is Map<String, dynamic>
        ? _locations.first as Map<String, dynamic>
        : null;

    return Scaffold(
      appBar: AppBar(
        title: const Text('Theo dõi hành trình'),
        actions: [
          IconButton(
            icon: const Icon(Icons.refresh),
            onPressed: () => _loadLocations(isBackground: false),
            tooltip: 'Làm mới vị trí',
          ),
        ],
      ),
      body: Stack(
        children: [
          if (firstLocation != null)
            Positioned.fill(
              child: TrackAsiaMapPanel(locationData: firstLocation),
            )
          else if (!_loading && _error == null)
            const Center(
              child: Text(
                'Hiện tại chưa có dữ liệu vị trí cho chuyến đi này.',
                textAlign: TextAlign.center,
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
                  padding: const EdgeInsets.all(12.0),
                  child: Text(
                    'Lỗi tải vị trí: $_error',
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
