import 'package:flutter_test/flutter_test.dart';
import 'package:ventourkid_mobile/features/attendance/domain/entities/offline_attendance.dart';
import 'package:ventourkid_mobile/features/guide/presentation/utils/guide_itinerary_now_bar.dart';

GuideTourItineraryCheckpoint _cp({
  required String id,
  required int sortOrder,
  required String status,
  String kind = 'NORMAL',
  String? destinationId,
  bool activityDone = false,
}) {
  return GuideTourItineraryCheckpoint(
    id: id,
    sortOrder: sortOrder,
    kind: kind,
    name: id,
    destinationId: destinationId,
    progressStatus: status,
    activityDone: activityDone,
  );
}

GuideTourItineraryItem _item({
  required String planItemId,
  required String checkpointId,
  required String kind,
  bool completed = false,
  String? legType,
}) {
  return GuideTourItineraryItem(
    planItemId: planItemId,
    itemKind: kind,
    title: planItemId,
    sortOrder: 0,
    required: true,
    executionStatus: completed ? 'COMPLETED' : 'NOT_STARTED',
    completed: completed,
    checkpointId: checkpointId,
    legType: legType,
  );
}

void main() {
  group('resolveNowBarAction', () {
    test('returns none without current checkpoint', () {
      final itinerary = GuideTourItinerary(
        tourId: 't1',
        myVehicleIds: const ['v1'],
        vehicles: const [],
        checkpoints: [_cp(id: 'a', sortOrder: 1, status: 'PENDING')],
        items: const [],
      );
      final action = resolveNowBarAction(
        itinerary: itinerary,
        operationsLocked: false,
      );
      expect(action.kind, NowBarActionKind.none);
    });

    test('returns viewOnly when operations locked', () {
      final itinerary = GuideTourItinerary(
        tourId: 't1',
        myVehicleIds: const ['v1'],
        vehicles: const [],
        checkpoints: [_cp(id: 'a', sortOrder: 1, status: 'CURRENT')],
        items: const [],
        currentCheckpointId: 'a',
        currentCheckpointName: 'a',
      );
      final action = resolveNowBarAction(
        itinerary: itinerary,
        operationsLocked: true,
      );
      expect(action.kind, NowBarActionKind.viewOnly);
    });

    test('returns confirmArrival when current is not arrived', () {
      final itinerary = GuideTourItinerary(
        tourId: 't1',
        myVehicleIds: const ['v1'],
        vehicles: const [],
        checkpoints: [_cp(id: 'a', sortOrder: 1, status: 'CURRENT')],
        items: [
          _item(
            planItemId: 'att-1',
            checkpointId: 'a',
            kind: 'ATTENDANCE',
            legType: 'BOARDING',
          ),
        ],
        currentCheckpointId: 'a',
        currentCheckpointName: 'a',
      );
      final action = resolveNowBarAction(
        itinerary: itinerary,
        operationsLocked: false,
      );
      expect(action.kind, NowBarActionKind.confirmArrival);
    });

    test('returns startRemainingWork when arrived with open attendance', () {
      final itinerary = GuideTourItinerary(
        tourId: 't1',
        myVehicleIds: const ['v1'],
        vehicles: const [],
        checkpoints: [_cp(id: 'a', sortOrder: 1, status: 'ARRIVED')],
        items: [
          _item(
            planItemId: 'att-1',
            checkpointId: 'a',
            kind: 'ATTENDANCE',
            legType: 'BOARDING',
          ),
          _item(
            planItemId: 'hc-1',
            checkpointId: 'a',
            kind: 'ACTUAL_HEADCOUNT',
          ),
        ],
        currentCheckpointId: 'a',
        currentCheckpointName: 'a',
      );
      final action = resolveNowBarAction(
        itinerary: itinerary,
        operationsLocked: false,
      );
      expect(action.kind, NowBarActionKind.startRemainingWork);
      expect(action.remainingCount, 2);
      expect(action.firstRemainingItem?.planItemId, 'att-1');
    });

    test('returns markActivityDone when arrived, ops done, catalog activity open', () {
      final itinerary = GuideTourItinerary(
        tourId: 't1',
        myVehicleIds: const ['v1'],
        vehicles: const [],
        checkpoints: [_cp(id: 'a', sortOrder: 1, status: 'ARRIVED')],
        items: [
          _item(
            planItemId: 'att-1',
            checkpointId: 'a',
            kind: 'ATTENDANCE',
            completed: true,
            legType: 'BOARDING',
          ),
        ],
        currentCheckpointId: 'a',
        currentCheckpointName: 'a',
      );
      final action = resolveNowBarAction(
        itinerary: itinerary,
        operationsLocked: false,
      );
      expect(action.kind, NowBarActionKind.markActivityDone);
    });

    test('returns completeCheckpoint when arrived and all work including activity done', () {
      final itinerary = GuideTourItinerary(
        tourId: 't1',
        myVehicleIds: const ['v1'],
        vehicles: const [],
        checkpoints: [
          _cp(id: 'a', sortOrder: 1, status: 'ARRIVED', activityDone: true),
        ],
        items: [
          _item(
            planItemId: 'att-1',
            checkpointId: 'a',
            kind: 'ATTENDANCE',
            completed: true,
            legType: 'BOARDING',
          ),
        ],
        currentCheckpointId: 'a',
        currentCheckpointName: 'a',
      );
      final action = resolveNowBarAction(
        itinerary: itinerary,
        operationsLocked: false,
      );
      expect(action.kind, NowBarActionKind.completeCheckpoint);
    });

    test('returns completeCheckpoint on pickup when attendance is done', () {
      final itinerary = GuideTourItinerary(
        tourId: 't1',
        myVehicleIds: const ['v1'],
        vehicles: const [],
        checkpoints: [
          _cp(id: 'a', sortOrder: 1, status: 'ARRIVED', kind: 'PICKUP'),
        ],
        items: [
          _item(
            planItemId: 'att-1',
            checkpointId: 'a',
            kind: 'ATTENDANCE',
            completed: true,
            legType: 'BOARDING',
          ),
        ],
        currentCheckpointId: 'a',
        currentCheckpointName: 'a',
      );
      final action = resolveNowBarAction(
        itinerary: itinerary,
        operationsLocked: false,
      );
      expect(action.kind, NowBarActionKind.completeCheckpoint);
    });
  });

  group('progress helpers', () {
    test('counts completed checkpoints and remaining work', () {
      final itinerary = GuideTourItinerary(
        tourId: 't1',
        myVehicleIds: const ['v1'],
        vehicles: const [],
        checkpoints: [
          _cp(id: 'a', sortOrder: 1, status: 'COMPLETED'),
          _cp(id: 'b', sortOrder: 2, status: 'ARRIVED'),
          _cp(id: 'c', sortOrder: 3, status: 'PENDING'),
        ],
        items: [
          _item(
            planItemId: 'att-b',
            checkpointId: 'b',
            kind: 'ATTENDANCE',
            legType: 'ALIGHTING',
          ),
          _item(
            planItemId: 'att-b2',
            checkpointId: 'b',
            kind: 'ATTENDANCE',
            completed: true,
            legType: 'BOARDING',
          ),
        ],
        currentCheckpointId: 'b',
        currentCheckpointName: 'b',
      );

      expect(countCompletedCheckpoints(itinerary), 1);
      expect(countRemainingWorkAtCurrent(itinerary), 2);
    });
  });
}
