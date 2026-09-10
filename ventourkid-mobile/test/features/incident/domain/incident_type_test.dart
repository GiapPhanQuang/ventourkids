import 'package:flutter_test/flutter_test.dart';
import 'package:ventourkid_mobile/features/incident/domain/entities/incident_severity.dart';
import 'package:ventourkid_mobile/features/incident/domain/entities/incident_type.dart';

void main() {
  test('toJson emits backend enum names', () {
    expect(IncidentType.propertyDamage.toJson(), 'PROPERTY_DAMAGE');
    expect(IncidentType.lostStudent.toJson(), 'LOST_STUDENT');
    expect(IncidentType.medical.toJson(), 'MEDICAL');
  });

  test('fromJson accepts backend enum names', () {
    expect(IncidentType.fromJson('PROPERTY_DAMAGE'), IncidentType.propertyDamage);
    expect(IncidentType.fromJson('LOST_STUDENT'), IncidentType.lostStudent);
  });

  test('creatableTypes excludes lostStudent', () {
    expect(IncidentType.creatableTypes, isNot(contains(IncidentType.lostStudent)));
    expect(IncidentType.creatableTypes, containsAll([
      IncidentType.medical,
      IncidentType.behavioral,
      IncidentType.injury,
      IncidentType.delay,
      IncidentType.propertyDamage,
      IncidentType.other,
    ]));
  });

  test('selectableOnCreate excludes critical', () {
    expect(
      IncidentSeverity.selectableOnCreate,
      equals([
        IncidentSeverity.low,
        IncidentSeverity.medium,
        IncidentSeverity.high,
      ]),
    );
  });

  test('defaultForType maps severity by incident type', () {
    expect(IncidentSeverity.defaultForType(IncidentType.medical), IncidentSeverity.high);
    expect(IncidentSeverity.defaultForType(IncidentType.injury), IncidentSeverity.high);
    expect(IncidentSeverity.defaultForType(IncidentType.behavioral), IncidentSeverity.medium);
    expect(
      IncidentSeverity.defaultForType(IncidentType.propertyDamage),
      IncidentSeverity.medium,
    );
    expect(IncidentSeverity.defaultForType(IncidentType.delay), IncidentSeverity.low);
    expect(IncidentSeverity.defaultForType(IncidentType.other), IncidentSeverity.low);
  });
}
