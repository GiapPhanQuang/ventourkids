import '../models/incident_report_model.dart';

/// Parses `affectedStudents: [{id, displayName}]` from incident API payloads.
Map<String, String> parseAffectedStudentNames(Map<String, dynamic>? raw) {
  if (raw == null) return const {};
  final names = <String, String>{};
  final rows = raw['affectedStudents'];
  if (rows is! List) return names;
  for (final row in rows) {
    if (row is! Map) continue;
    final id = row['id']?.toString().trim() ?? '';
    final name = row['displayName']?.toString().trim() ?? '';
    if (id.isEmpty || name.isEmpty) continue;
    names[id] = name;
  }
  return names;
}

/// Label for an affected student on incident UI.
///
/// Parents cannot load the HDV attendance roster, so the API display name is
/// the source of truth. Roster/snapshot are extras when available.
String resolveIncidentStudentLabel({
  required String studentId,
  Map<String, String> namesFromApi = const {},
  String? rosterFullName,
  String? rosterClassName,
  String? snapshotStudentId,
  String? snapshotStudentName,
}) {
  final apiName = namesFromApi[studentId]?.trim() ?? '';
  if (apiName.isNotEmpty && apiName != 'Không rõ tên') {
    return apiName;
  }
  final rosterName = rosterFullName?.trim() ?? '';
  if (rosterName.isNotEmpty) {
    final className = rosterClassName?.trim();
    if (className != null && className.isNotEmpty) {
      return '$rosterName ($className)';
    }
    return rosterName;
  }
  if (snapshotStudentId == studentId) {
    final snapshotName = snapshotStudentName?.trim() ?? '';
    if (snapshotName.isNotEmpty) return snapshotName;
  }
  if (apiName.isNotEmpty) return apiName;
  return 'Học sinh liên quan';
}

final _namesByModel = Expando<Map<String, String>>();

IncidentReportModel bindAffectedStudentNames(
  IncidentReportModel model,
  Map<String, String> names,
) {
  _namesByModel[model] = names;
  return model;
}

Map<String, String> affectedStudentNamesOf(IncidentReportModel model) {
  return Map<String, String>.unmodifiable(_namesByModel[model] ?? const {});
}
