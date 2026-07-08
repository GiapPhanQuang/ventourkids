import 'package:flutter_test/flutter_test.dart';
import 'package:ventourkid_mobile/features/tracking/domain/models/tracker_location_view_model.dart';

void main() {
  group('TrackerLocationViewModel', () {
    test('parses production backend DTO fields', () {
      final model = TrackerLocationViewModel.fromJson({
        'assignmentId': 'cccccccc-2000-4000-8000-000000000001',
        'targetType': 'VEHICLE',
        'targetId': null,
        'deviceId': null,
        'latitude': 21.028511,
        'longitude': 105.852598,
        'accuracyMeters': 5.0,
        'trackerState': 'ACTIVE',
        'batteryLevel': 85,
        'signalQuality': 90,
        'sourceType': 'GPS',
        'recordedAt': '2026-07-07T03:00:00Z',
        'lastSeenAgeSeconds': 12,
      });

      expect(model.latitude, 21.028511);
      expect(model.longitude, 105.852598);
      expect(model.trackerState, 'ACTIVE');
      expect(model.deviceId, isNull);
      expect(model.recordedAt.toUtc(), DateTime.parse('2026-07-07T03:00:00Z'));
    });

    test('rejects missing coordinates', () {
      expect(
        () => TrackerLocationViewModel.fromJson({
          'assignmentId': 'assignment-001',
          'trackerState': 'ACTIVE',
          'recordedAt': '2026-07-07T03:00:00Z',
        }),
        throwsFormatException,
      );
    });
  });
}
