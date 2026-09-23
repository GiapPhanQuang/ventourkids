import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:iconsax_flutter/iconsax_flutter.dart';

import '../../../../app/providers.dart';
import '../../../../core/network/api_exception.dart';
import '../../../../shared/theme/app_theme.dart';
import '../../data/datasources/tour_closing_remote_data_source.dart';

/// WF5 Phase D — Guide closing checklist (auto handover from DROPOFF).
/// GPS hardware return is retired (guide-phone telemetry).
class TourClosingPage extends ConsumerStatefulWidget {
  const TourClosingPage({
    super.key,
    required this.tourId,
    this.tourName,
  });

  final String tourId;
  final String? tourName;

  @override
  ConsumerState<TourClosingPage> createState() => _TourClosingPageState();
}

class _TourClosingPageState extends ConsumerState<TourClosingPage> {
  Map<String, dynamic>? _checklist;
  Map<String, dynamic>? _ready;
  bool _loading = true;
  bool _busy = false;
  String? _error;
  bool _completionDialogShown = false;
  bool _pendingCompleteHintShown = false;

  @override
  void initState() {
    super.initState();
    Future.microtask(_load);
  }

  String get _checklistStatus =>
      (_checklist?['status']?.toString() ?? '').toUpperCase();

  bool get _isCompleted => _checklistStatus == 'COMPLETED';

  bool get _isReadyToComplete =>
      _checklistStatus == 'READY_TO_COMPLETE' && _ready?['ready'] == true;

  String get _tourDisplayName {
    final fromRoute = (widget.tourName ?? '').trim();
    if (fromRoute.isNotEmpty) return fromRoute;

    final snapshot = (_checklist?['reportSnapshot'] as Map?)
            ?.cast<String, dynamic>() ??
        const <String, dynamic>{};
    final tour = (snapshot['tour'] as Map?)?.cast<String, dynamic>();
    final packageName = tour?['tourPackageName']?.toString().trim();
    if (packageName != null && packageName.isNotEmpty) return packageName;
    final schoolName = tour?['schoolName']?.toString().trim();
    if (schoolName != null && schoolName.isNotEmpty) return schoolName;

    return 'Chuyến tour';
  }

  String get _checklistStatusLabel =>
      _closingStatusLabel(_checklist?['status']?.toString());

  static String _closingStatusLabel(String? raw) {
    switch ((raw ?? '').trim().toUpperCase()) {
      case 'IN_PROGRESS':
        return 'Đang thực hiện';
      case 'READY_TO_COMPLETE':
        return 'Sẵn sàng hoàn tất';
      case 'COMPLETED':
        return 'Đã hoàn tất';
      case 'REJECTED':
        return 'Bị từ chối';
      case '':
        return '—';
      default:
        return raw!.trim();
    }
  }

  Future<void> _load({bool fromAction = false}) async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final ds = ref.read(tourClosingRemoteDataSourceProvider);
      var checklist = await ds.getChecklist(widget.tourId);
      // Auto-complete runs afterCommit — poll briefly so UI can flip to COMPLETED.
      checklist = await _pollUntilCompletedOrSettle(ds, checklist);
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
      await _afterChecklistLoaded(fromAction: fromAction);
    } on Object catch (e) {
      if (!mounted) return;
      setState(() {
        _error = _friendlyErrorMessage(e);
      });
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<Map<String, dynamic>> _pollUntilCompletedOrSettle(
    TourClosingRemoteDataSource ds,
    Map<String, dynamic> checklist,
  ) async {
    var current = checklist;
    final status = (current['status']?.toString() ?? '').toUpperCase();
    if (status == 'COMPLETED' || status != 'READY_TO_COMPLETE') {
      return current;
    }
    for (var i = 0; i < 4; i++) {
      await Future<void>.delayed(Duration(milliseconds: 350 + i * 150));
      if (!mounted) return current;
      try {
        current = await ds.getChecklist(widget.tourId);
      } catch (_) {
        return current;
      }
      if ((current['status']?.toString() ?? '').toUpperCase() == 'COMPLETED') {
        return current;
      }
    }
    return current;
  }

  Future<void> _afterChecklistLoaded({required bool fromAction}) async {
    if (!mounted) return;
    if (_isCompleted) {
      if (!_completionDialogShown) {
        _completionDialogShown = true;
        await _showTourCompletedDialog();
      }
      return;
    }
    if (_isReadyToComplete && fromAction && !_pendingCompleteHintShown) {
      _pendingCompleteHintShown = true;
      await _showInfoPopup(
        title: 'Đang hoàn tất chuyến tour…',
        message:
            'Checklist đã đủ điều kiện. Hệ thống đang tự khóa chuyến tour. '
            'Nếu sau khi làm mới vẫn chưa thấy “Đã hoàn tất”, hãy liên hệ điều hành trên web.',
      );
    }
  }

  Future<void> _showTourCompletedDialog() async {
    if (!mounted) return;
    await showDialog<void>(
      context: context,
      barrierDismissible: false,
      builder: (ctx) => AlertDialog(
        icon: Icon(
          Icons.check_circle_outline_rounded,
          color: Colors.green.shade700,
          size: 40,
        ),
        title: const Text(
          'Chuyến tour đã hoàn tất',
          textAlign: TextAlign.center,
        ),
        content: const Text(
          'Checklist đóng tour đã khóa.\n'
          'Báo cáo do điều hành tạo trên web (mục Đóng tour).',
          textAlign: TextAlign.center,
        ),
        actionsAlignment: MainAxisAlignment.center,
        actions: [
          FilledButton(
            onPressed: () {
              Navigator.of(ctx).pop();
              if (!mounted) return;
              context.go('/guide/dashboard');
            },
            child: const Text('Về màn hình chính'),
          ),
        ],
      ),
    );
  }

  Future<void> _run(
    Future<void> Function() action, {
    String? okSnackMsg,
    String? okPopupTitle,
    String? okPopupMessage,
  }) async {
    setState(() => _busy = true);
    try {
      await action();
      if (!mounted) return;
      await _load(fromAction: true);
      if (!mounted) return;
      if (_isCompleted) {
        // Success dialog handled in _afterChecklistLoaded.
        return;
      }
      if (okPopupTitle != null && okPopupMessage != null) {
        await _showInfoPopup(
          title: okPopupTitle,
          message: okPopupMessage,
          isError: false,
        );
      } else if (okSnackMsg != null) {
        ScaffoldMessenger.of(context)
          ..hideCurrentSnackBar()
          ..showSnackBar(SnackBar(content: Text(okSnackMsg)));
      }
    } on Object catch (e) {
      if (!mounted) return;
      await _showErrorPopup(e);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  ApiException? _asApiException(Object error) {
    final existing = ApiException.maybeFrom(error);
    if (existing != null) return existing;
    if (error is DioException) {
      return ApiException.fromDioException(error);
    }
    return null;
  }

  String? _apiErrorCode(ApiException? error) {
    final details = error?.details;
    if (details is Map) {
      return details['code']?.toString() ??
          details['errorCode']?.toString();
    }
    return null;
  }

  String _friendlyErrorMessage(Object error) {
    final api = _asApiException(error);
    final code = _apiErrorCode(api);
    final raw = (api?.message ?? error.toString())
        .replaceFirst(RegExp(r'^DioException\s*\[[^\]]*\]:\s*'), '')
        .replaceFirst('Exception: ', '')
        .trim();

    switch (code) {
      case 'CLS-007':
        return 'Chuyến tour chưa khởi hành nên chưa mở được phần đóng tour. '
            'Chức năng này chỉ dùng khi chuyến đang diễn ra hoặc đã hoàn thành.';
    }

    if (raw.isNotEmpty) return raw;
    return 'Không thể tải checklist đóng tour. Vui lòng thử lại.';
  }

  String _errorTitle(Object error) {
    return 'Không thể đóng tour';
  }

  Future<void> _showErrorPopup(Object error) async {
    await _showInfoPopup(
      title: _errorTitle(error),
      message: _friendlyErrorMessage(error),
      isError: true,
    );
  }

  Future<void> _showInfoPopup({
    required String title,
    required String message,
    bool isError = false,
  }) async {
    if (!mounted) return;
    await showDialog<void>(
      context: context,
      builder: (ctx) => AlertDialog(
        icon: Icon(
          isError
              ? Icons.error_outline_rounded
              : Icons.check_circle_outline_rounded,
          color: isError ? Colors.red.shade700 : Colors.green.shade700,
          size: 40,
        ),
        title: Text(title, textAlign: TextAlign.center),
        content: Text(message, textAlign: TextAlign.center),
        actionsAlignment: MainAxisAlignment.center,
        actions: [
          FilledButton(
            onPressed: () => Navigator.of(ctx).pop(),
            child: Text(isError ? 'Đã hiểu' : 'OK'),
          ),
        ],
      ),
    );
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
    final readOnly = _isCompleted;

    return Scaffold(
      backgroundColor: AppTheme.surfaceLight,
      appBar: AppBar(
        title: const Text(
          'Đóng tour',
          style: TextStyle(fontWeight: FontWeight.w700),
        ),
        backgroundColor: AppTheme.surface,
        actions: [
          IconButton(
            icon: const Icon(Iconsax.refresh),
            onPressed: _busy ? null : () => _load(fromAction: true),
          ),
        ],
      ),
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : RefreshIndicator(
              onRefresh: () => _load(fromAction: true),
              child: ListView(
                padding: const EdgeInsets.all(16),
                children: [
                  if (_error != null)
                    Card(
                      color: Colors.red.shade50,
                      child: Padding(
                        padding: const EdgeInsets.all(12),
                        child: Text(
                          _error!,
                          style: TextStyle(color: Colors.red.shade900),
                        ),
                      ),
                    ),
                  if (_isCompleted) ...[
                    _StatusBanner(
                      color: Colors.green,
                      title: 'Chuyến tour đã hoàn tất',
                      body:
                          'Checklist đóng tour đã khóa. Báo cáo do điều hành tạo trên web (mục Đóng tour).',
                      actionLabel: 'Về màn hình chính',
                      onAction: () => context.go('/guide/dashboard'),
                    ),
                    const SizedBox(height: 12),
                  ] else if (_isReadyToComplete) ...[
                    _StatusBanner(
                      color: Colors.orange,
                      title: 'Đang hoàn tất chuyến tour…',
                      body:
                          'Checklist đã xanh. Hệ thống đang tự hoàn tất. '
                          'Bấm Làm mới nếu chưa thấy trạng thái Đã hoàn tất — '
                          'nếu vẫn chưa, liên hệ điều hành trên web.',
                      actionLabel: 'Làm mới',
                      onAction: _busy ? null : () => _load(fromAction: true),
                    ),
                    const SizedBox(height: 12),
                  ],
                  Text(
                    'Chuyến tour: $_tourDisplayName',
                    style: const TextStyle(fontSize: 13, color: Colors.black87),
                  ),
                  const SizedBox(height: 8),
                  Text(
                    'Checklist: $_checklistStatusLabel · Sẵn sàng: ${_ready?['ready'] == true ? 'Có' : 'Chưa'}',
                    style: const TextStyle(fontWeight: FontWeight.w600),
                  ),
                  const SizedBox(height: 12),
                  ..._displayGates(hard).entries.map(
                    (e) => ListTile(
                      dense: true,
                      contentPadding: EdgeInsets.zero,
                      leading: Icon(
                        e.value == true
                            ? Iconsax.tick_circle
                            : Iconsax.close_circle,
                        color: e.value == true ? Colors.green : Colors.orange,
                      ),
                      title: Text(_gateLabel(e.key)),
                      subtitle: Text(_gateSubtitle(e.key)),
                    ),
                  ),
                  const Divider(height: 32),
                  const Text(
                    'Bàn giao học sinh',
                    style: TextStyle(fontWeight: FontWeight.bold),
                  ),
                  const SizedBox(height: 8),
                  Text(
                    _handoverDetailText(),
                    style: const TextStyle(fontSize: 13, color: Colors.black54),
                  ),
                  const Divider(height: 32),
                  const Text(
                    'GPS điện thoại HDV',
                    style: TextStyle(fontWeight: FontWeight.bold),
                  ),
                  const SizedBox(height: 8),
                  Text(
                    _devicesDetailText(),
                    style: const TextStyle(fontSize: 13, color: Colors.black54),
                  ),
                  if (!readOnly) ...[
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
                                okSnackMsg: 'Đã làm mới danh sách sự cố',
                              ),
                      child: const Text('Làm mới sự cố'),
                    ),
                  ],
                  const SizedBox(height: 24),
                  Text(
                    readOnly
                        ? 'Chuyến tour đã khóa. Báo cáo do điều hành tạo trên web (mục Đóng tour).'
                        : 'Chuyến tour tự hoàn tất khi checklist đã đủ. Báo cáo do điều hành tạo trên web (mục Đóng tour).',
                    style: const TextStyle(fontSize: 12, color: Colors.black54),
                  ),
                ],
              ),
            ),
    );
  }

  /// Merge finalAttendance + handover into one UX gate.
  Map<String, bool> _displayGates(Map hard) {
    final handoverOk = hard['handover'] == true;
    final finalOk = hard['finalAttendance'] == true;
    return {
      'studentHandover': handoverOk && finalOk,
      'devices': true, // Hardware GPS return retired — always pass.
      'incidents': hard['incidents'] == true,
    };
  }

  String _gateSubtitle(String key) {
    switch (key) {
      case 'studentHandover':
        return _handoverSubtitle();
      case 'devices':
        return 'GPS điện thoại HDV — không thu hồi thiết bị';
      default:
        return '';
    }
  }

  String _handoverSubtitle() {
    final vehicles = _vehicleEntries();
    if (vehicles.isEmpty) return 'Chưa có xe trên checklist';
    final dropoffDone =
        vehicles.where((v) => _isDropoffConfirmed(v)).length;
    return '$dropoffDone/${vehicles.length} xe đã hoàn thành trả học sinh';
  }

  String _handoverDetailText() {
    final vehicles = _vehicleEntries();
    if (vehicles.isEmpty) {
      return 'Chưa có xe. Mục này sẽ tự xanh khi mọi hướng dẫn viên hoàn thành '
          'điểm danh và trả học sinh của xe mình.';
    }
    final lines = vehicles.map((v) {
      final label = _vehicleDisplayLabel(v);
      if (_isDropoffConfirmed(v)) return '✓ $label (đã trả học sinh)';
      if (v['confirmed'] == true) {
        return '✓ $label (xác nhận thủ công — chưa tính trả học sinh)';
      }
      return '○ $label';
    });
    return 'Chỉ tích trả học sinh khi hướng dẫn viên hoàn thành mốc Trả HS:\n'
        '${lines.join('\n')}';
  }

  String _devicesDetailText() {
    return 'Theo dõi dùng GPS điện thoại hướng dẫn viên. '
        'Không cần thu hồi thiết bị phần cứng.';
  }

  bool _isDropoffConfirmed(Map<String, dynamic> v) {
    final source = v['confirmedSource']?.toString().toUpperCase();
    return v['confirmed'] == true && source == 'DROPOFF';
  }

  String _vehicleDisplayLabel(Map<String, dynamic> v) {
    final label = v['label']?.toString().trim();
    final plate = v['plateNumber']?.toString().trim();
    if (label != null && label.isNotEmpty) {
      if (plate != null &&
          plate.isNotEmpty &&
          !label.toUpperCase().contains(plate.toUpperCase())) {
        return '$label: $plate';
      }
      return label;
    }
    if (plate != null && plate.isNotEmpty) return plate;
    return v['operationVehicleId']?.toString() ?? 'Xe';
  }

  List<Map<String, dynamic>> _vehicleEntries() {
    final gates = (_checklist?['gates'] as Map?)?.cast<String, dynamic>() ?? {};
    final raw = ((gates['handover'] as Map?)?['byVehicle'] as List?) ?? const [];
    return raw
        .whereType<Map>()
        .map((e) => Map<String, dynamic>.from(e))
        .toList();
  }

  String _gateLabel(String code) {
    switch (code) {
      case 'studentHandover':
        return 'Bàn giao học sinh';
      case 'devices':
        return 'GPS điện thoại HDV';
      case 'incidents':
        return 'Sự cố đã chốt';
      default:
        return code;
    }
  }
}

class _StatusBanner extends StatelessWidget {
  const _StatusBanner({
    required this.color,
    required this.title,
    required this.body,
    this.actionLabel,
    this.onAction,
  });

  final MaterialColor color;
  final String title;
  final String body;
  final String? actionLabel;
  final VoidCallback? onAction;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: color.shade50,
        borderRadius: BorderRadius.circular(10),
        border: Border.all(color: color.shade200),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            title,
            style: TextStyle(
              fontWeight: FontWeight.w800,
              color: color.shade900,
              fontSize: 15,
            ),
          ),
          const SizedBox(height: 6),
          Text(
            body,
            style: TextStyle(fontSize: 13, color: color.shade900, height: 1.35),
          ),
          if (actionLabel != null && onAction != null) ...[
            const SizedBox(height: 10),
            Align(
              alignment: Alignment.centerLeft,
              child: FilledButton(
                onPressed: onAction,
                style: FilledButton.styleFrom(
                  backgroundColor: color.shade700,
                ),
                child: Text(actionLabel!),
              ),
            ),
          ],
        ],
      ),
    );
  }
}
