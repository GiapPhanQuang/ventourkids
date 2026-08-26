import 'package:flutter_test/flutter_test.dart';
import 'package:ventourkid_mobile/features/tracking/domain/guide_gps_gate.dart';

void main() {
  final now = DateTime.utc(2026, 8, 26, 12);

  test('blocks when location service is off — no override', () {
    final result = classifyGuideGps(
      serviceEnabled: false,
      permission: GuideGpsPermission.granted,
      lastFixAt: now,
      now: now,
    );
    expect(result.kind, GuideGpsGateKind.blockedServiceOff);
  });

  test('blocks when permission denied — no override', () {
    final result = classifyGuideGps(
      serviceEnabled: true,
      permission: GuideGpsPermission.deniedForever,
      lastFixAt: now,
      now: now,
    );
    expect(result.kind, GuideGpsGateKind.blockedPermission);
  });

  test('allows a fresh fix within 90s', () {
    final result = classifyGuideGps(
      serviceEnabled: true,
      permission: GuideGpsPermission.granted,
      lastFixAt: now.subtract(const Duration(seconds: 90)),
      now: now,
    );
    expect(result.kind, GuideGpsGateKind.allow);
  });

  test('needs override when GPS is on but lock is stale', () {
    final result = classifyGuideGps(
      serviceEnabled: true,
      permission: GuideGpsPermission.granted,
      lastFixAt: now.subtract(const Duration(seconds: 91)),
      now: now,
    );
    expect(result.kind, GuideGpsGateKind.needsOverride);
  });

  test('needs override when GPS is on but never locked', () {
    final result = classifyGuideGps(
      serviceEnabled: true,
      permission: GuideGpsPermission.granted,
      lastFixAt: null,
      now: now,
    );
    expect(result.kind, GuideGpsGateKind.needsOverride);
  });
}
