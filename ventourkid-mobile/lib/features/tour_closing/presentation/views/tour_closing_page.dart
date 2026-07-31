import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:iconsax_flutter/iconsax_flutter.dart';

import '../../../../app/providers.dart';
import '../../../../shared/theme/app_theme.dart';

/// WF5 Phase D — Guide/Teacher closing checklist (final attendance, handover, GPS return).
class TourClosingPage extends ConsumerStatefulWidget {
  const TourClosingPage({super.key, required this.tourId});

  final String tourId;

  @override
  ConsumerState<TourClosingPage> createState() => _TourClosingPageState();
}

class _TourClosingPageState extends ConsumerState<TourClosingPage> {
  Map<String, dynamic>? _checklist;
  Map<String, dynamic>? _ready;
  bool _loading = true;
  bool _busy = false;
  String? _error;
  final _sessionCtrl = TextEditingController();
  final _deviceCtrl = TextEditingController();

  @override
  void initState() {
    super.initState();
    Future.microtask(_load);
  }

  @override
  void dispose() {
    _sessionCtrl.dispose();
    _deviceCtrl.dispose();
    super.dispose();
  }

  Future<void> _load() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final ds = ref.read(tourClosingRemoteDataSourceProvider);
      final checklist = await ds.getChecklist(widget.tourId);
      Map<String, dynamic>? ready;
      try {
        ready = await ds.getReadyCheck(widget.tourId);
      } catch (_) {
        ready = null;
      }
      if (!mounted) return;
      setState(() {
        _checklist = checklist;
        _ready = ready;
      });
    } on Object catch (e) {
      if (!mounted) return;
      setState(() {
        _error = e.toString().replaceFirst('Exception: ', '');
      });
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _run(Future<void> Function() action, String okMsg) async {
    setState(() => _busy = true);
    try {
      await action();
      if (!mounted) return;
      ScaffoldMessenger.of(context)
        ..hideCurrentSnackBar()
        ..showSnackBar(SnackBar(content: Text(okMsg)));
      await _load();
    } on Object catch (e) {
      if (!mounted) return;
      ScaffoldMessenger.of(context)
        ..hideCurrentSnackBar()
        ..showSnackBar(
          SnackBar(
            content: Text(e.toString().replaceFirst('Exception: ', '')),
            backgroundColor: Colors.red.shade700,
          ),
        );
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final gates = (_checklist?['gates'] as Map?)?.cast<String, dynamic>() ?? {};
    final hard = (_ready?['hardGates'] as Map?)?.cast<String, dynamic>() ??
        {
          'finalAttendance': gates['finalAttendance']?['ok'] == true,
          'handover': gates['handover']?['ok'] == true,
          'devices': gates['devices']?['ok'] == true,
          'incidents': gates['incidents']?['ok'] == true,
        };
    final vehicles = ((gates['handover'] as Map?)?['byVehicle'] as List?) ?? [];

    return Scaffold(
      backgroundColor: AppTheme.surfaceLight,
      appBar: AppBar(
        title: const Text('Đóng tour', style: TextStyle(fontWeight: FontWeight.w700)),
        backgroundColor: AppTheme.surface,
        actions: [
          IconButton(
            icon: const Icon(Iconsax.refresh),
            onPressed: _busy ? null : _load,
          ),
        ],
      ),
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : RefreshIndicator(
              onRefresh: _load,
              child: ListView(
                padding: const EdgeInsets.all(16),
                children: [
                  if (_error != null)
                    Card(
                      color: Colors.red.shade50,
                      child: Padding(
                        padding: const EdgeInsets.all(12),
                        child: Text(_error!, style: TextStyle(color: Colors.red.shade900)),
                      ),
                    ),
                  Text(
                    'Tour: ${widget.tourId}',
                    style: const TextStyle(fontSize: 12, color: Colors.black54),
                  ),
                  const SizedBox(height: 8),
                  Text(
                    'Checklist: ${_checklist?['status'] ?? '—'} · Ready: ${_ready?['ready'] == true ? 'Có' : 'Chưa'}',
                    style: const TextStyle(fontWeight: FontWeight.w600),
                  ),
                  const SizedBox(height: 12),
                  ...hard.entries.map(
                    (e) => ListTile(
                      dense: true,
                      contentPadding: EdgeInsets.zero,
                      leading: Icon(
                        e.value == true ? Iconsax.tick_circle : Iconsax.close_circle,
                        color: e.value == true ? Colors.green : Colors.orange,
                      ),
                      title: Text(_gateLabel(e.key)),
                    ),
                  ),
                  const Divider(height: 32),
                  const Text('Điểm danh cuối', style: TextStyle(fontWeight: FontWeight.bold)),
                  const SizedBox(height: 8),
                  TextField(
                    controller: _sessionCtrl,
                    decoration: const InputDecoration(
                      labelText: 'Session ID (CLOSED)',
                      border: OutlineInputBorder(),
                    ),
                  ),
                  const SizedBox(height: 8),
                  FilledButton(
                    onPressed: _busy || _sessionCtrl.text.trim().isEmpty
                        ? null
                        : () => _run(
                              () async {
                                await ref
                                    .read(tourClosingRemoteDataSourceProvider)
                                    .confirmFinalAttendance(
                                      widget.tourId,
                                      _sessionCtrl.text.trim(),
                                    );
                              },
                              'Đã chốt điểm danh cuối',
                            ),
                    child: const Text('Chốt điểm danh'),
                  ),
                  const Divider(height: 32),
                  const Text('Bàn giao theo xe', style: TextStyle(fontWeight: FontWeight.bold)),
                  const SizedBox(height: 8),
                  if (vehicles.isEmpty)
                    const Text('Chưa có xe trên checklist.', style: TextStyle(color: Colors.black54)),
                  ...vehicles.map((raw) {
                    final v = Map<String, dynamic>.from(raw as Map);
                    final confirmed = v['confirmed'] == true;
                    final id = v['operationVehicleId']?.toString() ?? '';
                    final label = v['label']?.toString() ?? id;
                    return Padding(
                      padding: const EdgeInsets.only(bottom: 8),
                      child: OutlinedButton(
                        onPressed: _busy || confirmed || id.isEmpty
                            ? null
                            : () => _run(
                                  () async {
                                    await ref
                                        .read(tourClosingRemoteDataSourceProvider)
                                        .confirmHandover(widget.tourId, id);
                                  },
                                  'Đã bàn giao $label',
                                ),
                        child: Text(confirmed ? '✓ $label' : 'Bàn giao $label'),
                      ),
                    );
                  }),
                  const Divider(height: 32),
                  const Text('Trả GPS', style: TextStyle(fontWeight: FontWeight.bold)),
                  const SizedBox(height: 8),
                  TextField(
                    controller: _deviceCtrl,
                    decoration: const InputDecoration(
                      labelText: 'Mã thiết bị (phẩy)',
                      border: OutlineInputBorder(),
                    ),
                  ),
                  const SizedBox(height: 8),
                  FilledButton.tonal(
                    onPressed: _busy
                        ? null
                        : () => _run(
                              () async {
                                final ds = ref.read(tourClosingRemoteDataSourceProvider);
                                final codes = _deviceCtrl.text
                                    .split(',')
                                    .map((s) => s.trim())
                                    .where((s) => s.isNotEmpty)
                                    .toList();
                                if (codes.isNotEmpty) {
                                  await ds.returnDevices(widget.tourId, deviceCodes: codes);
                                }
                                await ds.inspectDevices(widget.tourId);
                              },
                              'Đã trả/kiểm GPS',
                            ),
                    child: const Text('Trả + kiểm GPS'),
                  ),
                  const SizedBox(height: 8),
                  OutlinedButton(
                    onPressed: _busy
                        ? null
                        : () => _run(
                              () async {
                                await ref
                                    .read(tourClosingRemoteDataSourceProvider)
                                    .refreshIncidents(widget.tourId);
                              },
                              'Đã refresh sự cố',
                            ),
                    child: const Text('Refresh sự cố'),
                  ),
                  const SizedBox(height: 24),
                  const Text(
                    'Complete tour / báo cáo do Operator trên Web (tab Đóng tour).',
                    style: TextStyle(fontSize: 12, color: Colors.black54),
                  ),
                ],
              ),
            ),
    );
  }

  String _gateLabel(String code) {
    switch (code) {
      case 'finalAttendance':
        return 'Điểm danh cuối';
      case 'handover':
        return 'Bàn giao HS';
      case 'devices':
        return 'Thu hồi GPS';
      case 'incidents':
        return 'Sự cố đã chốt';
      default:
        return code;
    }
  }
}
