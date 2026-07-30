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

  Future<void> _startItineraryItem(
    GuideTourItinerary itinerary,
    GuideTourItineraryItem item,
  ) async {
    final isLivestream = item.itemKind.toUpperCase() == 'LIVESTREAM';
    if (isLivestream) {
      await context.push(
        Uri(
          path: '/livestream/setup',
          queryParameters: {
            'tourId': widget.tourId,
            'planItemId': item.planItemId,
            'fromItinerary': 'true',
          },
        ).toString(),
      );
    } else {
      final vehicleId = (item.operationVehicleId?.isNotEmpty ?? false)
          ? item.operationVehicleId!
          : (itinerary.vehicles.isNotEmpty ? itinerary.vehicles.first.id : '');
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
  }

  List<Widget> _buildActivityContent(
    GuideTourItinerary itinerary,
    GuideItineraryActivityNode activity,
  ) {
    final children = <Widget>[];
    for (var i = 0; i < activity.checkpoints.length; i++) {
      final checkpoint = activity.checkpoints[i];
      final isLast = i == activity.checkpoints.length - 1;
      children.add(_CheckpointContextCard(checkpoint: checkpoint));
      if (!isLast) {
        for (final item in itemsForAnchor(checkpoint.id, itinerary.items)) {
          children
            ..add(const SizedBox(height: 10))
            ..add(
              _ItineraryTimelineTile(
                item: item,
                timeLabel: _formatWindow(item),
                onStart: item.completed
                    ? null
                    : () => _startItineraryItem(itinerary, item),
              ),
            );
        }
      }
      children.add(const SizedBox(height: 10));
    }

    for (final item in livestreamForActivity(
      activity.activityId,
      activity.checkpoints.map((cp) => cp.id).toList(),
      itinerary.items,
    )) {
      children
        ..add(
          _ItineraryTimelineTile(
            item: item,
            timeLabel: _formatWindow(item),
            onStart: item.completed
                ? null
                : () => _startItineraryItem(itinerary, item),
          ),
        )
        ..add(const SizedBox(height: 10));
    }

    if (activity.checkpoints.isNotEmpty) {
      for (final item in itemsForAnchor(
        activity.checkpoints.last.id,
        itinerary.items,
      ).where((entry) => entry.itemKind.toUpperCase() == 'ATTENDANCE')) {
        children
          ..add(
            _ItineraryTimelineTile(
              item: item,
              timeLabel: _formatWindow(item),
              onStart: item.completed
                  ? null
                  : () => _startItineraryItem(itinerary, item),
            ),
          )
          ..add(const SizedBox(height: 10));
      }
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
                  for (final node in tree) ...[
                    if (node is GuideItineraryTerminalNode) ...[
                      _CheckpointContextCard(checkpoint: node.checkpoint),
                      for (final item in node.afterItems) ...[
                        const SizedBox(height: 10),
                        _ItineraryTimelineTile(
                          item: item,
                          timeLabel: _formatWindow(item),
                          onStart: item.completed
                              ? null
                              : () => _startItineraryItem(itinerary, item),
                        ),
                      ],
                      const SizedBox(height: 16),
                    ],
                    if (node is GuideItineraryDestinationNode) ...[
                      _DestinationHeader(
                        destinationName: node.destinationName,
                        activityCount: node.activities.length,
                      ),
                      const SizedBox(height: 10),
                      for (final activity in node.activities) ...[
                        _ActivitySection(
                          activityName: activity.activityName,
                          child: Column(
                            children: _buildActivityContent(itinerary, activity),
                          ),
                        ),
                        const SizedBox(height: 12),
                      ],
                      const SizedBox(height: 4),
                    ],
                  ],
                ],
              ),
      ),
    );
  }
}

class _DestinationHeader extends StatelessWidget {
  const _DestinationHeader({
    required this.destinationName,
    required this.activityCount,
  });

  final String destinationName;
  final int activityCount;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
      decoration: BoxDecoration(
        color: AppTheme.surface,
        borderRadius: BorderRadius.circular(14),
        border: Border.all(color: AppTheme.neutral200),
      ),
      child: Row(
        children: [
          const Icon(Icons.place_outlined, size: 18, color: AppTheme.secondary),
          const SizedBox(width: 8),
          Expanded(
            child: Text(
              destinationName,
              style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 15),
            ),
          ),
          Text(
            '$activityCount hoạt động',
            style: const TextStyle(
              color: AppTheme.onSurfaceVariant,
              fontSize: 12,
            ),
          ),
        ],
      ),
    );
  }
}

class _ActivitySection extends StatelessWidget {
  const _ActivitySection({
    required this.activityName,
    required this.child,
  });

  final String activityName;
  final Widget child;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.fromLTRB(12, 12, 12, 4),
      decoration: BoxDecoration(
        color: AppTheme.surface,
        borderRadius: BorderRadius.circular(14),
        border: Border.all(color: AppTheme.neutral200),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            'Hoạt động · $activityName',
            style: const TextStyle(
              color: AppTheme.onSurfaceVariant,
              fontWeight: FontWeight.w700,
              fontSize: 12,
              letterSpacing: 0.3,
            ),
          ),
          const SizedBox(height: 10),
          child,
        ],
      ),
    );
  }
}

class _CheckpointContextCard extends StatelessWidget {
  const _CheckpointContextCard({required this.checkpoint});

  final GuideTourItineraryCheckpoint checkpoint;

  @override
  Widget build(BuildContext context) {
    final time = checkpoint.plannedStart == null
        ? null
        : DateFormat('HH:mm').format(checkpoint.plannedStart!.toLocal());

    return Container(
      width: double.infinity,
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: AppTheme.surfaceContainerHigh,
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: AppTheme.neutral200),
      ),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          const Icon(Icons.flag_outlined, size: 18, color: AppTheme.secondary),
          const SizedBox(width: 10),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  checkpoint.name,
                  style: const TextStyle(fontWeight: FontWeight.w700),
                ),
                const SizedBox(height: 4),
                Text(
                  [
                    if (time != null) time,
                    _checkpointKindLabel(checkpoint.kind),
                  ].join(' · '),
                  style: const TextStyle(
                    color: AppTheme.onSurfaceVariant,
                    fontSize: 12,
                  ),
                ),
              ],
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

class _ItineraryTimelineTile extends StatelessWidget {
  const _ItineraryTimelineTile({
    required this.item,
    required this.timeLabel,
    required this.onStart,
  });

  final GuideTourItineraryItem item;
  final String timeLabel;
  final VoidCallback? onStart;

  @override
  Widget build(BuildContext context) {
    final isLivestream = item.itemKind.toUpperCase() == 'LIVESTREAM';
    final isCompleted = item.completed;
    final accent = isCompleted
        ? AppTheme.accentGreen
        : isLivestream
        ? Colors.red.shade600
        : AppTheme.accentGreen;

    return Container(
      decoration: BoxDecoration(
        color: AppTheme.surface,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(
          color: isCompleted ? AppTheme.accentGreen.withValues(alpha: 0.35) : AppTheme.neutral200,
        ),
      ),
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Container(
              width: 40,
              height: 40,
              decoration: BoxDecoration(
                color: accent.withValues(alpha: 0.12),
                shape: BoxShape.circle,
              ),
              child: Icon(
                isCompleted
                    ? Icons.check_rounded
                    : isLivestream
                    ? Icons.videocam_outlined
                    : Icons.fact_check_outlined,
                color: accent,
                size: 20,
              ),
            ),
            const SizedBox(width: 12),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    children: [
                      Expanded(
                        child: Text(
                          item.title,
                          style: const TextStyle(
                            fontWeight: FontWeight.w800,
                            fontSize: 15,
                          ),
                        ),
                      ),
                      _StatusChip(
                        label: isCompleted
                            ? 'Hoàn thành'
                            : item.executionStatusLabel,
                        color: accent,
                      ),
                    ],
                  ),
                  const SizedBox(height: 6),
                  Text(
                    timeLabel,
                    style: const TextStyle(
                      color: AppTheme.onSurfaceVariant,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                  if ((item.vehicleLabel ?? '').isNotEmpty) ...[
                    const SizedBox(height: 4),
                    Text(
                      'Xe: ${item.vehicleLabel}',
                      style: const TextStyle(color: AppTheme.onSurfaceVariant),
                    ),
                  ],
                  const SizedBox(height: 4),
                  Text(
                    item.itemKindLabel,
                    style: TextStyle(
                      color: accent,
                      fontWeight: FontWeight.w700,
                      fontSize: 12,
                    ),
                  ),
                  if (item.required) ...[
                    const SizedBox(height: 8),
                    const Text(
                      'Bắt buộc',
                      style: TextStyle(
                        color: AppTheme.secondary,
                        fontWeight: FontWeight.w700,
                        fontSize: 12,
                      ),
                    ),
                  ],
                  if (!isCompleted) ...[
                    const SizedBox(height: 12),
                    SizedBox(
                      width: double.infinity,
                      child: FilledButton.icon(
                        onPressed: onStart,
                        icon: Icon(
                          isLivestream
                              ? Icons.play_arrow_rounded
                              : Icons.fact_check_outlined,
                        ),
                        label: Text(
                          isLivestream
                              ? 'Bắt đầu phát sóng'
                              : 'Bắt đầu điểm danh',
                        ),
                      ),
                    ),
                  ],
                ],
              ),
            ),
          ],
        ),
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
