import '../models/parent_dashboard_api_models.dart';

abstract interface class ParentDashboardRemoteDataSource {
  Future<List<LinkedChildModel>> getLinkedChildren();

  Future<ParentCurrentTourModel?> getCurrentTour({
    required String rosterStudentId,
  });
}
