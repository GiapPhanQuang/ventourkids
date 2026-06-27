import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:ventourkid_mobile/app/providers.dart';
import 'package:ventourkid_mobile/features/tracking/data/datasources/tracking_remote_data_source.dart';
import 'package:ventourkid_mobile/features/tracking/presentation/widgets/trackasia_map_panel.dart';

final trackingRemoteDataSourceProvider = Provider<TrackingRemoteDataSource>((ref) {
  return TrackingRemoteDataSource(ref.watch(dioClientProvider));
});

class TrackingTestScreen extends ConsumerStatefulWidget {
  const TrackingTestScreen({super.key});

  @override
  ConsumerState<TrackingTestScreen> createState() => _TrackingTestScreenState();
}

class _TrackingTestScreenState extends ConsumerState<TrackingTestScreen> {
  final _operationPlanController = TextEditingController();
  final _assignmentController = TextEditingController();

  bool _loading = false;
  String? _error;
  List<dynamic> _locations = const [];
  Map<String, dynamic>? _selectedLocation;

  @override
  void dispose() {
    _operationPlanController.dispose();
    _assignmentController.dispose();
    super.dispose();
  }

  Future<void> _loadVehicleLocations() async {
    await _runRequest(() async {
      final response = await ref
          .read(trackingRemoteDataSourceProvider)
          .getVehicleLocation(_operationPlanController.text.trim());
      final data = _responseData(response.data);
      setState(() {
        _locations = data is List ? data : const [];
        _selectedLocation = null;
      });
    });
  }

  Future<void> _loadSelectedTracker() async {
    await _runRequest(() async {
      final response = await ref
          .read(trackingRemoteDataSourceProvider)
          .getTargetLocation(_assignmentController.text.trim());
      final data = _responseData(response.data);
      setState(() {
        _selectedLocation = data is Map<String, dynamic> ? data : null;
        _locations = const [];
      });
    });
  }

  Future<void> _runRequest(Future<void> Function() request) async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      await request();
    } catch (error) {
      setState(() {
        _error = error.toString();
      });
    } finally {
      if (mounted) {
        setState(() {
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
    final firstLocation = _selectedLocation ??
        (_locations.isNotEmpty && _locations.first is Map<String, dynamic>
            ? _locations.first as Map<String, dynamic>
            : null);

    return Scaffold(
      appBar: AppBar(title: const Text('Tracking Map')),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          TextField(
            controller: _operationPlanController,
            decoration: const InputDecoration(
              labelText: 'Operation plan ID',
              border: OutlineInputBorder(),
            ),
          ),
          const SizedBox(height: 12),
          FilledButton(
            onPressed: _loading ? null : _loadVehicleLocations,
            child: const Text('Load vehicle tracking'),
          ),
          const SizedBox(height: 24),
          TextField(
            controller: _assignmentController,
            decoration: const InputDecoration(
              labelText: 'Selected tracker assignment ID',
              border: OutlineInputBorder(),
            ),
          ),
          const SizedBox(height: 12),
          OutlinedButton(
            onPressed: _loading ? null : _loadSelectedTracker,
            child: const Text('Load selected tracker'),
          ),
          const SizedBox(height: 24),
          if (_loading) const LinearProgressIndicator(),
          if (_error != null) ...[
            Text(
              _error!,
              style: TextStyle(color: Theme.of(context).colorScheme.error),
            ),
            const SizedBox(height: 12),
          ],
          if (firstLocation == null)
            const Text('No tracker location available')
          else
            TrackAsiaMapPanel(locationData: firstLocation),
        ],
      ),
    );
  }
}
