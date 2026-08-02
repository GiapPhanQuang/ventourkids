import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:intl/intl.dart';

import '../../../../app/providers.dart';
import '../../../../core/network/api_exception.dart';
import '../../../../shared/theme/app_theme.dart';
import '../../../../shared/widgets/app_back_leading.dart';
import '../../../attendance/domain/entities/offline_attendance.dart';
import '../utils/guide_itinerary_tree.dart';

class GuideItineraryPage extends ConsumerStatefulWidget {
  const GuideItineraryPage({super.key, required this.tourId});

  final String tourId;

  @override
  ConsumerState<GuideItineraryPage> createState() => _GuideItineraryPageState();
}

class _GuideItineraryPageState extends ConsumerState<GuideItineraryPage> {
  GuideTourItinerary? _itinerary;
  bool _loading = true;
  bool _completingCheckpoint = false;
  String? _openingPlanItemId;
  String? _error;

  @override
  void initState() {
    super.initState();
    Future.microtask(_loadItinerary);
  }

  Future<void> _loadItinerary() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final itinerary = await ref
          .read(offlineAttendanceRepositoryProvider)
          .getTourItinerary(widget.tourId);
      if (!mounted) return;
      setState(() {
        _itinerary = itinerary;
        _loading = false;
      });
    } on Object catch (error) {
      if (!mounted) return;
      final apiError = ApiException.maybeFrom(error);
      setState(() {
        _loading = false;
        _error = apiError?.message ??
            error.toString().replaceFirst('Exception: ', '');
      });
    }
  }

  Future<void> _completeCurrentCheckpoint(GuideTourItinerary itinerary) async {
    final checkpointId = itinerary.currentCheckpointId;
    final vehicleId = _resolveGuideVehicle(itinerary);
    if (checkpointId == null || checkpointId.isEmpty || vehicleId.isEmpty) {
      return;
    }
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Hoàn thành checkpoint?'),
        content: Text(
          'Xác nhận đã xong công việc tại “${itinerary.currentCheckpointName ?? 'mốc hiện tại'}”'
          '${itinerary.nextCheckpointName != null ? ' và chuyển sang “${itinerary.nextCheckpointName}”.' : '.'}',
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(context).pop(false),
            child: const Text('Huỷ'),
          ),
          FilledButton(
            onPressed: () => Navigator.of(context).pop(true),
            child: const Text('Hoàn thành'),
          ),
        ],
      ),
    );
    if (confirmed != true || !mounted) return;

    setState(() => _completingCheckpoint = true);
    try {
      await ref.read(offlineAttendanceRepositoryProvider).completeCheckpoint(
            tourId: widget.tourId,
            operationVehicleId: vehicleId,
            checkpointId: checkpointId,
          );
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(
            itinerary.nextCheckpointName != null
                ? 'Đã chuyển sang: ${itinerary.nextCheckpointName}'
                : 'Đã hoàn thành toàn bộ checkpoint',
          ),
        ),
      );
      await _loadItinerary();
    } on Object catch (error) {
      if (!mounted) return;
      final apiError = ApiException.maybeFrom(error);
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(
            apiError?.message ??
                error.toString().replaceFirst('Exception: ', ''),
          ),
        ),
      );
    } finally {
      if (mounted) {
        setState(() => _completingCheckpoint = false);
      }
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

  /// Prefer the guide's assigned vehicle. Plan-item vehicle is used only when
  /// it belongs to this guide — otherwise API returns ATT_VEHICLE_FORBIDDEN.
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
    if (_openingPlanItemId != null) return;
    setState(() => _openingPlanItemId = item.planItemId);
    try {
      final isLivestream = item.itemKind.toUpperCase() == 'LIVESTREAM';
      if (isLivestream) {
        await context.push(
          Uri(
            path: '/livestream/setup',
            queryParameters: {
              'tourId': widget.tourId,
              'planItemId': item.planItemId,
              'fromItinerary': 'true',
              if (item.completed) 'retryStream': 'true',
            },
          ).toString(),
        );
      } else {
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
      }
      if (mounted) {
        await _loadItinerary();
      }
    } finally {
      if (mounted) {
        setState(() => _openingPlanItemId = null);
      }
    }
  }

  List<Widget> _buildActivityContent(
    GuideTourItinerary itinerary,
    GuideItineraryActivityNode activity,
  ) {
    final children = <Widget>[];
    final checkpointIds = activity.checkpoints.map((cp) => cp.id).toList();
    final lastCheckpoint = activity.checkpoints.isNotEmpty
        ? activity.checkpoints.last
        : null;

    for (var i = 0; i < activity.checkpoints.length; i++) {
      final checkpoint = activity.checkpoints[i];
      final isLast = i == activity.checkpoints.length - 1;
      final anchorItems = isLast
          ? const <GuideTourItineraryItem>[]
          : itemsForAnchor(checkpoint.id, itinerary.items);

      children.add(
        _CheckpointGroup(
          checkpoint: checkpoint,
          items: anchorItems,
          formatWindow: _formatWindow,
          openingPlanItemId: _openingPlanItemId,
          onStartItem: (item) => _startItineraryItem(itinerary, item),
        ),
      );
      if (!isLast) {
        children.add(const SizedBox(height: 8));
      }
    }

    final livestreams = livestreamForActivity(
      activity.activityId,
      checkpointIds,
      itinerary.items,
    );
    final boardingItems = lastCheckpoint == null
        ? const <GuideTourItineraryItem>[]
        : itemsForAnchor(lastCheckpoint.id, itinerary.items)
              .where((item) => item.itemKind.toUpperCase() == 'ATTENDANCE')
              .toList();

    final trailingItems = [...livestreams, ...boardingItems];
    if (trailingItems.isNotEmpty) {
      children
        ..add(const SizedBox(height: 8))
        ..add(
          _TrailingItemsGroup(
            items: trailingItems,
            formatWindow: _formatWindow,
            openingPlanItemId: _openingPlanItemId,
            onStartItem: (item) => _startItineraryItem(itinerary, item),
          ),
        );
    }

    return children;
  }

  @override
  Widget build(BuildContext context) {
    final itinerary = _itinerary;
    final tree = itinerary == null ? const <GuideItineraryTreeNode>[] : buildGuideItineraryTree(itinerary);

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
      body: RefreshIndicator(
        onRefresh: _loadItinerary,
        child: _loading
            ? ListView(
                physics: const AlwaysScrollableScrollPhysics(),
                children: const [
                  SizedBox(height: 180),
                  Center(child: CircularProgressIndicator()),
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
                  (itinerary.checkpoints.isEmpty && itinerary.items.isEmpty)
            ? ListView(
                physics: const AlwaysScrollableScrollPhysics(),
                padding: const EdgeInsets.all(16),
                children: [
                  _MessageCard(
                    icon: Icons.event_busy_outlined,
                    message:
                        'Chưa có lịch trình vận hành cho xe của bạn trong tour này.',
                  ),
                ],
              )
            : ListView(
                physics: const AlwaysScrollableScrollPhysics(),
                padding: const EdgeInsets.fromLTRB(16, 16, 16, 28),
                children: [
                  if (itinerary.vehicles.isNotEmpty) ...[
                    Wrap(
                      spacing: 8,
                      runSpacing: 8,
                      children: [
                        for (final vehicle in itinerary.vehicles)
                          Chip(
                            avatar: const Icon(
                              Icons.directions_bus_outlined,
                              size: 18,
                            ),
                            label: Text(vehicle.label),
                          ),
                      ],
                    ),
                    const SizedBox(height: 16),
                  ],
                  Text(
                    'Lịch trình theo điểm đến và hoạt động',
                    style: Theme.of(context).textTheme.titleMedium?.copyWith(
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                  const SizedBox(height: 6),
                  Text(
                    'Hiển thị địa điểm, hoạt động và các mốc điểm danh/livestream của xe bạn — giống lịch trình trên web.',
                    style: Theme.of(context).textTheme.bodySmall?.copyWith(
                      color: AppTheme.onSurfaceVariant,
                      height: 1.45,
                    ),
                  ),
                  const SizedBox(height: 16),
                  if (itinerary.currentCheckpointId != null &&
                      itinerary.currentCheckpointId!.isNotEmpty) ...[
                    _CheckpointProgressBanner(
                      currentName: itinerary.currentCheckpointName ?? '—',
                      nextName: itinerary.nextCheckpointName,
                      completing: _completingCheckpoint,
                      onComplete: () => _completeCurrentCheckpoint(itinerary),
                    ),
                    const SizedBox(height: 16),
                  ],
                  for (final node in tree) ...[
                    if (node is GuideItineraryTerminalNode) ...[
                      _TerminalCheckpointCard(
                        checkpoint: node.checkpoint,
                        items: node.afterItems,
                        formatWindow: _formatWindow,
                        openingPlanItemId: _openingPlanItemId,
                        onStartItem: (item) =>
                            _startItineraryItem(itinerary, item),
                      ),
                      const SizedBox(height: 12),
                    ],
                    if (node is GuideItineraryDestinationNode)
                      Padding(
                        padding: const EdgeInsets.only(bottom: 12),
                        child: _DestinationItineraryCard(
                          destinationName: node.destinationName,
                          activityCount: node.activities.length,
                          children: [
                            for (var i = 0; i < node.activities.length; i++)
                              _ActivityBlock(
                                activityName: node.activities[i].activityName,
                                child: Column(
                                  children: _buildActivityContent(
                                    itinerary,
                                    node.activities[i],
                                  ),
                                ),
                              ),
                          ],
                        ),
                      ),
                  ],
                ],
              ),
      ),
    );
  }
}

class _CheckpointProgressBanner extends StatelessWidget {
  const _CheckpointProgressBanner({
    required this.currentName,
    required this.nextName,
    required this.completing,
    required this.onComplete,
  });

  final String currentName;
  final String? nextName;
  final bool completing;
  final VoidCallback onComplete;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: AppTheme.secondary.withValues(alpha: 0.06),
        borderRadius: BorderRadius.circular(14),
        border: Border.all(color: AppTheme.secondary.withValues(alpha: 0.25)),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          const Text(
            'CHECKPOINT HIỆN TẠI',
            style: TextStyle(
              fontSize: 10,
              fontWeight: FontWeight.w700,
              letterSpacing: 0.5,
              color: AppTheme.onSurfaceVariant,
            ),
          ),
          const SizedBox(height: 4),
          Text(
            currentName,
            style: const TextStyle(
              fontWeight: FontWeight.w800,
              fontSize: 16,
            ),
          ),
          const SizedBox(height: 4),
          Text(
            nextName == null
                ? 'Đây là mốc cuối — hoàn thành khi xong công việc tại đây.'
                : 'Tiếp theo: $nextName',
            style: const TextStyle(
              color: AppTheme.onSurfaceVariant,
              fontSize: 12,
              height: 1.4,
            ),
          ),
          const SizedBox(height: 12),
          SizedBox(
            width: double.infinity,
            child: FilledButton.icon(
              onPressed: completing ? null : onComplete,
              icon: completing
                  ? const SizedBox(
                      width: 16,
                      height: 16,
                      child: CircularProgressIndicator(strokeWidth: 2),
                    )
                  : const Icon(Icons.check_circle_outline, size: 18),
              label: Text(
                completing ? 'Đang lưu…' : 'Hoàn thành mốc này',
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _DestinationItineraryCard extends StatelessWidget {
  const _DestinationItineraryCard({
    required this.destinationName,
    required this.activityCount,
    required this.children,
  });

  final String destinationName;
  final int activityCount;
  final List<Widget> children;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: double.infinity,
      decoration: BoxDecoration(
        color: AppTheme.surface,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: AppTheme.neutral200),
      ),
      clipBehavior: Clip.antiAlias,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Container(
            width: double.infinity,
            padding: const EdgeInsets.fromLTRB(14, 12, 14, 12),
            decoration: const BoxDecoration(
              border: Border(bottom: BorderSide(color: AppTheme.neutral200)),
            ),
            child: Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Container(
                  width: 32,
                  height: 32,
                  decoration: BoxDecoration(
                    color: AppTheme.secondary.withValues(alpha: 0.08),
                    shape: BoxShape.circle,
                  ),
                  child: const Icon(
                    Icons.place_outlined,
                    size: 18,
                    color: AppTheme.secondary,
                  ),
                ),
                const SizedBox(width: 10),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      const Text(
                        'ĐIỂM ĐẾN',
                        style: TextStyle(
                          color: AppTheme.onSurfaceVariant,
                          fontWeight: FontWeight.w700,
                          fontSize: 10,
                          letterSpacing: 0.5,
                        ),
                      ),
                      const SizedBox(height: 2),
                      Text(
                        destinationName,
                        style: const TextStyle(
                          fontWeight: FontWeight.w800,
                          fontSize: 15,
                          height: 1.25,
                        ),
                      ),
                    ],
                  ),
                ),
                Container(
                  padding:
                      const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
                  decoration: BoxDecoration(
                    color: AppTheme.surfaceLow,
                    borderRadius: BorderRadius.circular(999),
                  ),
                  child: Text(
                    '$activityCount hoạt động',
                    style: const TextStyle(
                      color: AppTheme.onSurfaceVariant,
                      fontSize: 11,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                ),
              ],
            ),
          ),
          Container(
            width: double.infinity,
            color: AppTheme.surfaceLow,
            padding: const EdgeInsets.fromLTRB(12, 12, 12, 12),
            child: Column(
              children: [
                for (var i = 0; i < children.length; i++) ...[
                  if (i > 0) const SizedBox(height: 10),
                  children[i],
                ],
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _ActivityBlock extends StatelessWidget {
  const _ActivityBlock({
    required this.activityName,
    required this.child,
  });

  final String activityName;
  final Widget child;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: double.infinity,
      decoration: BoxDecoration(
        color: AppTheme.surface,
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: AppTheme.neutral200),
      ),
      clipBehavior: Clip.antiAlias,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Container(
            width: double.infinity,
            padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
            decoration: const BoxDecoration(
              color: AppTheme.surfaceContainer,
              border: Border(bottom: BorderSide(color: AppTheme.neutral200)),
            ),
            child: Text(
              'Hoạt động · $activityName',
              style: const TextStyle(
                color: AppTheme.onSurface,
                fontWeight: FontWeight.w700,
                fontSize: 13,
              ),
            ),
          ),
          Padding(
            padding: const EdgeInsets.all(10),
            child: child,
          ),
        ],
      ),
    );
  }
}

class _TerminalCheckpointCard extends StatelessWidget {
  const _TerminalCheckpointCard({
    required this.checkpoint,
    required this.items,
    required this.formatWindow,
    required this.onStartItem,
    this.openingPlanItemId,
  });

  final GuideTourItineraryCheckpoint checkpoint;
  final List<GuideTourItineraryItem> items;
  final String Function(GuideTourItineraryItem item) formatWindow;
  final Future<void> Function(GuideTourItineraryItem item) onStartItem;
  final String? openingPlanItemId;

  @override
  Widget build(BuildContext context) {
    final kind = checkpoint.kind.toUpperCase();
    final isPickup = kind == 'PICKUP';
    final time = checkpoint.plannedStart == null
        ? null
        : DateFormat('HH:mm').format(checkpoint.plannedStart!.toLocal());
    final sectionLabel = isPickup ? 'ĐƯA ĐÓN' : 'TRẢ HỌC SINH';
    final sectionIcon = isPickup
        ? Icons.directions_bus_outlined
        : Icons.home_work_outlined;

    return Container(
      width: double.infinity,
      decoration: BoxDecoration(
        color: AppTheme.surface,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: AppTheme.neutral200),
      ),
      clipBehavior: Clip.antiAlias,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Container(
            width: double.infinity,
            padding: const EdgeInsets.fromLTRB(14, 12, 14, 12),
            decoration: const BoxDecoration(
              color: AppTheme.surfaceContainer,
              border: Border(bottom: BorderSide(color: AppTheme.neutral200)),
            ),
            child: Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Container(
                  width: 32,
                  height: 32,
                  decoration: BoxDecoration(
                    color: AppTheme.secondary.withValues(alpha: 0.08),
                    shape: BoxShape.circle,
                  ),
                  child: Icon(sectionIcon, size: 18, color: AppTheme.secondary),
                ),
                const SizedBox(width: 10),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        sectionLabel,
                        style: const TextStyle(
                          color: AppTheme.onSurfaceVariant,
                          fontWeight: FontWeight.w700,
                          fontSize: 10,
                          letterSpacing: 0.5,
                        ),
                      ),
                      const SizedBox(height: 2),
                      Text(
                        checkpoint.name,
                        style: const TextStyle(
                          fontWeight: FontWeight.w800,
                          fontSize: 15,
                          height: 1.25,
                        ),
                      ),
                      if (time != null) ...[
                        const SizedBox(height: 4),
                        Text(
                          '$time · ${_checkpointKindLabel(kind)}',
                          style: const TextStyle(
                            color: AppTheme.onSurfaceVariant,
                            fontSize: 12,
                            fontWeight: FontWeight.w600,
                          ),
                        ),
                      ],
                    ],
                  ),
                ),
              ],
            ),
          ),
          Padding(
            padding: const EdgeInsets.all(12),
            child: items.isEmpty
                ? Text(
                    isPickup
                        ? 'Mốc đưa đón — không có thao tác bổ sung trên hệ thống.'
                        : 'Mốc trả học sinh — không có thao tác bổ sung trên hệ thống.',
                    style: const TextStyle(
                      color: AppTheme.onSurfaceVariant,
                      fontSize: 12,
                      height: 1.45,
                    ),
                  )
                : _NestedItemsColumn(
                    items: items,
                    formatWindow: formatWindow,
                    openingPlanItemId: openingPlanItemId,
                    onStartItem: onStartItem,
                  ),
          ),
        ],
      ),
    );
  }

  String _checkpointKindLabel(String kind) {
    return switch (kind.toUpperCase()) {
      'PICKUP' => 'Đón',
      'DROPOFF' => 'Trả',
      'MEAL' => 'Ăn uống',
      _ => 'Địa điểm',
    };
  }
}

class _CheckpointGroup extends StatelessWidget {
  const _CheckpointGroup({
    required this.checkpoint,
    required this.items,
    required this.formatWindow,
    required this.onStartItem,
    this.openingPlanItemId,
  });

  final GuideTourItineraryCheckpoint checkpoint;
  final List<GuideTourItineraryItem> items;
  final String Function(GuideTourItineraryItem item) formatWindow;
  final Future<void> Function(GuideTourItineraryItem item) onStartItem;
  final String? openingPlanItemId;

  @override
  Widget build(BuildContext context) {
    final time = checkpoint.plannedStart == null
        ? null
        : DateFormat('HH:mm').format(checkpoint.plannedStart!.toLocal());

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Container(
          width: double.infinity,
          padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 9),
          decoration: BoxDecoration(
            color: AppTheme.surfaceContainerHigh,
            borderRadius: BorderRadius.circular(8),
          ),
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const Icon(
                Icons.flag_outlined,
                size: 16,
                color: AppTheme.secondary,
              ),
              const SizedBox(width: 8),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      checkpoint.name,
                      style: const TextStyle(
                        fontWeight: FontWeight.w700,
                        fontSize: 13,
                      ),
                    ),
                    const SizedBox(height: 2),
                    Text(
                      [
                        ?time,
                        _checkpointKindLabel(checkpoint.kind),
                      ].whereType<String>().join(' · '),
                      style: const TextStyle(
                        color: AppTheme.onSurfaceVariant,
                        fontSize: 12,
                      ),
                    ),
                  ],
                ),
              ),
              if (checkpoint.isCurrent || checkpoint.isCompleted)
                Container(
                  margin: const EdgeInsets.only(left: 8),
                  padding:
                      const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
                  decoration: BoxDecoration(
                    color: checkpoint.isCompleted
                        ? AppTheme.accentGreen.withValues(alpha: 0.12)
                        : AppTheme.secondary.withValues(alpha: 0.12),
                    borderRadius: BorderRadius.circular(999),
                  ),
                  child: Text(
                    checkpoint.isCompleted ? 'Đã xong' : 'Đang ở đây',
                    style: TextStyle(
                      color: checkpoint.isCompleted
                          ? AppTheme.accentGreen
                          : AppTheme.secondary,
                      fontSize: 10,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                ),
            ],
          ),
        ),
        if (items.isNotEmpty) ...[
          const SizedBox(height: 8),
          _NestedItemsColumn(
            items: items,
            formatWindow: formatWindow,
            openingPlanItemId: openingPlanItemId,
            onStartItem: onStartItem,
          ),
        ],
      ],
    );
  }

  String _checkpointKindLabel(String kind) {
    return switch (kind.toUpperCase()) {
      'PICKUP' => 'Đón',
      'DROPOFF' => 'Trả',
      'MEAL' => 'Ăn uống',
      _ => 'Địa điểm',
    };
  }
}

class _TrailingItemsGroup extends StatelessWidget {
  const _TrailingItemsGroup({
    required this.items,
    required this.formatWindow,
    required this.onStartItem,
    this.openingPlanItemId,
  });

  final List<GuideTourItineraryItem> items;
  final String Function(GuideTourItineraryItem item) formatWindow;
  final Future<void> Function(GuideTourItineraryItem item) onStartItem;
  final String? openingPlanItemId;

  @override
  Widget build(BuildContext context) {
    return _NestedItemsColumn(
      items: items,
      formatWindow: formatWindow,
      openingPlanItemId: openingPlanItemId,
      onStartItem: onStartItem,
    );
  }
}

class _NestedItemsColumn extends StatelessWidget {
  const _NestedItemsColumn({
    required this.items,
    required this.formatWindow,
    required this.onStartItem,
    this.openingPlanItemId,
  });

  final List<GuideTourItineraryItem> items;
  final String Function(GuideTourItineraryItem item) formatWindow;
  final Future<void> Function(GuideTourItineraryItem item) onStartItem;
  final String? openingPlanItemId;

  @override
  Widget build(BuildContext context) {
    return Column(
      children: [
        for (var i = 0; i < items.length; i++) ...[
          if (i > 0) const SizedBox(height: 8),
          _NestedPlanItemTile(
            item: items[i],
            timeLabel: formatWindow(items[i]),
            opening: openingPlanItemId == items[i].planItemId,
            busy: openingPlanItemId != null,
            onStart: openingPlanItemId != null
                ? null
                : () => onStartItem(items[i]),
          ),
        ],
      ],
    );
  }
}

class _NestedPlanItemTile extends StatelessWidget {
  const _NestedPlanItemTile({
    required this.item,
    required this.timeLabel,
    required this.onStart,
    this.opening = false,
    this.busy = false,
  });

  final GuideTourItineraryItem item;
  final String timeLabel;
  final VoidCallback? onStart;
  final bool opening;
  final bool busy;

  @override
  Widget build(BuildContext context) {
    final isLivestream = item.itemKind.toUpperCase() == 'LIVESTREAM';
    final isAttendance = item.itemKind.toUpperCase() == 'ATTENDANCE';
    final isCompleted = item.completed;
    final inProgress =
        item.executionStatus.toUpperCase() == 'IN_PROGRESS' && !isCompleted;
    final canRetryAttendance = isAttendance && isCompleted;
    // Same plan-item can host another LiveKit session after the previous one ENDED.
    final canRetryLivestream = isLivestream && isCompleted;
    final canRetry = canRetryAttendance || canRetryLivestream;
    final showAction = !isCompleted || canRetry;
    final accent = canRetryLivestream
        ? Colors.deepOrange.shade700
        : isCompleted
        ? AppTheme.accentGreen
        : isLivestream
        ? Colors.red.shade600
        : AppTheme.accentGreen;

    String actionLabel() {
      if (opening) return 'Đang mở…';
      if (canRetryLivestream) return 'Phát sóng lại · lần 2+';
      if (isLivestream && inProgress) return 'Tiếp tục phát sóng';
      if (isLivestream) return 'Bắt đầu phát sóng';
      if (canRetryAttendance) return 'Mở phiên mới';
      if (inProgress) return 'Tiếp tục điểm danh';
      return 'Bắt đầu điểm danh';
    }

    String statusChipLabel() {
      if (canRetryLivestream) return 'Đã phát · mở lại được';
      if (isCompleted) return 'Hoàn thành';
      return item.executionStatusLabel;
    }

    return Container(
      width: double.infinity,
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: AppTheme.surface,
        borderRadius: BorderRadius.circular(10),
        border: Border.all(
          color: isCompleted
              ? AppTheme.accentGreen.withValues(alpha: 0.35)
              : AppTheme.neutral200,
        ),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Icon(
                canRetryLivestream
                    ? Icons.replay_circle_filled_outlined
                    : isCompleted
                    ? Icons.check_circle_outline
                    : isLivestream
                    ? Icons.videocam_outlined
                    : Icons.fact_check_outlined,
                size: 18,
                color: accent,
              ),
              const SizedBox(width: 8),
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
                    const SizedBox(height: 4),
                    Text(
                      timeLabel,
                      style: const TextStyle(
                        color: AppTheme.onSurfaceVariant,
                        fontSize: 12,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                  ],
                ),
              ),
              _StatusChip(
                label: statusChipLabel(),
                color: accent,
              ),
            ],
          ),
          if ((item.vehicleLabel ?? '').isNotEmpty) ...[
            const SizedBox(height: 6),
            Text(
              'Xe: ${item.vehicleLabel}',
              style: const TextStyle(
                color: AppTheme.onSurfaceVariant,
                fontSize: 12,
              ),
            ),
          ],
          const SizedBox(height: 4),
          Row(
            children: [
              Text(
                item.itemKindLabel,
                style: TextStyle(
                  color: accent,
                  fontWeight: FontWeight.w700,
                  fontSize: 11,
                ),
              ),
              if (item.required) ...[
                const SizedBox(width: 8),
                const Text(
                  '· Bắt buộc',
                  style: TextStyle(
                    color: AppTheme.secondary,
                    fontWeight: FontWeight.w700,
                    fontSize: 11,
                  ),
                ),
              ],
            ],
          ),
          if (showAction) ...[
            if (canRetryAttendance) ...[
              const SizedBox(height: 8),
              Text(
                'Có thể mở phiên điểm danh mới để cập nhật hoặc bổ sung.',
                style: TextStyle(
                  color: AppTheme.onSurfaceVariant.withValues(alpha: 0.9),
                  fontSize: 11,
                  height: 1.4,
                ),
              ),
            ],
            if (canRetryLivestream) ...[
              const SizedBox(height: 8),
              Text(
                'Mốc này đã phát sóng xong. Bấm để mở livestream lần tiếp theo '
                '(phiên mới, khác lần trước).',
                style: TextStyle(
                  color: AppTheme.onSurfaceVariant.withValues(alpha: 0.9),
                  fontSize: 11,
                  height: 1.4,
                ),
              ),
            ],
            const SizedBox(height: 10),
            SizedBox(
              width: double.infinity,
              child: canRetry
                  ? OutlinedButton.icon(
                      onPressed: busy ? null : onStart,
                      style: OutlinedButton.styleFrom(
                        minimumSize: const Size.fromHeight(42),
                        padding: const EdgeInsets.symmetric(horizontal: 12),
                        foregroundColor: canRetryLivestream
                            ? Colors.deepOrange.shade700
                            : AppTheme.secondary,
                        side: BorderSide(
                          color: canRetryLivestream
                              ? Colors.deepOrange.shade300
                              : AppTheme.neutral300,
                        ),
                      ),
                      icon: opening
                          ? const SizedBox.square(
                              dimension: 18,
                              child: CircularProgressIndicator(strokeWidth: 2),
                            )
                          : Icon(
                              canRetryLivestream
                                  ? Icons.videocam_outlined
                                  : Icons.replay_rounded,
                              size: 18,
                            ),
                      label: Text(
                        actionLabel(),
                        style: const TextStyle(fontSize: 13),
                      ),
                    )
                  : FilledButton.icon(
                      onPressed: busy ? null : onStart,
                      style: FilledButton.styleFrom(
                        minimumSize: const Size.fromHeight(42),
                        padding: const EdgeInsets.symmetric(horizontal: 12),
                      ),
                      icon: opening
                          ? const SizedBox.square(
                              dimension: 18,
                              child: CircularProgressIndicator(
                                strokeWidth: 2,
                                color: Colors.white,
                              ),
                            )
                          : Icon(
                              isLivestream
                                  ? Icons.play_arrow_rounded
                                  : Icons.fact_check_outlined,
                              size: 18,
                            ),
                      label: Text(
                        actionLabel(),
                        style: const TextStyle(fontSize: 13),
                      ),
                    ),
            ),
          ],
        ],
      ),
    );
  }
}

class _StatusChip extends StatelessWidget {
  const _StatusChip({required this.label, required this.color});

  final String label;
  final Color color;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
      decoration: BoxDecoration(
        color: color.withValues(alpha: 0.12),
        borderRadius: BorderRadius.circular(999),
      ),
      child: Text(
        label,
        style: TextStyle(
          color: color,
          fontSize: 11,
          fontWeight: FontWeight.w700,
        ),
      ),
    );
  }
}

class _MessageCard extends StatelessWidget {
  const _MessageCard({
    required this.icon,
    required this.message,
    this.color,
  });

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
