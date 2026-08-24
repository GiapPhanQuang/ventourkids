import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../domain/repositories/parent_dashboard_repository.dart';
import 'parent_dashboard_view_state.dart';

class ParentDashboardViewModel extends StateNotifier<ParentDashboardViewState> {
  ParentDashboardViewModel(this._repository)
    : super(const ParentDashboardViewState());

  final ParentDashboardRepository _repository;
  int _loadEpoch = 0;

  Future<void> load({
    String? selectedRosterStudentId,
    String? selectedTourId,
  }) async {
    final epoch = ++_loadEpoch;
    state = ParentDashboardViewState(data: state.data, isLoading: true);
    try {
      final dashboard = await _repository.getDashboard(
        selectedRosterStudentId: selectedRosterStudentId,
        selectedTourId: selectedTourId,
      );
      if (epoch != _loadEpoch) return;
      state = ParentDashboardViewState(data: dashboard);
    } on Object {
      if (epoch != _loadEpoch) return;
      state = const ParentDashboardViewState(
        errorMessage: 'Không thể tải bảng điều khiển.',
      );
    }
  }

  Future<void> selectChild(String rosterStudentId) {
    return load(selectedRosterStudentId: rosterStudentId);
  }

  /// Parent saves the shared medical note, then reloads the selected child so the
  /// dashboard reflects the new value. Rethrows so the caller can surface a snackbar.
  Future<void> updateMedicalNote(String rosterStudentId, String? note) async {
    await _repository.updateMedicalNote(
      rosterStudentId: rosterStudentId,
      note: note,
    );
    await load(selectedRosterStudentId: rosterStudentId);
  }

  Future<void> selectTour(String tourId) {
    final rosterId = state.data?.child?.rosterStudentId;
    return load(
      selectedRosterStudentId: rosterId,
      selectedTourId: tourId,
    );
  }
}
