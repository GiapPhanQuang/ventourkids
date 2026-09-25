import '../entities/parent_dashboard.dart';

abstract interface class ParentDashboardRepository {
  Future<ParentDashboardData> getDashboard({
    String? selectedRosterStudentId,
    String? selectedTourId,
  });

  /// Parent updates the shared medical note and danger level for a linked child.
  Future<void> updateMedicalNote({
    required String rosterStudentId,
    required String? note,
    required String severity,
  });
}
