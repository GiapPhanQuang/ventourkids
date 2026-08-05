import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:uuid/uuid.dart';

import '../../../../app/providers.dart';
import '../../../../core/network/api_exception.dart';
import '../../../../shared/theme/app_theme.dart';
import '../../../../shared/widgets/app_back_leading.dart';
import '../../data/datasources/tracking_remote_data_source.dart';
import '../../domain/models/tracker_location_view_model.dart';
import '../../providers.dart';
import '../widgets/map4d_map_panel.dart';
import 'replacement_scanner_screen.dart';

class TrackingScreen extends ConsumerStatefulWidget {
  const TrackingScreen({super.key, required this.operationPlanId});

  final String operationPlanId;

  @override
  ConsumerState<TrackingScreen> createState() => _TrackingScreenState();
}

class _TrackingScreenState extends ConsumerState<TrackingScreen> {
  Timer? _pollingTimer;
  Timer? _reconnectTimer;
  StreamSubscription<TrackingRealtimeMessage>? _realtimeSubscription;
  TrackingSnapshotViewModel _snapshot = const TrackingSnapshotViewModel(
    locations: [],
    checkpoints: [],
    alerts: [],
  );
  bool _loading = true;
  bool _isGuide = false;
  String? _error;
  String _connection = 'CONNECTING';
  String? _lastEventId;
  String? _selectedAssignmentId;
  int _reconnectAttempt = 0;

  TrackingRemoteDataSource get _remote =>
      ref.read(trackingRemoteDataSourceProvider);

  @override
  void initState() {
    super.initState();
    unawaited(_loadRole());
    unawaited(_loadSnapshot().then((_) => _connectRealtime()));
    _pollingTimer = Timer.periodic(const Duration(seconds: 15), (_) {
      if (_connection != 'LIVE') unawaited(_loadSnapshot(background: true));
    });
  }

  @override
  void dispose() {
    _pollingTimer?.cancel();
    _reconnectTimer?.cancel();
    _realtimeSubscription?.cancel();
    super.dispose();
  }

  Future<void> _loadRole() async {
    final role = await ref.read(routeGuardsProvider).userRole;
    if (mounted) setState(() => _isGuide = role == 'TOUR_GUIDE');
  }

  Future<void> _loadSnapshot({bool background = false}) async {
    if (!background && mounted)
      setState(() {
        _loading = true;
        _error = null;
      });
    try {
      final snapshot = await _remote.getSnapshot(widget.operationPlanId);
      if (!mounted) return;
      setState(() {
        _snapshot = snapshot;
        _loading = false;
        _error = null;
        _selectedAssignmentId ??= snapshot.locations.isEmpty
            ? null
            : snapshot.locations.first.assignmentId;
      });
      unawaited(ref.read(trackingOfflineOutboxProvider).flush(_remote));
    } catch (error) {
      if (mounted)
        setState(() {
          _loading = false;
          _error = error.toString();
        });
    }
  }

  Future<void> _connectRealtime() async {
    await _realtimeSubscription?.cancel();
    if (!mounted) return;
    setState(
      () =>
          _connection = _reconnectAttempt == 0 ? 'CONNECTING' : 'RECONNECTING',
    );
    _realtimeSubscription = _remote
        .openRealtime(widget.operationPlanId, lastEventId: _lastEventId)
        .listen(
          _handleRealtime,
          onError: (_) => _scheduleReconnect(),
          onDone: _scheduleReconnect,
          cancelOnError: true,
        );
  }

  void _handleRealtime(TrackingRealtimeMessage message) {
    if (!mounted) return;
    if (message.id != null && message.id != '0') _lastEventId = message.id;
    if (message.type == 'stream.ready') {
      setState(() {
        _connection = 'LIVE';
        _reconnectAttempt = 0;
        _error = null;
      });
      return;
    }
    if (message.type == 'stream.reset') {
      unawaited(_loadSnapshot(background: true));
      return;
    }
    if (message.type == 'checkpoint.updated') {
      unawaited(_loadSnapshot(background: true));
      return;
    }
    if (message.type == 'location.updated') {
      final assignmentId = message.data['assignmentId']?.toString();
      if (assignmentId == null) return;
      final locations = [..._snapshot.locations];
      final index = locations.indexWhere(
        (item) => item.assignmentId == assignmentId,
      );
      try {
        if (index >= 0) {
          locations[index] = locations[index].mergeRealtime(message.data);
        } else {
          locations.add(TrackerLocationViewModel.fromJson(message.data));
        }
        setState(
          () => _snapshot = TrackingSnapshotViewModel(
            locations: locations,
            checkpoints: _snapshot.checkpoints,
            alerts: _snapshot.alerts,
          ),
        );
      } on FormatException {
        unawaited(_loadSnapshot(background: true));
      }
      return;
    }
    if (message.type == 'device.state.changed') {
      final assignmentId = message.data['assignmentId']?.toString();
      final state = message.data['state']?.toString();
      if (assignmentId == null || state == null) return;
      setState(
        () => _snapshot = TrackingSnapshotViewModel(
          locations: _snapshot.locations
              .map(
                (item) => item.assignmentId == assignmentId
                    ? item.copyWith(signalStatus: state)
                    : item,
              )
              .toList(growable: false),
          checkpoints: _snapshot.checkpoints,
          alerts: _snapshot.alerts,
        ),
      );
      return;
    }
    if (message.type == 'alert.updated') {
      final next = TrackingAlertViewModel.fromJson(message.data);
      final alerts = [..._snapshot.alerts]
        ..removeWhere((item) => item.id == next.id);
      if (next.status != 'RESOLVED' && next.status != 'SUPPRESSED')
        alerts.insert(0, next);
      setState(
        () => _snapshot = TrackingSnapshotViewModel(
          locations: _snapshot.locations,
          checkpoints: _snapshot.checkpoints,
          alerts: alerts,
        ),
      );
    }
  }

  void _scheduleReconnect() {
    if (!mounted) return;
    _realtimeSubscription = null;
    setState(() => _connection = 'POLLING');
    _reconnectTimer?.cancel();
    final cappedAttempt = _reconnectAttempt > 5 ? 5 : _reconnectAttempt;
    final seconds = 1 << cappedAttempt;
    _reconnectAttempt++;
    _reconnectTimer = Timer(Duration(seconds: seconds), _connectRealtime);
  }

  TrackerLocationViewModel? get _selectedLocation {
    for (final location in _snapshot.locations) {
      if (location.assignmentId == _selectedAssignmentId) return location;
    }
    return _snapshot.locations.isEmpty ? null : _snapshot.locations.first;
  }

  Future<void> _replaceDevice() async {
    final selected = _selectedLocation;
    if (selected == null) return;
    final replaced = await Navigator.of(context).push<bool>(
      MaterialPageRoute(
        builder: (_) =>
            ReplacementScannerScreen(assignmentId: selected.assignmentId),
      ),
    );
    if (replaced == true && mounted) {
      ScaffoldMessenger.of(
        context,
      ).showSnackBar(const SnackBar(content: Text('Đã thay thiết bị GPS.')));
      await _loadSnapshot();
    }
  }

  Future<void> _sendSos() async {
    final selected = _selectedLocation;
    if (selected == null) return;
    try {
      await _remote.sendSos(
        widget.operationPlanId,
        selected.assignmentId,
        'SOS từ hướng dẫn viên',
      );
      if (mounted)
        ScaffoldMessenger.of(
          context,
        ).showSnackBar(const SnackBar(content: Text('SOS đã được gửi.')));
    } catch (error) {
      if (mounted)
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(
            content: Text('SOS chưa gửi được: $error'),
            backgroundColor: AppTheme.accentRed,
          ),
        );
    }
  }

  Future<void> _confirmJourney(bool departure) async {
    final vehicleId = _selectedLocation?.targetId;
    if (vehicleId == null) return;
    try {
      if (departure) {
        await _remote.confirmDeparture(widget.operationPlanId, vehicleId);
      } else {
        await _remote.confirmArrival(widget.operationPlanId, vehicleId);
      }
      if (mounted)
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(
            content: Text(
              departure ? 'Đã xác nhận khởi hành.' : 'Đã xác nhận đến nơi.',
            ),
          ),
        );
      await _loadSnapshot(background: true);
    } catch (error) {
      if (mounted)
        ScaffoldMessenger.of(
          context,
        ).showSnackBar(SnackBar(content: Text(error.toString())));
    }
  }

  Future<void> _acknowledge(TrackingAlertViewModel alert) async {
    try {
      await _remote.acknowledgeAlert(widget.operationPlanId, alert.id);
      await _loadSnapshot(background: true);
    } catch (error) {
      if (mounted)
        ScaffoldMessenger.of(
          context,
        ).showSnackBar(SnackBar(content: Text(error.toString())));
    }
  }

  Future<void> _createIncident() async {
    final draft = await _incidentDialog();
    if (draft == null) return;
    final selected = _selectedLocation;
    final payload = <String, dynamic>{
      'incidentType': 'SAFETY',
      'severity': draft.$1,
      'title': draft.$2,
      'description': draft.$3,
      'incidentTime': DateTime.now().toUtc().toIso8601String(),
      'latitude': selected?.latitude,
      'longitude': selected?.longitude,
      'affectedRosterStudentIds': <String>[],
      'offlineCreated': false,
      'idempotencyKey': const Uuid().v4(),
    };
    try {
      await _remote.createIncident(widget.operationPlanId, payload);
      if (mounted)
        ScaffoldMessenger.of(
          context,
        ).showSnackBar(const SnackBar(content: Text('Đã tạo báo cáo sự cố.')));
    } catch (error) {
      final status = ApiException.maybeFrom(error)?.statusCode;
      if (status == null || status >= 500) {
        await ref
            .read(trackingOfflineOutboxProvider)
            .enqueueIncident(widget.operationPlanId, payload);
        if (mounted)
          ScaffoldMessenger.of(context).showSnackBar(
            const SnackBar(
              content: Text('Mất kết nối. Báo cáo đã được lưu để gửi bù.'),
            ),
          );
      } else if (mounted) {
        ScaffoldMessenger.of(
          context,
        ).showSnackBar(SnackBar(content: Text(error.toString())));
      }
    }
  }

  Future<(String, String, String)?> _incidentDialog() async {
    final titleController = TextEditingController();
    final descriptionController = TextEditingController();
    var severity = 'WARNING';
    final result = await showDialog<(String, String, String)>(
      context: context,
      builder: (context) => StatefulBuilder(
        builder: (context, setDialogState) => AlertDialog(
          title: const Text('Báo cáo sự cố'),
          content: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              DropdownButtonFormField<String>(
                initialValue: severity,
                decoration: const InputDecoration(labelText: 'Mức độ'),
                items: const [
                  DropdownMenuItem(value: 'INFO', child: Text('Thông tin')),
                  DropdownMenuItem(value: 'WARNING', child: Text('Cảnh báo')),
                  DropdownMenuItem(
                    value: 'CRITICAL',
                    child: Text('Nghiêm trọng'),
                  ),
                ],
                onChanged: (value) =>
                    setDialogState(() => severity = value ?? severity),
              ),
              TextField(
                controller: titleController,
                decoration: const InputDecoration(labelText: 'Tiêu đề'),
                maxLength: 300,
              ),
              TextField(
                controller: descriptionController,
                decoration: const InputDecoration(labelText: 'Mô tả'),
                minLines: 2,
                maxLines: 4,
                maxLength: 5000,
              ),
            ],
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(context),
              child: const Text('Hủy'),
            ),
            FilledButton(
              onPressed: () {
                final title = titleController.text.trim();
                if (title.isNotEmpty)
                  Navigator.pop(context, (
                    severity,
                    title,
                    descriptionController.text.trim(),
                  ));
              },
              child: const Text('Lưu báo cáo'),
            ),
          ],
        ),
      ),
    );
    titleController.dispose();
    descriptionController.dispose();
    return result;
  }

  @override
  Widget build(BuildContext context) {
    final selected = _selectedLocation;
    return Scaffold(
      backgroundColor: AppTheme.surfaceLight,
      appBar: AppBar(
        leading: buildAppBackLeading(
          context,
          fallbackRoute: '/tracking',
        ),
        title: const Text('Theo dõi an toàn'),
        actions: [
          Padding(
            padding: const EdgeInsets.symmetric(vertical: 12, horizontal: 4),
            child: Chip(
              backgroundColor: AppTheme.primarySoft,
              avatar: Icon(
                _connection == 'LIVE' ? Icons.sensors : Icons.sync_problem,
                size: 17,
                color: AppTheme.primary,
              ),
              label: Text(
                _connection == 'LIVE'
                    ? 'Realtime'
                    : _connection == 'POLLING'
                    ? 'Polling'
                    : 'Đang nối',
                style: const TextStyle(
                  color: AppTheme.primary,
                  fontWeight: FontWeight.w700,
                ),
              ),
              visualDensity: VisualDensity.compact,
            ),
          ),
          IconButton(
            onPressed: () => _loadSnapshot(),
            icon: const Icon(Icons.refresh),
            tooltip: 'Làm mới',
          ),
        ],
      ),
      body: Stack(
        children: [
          Positioned.fill(
            child: Map4dMapPanel(
              locations: _snapshot.locations,
              checkpoints: _snapshot.checkpoints,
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
              top: 10,
              left: 12,
              right: 12,
              child: MaterialBanner(
                backgroundColor: AppTheme.primarySoft,
                content: Text(_error!),
                actions: [
                  TextButton(
                    onPressed: () => _loadSnapshot(),
                    child: const Text('Thử lại'),
                  ),
                ],
              ),
            ),
          DraggableScrollableSheet(
            initialChildSize: 0.34,
            minChildSize: 0.16,
            maxChildSize: 0.76,
            builder: (context, controller) => Material(
              elevation: 12,
              borderRadius: const BorderRadius.vertical(
                top: Radius.circular(AppTheme.radiusLg),
              ),
              clipBehavior: Clip.antiAlias,
              color: AppTheme.surface,
              child: ListView(
                controller: controller,
                padding: const EdgeInsets.fromLTRB(16, 8, 16, 28),
                children: [
                  Center(
                    child: Container(
                      width: 42,
                      height: 4,
                      decoration: BoxDecoration(
                        color: Theme.of(context).dividerColor,
                        borderRadius: BorderRadius.circular(2),
                      ),
                    ),
                  ),
                  const SizedBox(height: 12),
                  Text(
                    'Xe và thiết bị',
                    style: Theme.of(context).textTheme.titleSmall?.copyWith(
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                  const SizedBox(height: 8),
                  RadioGroup<String>(
                    groupValue: selected?.assignmentId,
                    onChanged: (value) =>
                        setState(() => _selectedAssignmentId = value),
                    child: Column(
                      children: _snapshot.locations
                          .map(
                            (location) => RadioListTile<String>(
                              value: location.assignmentId,
                              dense: true,
                              contentPadding: EdgeInsets.zero,
                              title: Text(
                                location.targetType == 'SELECTED_STUDENT'
                                    ? 'Thiết bị học sinh'
                                    : 'Xe tour',
                              ),
                              subtitle: Text(
                                '${location.signalStatus} · Pin ${location.batteryLevel ?? '-'}%',
                              ),
                            ),
                          )
                          .toList(growable: false),
                    ),
                  ),
                  if (_isGuide && selected != null) ...[
                    const Divider(),
                    Wrap(
                      spacing: 8,
                      runSpacing: 8,
                      children: [
                        OutlinedButton.icon(
                          onPressed: _replaceDevice,
                          icon: const Icon(Icons.qr_code_scanner),
                          label: const Text('Thay GPS'),
                        ),
                        OutlinedButton.icon(
                          onPressed: () => _confirmJourney(true),
                          icon: const Icon(Icons.play_arrow),
                          label: const Text('Khởi hành'),
                        ),
                        OutlinedButton.icon(
                          onPressed: () => _confirmJourney(false),
                          icon: const Icon(Icons.flag_outlined),
                          label: const Text('Đến nơi'),
                        ),
                        OutlinedButton.icon(
                          onPressed: _createIncident,
                          icon: const Icon(Icons.report_outlined),
                          label: const Text('Sự cố'),
                        ),
                        Semantics(
                          button: true,
                          label: 'Giữ để gửi SOS',
                          child: InkWell(
                            onLongPress: _sendSos,
                            borderRadius: BorderRadius.circular(6),
                            child: Container(
                              padding: const EdgeInsets.symmetric(
                                horizontal: 14,
                                vertical: 10,
                              ),
                              decoration: BoxDecoration(
                                color: Theme.of(context).colorScheme.error,
                                borderRadius: BorderRadius.circular(6),
                              ),
                              child: const Row(
                                mainAxisSize: MainAxisSize.min,
                                children: [
                                  Icon(Icons.sos, color: Colors.white),
                                  SizedBox(width: 8),
                                  Text(
                                    'Giữ để SOS',
                                    style: TextStyle(
                                      color: Colors.white,
                                      fontWeight: FontWeight.w700,
                                    ),
                                  ),
                                ],
                              ),
                            ),
                          ),
                        ),
                      ],
                    ),
                  ],
                  const Divider(height: 28),
                  Text(
                    'Checkpoint',
                    style: Theme.of(context).textTheme.titleSmall?.copyWith(
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                  ..._snapshot.checkpoints.map(
                    (checkpoint) => ListTile(
                      dense: true,
                      contentPadding: EdgeInsets.zero,
                      leading: Icon(
                        checkpoint.checkpointType == 'SCHOOL'
                            ? Icons.school_outlined
                            : Icons.location_on_outlined,
                      ),
                      title: Text(checkpoint.name),
                      subtitle: Text(
                        checkpoint.checkpointType == 'SCHOOL'
                            ? 'Điểm xuất phát từ trường'
                            : checkpoint.address ?? checkpoint.checkpointType,
                      ),
                    ),
                  ),
                  const Divider(height: 28),
                  Text(
                    'Cảnh báo',
                    style: Theme.of(context).textTheme.titleSmall?.copyWith(
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                  if (_snapshot.alerts.isEmpty)
                    const Padding(
                      padding: EdgeInsets.symmetric(vertical: 12),
                      child: Text('Không có cảnh báo đang mở.'),
                    ),
                  ..._snapshot.alerts.map(
                    (alert) => ListTile(
                      dense: true,
                      contentPadding: EdgeInsets.zero,
                      leading: Icon(
                        Icons.warning_amber,
                        color: alert.severity == 'CRITICAL'
                            ? AppTheme.accentRed
                            : AppTheme.accentOrange,
                      ),
                      title: Text(alert.title),
                      subtitle: Text(alert.message),
                      trailing: _isGuide && alert.status == 'OPEN'
                          ? IconButton(
                              onPressed: () => _acknowledge(alert),
                              icon: const Icon(Icons.done),
                              tooltip: 'Xác nhận',
                            )
                          : null,
                    ),
                  ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}
