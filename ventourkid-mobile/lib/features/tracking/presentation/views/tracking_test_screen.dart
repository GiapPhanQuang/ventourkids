import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:dio/dio.dart';
import 'dart:convert';
import '../../../../app/providers.dart';
import '../../data/datasources/tracking_remote_data_source.dart';
import '../widgets/trackasia_map_panel.dart';

final trackingRemoteDataSourceProvider = Provider<TrackingRemoteDataSource>((ref) {
  return TrackingRemoteDataSource(ref.watch(dioClientProvider));
});

class TrackingTestScreen extends ConsumerStatefulWidget {
  const TrackingTestScreen({super.key});

  @override
  ConsumerState<TrackingTestScreen> createState() => _TrackingTestScreenState();
}

class _TrackingTestScreenState extends ConsumerState<TrackingTestScreen> {
  String _response = '';
  
  // Telemetry state
  final _deviceCodeCtrl = TextEditingController(text: 'DEV_TEST_001');
  final _secretCtrl = TextEditingController(text: 'demo_secret');
  String _sourceType = 'GPS';
  final _latCtrl = TextEditingController(text: '10.762622');
  final _lngCtrl = TextEditingController(text: '106.660172');
  final _batteryCtrl = TextEditingController(text: '85');
  String _signalQuality = 'GOOD';
  
  // Viewers state
  final _tourIdCtrl = TextEditingController(text: 'TOUR_DEMO_123');
  final _targetIdCtrl = TextEditingController(text: 'TARGET_DEMO_456');
  final _rawTrackerCtrl = TextEditingController(text: 'RAW_TRACKER_789');

  Map<String, dynamic>? _vehicleRes;
  Map<String, dynamic>? _targetRes;

  void _setResponse(Response? res, DioException? err, {bool isVehicle = false, bool isTarget = false}) {
    if (err != null) {
      setState(() {
        _response = 'Error: ${err.response?.statusCode} - ${err.message}\nData: ${err.response?.data}';
        if (isVehicle) _vehicleRes = null;
        if (isTarget) _targetRes = null;
      });
    } else if (res != null) {
      setState(() {
        _response = 'Status: ${res.statusCode}\nData: ${const JsonEncoder.withIndent('  ').convert(res.data)}';
        if (isVehicle) _vehicleRes = res.data;
        if (isTarget) _targetRes = res.data;
      });
    }
  }

  Future<void> _sendTelemetry() async {
    try {
      final ds = ref.read(trackingRemoteDataSourceProvider);
      final payload = {
        'deviceCode': _deviceCodeCtrl.text,
        'secret': _secretCtrl.text,
        'sourceType': _sourceType,
        'lat': double.tryParse(_latCtrl.text) ?? 0.0,
        'lng': double.tryParse(_lngCtrl.text) ?? 0.0,
        'batteryLevel': int.tryParse(_batteryCtrl.text) ?? 100,
        'signalQuality': _signalQuality,
      };
      final res = await ds.sendTelemetry(payload);
      _setResponse(res, null);
    } on DioException catch (e) {
      _setResponse(null, e);
    }
  }

  Future<void> _loadVehicle() async {
    try {
      final ds = ref.read(trackingRemoteDataSourceProvider);
      final res = await ds.getVehicleLocation(_tourIdCtrl.text);
      _setResponse(res, null, isVehicle: true);
    } on DioException catch (e) {
      _setResponse(null, e, isVehicle: true);
    }
  }

  Future<void> _loadTarget() async {
    try {
      final ds = ref.read(trackingRemoteDataSourceProvider);
      final res = await ds.getTargetLocation(_targetIdCtrl.text);
      _setResponse(res, null, isTarget: true);
    } on DioException catch (e) {
      _setResponse(null, e, isTarget: true);
    }
  }
  
  Future<void> _testRawLocation() async {
    try {
      final ds = ref.read(trackingRemoteDataSourceProvider);
      final res = await ds.getRawLocation(_rawTrackerCtrl.text);
      _setResponse(res, null);
    } on DioException catch (e) {
      _setResponse(null, e);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Tracking Test Screen')),
      body: SingleChildScrollView(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            _buildSection(
              title: 'A. Send Synthetic Telemetry',
              child: Column(
                children: [
                  TextField(controller: _deviceCodeCtrl, decoration: const InputDecoration(labelText: 'Device Code')),
                  TextField(controller: _secretCtrl, decoration: const InputDecoration(labelText: 'Device Secret')),
                  DropdownButtonFormField<String>(
                    value: _sourceType,
                    items: const [
                      DropdownMenuItem(value: 'GPS', child: Text('GPS')),
                      DropdownMenuItem(value: 'LBS', child: Text('LBS')),
                      DropdownMenuItem(value: 'LAST_KNOWN', child: Text('LAST_KNOWN')),
                    ],
                    onChanged: (val) => setState(() => _sourceType = val ?? 'GPS'),
                    decoration: const InputDecoration(labelText: 'Source Type'),
                  ),
                  TextField(controller: _latCtrl, decoration: const InputDecoration(labelText: 'Latitude'), keyboardType: TextInputType.number),
                  TextField(controller: _lngCtrl, decoration: const InputDecoration(labelText: 'Longitude'), keyboardType: TextInputType.number),
                  TextField(controller: _batteryCtrl, decoration: const InputDecoration(labelText: 'Battery Level'), keyboardType: TextInputType.number),
                  DropdownButtonFormField<String>(
                    value: _signalQuality,
                    items: const [
                      DropdownMenuItem(value: 'EXCELLENT', child: Text('EXCELLENT')),
                      DropdownMenuItem(value: 'GOOD', child: Text('GOOD')),
                      DropdownMenuItem(value: 'POOR', child: Text('POOR')),
                    ],
                    onChanged: (val) => setState(() => _signalQuality = val ?? 'GOOD'),
                    decoration: const InputDecoration(labelText: 'Signal Quality'),
                  ),
                  const SizedBox(height: 8),
                  ElevatedButton(onPressed: _sendTelemetry, child: const Text('Send Telemetry')),
                ],
              )
            ),
            _buildSection(
              title: 'B. View Vehicle / Group Tracker',
              child: Column(
                children: [
                  TextField(controller: _tourIdCtrl, decoration: const InputDecoration(labelText: 'Tour ID')),
                  const SizedBox(height: 8),
                  ElevatedButton(onPressed: _loadVehicle, child: const Text('Load Vehicle Location')),
                  if (_vehicleRes != null && _vehicleRes!['trackerId'] != null)
                    Padding(
                      padding: const EdgeInsets.only(top: 16),
                      child: TrackAsiaMapPanel(locationData: _vehicleRes!),
                    ),
                ],
              )
            ),
            _buildSection(
              title: 'C. View Target Tracker',
              child: Column(
                children: [
                  TextField(controller: _targetIdCtrl, decoration: const InputDecoration(labelText: 'Target ID')),
                  const SizedBox(height: 8),
                  ElevatedButton(onPressed: _loadTarget, child: const Text('Load Target Location')),
                  if (_targetRes != null && _targetRes!['trackerId'] != null)
                    Padding(
                      padding: const EdgeInsets.only(top: 16),
                      child: TrackAsiaMapPanel(locationData: _targetRes!),
                    ),
                ],
              )
            ),
            _buildSection(
              title: 'D. Debug Result Panel',
              child: Column(
                children: [
                  Row(
                    children: [
                      Expanded(child: TextField(controller: _rawTrackerCtrl, decoration: const InputDecoration(labelText: 'Raw Tracker ID'))),
                      ElevatedButton(onPressed: _testRawLocation, child: const Text('Test 403')),
                    ],
                  ),
                  const SizedBox(height: 16),
                  Container(
                    width: double.infinity,
                    padding: const EdgeInsets.all(8),
                    color: Colors.grey[200],
                    child: SelectableText(_response.isEmpty ? 'No response yet' : _response),
                  )
                ],
              )
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildSection({required String title, required Widget child}) {
    return Card(
      margin: const EdgeInsets.only(bottom: 16),
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Text(title, style: const TextStyle(fontWeight: FontWeight.bold, fontSize: 16)),
            const SizedBox(height: 8),
            child,
          ],
        ),
      ),
    );
  }
}
