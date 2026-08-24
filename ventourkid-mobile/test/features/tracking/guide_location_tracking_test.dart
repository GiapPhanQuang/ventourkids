import 'package:flutter_test/flutter_test.dart';
import 'package:ventourkid_mobile/features/attendance/domain/entities/offline_attendance.dart';
import 'package:ventourkid_mobile/features/tracking/data/services/guide_location_tracking_service.dart';

void main() {
  AttendanceTour tour({
    required String id,
    required String status,
    DateTime? date,
    String? planStatus,
  }) {
    return AttendanceTour(
      tourId: id,
      tourName: id,
      status: status,
      rosterCount: 10,
      tourDate: date,
      operationPlanStatus: planStatus,
    );
  }

  test('liveTourIdsForGuideTracking skips completed and future prep tours', () {
    final today = DateTime.now();
    final tomorrow = today.add(const Duration(days: 1));
    final ids = liveTourIdsForGuideTracking([
      tour(id: 'done', status: 'COMPLETED'),
      tour(id: 'later', status: 'READY', date: tomorrow, planStatus: 'READY'),
      tour(id: 'running', status: 'IN_PROGRESS', date: today),
    ]);

    expect(ids, ['running']);
  });
}
