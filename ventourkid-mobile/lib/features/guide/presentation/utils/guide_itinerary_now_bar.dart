import '../../../attendance/domain/entities/offline_attendance.dart';
import 'guide_itinerary_tree.dart';

enum NowBarActionKind {
  viewOnly,
  confirmArrival,
  startRemainingWork,
  markActivityDone,
  completeCheckpoint,
  none,
}

class NowBarAction {
  const NowBarAction({
    required this.kind,
    this.remainingCount = 0,
    this.firstRemainingItem,
  });

  final NowBarActionKind kind;
  final int remainingCount;
  final GuideTourItineraryItem? firstRemainingItem;
}

/// Work items that block / drive the "now" CTA at a stop (attendance + headcount).
bool isNowBarWorkItem(GuideTourItineraryItem item) {
  return item.isAttendance || item.isActualHeadcount;
}

List<GuideTourItineraryItem> remainingWorkItemsAtCheckpoint(
  GuideTourItinerary itinerary,
  String? checkpointId,
) {
  if (checkpointId == null || checkpointId.isEmpty) return const [];
  return itemsForAnchor(checkpointId, itinerary.items)
      .where((item) => isNowBarWorkItem(item) && !item.completed)
      .toList(growable: false);
}

int countCompletedCheckpoints(GuideTourItinerary itinerary) {
  return itinerary.checkpoints.where((c) => itinerary.isCheckpointCompleted(c.id)).length;
}

int countRemainingWorkAtCurrent(GuideTourItinerary itinerary) {
  final currentId = itinerary.currentCheckpointId;
  var remaining = remainingWorkItemsAtCheckpoint(itinerary, currentId).length;
  final current = itinerary.checkpointById(currentId);
  if (current != null && current.needsActivityAck && !current.activityDone) {
    remaining++;
  }
  return remaining;
}

NowBarAction resolveNowBarAction({
  required GuideTourItinerary itinerary,
  required bool operationsLocked,
}) {
  final currentId = itinerary.currentCheckpointId;
  if (currentId == null || currentId.isEmpty) {
    return const NowBarAction(kind: NowBarActionKind.none);
  }
  if (operationsLocked) {
    return const NowBarAction(kind: NowBarActionKind.viewOnly);
  }

  final current = itinerary.checkpointById(currentId);
  if (current == null) {
    return const NowBarAction(kind: NowBarActionKind.none);
  }

  if (!current.isArrived) {
    return const NowBarAction(kind: NowBarActionKind.confirmArrival);
  }

  final remaining = remainingWorkItemsAtCheckpoint(itinerary, currentId);
  if (remaining.isNotEmpty) {
    return NowBarAction(
      kind: NowBarActionKind.startRemainingWork,
      remainingCount: remaining.length,
      firstRemainingItem: remaining.first,
    );
  }

  if (current.needsActivityAck && !current.activityDone) {
    return const NowBarAction(kind: NowBarActionKind.markActivityDone);
  }

  return const NowBarAction(kind: NowBarActionKind.completeCheckpoint);
}
