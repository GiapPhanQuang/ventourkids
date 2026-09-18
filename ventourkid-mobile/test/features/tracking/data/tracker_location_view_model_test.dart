import 'package:flutter_test/flutter_test.dart';
import 'package:ventourkid_mobile/features/tracking/domain/models/tracker_location_view_model.dart';

void main() {
  group('TrackerLocationViewModel', () {
    test('parses guide-phone backend DTO fields', () {
      final model = TrackerLocationViewModel.fromJson({
        'operationVehicleId': 'cccccccc-2000-4000-8000-000000000001',
        'tourGuideId': 'dddddddd-2000-4000-8000-000000000002',
        'guideName': 'Nguyen Van A',
        'targetType': 'TOUR_GUIDE',
        'vehicleLabel': '51A-12345',
        'latitude': 21.028511,
        'longitude': 105.852598,
        'accuracyMeters': 5.0,
        'freshness': 'LIVE',
        'batteryLevel': 85,
        'recordedAt': '2026-07-07T03:00:00Z',
        'lastSeenAgeSeconds': 12,
      });

      expect(model.operationVehicleId, 'cccccccc-2000-4000-8000-000000000001');
      expect(model.tourGuideId, 'dddddddd-2000-4000-8000-000000000002');
      expect(model.guideName, 'Nguyen Van A');
      expect(model.locationKey, 'cccccccc-2000-4000-8000-000000000001');
      expect(model.isGuide, isTrue);
      expect(model.hasLiveSignal, isTrue);
      expect(model.displayTitle, 'Nguyen Van A');
      expect(model.latitude, 21.028511);
      expect(model.longitude, 105.852598);
      expect(model.freshness, 'LIVE');
      expect(model.recordedAt.toUtc(), DateTime.parse('2026-07-07T03:00:00Z'));
    });

    test('keys by tourGuideId when operationVehicleId is absent', () {
      final model = TrackerLocationViewModel.fromJson({
        'tourGuideId': 'guide-only',
        'targetType': 'TOUR_GUIDE',
        'freshness': 'STALE',
        'recordedAt': '2026-07-07T03:00:00Z',
      });
      expect(model.locationKey, 'guide-only');
      expect(model.hasLiveSignal, isFalse);
      expect(model.freshnessLabel, 'Mất tín hiệu');
      expect(model.matchesKey('guide-only'), isTrue);
    });

    test('ENDED freshness is not shown as lost signal', () {
      final model = TrackerLocationViewModel.fromJson({
        'operationVehicleId': 'vehicle-ended',
        'tourGuideId': 'guide-ended',
        'targetType': 'TOUR_GUIDE',
        'freshness': 'ENDED',
        'latitude': 10.76,
        'longitude': 106.66,
        'recordedAt': '2026-07-07T03:00:00Z',
      });
      expect(model.effectiveFreshness, 'ENDED');
      expect(model.hasLiveSignal, isFalse);
      expect(model.freshnessLabel, 'Đã kết thúc theo dõi');
    });

    test('completed snapshot forces ENDED freshness on locations', () {
      final snapshot = TrackingSnapshotViewModel.fromJson({
        'operationStatus': 'COMPLETED',
        'locations': [
          {
            'operationVehicleId': 'vehicle-1',
            'tourGuideId': 'guide-1',
            'guideName': 'Guide',
            'targetType': 'TOUR_GUIDE',
            'latitude': 10.76,
            'longitude': 106.66,
            'freshness': 'LOST',
            'recordedAt': '2026-07-07T03:00:00Z',
          },
        ],
        'checkpoints': [],
        'activeAlerts': [],
      });
      expect(snapshot.operationStatus, 'COMPLETED');
      expect(snapshot.locations.single.freshness, 'ENDED');
      expect(snapshot.locations.single.freshnessLabel, 'Đã kết thúc theo dõi');
    });

    test('ignores legacy student/hardware fields and empty identities', () {
      expect(
        TrackerLocationViewModel.tryParse({
          'assignmentId': 'student-1',
          'targetType': 'SELECTED_STUDENT',
          'signalStatus': 'ONLINE',
          'studentName': 'N***n',
          'locationSource': 'VEHICLE_PROXY',
          'recordedAt': '2026-07-07T03:00:00Z',
        }),
        isNull,
      );

      final checkpoint = TrackingCheckpointViewModel.fromJson({
        'id': 'cp-1',
        'name': 'Điểm A',
        'kind': 'ACTIVITY',
        'sortOrder': 2,
        'latitude': 10.8,
        'longitude': 106.7,
      });
      expect(checkpoint.checkpointType, 'ACTIVITY');
      expect(checkpoint.sequenceNo, 2);

      final snapshot = TrackingSnapshotViewModel.fromJson({
        'locations': [
          {
            'operationVehicleId': 'vehicle-1',
            'tourGuideId': 'guide-1',
            'guideName': 'Guide',
            'targetType': 'TOUR_GUIDE',
            'latitude': 10.76,
            'longitude': 106.66,
            'freshness': 'LIVE',
            'recordedAt': '2026-07-07T03:00:00Z',
          },
          {
            'operationVehicleId': 'vehicle-2',
            'targetType': 'TOUR_GUIDE',
            'freshness': 'UNKNOWN',
          },
          {
            'assignmentId': 'legacy-broken',
            'targetType': 'VEHICLE',
            'signalStatus': 'ONLINE',
          },
        ],
        'checkpoints': [
          {'id': 'cp-1', 'name': 'A', 'kind': 'SCHOOL', 'sortOrder': 0},
        ],
        'activeAlerts': [
          {
            'id': 'a1',
            'alertType': 'OFFLINE',
            'severity': 'WARNING',
            'status': 'OPEN',
            'title': 'Offline',
            'message': 'Mất tín hiệu',
          },
        ],
      });
      expect(snapshot.locations, hasLength(2));
      expect(snapshot.locations.first.isGuide, isTrue);
      expect(snapshot.locations[1].hasCoordinates, isFalse);
    });

    test('keeps a guide row without a location fix', () {
      final model = TrackerLocationViewModel.fromJson({
        'operationVehicleId': 'vehicle-001',
        'targetType': 'TOUR_GUIDE',
        'freshness': 'UNKNOWN',
        'recordedAt': '2026-07-07T03:00:00Z',
      });
      expect(model.hasCoordinates, isFalse);
      expect(
        TrackerLocationViewModel.tryParse({
          'operationVehicleId': 'vehicle-001',
          'targetType': 'TOUR_GUIDE',
          'freshness': 'UNKNOWN',
        }),
        isNotNull,
      );
    });

    test('merges realtime payloads keyed by operationVehicleId', () {
      final base = TrackerLocationViewModel.fromJson({
        'operationVehicleId': 'vehicle-1',
        'tourGuideId': 'guide-1',
        'guideName': 'Guide',
        'targetType': 'TOUR_GUIDE',
        'freshness': 'STALE',
        'recordedAt': '2026-07-07T03:00:00Z',
      });
      final merged = base.mergeRealtime({
        'operationVehicleId': 'vehicle-1',
        'latitude': 10.1,
        'longitude': 106.2,
        'batteryLevel': 70,
        'recordedAt': '2026-07-07T03:05:00Z',
      });
      expect(merged.hasLiveSignal, isTrue);
      expect(merged.batteryLevel, 70);
      expect(merged.guideName, 'Guide');
    });
  });

  group('checkpointsForVehicle', () {
    test('uses the selected vehicle arrival, not the other bus', () {
      final checkpoints = [
        TrackingCheckpointViewModel.fromJson({
          'id': 'pickup',
          'name': 'Đón',
          'kind': 'PICKUP',
          'sortOrder': 0,
          'progressStatus': 'COMPLETED',
          'vehicleArrivals': [
            {
              'operationVehicleId': 'bus-a',
              'progressStatus': 'COMPLETED',
              'completedAt': '2026-09-07T01:00:00Z',
            },
            {
              'operationVehicleId': 'bus-b',
              'progressStatus': 'ARRIVED',
              'arrivedAt': '2026-09-07T01:10:00Z',
            },
          ],
        }),
        TrackingCheckpointViewModel.fromJson({
          'id': 'museum',
          'name': 'Bảo tàng',
          'kind': 'NORMAL',
          'sortOrder': 1,
          'progressStatus': 'CURRENT',
          'vehicleArrivals': [],
        }),
      ];

      final forB = checkpointsForVehicle(checkpoints, 'bus-b');
      expect(forB[0].locationStatus, 'ARRIVED');
      expect(forB[1].locationStatus, 'PENDING');
    });
  });
}
