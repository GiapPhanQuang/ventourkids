import 'package:flutter_test/flutter_test.dart';
import 'package:ventourkid_mobile/features/attendance/domain/entities/offline_attendance.dart';

void main() {
  test('GuideTourItineraryCheckpoint parses ARRIVED status and arrivedAt', () {
    final checkpoint = GuideTourItineraryCheckpoint.fromJson({
      'id': 'cp-1',
      'sortOrder': 1,
      'kind': 'NORMAL',
      'name': 'Điểm tham quan',
      'progressStatus': 'ARRIVED',
      'arrivedAt': '2026-08-06T07:30:00Z',
    });

    expect(checkpoint.isArrived, isTrue);
    expect(checkpoint.isCurrent, isFalse);
    expect(checkpoint.canComplete, isTrue);
    expect(checkpoint.arrivedAt, isNotNull);
    expect(checkpoint.needsActivityAck, isTrue);
    expect(checkpoint.activityDone, isFalse);
  });

  test('GuideTourItineraryCheckpoint parses activityDone and skips pickup ack', () {
    final destination = GuideTourItineraryCheckpoint.fromJson({
      'id': 'cp-2',
      'sortOrder': 2,
      'kind': 'NORMAL',
      'name': 'Tham quan',
      'progressStatus': 'ARRIVED',
      'activityDone': true,
    });
    final pickup = GuideTourItineraryCheckpoint.fromJson({
      'id': 'cp-1',
      'sortOrder': 1,
      'kind': 'PICKUP',
      'name': 'Trường',
      'progressStatus': 'ARRIVED',
    });

    expect(destination.needsActivityAck, isTrue);
    expect(destination.activityDone, isTrue);
    expect(pickup.needsActivityAck, isFalse);
    expect(pickup.activityDone, isFalse);
  });

  test('isCheckpointOperable allows later stop at the same destination', () {
    GuideTourItineraryCheckpoint checkpoint({
      required String id,
      required int sortOrder,
      required String status,
    }) {
      return GuideTourItineraryCheckpoint(
        id: id,
        sortOrder: sortOrder,
        kind: 'NORMAL',
        name: id,
        destinationId: 'dest-fpt',
        destinationName: 'FPT Software',
        progressStatus: status,
      );
    }

    final itinerary = GuideTourItinerary(
      tourId: 'tour-1',
      myVehicleIds: const ['v1'],
      vehicles: const [],
      checkpoints: [
        checkpoint(id: 'visit', sortOrder: 2, status: 'ARRIVED'),
        checkpoint(id: 'lunch', sortOrder: 3, status: 'PENDING'),
      ],
      items: const [],
      currentCheckpointId: 'visit',
      currentCheckpointName: 'visit',
    );

    expect(itinerary.isCheckpointOperable('visit'), isTrue);
    expect(itinerary.isCheckpointOperable('lunch'), isTrue);
  });
}
