import 'package:flutter_test/flutter_test.dart';
import 'package:ventourkid_mobile/features/notification/presentation/notification_tap_path.dart';

void main() {
  test('parent tapping tour-started itinerary path opens parent dashboard', () {
    expect(
      resolveNotificationTapPath(
        role: 'PARENT',
        mobileActionPath: '/guide/itinerary?tourId=plan-1',
        tourId: 'plan-1',
      ),
      '/parent/dashboard?tourId=plan-1',
    );
  });

  test('parent fallback with tourId still avoids guide itinerary', () {
    expect(
      resolveNotificationTapPath(
        role: 'PARENT',
        mobileActionPath: null,
        tourId: 'plan-2',
      ),
      '/parent/dashboard?tourId=plan-2',
    );
  });

  test('parent keeps incident and tracking destinations', () {
    expect(
      resolveNotificationTapPath(
        role: 'PARENT',
        mobileActionPath: '/incident/abc',
        tourId: 'plan-1',
      ),
      '/incident/abc?readOnly=true',
    );
    expect(
      resolveNotificationTapPath(
        role: 'PARENT',
        mobileActionPath: '/tracking/plan-1',
        tourId: 'plan-1',
      ),
      '/tracking/plan-1',
    );
  });

  test('parent incident path preserves query and forces readOnly', () {
    expect(
      resolveNotificationTapPath(
        role: 'PARENT',
        mobileActionPath: '/incident/abc?tourId=plan-1',
        tourId: 'plan-1',
      ),
      '/incident/abc?tourId=plan-1&readOnly=true',
    );
  });

  test('parent rewrites web tracking query to mobile tracking route', () {
    expect(
      resolveNotificationTapPath(
        role: 'PARENT',
        mobileActionPath: '/tracking?operationPlanId=plan-1',
        tourId: 'plan-1',
      ),
      '/tracking/plan-1',
    );
  });

  test('guide keeps itinerary path for tour started', () {
    expect(
      resolveNotificationTapPath(
        role: 'TOUR_GUIDE',
        mobileActionPath: '/guide/itinerary?tourId=plan-1',
        tourId: 'plan-1',
      ),
      '/guide/itinerary?tourId=plan-1',
    );
  });

  test('guide falls back to itinerary when only tourId is present', () {
    expect(
      resolveNotificationTapPath(
        role: 'TOUR_GUIDE',
        mobileActionPath: null,
        tourId: 'plan-3',
      ),
      '/guide/itinerary?tourId=plan-3',
    );
  });
}
