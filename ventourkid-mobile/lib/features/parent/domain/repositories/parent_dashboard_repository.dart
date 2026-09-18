import '../entities/parent_dashboard.dart';

abstract interface class ParentDashboardRepository {
  Future<ParentDashboardData> getDashboard({
    String? selectedRosterStudentId,
    String? selectedTourId,
  });

  /// Parent updates the shared medical note for a linked child. Null/blank clears it.
  Future<void> updateMedicalNote({
    required String rosterStudentId,
    required String? note,
  });
}
