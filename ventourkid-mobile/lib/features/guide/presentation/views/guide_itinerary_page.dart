import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:intl/intl.dart';

import '../../../../app/providers.dart';
import '../../../../core/network/api_exception.dart';
import '../../../../shared/theme/app_theme.dart';
import '../../../../shared/widgets/app_back_leading.dart';
import '../../../attendance/domain/entities/offline_attendance.dart';
import '../../../tracking/presentation/widgets/guide_gps_gate.dart';
import '../utils/guide_itinerary_now_bar.dart';
import '../utils/guide_itinerary_tree.dart';

bool _checkpointIsActive(GuideTourItineraryCheckpoint checkpoint) =>
    checkpoint.isCurrent || checkpoint.isArrived;

String? _checkpointStatusLabel(GuideTourItineraryCheckpoint checkpoint) {
  if (checkpoint.isCompleted) return 'Đã xong';
  if (checkpoint.isArrived) return 'Xe đã đến';
  if (checkpoint.isCurrent) return 'Đang ở đây';
  return null;
}

String _checkpointKindLabel(String kind) {
  return switch (kind.toUpperCase()) {
    'PICKUP' => 'Đón',
    'DROPOFF' => 'Trả',
    'MEAL' => 'Ăn uống',
    _ => 'Địa điểm',
  };
}

class GuideItineraryPage extends ConsumerStatefulWidget {
  const GuideItineraryPage({
    super.key,
    required this.tourId,
    this.prepReadOnlyHint = false,
  });

  final String tourId;

  /// From dashboard upcoming tab (`prep=1`) — still re-checked against tour meta.
  final bool prepReadOnlyHint;

  @override
  ConsumerState<GuideItineraryPage> createState() => _GuideItineraryPageState();
}

class _GuideItineraryPageState extends ConsumerState<GuideItineraryPage> {
  GuideTourItinerary? _itinerary;
  bool _loading = true;
  bool _completingCheckpoint = false;
  bool _confirmingManualArrival = false;
  bool _isTeacher = false;
  bool _operationsLocked = false;
  String? _openingPlanItemId;
  String? _error;
  _ItineraryFeedback? _feedback;

  final _scrollController = ScrollController();
  final Map<String, GlobalKey> _checkpointKeys = {};
  final Set<String> _expandedOverride = {};
  bool _currentCheckpointVisible = true;
  String? _selectedVehicleId;

  static const _prepLockedMessage = 'Tour chưa tới ngày đi, chỉ xem kế hoạch.';

  @override
  void initState() {
    super.initState();
    _operationsLocked = widget.prepReadOnlyHint;
    _scrollController.addListener(_onScroll);
    Future.microtask(() async {
      final role = await ref.read(routeGuardsProvider).userRole;
      if (mounted) {
        setState(() => _isTeacher = role == 'TEACHER');
      }
      await _loadItinerary();
    });
  }

  @override
  void dispose() {
    _scrollController.removeListener(_onScroll);
    _scrollController.dispose();
    super.dispose();
  }

  GlobalKey _keyForCheckpoint(String id) {
    return _checkpointKeys.putIfAbsent(id, GlobalKey.new);
  }

  void _onScroll() {
    final itinerary = _itinerary;
    final currentId = itinerary?.currentCheckpointId;
    if (currentId == null || currentId.isEmpty) {
      if (!_currentCheckpointVisible) {
        setState(() => _currentCheckpointVisible = true);
      }
      return;
    }
    final key = _checkpointKeys[currentId];
    final ctx = key?.currentContext;
    if (ctx == null) return;
    final renderObject = ctx.findRenderObject();
    if (renderObject is! RenderBox || !renderObject.hasSize) return;
    final offset = renderObject.localToGlobal(Offset.zero);
    final size = renderObject.size;
    final media = MediaQuery.of(context);
    final top = media.padding.top + kToolbarHeight + 120;
    final bottom = media.size.height - media.padding.bottom - 80;
    final visible =
        offset.dy + size.height > top && offset.dy < bottom;
    if (visible != _currentCheckpointVisible) {
      setState(() => _currentCheckpointVisible = visible);
    }
  }

  Future<void> _scrollToCheckpoint(String checkpointId) async {
    final key = _checkpointKeys[checkpointId];
    final ctx = key?.currentContext;
    if (ctx == null) return;
    await Scrollable.ensureVisible(
      ctx,
      duration: const Duration(milliseconds: 280),
      curve: Curves.easeOutCubic,
      alignment: 0.15,
    );
    if (mounted) setState(() => _currentCheckpointVisible = true);
  }

  void _showPrepLockedSnack() {
    if (!mounted) return;
    ScaffoldMessenger.of(context)
      ..hideCurrentSnackBar()
      ..showSnackBar(const SnackBar(content: Text(_prepLockedMessage)));
  }

  bool _inferPrepFromItinerary(GuideTourItinerary itinerary) {
    DateTime? earliest;
    void consider(DateTime? value) {
      if (value == null) return;
      final local = value.toLocal();
      final day = DateTime(local.year, local.month, local.day);
      if (earliest == null || day.isBefore(earliest!)) {
        earliest = day;
      }
    }

    for (final checkpoint in itinerary.checkpoints) {
      consider(checkpoint.plannedStart);
    }
    for (final item in itinerary.items) {
      consider(item.plannedStart);
      consider(item.plannedEnd);
    }
    if (earliest == null) return false;
    final now = DateTime.now();
    final today = DateTime(now.year, now.month, now.day);
    return earliest!.isAfter(today);
  }

  Future<AttendanceTour?> _resolveTourMeta() async {
    final repo = ref.read(offlineAttendanceRepositoryProvider);
    try {
      final upcoming = await repo.listUpcomingTours(days: 30);
      for (final tour in upcoming) {
        if (tour.tourId == widget.tourId) return tour;
      }
    } on Object {
      // Fall through to cached active tours.
    }
    try {
      final active = await repo.getCachedTours();
      for (final tour in active) {
        if (tour.tourId == widget.tourId) return tour;
      }
    } on Object {
      // Ignore — itinerary view can still load without meta.
    }
    return null;
  }

  bool _computeOperationsLocked({
    required AttendanceTour? meta,
    required GuideTourItinerary itinerary,
  }) {
    if (widget.prepReadOnlyHint) return true;
    if (meta != null) return meta.isUpcomingPrepOnly;
    return _inferPrepFromItinerary(itinerary);
  }

  void _showFeedback({
    required String title,
    required String message,
    required bool isError,
  }) {
    setState(() {
      _feedback = _ItineraryFeedback(
        title: title,
        message: message,
        isError: isError,
      );
    });
  }

  void _clearFeedback() {
    if (_feedback == null) return;
    setState(() => _feedback = null);
  }

  String? _apiErrorCode(ApiException? error) {
    final details = error?.details;
    if (details is Map) {
      return details['code']?.toString();
    }
    return null;
  }

  Future<void> _loadItinerary() async {
    final repo = ref.read(offlineAttendanceRepositoryProvider);

    // Paint a cached itinerary immediately if we have one, before touching the
    // network at all. Without this, going offline before ever loading a tour's
    // itinerary leaves the guide stuck on a spinner/hard error with no
    // checkpoints or plan items to pick from — unable to reach the attendance
    // screen even though a session can technically be created offline. See
    // [[project_offline_attendance_gaps]].
    GuideTourItinerary? cachedItinerary;
    try {
      cachedItinerary = await repo.getCachedItinerary(widget.tourId);
    } on Object {
      cachedItinerary = null;
    }
    if (!mounted) return;
    if (cachedItinerary != null) {
      setState(() {
        _itinerary = cachedItinerary;
        _operationsLocked = _computeOperationsLocked(
          meta: null,
          itinerary: cachedItinerary!,
        );
        _loading = false;
        _error = null;
        _expandedOverride.clear();
      });
      WidgetsBinding.instance.addPostFrameCallback((_) => _onScroll());
    } else {
      setState(() {
        _loading = true;
        _error = null;
      });
    }

    try {
      final results = await Future.wait<Object?>([
        repo.getTourItinerary(
          widget.tourId,
          operationVehicleId: _selectedVehicleId,
        ),
        _resolveTourMeta(),
      ]);
      if (!mounted) return;
      final itinerary = results[0]! as GuideTourItinerary;
      final meta = results[1] as AttendanceTour?;
      setState(() {
        _itinerary = itinerary;
        _selectedVehicleId = itinerary.operationVehicleId ??
            (itinerary.myVehicleIds.isNotEmpty
                ? itinerary.myVehicleIds.first
                : _selectedVehicleId);
        _operationsLocked = _computeOperationsLocked(
          meta: meta,
          itinerary: itinerary,
        );
        _loading = false;
        _error = null;
        _expandedOverride.clear();
      });
      WidgetsBinding.instance.addPostFrameCallback((_) => _onScroll());
    } on Object catch (error) {
      if (!mounted) return;
      if (cachedItinerary != null) {
        // Already showing cached data — a failed refresh (offline or any
        // transient error) must not blank the screen out from under the
        // guide; just note the itinerary may not be current.
        setState(() {
          _loading = false;
          _feedback = const _ItineraryFeedback(
            title: 'Đang xem lịch trình đã lưu',
            message:
                'Không kết nối được máy chủ để cập nhật — dữ liệu có thể chưa mới nhất.',
            isError: false,
          );
        });
        return;
      }
      final apiError = ApiException.maybeFrom(error);
      setState(() {
        _loading = false;
        _error =
            apiError?.message ??
            error.toString().replaceFirst('Exception: ', '');
      });
    }
  }

  Future<bool> _ensureGuideGps(String actionLabel, {String? checkpointId}) async {
    if (_isTeacher) return true;
    return ensureGuideGpsForItineraryAction(
      context: context,
      tracking: ref.read(guideLocationTrackingServiceProvider),
      remote: ref.read(trackingRemoteDataSourceProvider),
      operationPlanId: widget.tourId,
      actionLabel: actionLabel,
      checkpointId: checkpointId,
    );
  }

  Future<void> _completeCurrentCheckpoint(
    GuideTourItinerary itinerary, {
    bool requireConfirm = true,
  }) async {
    if (_operationsLocked) {
      _showPrepLockedSnack();
      return;
    }
    final checkpointId = itinerary.currentCheckpointId;
    final vehicleId = _resolveGuideVehicle(itinerary);
    if (checkpointId == null || checkpointId.isEmpty || vehicleId.isEmpty) {
      return;
    }
    final gpsOk = await _ensureGuideGps(
      'hoàn thành mốc',
      checkpointId: checkpointId,
    );
    if (!gpsOk || !mounted) return;
    if (requireConfirm) {
      final confirmed = await showDialog<bool>(
        context: context,
        barrierDismissible: !_completingCheckpoint,
        builder: (context) => _CompleteCheckpointDialog(
          currentName: itinerary.currentCheckpointName ?? 'Mốc hiện tại',
          nextName: itinerary.nextCheckpointName,
        ),
      );
      if (confirmed != true || !mounted) return;
    }

    setState(() {
      _completingCheckpoint = true;
      _feedback = null;
    });
    try {
      final result = await ref
          .read(offlineAttendanceRepositoryProvider)
          .completeCheckpoint(
            tourId: widget.tourId,
            operationVehicleId: vehicleId,
            checkpointId: checkpointId,
          );
      if (!mounted) return;
      final nextName = itinerary.nextCheckpointName;
      final promptClosing =
          result['promptTourClosing'] == true ||
          (result['completedCheckpointKind']?.toString().toUpperCase() ==
              'DROPOFF');
      _showFeedback(
        title: nextName != null ? 'Đã chuyển mốc' : 'Hoàn thành lịch trình',
        message: nextName != null
            ? 'Tiếp theo: $nextName'
            : 'Bạn đã hoàn thành toàn bộ mốc trên tuyến.',
        isError: false,
      );
      await _loadItinerary();
      if (!mounted) return;
      if (promptClosing) {
        final goClosing = await showDialog<bool>(
          context: context,
          builder: (context) => AlertDialog(
            title: const Text('Đóng tour'),
            content: const Text(
              'Đã trả HS tại trường. Sang checklist đóng tour?',
            ),
            actions: [
              TextButton(
                onPressed: () => Navigator.of(context).pop(false),
                child: const Text('Để sau'),
              ),
              FilledButton(
                onPressed: () => Navigator.of(context).pop(true),
                child: const Text('Sang đóng tour'),
              ),
            ],
          ),
        );
        if (goClosing == true && mounted) {
          await context.push('/closing?tourId=${widget.tourId}');
        }
      }
    } on Object catch (error) {
      if (!mounted) return;
      final apiError = ApiException.maybeFrom(error);
      final code = _apiErrorCode(apiError);
      final rawMessage =
          apiError?.message ?? error.toString().replaceFirst('Exception: ', '');
      if (code == 'CP_ATTENDANCE_REQUIRED' ||
          rawMessage.toLowerCase().contains('điểm danh')) {
        _showFeedback(
          title: 'Chưa thể hoàn thành mốc',
          message: rawMessage.contains('điểm danh')
              ? rawMessage
              : 'Chưa hoàn thành điểm danh bắt buộc tại mốc này. '
                    'Hãy điểm danh xong rồi thử lại.',
          isError: true,
        );
      } else {
        _showFeedback(
          title: 'Không hoàn thành được mốc',
          message: rawMessage,
          isError: true,
        );
      }
    } finally {
      if (mounted) {
        setState(() => _completingCheckpoint = false);
      }
    }
  }

  Future<void> _maybeAutoCompleteAfterWork() async {
    if (!mounted || _operationsLocked || _completingCheckpoint) return;
    final itinerary = _itinerary;
    if (itinerary == null) return;
    final action = resolveNowBarAction(
      itinerary: itinerary,
      operationsLocked: _operationsLocked,
    );
    if (action.kind != NowBarActionKind.completeCheckpoint) return;
    await _completeCurrentCheckpoint(itinerary, requireConfirm: false);
  }

  Future<void> _markActivityDone(GuideTourItinerary itinerary, String checkpointId) async {
    if (_operationsLocked) {
      _showPrepLockedSnack();
      return;
    }
    final vehicleId = _resolveGuideVehicle(itinerary);
    if (vehicleId.isEmpty || checkpointId.isEmpty) return;
    if (!itinerary.isCheckpointOperable(checkpointId)) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(
            itinerary.currentCheckpointName == null ||
                    itinerary.currentCheckpointName!.isEmpty
                ? 'Chỉ thao tác mốc hiện tại'
                : 'Chỉ thao tác mốc hiện tại: ${itinerary.currentCheckpointName}',
          ),
        ),
      );
      return;
    }
    final gpsOk = await _ensureGuideGps(
      'đánh dấu xong hoạt động',
      checkpointId: checkpointId,
    );
    if (!gpsOk || !mounted) return;
    setState(() => _openingPlanItemId = 'activity:$checkpointId');
    try {
      await ref.read(offlineAttendanceRepositoryProvider).markCheckpointActivityDone(
            tourId: widget.tourId,
            operationVehicleId: vehicleId,
            checkpointId: checkpointId,
          );
      if (!mounted) return;
      await _loadItinerary();
      if (!mounted) return;
      await _maybeAutoCompleteAfterWork();
    } on Object catch (error) {
      if (!mounted) return;
      final apiError = ApiException.maybeFrom(error);
      _showFeedback(
        title: 'Chưa đánh dấu được hoạt động',
        message:
            apiError?.message ??
            error.toString().replaceFirst('Exception: ', ''),
        isError: true,
      );
    } finally {
      if (mounted) setState(() => _openingPlanItemId = null);
    }
  }

  Future<void> _confirmManualArrival(GuideTourItinerary itinerary) async {
    if (_operationsLocked) {
      _showPrepLockedSnack();
      return;
    }
    final checkpointId = itinerary.currentCheckpointId;
    final vehicleId = _resolveGuideVehicle(itinerary);
    if (checkpointId == null || checkpointId.isEmpty || vehicleId.isEmpty) {
      return;
    }
    final gpsOk = await _ensureGuideGps(
      'xác nhận xe đến',
      checkpointId: checkpointId,
    );
    if (!gpsOk || !mounted) return;
    final reason = await showDialog<String>(
      context: context,
      builder: (context) => _ManualArrivalDialog(
        checkpointName: itinerary.currentCheckpointName ?? 'Mốc hiện tại',
      ),
    );
    if (reason == null || !mounted) {
      return;
    }
    setState(() => _confirmingManualArrival = true);
    try {
      await ref
          .read(offlineAttendanceRepositoryProvider)
          .confirmManualArrival(
            tourId: widget.tourId,
            operationVehicleId: vehicleId,
            checkpointId: checkpointId,
            reason: reason,
          );
      if (!mounted) return;
      _showFeedback(
        title: 'Đã xác nhận xe đến',
        message:
            'Đã lưu xác nhận thủ công kèm lý do; dữ liệu GPS không bị thay đổi.',
        isError: false,
      );
      await _loadItinerary();
    } on Object catch (error) {
      if (!mounted) return;
      final apiError = ApiException.maybeFrom(error);
      _showFeedback(
        title: 'Chưa thể xác nhận xe đến',
        message:
            apiError?.message ??
            error.toString().replaceFirst('Exception: ', ''),
        isError: true,
      );
    } finally {
      if (mounted) setState(() => _confirmingManualArrival = false);
    }
  }

  String _formatTime(DateTime? value) {
    if (value == null) return '—';
    return DateFormat('HH:mm').format(value.toLocal());
  }

  String _formatWindow(GuideTourItineraryItem item) {
    final start = _formatTime(item.plannedStart);
    final end = _formatTime(item.plannedEnd);
    if (start == '—' && end == '—') return 'Chưa có giờ kế hoạch';
    if (end == '—') return start;
    return '$start - $end';
  }

  String _resolveGuideVehicle(GuideTourItinerary itinerary) {
    if (itinerary.operationVehicleId?.isNotEmpty == true) {
      return itinerary.operationVehicleId!;
    }
    if (itinerary.myVehicleIds.isNotEmpty) {
      return itinerary.myVehicleIds.first;
    }
    if (itinerary.vehicles.isNotEmpty) {
      return itinerary.vehicles.first.id;
    }
    return '';
  }

  String _resolveAttendanceVehicle(
    GuideTourItinerary itinerary,
    GuideTourItineraryItem item,
  ) {
    final itemVehicleId = item.operationVehicleId;
    final mine = itinerary.myVehicleIds;
    if (itemVehicleId != null &&
        itemVehicleId.isNotEmpty &&
        (mine.isEmpty || mine.contains(itemVehicleId))) {
      return itemVehicleId;
    }
    return _resolveGuideVehicle(itinerary);
  }

  Future<void> _startItineraryItem(
    GuideTourItinerary itinerary,
    GuideTourItineraryItem item,
  ) async {
    if (_operationsLocked) {
      _showPrepLockedSnack();
      return;
    }
    if (_openingPlanItemId != null) return;
    if (item.itemKind.toUpperCase() != 'VEHICLE_INSPECTION') {
      final gpsOk = await _ensureGuideGps(
        item.itemKind.toUpperCase() == 'ACTUAL_HEADCOUNT'
            ? 'điểm sĩ số thực tế'
            : 'điểm danh',
        checkpointId: item.checkpointId,
      );
      if (!gpsOk || !mounted) return;
    }
    setState(() => _openingPlanItemId = item.planItemId);
    try {
      final anchorId = item.checkpointId;
      if (anchorId != null && anchorId.isNotEmpty) {
        if (itinerary.isCheckpointCompleted(anchorId)) {
          if (mounted) {
            ScaffoldMessenger.of(context).showSnackBar(
              const SnackBar(
                content: Text(
                  'Mốc này đã hoàn thành — không mở lại điểm danh.',
                ),
              ),
            );
          }
          return;
        }
        if (!itinerary.isCheckpointOperable(anchorId)) {
          if (mounted) {
            ScaffoldMessenger.of(context).showSnackBar(
              SnackBar(
                content: Text(
                  itinerary.currentCheckpointName == null ||
                          itinerary.currentCheckpointName!.isEmpty
                      ? 'Chỉ thao tác mốc hiện tại'
                      : 'Chỉ thao tác mốc hiện tại: ${itinerary.currentCheckpointName}',
                ),
              ),
            );
          }
          return;
        }
      }
      if (item.itemKind.toUpperCase() == 'ACTUAL_HEADCOUNT') {
        final vehicleId = _resolveAttendanceVehicle(itinerary, item);
        if (vehicleId.isEmpty) {
          if (mounted) {
            ScaffoldMessenger.of(context).showSnackBar(
              const SnackBar(content: Text('Chưa gán xe cho hướng dẫn viên.')),
            );
          }
          return;
        }
        final submitted = await context.push<bool>(
          Uri(
            path: '/guide/actual-headcount',
            queryParameters: {
              'tourId': widget.tourId,
              'planItemId': item.planItemId,
              'vehicleId': vehicleId,
              if ((item.vehicleLabel ?? '').isNotEmpty)
                'vehicleLabel': item.vehicleLabel!,
              if (item.title.trim().isNotEmpty) 'title': item.title,
            },
          ).toString(),
        );
        if (submitted == true && mounted) {
          await _loadItinerary();
          if (mounted) await _maybeAutoCompleteAfterWork();
        }
        return;
      }
      if (item.itemKind.toUpperCase() == 'VEHICLE_INSPECTION') {
        if (!_isTeacher) {
          if (mounted) {
            ScaffoldMessenger.of(context).showSnackBar(
              const SnackBar(
                content: Text(
                  'Mốc kiểm tra xe do giáo viên xác nhận — HDV chỉ theo dõi trạng thái.',
                ),
              ),
            );
          }
          return;
        }
        if (item.completed) {
          if (mounted) {
            ScaffoldMessenger.of(context).showSnackBar(
              const SnackBar(
                content: Text('Mốc kiểm tra xe đã được xác nhận.'),
              ),
            );
          }
          return;
        }
        final vehicleId = _resolveAttendanceVehicle(itinerary, item);
        final confirmed = await context.push<bool>(
          Uri(
            path: '/teacher/vehicle-inspection',
            queryParameters: {
              'tourId': widget.tourId,
              'planItemId': item.planItemId,
              if (vehicleId.isNotEmpty) 'vehicleId': vehicleId,
              if ((item.vehicleLabel ?? '').isNotEmpty)
                'vehicleLabel': item.vehicleLabel!,
              if (item.title.trim().isNotEmpty) 'title': item.title,
            },
          ).toString(),
        );
        if (confirmed == true && mounted) {
          await _loadItinerary();
          if (mounted) await _maybeAutoCompleteAfterWork();
        }
        return;
      }
      final vehicleId = _resolveAttendanceVehicle(itinerary, item);
      await context.push(
        Uri(
          path: '/attendance/offline',
          queryParameters: {
            'tourId': widget.tourId,
            'planItemId': item.planItemId,
            if (item.checkpointId != null && item.checkpointId!.isNotEmpty)
              'checkpointId': item.checkpointId!,
            if (vehicleId.isNotEmpty) 'vehicleId': vehicleId,
            'sessionName': item.title,
            'autoStart': 'true',
            'fromItinerary': 'true',
          },
        ).toString(),
      );
      if (mounted) {
        await _loadItinerary();
        if (mounted) await _maybeAutoCompleteAfterWork();
      }
    } finally {
      if (mounted) {
        setState(() => _openingPlanItemId = null);
      }
    }
  }

  void _openAttendanceHistory(GuideTourItineraryItem item) {
    final extra = <String, String>{
      'tourId': widget.tourId,
      'planItemId': item.planItemId,
      if (item.title.trim().isNotEmpty) 'activityName': item.title.trim(),
      if ((item.destinationName ?? '').trim().isNotEmpty)
        'destinationName': item.destinationName!.trim(),
      if ((item.checkpointId ?? '').trim().isNotEmpty)
        'checkpointId': item.checkpointId!.trim(),
      if ((item.legType ?? '').trim().isNotEmpty)
        'legType': item.legType!.trim(),
    };
    final uri = Uri(path: '/attendance/history', queryParameters: extra);
    context.push(uri.toString(), extra: extra);
  }

  bool _isExpanded(GuideTourItinerary itinerary, String checkpointId) {
    if (_expandedOverride.contains(checkpointId)) return true;
    final currentId = itinerary.currentCheckpointId;
    return currentId != null && currentId == checkpointId;
  }

  void _toggleExpanded(String checkpointId) {
    setState(() {
      if (_expandedOverride.contains(checkpointId)) {
        _expandedOverride.remove(checkpointId);
      } else {
        _expandedOverride.add(checkpointId);
      }
    });
  }

  Future<void> _handleNowAction(
    GuideTourItinerary itinerary,
    NowBarAction action,
  ) async {
    switch (action.kind) {
      case NowBarActionKind.confirmArrival:
        await _confirmManualArrival(itinerary);
      case NowBarActionKind.markActivityDone:
        final checkpointId = itinerary.currentCheckpointId;
        if (checkpointId != null && checkpointId.isNotEmpty) {
          await _markActivityDone(itinerary, checkpointId);
        }
      case NowBarActionKind.completeCheckpoint:
        await _completeCurrentCheckpoint(itinerary);
      case NowBarActionKind.startRemainingWork:
        final item = action.firstRemainingItem;
        if (item == null) return;
        final anchor = item.checkpointId ?? itinerary.currentCheckpointId;
        if (anchor != null) {
          setState(() => _expandedOverride.add(anchor));
          await _scrollToCheckpoint(anchor);
        }
        await _startItineraryItem(itinerary, item);
      case NowBarActionKind.viewOnly:
        _showPrepLockedSnack();
      case NowBarActionKind.none:
        break;
    }
  }

  List<Widget> _buildTimeline(GuideTourItinerary itinerary) {
    final tree = buildGuideItineraryTree(itinerary);
    final widgets = <Widget>[];

    for (final node in tree) {
      if (node is GuideItineraryTerminalNode) {
        widgets.add(
          _TimelineCheckpointSection(
            key: _keyForCheckpoint(node.checkpoint.id),
            checkpoint: node.checkpoint,
            items: node.afterItems,
            itinerary: itinerary,
            expanded: _isExpanded(itinerary, node.checkpoint.id),
            onToggle: () => _toggleExpanded(node.checkpoint.id),
            formatWindow: _formatWindow,
            openingPlanItemId: _openingPlanItemId,
            prepOpsLocked: _operationsLocked,
            onStartItem: (item) => _startItineraryItem(itinerary, item),
            onMarkActivity: () =>
                _markActivityDone(itinerary, node.checkpoint.id),
            sectionLabel: node.checkpoint.kind.toUpperCase() == 'PICKUP'
                ? 'Đưa đón'
                : 'Trả học sinh',
          ),
        );
        widgets.add(const SizedBox(height: 8));
      } else if (node is GuideItineraryDestinationNode) {
        widgets.add(
          Padding(
            padding: const EdgeInsets.only(top: 4, bottom: 6),
            child: Text(
              node.destinationName,
              style: const TextStyle(
                color: AppTheme.onSurfaceVariant,
                fontWeight: FontWeight.w700,
                fontSize: 12,
              ),
            ),
          ),
        );
        for (final activity in node.activities) {
          final showActivityLabel =
              activity.activityName.trim().isNotEmpty &&
              (activity.checkpoints.length != 1 ||
                  activity.activityName.trim() !=
                      activity.checkpoints.first.name.trim());
          if (showActivityLabel) {
            widgets.add(
              Padding(
                padding: const EdgeInsets.only(left: 4, bottom: 6, top: 2),
                child: Text(
                  'Hoạt động · ${activity.activityName}',
                  style: const TextStyle(
                    color: AppTheme.onSurface,
                    fontWeight: FontWeight.w600,
                    fontSize: 13,
                  ),
                ),
              ),
            );
          }

          final firstCheckpoint = activity.checkpoints.isNotEmpty
              ? activity.checkpoints.first
              : null;
          final lastCheckpoint = activity.checkpoints.isNotEmpty
              ? activity.checkpoints.last
              : null;

          final alightingAtArrival = firstCheckpoint == null
              ? const <GuideTourItineraryItem>[]
              : itemsForAnchor(
                  firstCheckpoint.id,
                  itinerary.items,
                ).where((item) => item.isAlighting).toList();
          final boardingAfterActivity = lastCheckpoint == null
              ? const <GuideTourItineraryItem>[]
              : itemsForAnchor(
                  lastCheckpoint.id,
                  itinerary.items,
                ).where((item) => item.isBoardingAttendance).toList();

          for (var i = 0; i < activity.checkpoints.length; i++) {
            final checkpoint = activity.checkpoints[i];
            final isLast = i == activity.checkpoints.length - 1;
            final midItems = isLast
                ? const <GuideTourItineraryItem>[]
                : itemsForAnchor(
                    checkpoint.id,
                    itinerary.items,
                  ).where((item) => !item.isAlighting).toList();

            final sectionItems = <GuideTourItineraryItem>[
              if (i == 0) ...alightingAtArrival,
              ...midItems,
              if (isLast) ...boardingAfterActivity,
            ];

            // Deduplicate by planItemId while preserving order.
            final seen = <String>{};
            final uniqueItems = <GuideTourItineraryItem>[];
            for (final item in sectionItems) {
              if (seen.add(item.planItemId)) uniqueItems.add(item);
            }

            widgets.add(
              _TimelineCheckpointSection(
                key: _keyForCheckpoint(checkpoint.id),
                checkpoint: checkpoint,
                items: uniqueItems,
                itinerary: itinerary,
                expanded: _isExpanded(itinerary, checkpoint.id),
                onToggle: () => _toggleExpanded(checkpoint.id),
                formatWindow: _formatWindow,
                openingPlanItemId: _openingPlanItemId,
                prepOpsLocked: _operationsLocked,
                onStartItem: (item) => _startItineraryItem(itinerary, item),
                onMarkActivity: () => _markActivityDone(itinerary, checkpoint.id),
              ),
            );
            widgets.add(const SizedBox(height: 8));
          }
        }
      }
    }

    return widgets;
  }

  @override
  Widget build(BuildContext context) {
    final itinerary = _itinerary;
    final nowAction = itinerary == null
        ? const NowBarAction(kind: NowBarActionKind.none)
        : resolveNowBarAction(
            itinerary: itinerary,
            operationsLocked: _operationsLocked,
          );
    final hasCurrent =
        itinerary?.currentCheckpointId != null &&
        itinerary!.currentCheckpointId!.isNotEmpty;

    return Scaffold(
      backgroundColor: AppTheme.surfaceLight,
      appBar: AppBar(
        leading: buildAppBackLeading(context),
        title: const Text(
          'Lịch trình tour',
          style: TextStyle(fontWeight: FontWeight.w700),
        ),
        backgroundColor: AppTheme.surface,
        actions: [
          IconButton(
            tooltip: 'Tải lại',
            onPressed: _loading ? null : _loadItinerary,
            icon: const Icon(Icons.refresh_rounded),
          ),
        ],
      ),
      body: _GuideRoleScope(
        isTeacher: _isTeacher,
        child: _ItineraryActionsScope(
          onOpenAttendanceHistory: _openAttendanceHistory,
          child: Column(
            children: [
              if (_feedback != null)
                _TopFeedbackBanner(
                  feedback: _feedback!,
                  onDismiss: _clearFeedback,
                ),
              if (!_loading &&
                  _error == null &&
                  itinerary != null &&
                  hasCurrent)
                _NowBar(
                  itinerary: itinerary,
                  action: nowAction,
                  operationsLocked: _operationsLocked,
                  completing: _completingCheckpoint,
                  confirmingArrival: _confirmingManualArrival,
                  markingActivity:
                      _openingPlanItemId?.startsWith('activity:') == true,
                  showJumpToCurrent: !_currentCheckpointVisible,
                  onPrimary: () => _handleNowAction(itinerary, nowAction),
                  onConfirmArrival: () => _confirmManualArrival(itinerary),
                  onJumpToCurrent: () {
                    final id = itinerary.currentCheckpointId;
                    if (id != null) _scrollToCheckpoint(id);
                  },
                ),
              Expanded(
                child: RefreshIndicator(
                  onRefresh: _loadItinerary,
                  child: _loading
                      ? ListView(
                          physics: const AlwaysScrollableScrollPhysics(),
                          padding: const EdgeInsets.fromLTRB(16, 16, 16, 28),
                          children: const [
                            _ItinerarySkeleton(),
                          ],
                        )
                      : _error != null
                      ? ListView(
                          physics: const AlwaysScrollableScrollPhysics(),
                          padding: const EdgeInsets.all(16),
                          children: [
                            _MessageCard(
                              icon: Icons.error_outline,
                              message: _error!,
                              color: Colors.red.shade700,
                            ),
                          ],
                        )
                      : itinerary == null ||
                            (itinerary.checkpoints.isEmpty &&
                                itinerary.items.isEmpty)
                      ? ListView(
                          physics: const AlwaysScrollableScrollPhysics(),
                          padding: const EdgeInsets.all(16),
                          children: const [
                            _MessageCard(
                              icon: Icons.event_busy_outlined,
                              message:
                                  'Chưa có lịch trình vận hành cho xe của bạn trong tour này.',
                            ),
                          ],
                        )
                      : ListView(
                          controller: _scrollController,
                          physics: const AlwaysScrollableScrollPhysics(),
                          padding: const EdgeInsets.fromLTRB(16, 12, 16, 28),
                          children: [
                            if (_operationsLocked) ...[
                              const _PrepReadOnlyBanner(),
                              const SizedBox(height: 12),
                            ],
                            if (itinerary.vehicles.isNotEmpty) ...[
                              if (itinerary.vehicles.length == 1)
                                Text(
                                  'Xe của bạn: ${itinerary.vehicles.first.label}',
                                  style: const TextStyle(
                                    fontWeight: FontWeight.w600,
                                    fontSize: 13,
                                    color: AppTheme.onSurfaceVariant,
                                  ),
                                )
                              else
                                Wrap(
                                  spacing: 8,
                                  runSpacing: 8,
                                  children: [
                                    for (final vehicle in itinerary.vehicles)
                                      ChoiceChip(
                                        avatar: const Icon(
                                          Icons.directions_bus_outlined,
                                          size: 18,
                                        ),
                                        label: Text(vehicle.label),
                                        selected:
                                            vehicle.id == _selectedVehicleId,
                                        onSelected: (selected) {
                                          if (!selected ||
                                              vehicle.id ==
                                                  _selectedVehicleId) {
                                            return;
                                          }
                                          setState(
                                            () => _selectedVehicleId =
                                                vehicle.id,
                                          );
                                          _loadItinerary();
                                        },
                                      ),
                                  ],
                                ),
                              const SizedBox(height: 12),
                            ],
                            ..._buildTimeline(itinerary),
                          ],
                        ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _GuideRoleScope extends InheritedWidget {
  const _GuideRoleScope({required this.isTeacher, required super.child});

  final bool isTeacher;

  static bool isTeacherOf(BuildContext context) {
    return context
            .dependOnInheritedWidgetOfExactType<_GuideRoleScope>()
            ?.isTeacher ??
        false;
  }

  @override
  bool updateShouldNotify(_GuideRoleScope oldWidget) {
    return isTeacher != oldWidget.isTeacher;
  }
}

class _ItineraryActionsScope extends InheritedWidget {
  const _ItineraryActionsScope({
    required this.onOpenAttendanceHistory,
    required super.child,
  });

  final ValueChanged<GuideTourItineraryItem> onOpenAttendanceHistory;

  static ValueChanged<GuideTourItineraryItem>? of(BuildContext context) {
    return context
        .dependOnInheritedWidgetOfExactType<_ItineraryActionsScope>()
        ?.onOpenAttendanceHistory;
  }

  @override
  bool updateShouldNotify(_ItineraryActionsScope oldWidget) {
    return onOpenAttendanceHistory != oldWidget.onOpenAttendanceHistory;
  }
}

class _ItineraryFeedback {
  const _ItineraryFeedback({
    required this.title,
    required this.message,
    required this.isError,
  });

  final String title;
  final String message;
  final bool isError;
}

class _TopFeedbackBanner extends StatelessWidget {
  const _TopFeedbackBanner({required this.feedback, required this.onDismiss});

  final _ItineraryFeedback feedback;
  final VoidCallback onDismiss;

  @override
  Widget build(BuildContext context) {
    final accent = feedback.isError
        ? const Color(0xFFDC2626)
        : AppTheme.accentGreen;
    final bg = feedback.isError
        ? const Color(0xFFFEF2F2)
        : AppTheme.accentGreen.withValues(alpha: 0.10);

    return Material(
      color: bg,
      elevation: 1,
      shadowColor: Colors.black26,
      child: Container(
        width: double.infinity,
        decoration: BoxDecoration(
          border: Border(
            bottom: BorderSide(color: accent.withValues(alpha: 0.25)),
          ),
        ),
        padding: const EdgeInsets.fromLTRB(14, 12, 8, 12),
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Container(
              width: 34,
              height: 34,
              decoration: BoxDecoration(
                color: accent.withValues(alpha: 0.14),
                shape: BoxShape.circle,
              ),
              child: Icon(
                feedback.isError
                    ? Icons.warning_amber_rounded
                    : Icons.check_circle_rounded,
                color: accent,
                size: 20,
              ),
            ),
            const SizedBox(width: 10),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    feedback.title,
                    style: TextStyle(
                      color: accent,
                      fontWeight: FontWeight.w800,
                      fontSize: 13,
                    ),
                  ),
                  const SizedBox(height: 2),
                  Text(
                    feedback.message,
                    style: const TextStyle(
                      color: AppTheme.onSurface,
                      fontSize: 13,
                      height: 1.4,
                      fontWeight: FontWeight.w500,
                    ),
                  ),
                ],
              ),
            ),
            IconButton(
              tooltip: 'Đóng',
              onPressed: onDismiss,
              visualDensity: VisualDensity.compact,
              icon: Icon(
                Icons.close_rounded,
                size: 18,
                color: accent.withValues(alpha: 0.9),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _NowBar extends StatelessWidget {
  const _NowBar({
    required this.itinerary,
    required this.action,
    required this.operationsLocked,
    required this.completing,
    required this.confirmingArrival,
    required this.markingActivity,
    required this.showJumpToCurrent,
    required this.onPrimary,
    required this.onConfirmArrival,
    required this.onJumpToCurrent,
  });

  final GuideTourItinerary itinerary;
  final NowBarAction action;
  final bool operationsLocked;
  final bool completing;
  final bool confirmingArrival;
  final bool markingActivity;
  final bool showJumpToCurrent;
  final VoidCallback onPrimary;
  final VoidCallback onConfirmArrival;
  final VoidCallback onJumpToCurrent;

  @override
  Widget build(BuildContext context) {
    final done = countCompletedCheckpoints(itinerary);
    final total = itinerary.checkpoints.length;
    final remaining = countRemainingWorkAtCurrent(itinerary);
    final nextName = itinerary.nextCheckpointName;
    final current = itinerary.checkpointById(itinerary.currentCheckpointId);
    final statusLabel = current == null
        ? null
        : _checkpointStatusLabel(current);

    String? primaryLabel;
    IconData? primaryIcon;
    var primaryBusy = false;
    switch (action.kind) {
      case NowBarActionKind.confirmArrival:
        primaryLabel = confirmingArrival
            ? 'Đang lưu xác nhận…'
            : 'Xác nhận xe đã đến';
        primaryIcon = Icons.location_on_outlined;
        primaryBusy = confirmingArrival;
      case NowBarActionKind.startRemainingWork:
        primaryLabel = 'Điểm danh (còn ${action.remainingCount})';
        primaryIcon = Icons.fact_check_outlined;
      case NowBarActionKind.markActivityDone:
        primaryLabel = markingActivity ? 'Đang lưu…' : 'Đã xong hoạt động';
        primaryIcon = Icons.task_alt_outlined;
        primaryBusy = markingActivity;
      case NowBarActionKind.completeCheckpoint:
        primaryLabel = completing ? 'Đang lưu…' : 'Hoàn thành mốc này';
        primaryIcon = Icons.check_circle_outline;
        primaryBusy = completing;
      case NowBarActionKind.viewOnly:
      case NowBarActionKind.none:
        break;
    }

    // When primary CTA is attendance/complete but GPS arrival was never marked
    // (edge case), keep confirm-arrival reachable without competing for the CTA.
    final showArrivalAsSecondary =
        !operationsLocked &&
        current != null &&
        !current.isArrived &&
        (action.kind == NowBarActionKind.startRemainingWork ||
            action.kind == NowBarActionKind.markActivityDone ||
            action.kind == NowBarActionKind.completeCheckpoint);

    return Material(
      color: AppTheme.surface,
      elevation: 1,
      shadowColor: Colors.black12,
      child: Container(
        width: double.infinity,
        padding: const EdgeInsets.fromLTRB(14, 12, 14, 12),
        decoration: BoxDecoration(
          border: Border(
            bottom: BorderSide(color: AppTheme.primary.withValues(alpha: 0.2)),
          ),
          color: AppTheme.primary.withValues(alpha: 0.05),
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                const Expanded(
                  child: Text(
                    'Mốc hiện tại',
                    style: TextStyle(
                      fontSize: 12,
                      fontWeight: FontWeight.w700,
                      color: AppTheme.onSurfaceVariant,
                    ),
                  ),
                ),
                if (statusLabel != null)
                  Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 8,
                      vertical: 4,
                    ),
                    decoration: BoxDecoration(
                      color: AppTheme.primary,
                      borderRadius: BorderRadius.circular(999),
                    ),
                    child: Text(
                      statusLabel,
                      style: const TextStyle(
                        color: Colors.white,
                        fontSize: 11,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ),
                if (showArrivalAsSecondary)
                  PopupMenuButton<String>(
                    tooltip: 'Thêm',
                    onSelected: (value) {
                      if (value == 'arrival') onConfirmArrival();
                    },
                    itemBuilder: (context) => const [
                      PopupMenuItem(
                        value: 'arrival',
                        child: Text('Xác nhận xe đã đến'),
                      ),
                    ],
                    icon: const Icon(Icons.more_vert, size: 20),
                  ),
              ],
            ),
            const SizedBox(height: 4),
            Text(
              itinerary.currentCheckpointName ?? '—',
              style: const TextStyle(
                fontWeight: FontWeight.w800,
                fontSize: 16,
                height: 1.25,
              ),
            ),
            const SizedBox(height: 4),
            Text(
              operationsLocked
                  ? 'Tour chưa tới ngày đi — chỉ xem kế hoạch.'
                  : nextName == null
                  ? 'Mốc cuối trên tuyến.'
                  : 'Tiếp theo: $nextName',
              style: const TextStyle(
                color: AppTheme.onSurfaceVariant,
                fontSize: 12,
                height: 1.4,
              ),
            ),
            const SizedBox(height: 6),
            Text(
              remaining > 0
                  ? 'Mốc $done/$total · $remaining việc tại đây'
                  : 'Mốc $done/$total',
              style: const TextStyle(
                color: AppTheme.onSurface,
                fontSize: 12,
                fontWeight: FontWeight.w700,
              ),
            ),
            if (operationsLocked) ...[
              const SizedBox(height: 10),
              Container(
                width: double.infinity,
                padding: const EdgeInsets.symmetric(
                  horizontal: 12,
                  vertical: 10,
                ),
                decoration: BoxDecoration(
                  color: AppTheme.accentOrange.withValues(alpha: 0.1),
                  borderRadius: BorderRadius.circular(10),
                  border: Border.all(
                    color: AppTheme.accentOrange.withValues(alpha: 0.35),
                  ),
                ),
                child: const Text(
                  'Chỉ xem đến ngày đi',
                  style: TextStyle(
                    fontWeight: FontWeight.w700,
                    fontSize: 13,
                    color: AppTheme.onSurface,
                  ),
                ),
              ),
            ] else if (primaryLabel != null) ...[
              const SizedBox(height: 10),
              SizedBox(
                width: double.infinity,
                child: FilledButton.icon(
                  onPressed: primaryBusy ? null : onPrimary,
                  icon: primaryBusy
                      ? const SizedBox(
                          width: 16,
                          height: 16,
                          child: CircularProgressIndicator(strokeWidth: 2),
                        )
                      : Icon(primaryIcon, size: 18),
                  label: Text(primaryLabel),
                  style: FilledButton.styleFrom(
                    minimumSize: const Size.fromHeight(46),
                  ),
                ),
              ),
            ],
            if (showJumpToCurrent) ...[
              const SizedBox(height: 4),
              Align(
                alignment: Alignment.centerRight,
                child: TextButton.icon(
                  onPressed: onJumpToCurrent,
                  icon: const Icon(Icons.my_location, size: 16),
                  label: const Text('Về mốc hiện tại'),
                ),
              ),
            ],
          ],
        ),
      ),
    );
  }
}

class _TimelineCheckpointSection extends StatelessWidget {
  const _TimelineCheckpointSection({
    super.key,
    required this.checkpoint,
    required this.items,
    required this.itinerary,
    required this.expanded,
    required this.onToggle,
    required this.formatWindow,
    required this.onStartItem,
    this.onMarkActivity,
    this.openingPlanItemId,
    this.prepOpsLocked = false,
    this.sectionLabel,
  });

  final GuideTourItineraryCheckpoint checkpoint;
  final List<GuideTourItineraryItem> items;
  final GuideTourItinerary itinerary;
  final bool expanded;
  final VoidCallback onToggle;
  final String Function(GuideTourItineraryItem item) formatWindow;
  final Future<void> Function(GuideTourItineraryItem item) onStartItem;
  final Future<void> Function()? onMarkActivity;
  final String? openingPlanItemId;
  final bool prepOpsLocked;
  final String? sectionLabel;

  @override
  Widget build(BuildContext context) {
    final showActivity = checkpoint.needsActivityAck;
    final workCount = items.length + (showActivity ? 1 : 0);
    final hasBody = items.isNotEmpty || showActivity;
    final markingActivity = openingPlanItemId == 'activity:${checkpoint.id}';
    final isActive = _checkpointIsActive(checkpoint);
    final isCompleted = checkpoint.isCompleted;
    final statusLabel = _checkpointStatusLabel(checkpoint);
    final time = checkpoint.plannedStart == null
        ? null
        : DateFormat('HH:mm').format(checkpoint.plannedStart!.toLocal());

    Color railColor;
    IconData railIcon;
    if (isCompleted) {
      railColor = AppTheme.accentGreen;
      railIcon = Icons.check_circle;
    } else if (isActive) {
      railColor = AppTheme.primary;
      railIcon = Icons.my_location;
    } else {
      railColor = AppTheme.neutral400;
      railIcon = Icons.circle_outlined;
    }

    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        SizedBox(
          width: 28,
          child: Column(
            children: [
              Icon(railIcon, size: isActive ? 22 : 18, color: railColor),
              Container(
                width: 2,
                height: expanded && hasBody ? 12.0 : 8.0,
                color: railColor.withValues(alpha: 0.35),
              ),
            ],
          ),
        ),
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Material(
                color: isActive
                    ? AppTheme.primary.withValues(alpha: 0.08)
                    : isCompleted
                    ? AppTheme.accentGreen.withValues(alpha: 0.06)
                    : AppTheme.surface,
                borderRadius: BorderRadius.circular(12),
                child: InkWell(
                  onTap: onToggle,
                  borderRadius: BorderRadius.circular(12),
                  child: Container(
                    width: double.infinity,
                    padding: EdgeInsets.symmetric(
                      horizontal: isActive ? 12 : 10,
                      vertical: isActive ? 12 : 10,
                    ),
                    decoration: BoxDecoration(
                      borderRadius: BorderRadius.circular(12),
                      border: Border.all(
                        color: isActive
                            ? AppTheme.primary
                            : isCompleted
                            ? AppTheme.accentGreen.withValues(alpha: 0.45)
                            : AppTheme.neutral200,
                        width: isActive ? 2 : 1,
                      ),
                    ),
                    child: Row(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              if (sectionLabel != null) ...[
                                Text(
                                  sectionLabel!,
                                  style: const TextStyle(
                                    color: AppTheme.onSurfaceVariant,
                                    fontWeight: FontWeight.w700,
                                    fontSize: 11,
                                  ),
                                ),
                                const SizedBox(height: 2),
                              ],
                              Text(
                                checkpoint.name,
                                style: TextStyle(
                                  fontWeight: FontWeight.w800,
                                  fontSize: isActive ? 16 : 14,
                                  height: 1.25,
                                  color: isCompleted
                                      ? AppTheme.onSurfaceVariant
                                      : AppTheme.onSurface,
                                ),
                              ),
                              const SizedBox(height: 2),
                              Text(
                                [
                                  ?time,
                                  _checkpointKindLabel(checkpoint.kind),
                                  if (workCount > 0) '$workCount việc',
                                ].whereType<String>().join(' · '),
                                style: const TextStyle(
                                  color: AppTheme.onSurfaceVariant,
                                  fontSize: 12,
                                  fontWeight: FontWeight.w600,
                                ),
                              ),
                            ],
                          ),
                        ),
                        if (statusLabel != null) ...[
                          const SizedBox(width: 8),
                          Container(
                            padding: const EdgeInsets.symmetric(
                              horizontal: 8,
                              vertical: 4,
                            ),
                            decoration: BoxDecoration(
                              color: isCompleted || checkpoint.isArrived
                                  ? AppTheme.accentGreen.withValues(alpha: 0.14)
                                  : AppTheme.primary,
                              borderRadius: BorderRadius.circular(999),
                            ),
                            child: Text(
                              statusLabel,
                              style: TextStyle(
                                color: isCompleted || checkpoint.isArrived
                                    ? AppTheme.accentGreen
                                    : Colors.white,
                                fontSize: 11,
                                fontWeight: FontWeight.w800,
                              ),
                            ),
                          ),
                        ],
                        Icon(
                          expanded
                              ? Icons.expand_less_rounded
                              : Icons.expand_more_rounded,
                          color: AppTheme.onSurfaceVariant,
                        ),
                      ],
                    ),
                  ),
                ),
              ),
              if (expanded && hasBody) ...[
                const SizedBox(height: 8),
                ..._buildBodyRows(
                  markingActivity: markingActivity,
                ),
              ],
            ],
          ),
        ),
      ],
    );
  }

  List<Widget> _buildBodyRows({required bool markingActivity}) {
    final alighting = items.where((item) => item.isAlighting).toList();
    final rest = items.where((item) => !item.isAlighting).toList();
    final rows = <Widget>[];

    void addGap() {
      if (rows.isNotEmpty) rows.add(const SizedBox(height: 6));
    }

    void addItem(GuideTourItineraryItem item) {
      addGap();
      rows.add(
        _PlanItemRow(
          item: item,
          timeLabel: formatWindow(item),
          itinerary: itinerary,
          opening: openingPlanItemId == item.planItemId,
          busy: openingPlanItemId != null,
          prepOpsLocked: prepOpsLocked,
          onStart: openingPlanItemId != null ? null : () => onStartItem(item),
        ),
      );
    }

    for (final item in alighting) {
      addItem(item);
    }
    if (checkpoint.needsActivityAck) {
      addGap();
      rows.add(
        _ActivityDoneRow(
          checkpoint: checkpoint,
          itinerary: itinerary,
          opening: markingActivity,
          busy: openingPlanItemId != null,
          prepOpsLocked: prepOpsLocked,
          onMark: openingPlanItemId != null || onMarkActivity == null
              ? null
              : () => onMarkActivity!(),
        ),
      );
    }
    for (final item in rest) {
      addItem(item);
    }
    return rows;
  }
}

class _ActivityDoneRow extends StatelessWidget {
  const _ActivityDoneRow({
    required this.checkpoint,
    required this.itinerary,
    required this.onMark,
    this.opening = false,
    this.busy = false,
    this.prepOpsLocked = false,
  });

  final GuideTourItineraryCheckpoint checkpoint;
  final GuideTourItinerary itinerary;
  final VoidCallback? onMark;
  final bool opening;
  final bool busy;
  final bool prepOpsLocked;

  @override
  Widget build(BuildContext context) {
    final done = checkpoint.activityDone || checkpoint.isCompleted;
    final operable = itinerary.isCheckpointOperable(checkpoint.id);
    final notCurrent = !operable && !itinerary.isCheckpointCompleted(checkpoint.id);
    final canTap =
        !prepOpsLocked && !busy && !done && operable && onMark != null;
    final accent = done
        ? AppTheme.accentGreen
        : prepOpsLocked || notCurrent
        ? AppTheme.onSurfaceVariant
        : AppTheme.primary;
    final title = (checkpoint.activityName ?? '').trim().isNotEmpty
        ? checkpoint.activityName!.trim()
        : 'Hoạt động tại điểm';
    String chipLabel() {
      if (opening) return 'Đang lưu…';
      if (prepOpsLocked && operable) return 'Chưa tới ngày đi';
      if (notCurrent) return 'Chỉ mốc hiện tại';
      if (done) return 'Đã xong';
      return 'Tick khi xong';
    }

    String? helper;
    if (prepOpsLocked && operable) {
      helper = 'Chỉ xem đến ngày đi';
    } else if (notCurrent) {
      helper = 'Chỉ thao tác mốc hiện tại';
    }

    return Material(
      color: AppTheme.surface,
      borderRadius: BorderRadius.circular(10),
      child: InkWell(
        onTap: canTap ? onMark : null,
        borderRadius: BorderRadius.circular(10),
        child: Container(
          width: double.infinity,
          constraints: const BoxConstraints(minHeight: 48),
          padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 10),
          decoration: BoxDecoration(
            borderRadius: BorderRadius.circular(10),
            border: Border.all(
              color: done
                  ? AppTheme.accentGreen.withValues(alpha: 0.35)
                  : AppTheme.neutral200,
            ),
          ),
          child: Row(
            children: [
              Icon(
                done ? Icons.check_circle : Icons.flag_outlined,
                size: 20,
                color: accent,
              ),
              const SizedBox(width: 10),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      title,
                      style: const TextStyle(
                        fontWeight: FontWeight.w700,
                        fontSize: 14,
                      ),
                    ),
                    const SizedBox(height: 2),
                    const Text(
                      'Hoạt động catalog · Tick khi xong',
                      style: TextStyle(
                        color: AppTheme.onSurfaceVariant,
                        fontSize: 12,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                    if (helper != null) ...[
                      const SizedBox(height: 2),
                      Text(
                        helper,
                        style: TextStyle(
                          color: AppTheme.onSurfaceVariant.withValues(alpha: 0.9),
                          fontSize: 11,
                        ),
                      ),
                    ],
                  ],
                ),
              ),
              Container(
                margin: const EdgeInsets.only(left: 4),
                padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
                decoration: BoxDecoration(
                  color: accent.withValues(alpha: 0.12),
                  borderRadius: BorderRadius.circular(999),
                ),
                child: Text(
                  chipLabel(),
                  style: TextStyle(
                    color: accent,
                    fontSize: 11,
                    fontWeight: FontWeight.w700,
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _PlanItemRow extends StatelessWidget {
  const _PlanItemRow({
    required this.item,
    required this.timeLabel,
    required this.itinerary,
    required this.onStart,
    this.opening = false,
    this.busy = false,
    this.prepOpsLocked = false,
  });

  final GuideTourItineraryItem item;
  final String timeLabel;
  final GuideTourItinerary itinerary;
  final VoidCallback? onStart;
  final bool opening;
  final bool busy;
  final bool prepOpsLocked;

  String? _lockReason() {
    final id = item.checkpointId;
    if (id == null || id.isEmpty) return null;
    if (itinerary.isCheckpointOperable(id)) return null;
    if (itinerary.isCheckpointCompleted(id)) return 'completed';
    return 'not_current';
  }

  @override
  Widget build(BuildContext context) {
    final isTeacher = _GuideRoleScope.isTeacherOf(context);
    final isCompleted = item.completed;
    final isVehicleInspection = item.isVehicleInspection;
    final lockReason = _lockReason();
    final actionsLocked = lockReason != null;
    final checkpointReached = itinerary.hasReachedCheckpoint(item.checkpointId);
    final needsWork = !isCompleted && !actionsLocked && !prepOpsLocked;
    final inProgress =
        item.executionStatus.toUpperCase() == 'IN_PROGRESS' && !isCompleted;

    String chipLabel() {
      if (prepOpsLocked && !actionsLocked) return 'Chưa tới ngày đi';
      if (isVehicleInspection && isCompleted) return 'Đã xác nhận';
      if (isVehicleInspection &&
          item.executionStatus.toUpperCase() == 'FAILED') {
        return 'Không đạt — chờ đổi xe';
      }
      if (isVehicleInspection && lockReason == 'not_current') {
        return 'Chỉ mốc hiện tại';
      }
      if (isVehicleInspection) {
        return isTeacher ? 'Chờ bạn xác nhận' : 'Chờ giáo viên';
      }
      if (lockReason == 'not_current') return 'Chỉ mốc hiện tại';
      if (lockReason == 'completed' && item.isAttendance) {
        return isCompleted ? 'Đã khóa' : 'Mốc đã xong';
      }
      if (isCompleted) return 'Hoàn thành';
      if (inProgress) return 'Đang làm';
      return item.executionStatusLabel;
    }

    Color chipColor() {
      if (isCompleted || lockReason == 'completed') return AppTheme.accentGreen;
      if (isVehicleInspection &&
          item.executionStatus.toUpperCase() == 'FAILED') {
        return AppTheme.accentRed;
      }
      if (isVehicleInspection && !isCompleted) return AppTheme.cta;
      if (lockReason == 'not_current' || prepOpsLocked) {
        return AppTheme.onSurfaceVariant;
      }
      if (needsWork) return AppTheme.primary;
      return AppTheme.onSurfaceVariant;
    }

    final canTap =
        !prepOpsLocked &&
        !busy &&
        onStart != null &&
        (isVehicleInspection
            ? (isTeacher && !isCompleted && !actionsLocked)
            : (!actionsLocked &&
                (item.isAttendance ||
                    item.isActualHeadcount ||
                    !isCompleted)));

    String? helper;
    if (prepOpsLocked && !actionsLocked) {
      helper = 'Chỉ xem đến ngày đi';
    } else if (lockReason == 'not_current') {
      helper = 'Chỉ thao tác mốc hiện tại';
    } else if (lockReason == 'completed' && item.isAttendance) {
      helper = 'Mốc đã hoàn thành';
    } else if (isVehicleInspection &&
        item.executionStatus.toUpperCase() == 'FAILED') {
      helper = isTeacher
          ? 'Đã ký không đạt — chờ vận hành đổi xe'
          : 'Xe không đạt — chờ vận hành đổi xe';
    } else if (isVehicleInspection && !isTeacher && !isCompleted) {
      helper = 'Giáo viên xác nhận xe';
    }

    final accent = chipColor();

    return Material(
      color: AppTheme.surface,
      borderRadius: BorderRadius.circular(10),
      child: InkWell(
        onTap: canTap ? onStart : null,
        borderRadius: BorderRadius.circular(10),
        child: Container(
          width: double.infinity,
          constraints: const BoxConstraints(minHeight: 48),
          padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 10),
          decoration: BoxDecoration(
            borderRadius: BorderRadius.circular(10),
            border: Border.all(
              color: isCompleted
                  ? AppTheme.accentGreen.withValues(alpha: 0.35)
                  : isVehicleInspection
                  ? Colors.amber.shade200
                  : AppTheme.neutral200,
            ),
          ),
          child: Row(
            children: [
              Stack(
                clipBehavior: Clip.none,
                children: [
                  Icon(
                    prepOpsLocked && !actionsLocked
                        ? Icons.lock_outline
                        : isVehicleInspection
                        ? Icons.pending_actions_outlined
                        : isCompleted
                        ? Icons.check_circle
                        : Icons.fact_check_outlined,
                    size: 20,
                    color: accent,
                  ),
                  if (needsWork && !isVehicleInspection)
                    Positioned(
                      right: -2,
                      top: -2,
                      child: Container(
                        width: 8,
                        height: 8,
                        decoration: const BoxDecoration(
                          color: AppTheme.cta,
                          shape: BoxShape.circle,
                        ),
                      ),
                    ),
                ],
              ),
              const SizedBox(width: 10),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      item.title,
                      style: const TextStyle(
                        fontWeight: FontWeight.w700,
                        fontSize: 14,
                      ),
                    ),
                    const SizedBox(height: 2),
                    Text(
                      [
                        timeLabel,
                        item.itemKindLabel,
                        if (item.required) 'Bắt buộc',
                        if ((item.vehicleLabel ?? '').isNotEmpty)
                          'Xe: ${item.vehicleLabel}',
                      ].join(' · '),
                      style: const TextStyle(
                        color: AppTheme.onSurfaceVariant,
                        fontSize: 12,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                    if (helper != null) ...[
                      const SizedBox(height: 2),
                      Text(
                        helper,
                        style: TextStyle(
                          color: AppTheme.onSurfaceVariant.withValues(
                            alpha: 0.9,
                          ),
                          fontSize: 11,
                        ),
                      ),
                    ],
                  ],
                ),
              ),
              if (item.hasAttendanceHistory && checkpointReached)
                IconButton(
                  tooltip: 'Lịch sử',
                  visualDensity: VisualDensity.compact,
                  onPressed: () =>
                      _ItineraryActionsScope.of(context)?.call(item),
                  icon: const Icon(Icons.history_rounded, size: 20),
                ),
              Container(
                margin: const EdgeInsets.only(left: 4),
                padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
                decoration: BoxDecoration(
                  color: accent.withValues(alpha: 0.12),
                  borderRadius: BorderRadius.circular(999),
                ),
                child: Text(
                  opening ? 'Đang mở…' : chipLabel(),
                  style: TextStyle(
                    color: accent,
                    fontSize: 11,
                    fontWeight: FontWeight.w700,
                  ),
                ),
              ),
              if (canTap)
                Icon(
                  Icons.chevron_right_rounded,
                  color: accent,
                ),
            ],
          ),
        ),
      ),
    );
  }
}

class _PrepReadOnlyBanner extends StatelessWidget {
  const _PrepReadOnlyBanner();

  @override
  Widget build(BuildContext context) {
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: AppTheme.accentOrange.withValues(alpha: 0.08),
        borderRadius: BorderRadius.circular(14),
        border: Border.all(
          color: AppTheme.accentOrange.withValues(alpha: 0.28),
        ),
      ),
      child: const Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Icon(
            Icons.lock_clock_outlined,
            color: AppTheme.accentOrange,
            size: 22,
          ),
          SizedBox(width: 10),
          Expanded(
            child: Text(
              'Tour sắp tới — chỉ xem kế hoạch, thao tác vận hành khóa đến ngày đi.',
              style: TextStyle(
                color: AppTheme.onSurface,
                fontSize: 13,
                height: 1.4,
                fontWeight: FontWeight.w600,
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _ItinerarySkeleton extends StatelessWidget {
  const _ItinerarySkeleton();

  @override
  Widget build(BuildContext context) {
    Widget bar({double width = double.infinity, double height = 14}) {
      return Container(
        width: width,
        height: height,
        decoration: BoxDecoration(
          color: AppTheme.neutral200,
          borderRadius: BorderRadius.circular(8),
        ),
      );
    }

    return Column(
      children: [
        for (var i = 0; i < 5; i++) ...[
          if (i > 0) const SizedBox(height: 12),
          Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Container(
                width: 18,
                height: 18,
                margin: const EdgeInsets.only(top: 4),
                decoration: const BoxDecoration(
                  color: AppTheme.neutral200,
                  shape: BoxShape.circle,
                ),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: Container(
                  padding: const EdgeInsets.all(12),
                  decoration: BoxDecoration(
                    color: AppTheme.surface,
                    borderRadius: BorderRadius.circular(12),
                    border: Border.all(color: AppTheme.neutral200),
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      bar(width: 160, height: 16),
                      const SizedBox(height: 8),
                      bar(width: 100, height: 12),
                    ],
                  ),
                ),
              ),
            ],
          ),
        ],
      ],
    );
  }
}

class _CompleteCheckpointDialog extends StatelessWidget {
  const _CompleteCheckpointDialog({required this.currentName, this.nextName});

  final String currentName;
  final String? nextName;

  @override
  Widget build(BuildContext context) {
    return Dialog(
      backgroundColor: AppTheme.surface,
      insetPadding: const EdgeInsets.symmetric(horizontal: 24, vertical: 24),
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(20)),
      child: Padding(
        padding: const EdgeInsets.fromLTRB(20, 22, 20, 16),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Container(
              width: 56,
              height: 56,
              decoration: BoxDecoration(
                color: AppTheme.accentGreen.withValues(alpha: 0.12),
                shape: BoxShape.circle,
              ),
              child: const Icon(
                Icons.flag_circle_rounded,
                color: AppTheme.accentGreen,
                size: 32,
              ),
            ),
            const SizedBox(height: 14),
            const Text(
              'Hoàn thành mốc này?',
              textAlign: TextAlign.center,
              style: TextStyle(
                fontWeight: FontWeight.w800,
                fontSize: 18,
                height: 1.25,
              ),
            ),
            const SizedBox(height: 14),
            Container(
              width: double.infinity,
              padding: const EdgeInsets.all(12),
              decoration: BoxDecoration(
                color: AppTheme.surfaceContainer,
                borderRadius: BorderRadius.circular(14),
                border: Border.all(color: AppTheme.neutral200),
              ),
              child: Column(
                children: [
                  _DialogStopRow(
                    label: 'Đang ở',
                    name: currentName,
                    emphasized: true,
                  ),
                  if (nextName != null) ...[
                    Padding(
                      padding: const EdgeInsets.symmetric(vertical: 8),
                      child: Icon(
                        Icons.arrow_downward_rounded,
                        size: 18,
                        color: AppTheme.onSurfaceVariant.withValues(alpha: 0.8),
                      ),
                    ),
                    _DialogStopRow(label: 'Tiếp theo', name: nextName!),
                  ],
                ],
              ),
            ),
            const SizedBox(height: 12),
            Text(
              nextName == null
                  ? 'Xác nhận đã xong công việc tại mốc cuối. Sau đó điểm danh tại mốc này sẽ bị khóa.'
                  : 'Xác nhận đã xong công việc tại mốc hiện tại và chuyển sang mốc tiếp theo. Điểm danh của mốc này sẽ bị khóa.',
              textAlign: TextAlign.center,
              style: const TextStyle(
                color: AppTheme.onSurfaceVariant,
                fontSize: 12.5,
                height: 1.45,
              ),
            ),
            const SizedBox(height: 18),
            Row(
              children: [
                Expanded(
                  child: OutlinedButton(
                    onPressed: () => Navigator.of(context).pop(false),
                    style: OutlinedButton.styleFrom(
                      minimumSize: const Size.fromHeight(46),
                      foregroundColor: AppTheme.onSurface,
                      side: const BorderSide(color: AppTheme.neutral300),
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(12),
                      ),
                    ),
                    child: const Text('Để sau'),
                  ),
                ),
                const SizedBox(width: 10),
                Expanded(
                  child: FilledButton(
                    onPressed: () => Navigator.of(context).pop(true),
                    style: FilledButton.styleFrom(
                      minimumSize: const Size.fromHeight(46),
                      backgroundColor: AppTheme.accentGreen,
                      foregroundColor: Colors.white,
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(12),
                      ),
                    ),
                    child: const Text('Hoàn thành'),
                  ),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}

class _ManualArrivalDialog extends StatefulWidget {
  const _ManualArrivalDialog({required this.checkpointName});

  final String checkpointName;

  @override
  State<_ManualArrivalDialog> createState() => _ManualArrivalDialogState();
}

class _ManualArrivalDialogState extends State<_ManualArrivalDialog> {
  static const _otherReason = 'Khác';
  static const _reasonOptions = <String>[
    'GPS mất tín hiệu',
    'GPS lệch vị trí',
    'Xe đỗ ngoài vùng geofence',
    _otherReason,
  ];

  final _reasonController = TextEditingController();
  String? _selectedReason;
  String? _error;

  @override
  void dispose() {
    _reasonController.dispose();
    super.dispose();
  }

  void _confirm() {
    final selectedReason = _selectedReason;
    if (selectedReason == null) {
      setState(() => _error = 'Chọn lý do xác nhận thủ công.');
      return;
    }
    final detail = _reasonController.text.trim();
    if (selectedReason == _otherReason && detail.isEmpty) {
      setState(() => _error = 'Nhập mô tả cho lý do khác.');
      return;
    }
    Navigator.of(
      context,
    ).pop(selectedReason == _otherReason ? 'Khác: $detail' : selectedReason);
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: const Text('Xác nhận xe đã đến'),
      scrollable: true,
      content: ConstrainedBox(
        constraints: BoxConstraints(
          maxHeight: MediaQuery.sizeOf(context).height * 0.55,
        ),
        child: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text('Mốc: ${widget.checkpointName}'),
              const SizedBox(height: 8),
              const Text(
                'Chỉ dùng khi GPS/geofence không thể xác nhận. Thao tác này không sửa dữ liệu GPS.',
                style: TextStyle(
                  color: AppTheme.onSurfaceVariant,
                  fontSize: 13,
                ),
              ),
              const SizedBox(height: 14),
              const Text('Lý do xác nhận *'),
              const SizedBox(height: 8),
              Wrap(
                spacing: 8,
                runSpacing: 8,
                children: _reasonOptions
                    .map(
                      (reason) => ChoiceChip(
                        label: Text(reason),
                        selected: _selectedReason == reason,
                        onSelected: (_) => setState(() {
                          _selectedReason = reason;
                          _error = null;
                        }),
                      ),
                    )
                    .toList(growable: false),
              ),
              if (_selectedReason == _otherReason) ...[
                const SizedBox(height: 14),
                TextField(
                  controller: _reasonController,
                  maxLength: 200,
                  minLines: 2,
                  maxLines: 4,
                  textCapitalization: TextCapitalization.sentences,
                  decoration: const InputDecoration(
                    labelText: 'Mô tả lý do khác *',
                    hintText: 'Ví dụ: Xe được điều phối đỗ tại cổng phụ',
                    border: OutlineInputBorder(),
                  ),
                  onChanged: (_) {
                    if (_error != null) setState(() => _error = null);
                  },
                ),
              ],
              if (_error != null) ...[
                const SizedBox(height: 8),
                Text(
                  _error!,
                  style: TextStyle(
                    color: Theme.of(context).colorScheme.error,
                    fontSize: 12,
                  ),
                ),
              ],
            ],
          ),
        ),
      ),
      actions: [
        TextButton(
          onPressed: () => Navigator.of(context).pop(),
          child: const Text('Hủy'),
        ),
        FilledButton(onPressed: _confirm, child: const Text('Xác nhận')),
      ],
    );
  }
}

class _DialogStopRow extends StatelessWidget {
  const _DialogStopRow({
    required this.label,
    required this.name,
    this.emphasized = false,
  });

  final String label;
  final String name;
  final bool emphasized;

  @override
  Widget build(BuildContext context) {
    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        SizedBox(
          width: 72,
          child: Text(
            label,
            style: TextStyle(
              color: emphasized
                  ? AppTheme.accentGreen
                  : AppTheme.onSurfaceVariant,
              fontSize: 11,
              fontWeight: FontWeight.w700,
            ),
          ),
        ),
        Expanded(
          child: Text(
            name,
            style: TextStyle(
              fontWeight: emphasized ? FontWeight.w800 : FontWeight.w600,
              fontSize: emphasized ? 15 : 14,
              height: 1.3,
            ),
          ),
        ),
      ],
    );
  }
}

class _MessageCard extends StatelessWidget {
  const _MessageCard({required this.icon, required this.message, this.color});

  final IconData icon;
  final String message;
  final Color? color;

  @override
  Widget build(BuildContext context) {
    final resolvedColor = color ?? AppTheme.onSurfaceVariant;
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: AppTheme.surface,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: AppTheme.neutral200),
      ),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Icon(icon, color: resolvedColor),
          const SizedBox(width: 10),
          Expanded(
            child: Text(
              message,
              style: TextStyle(color: resolvedColor, height: 1.45),
            ),
          ),
        ],
      ),
    );
  }
}
