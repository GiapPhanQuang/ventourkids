import '../../../../core/network/dio_client.dart';
import '../models/parent_dashboard_api_models.dart';
import 'parent_dashboard_remote_data_source.dart';

class ParentDashboardRemoteDataSourceImpl
    implements ParentDashboardRemoteDataSource {
  ParentDashboardRemoteDataSourceImpl(this._dio);

  final DioClient _dio;

  @override
  Future<List<LinkedChildModel>> getLinkedChildren() async {
    final response = await _dio.dio.get('/v1/parents/children');
    final list = response.data['data'] as List<dynamic>? ?? [];
    return list
        .map((e) => LinkedChildModel.fromJson(Map<String, dynamic>.from(e as Map)))
        .where((child) => child.rosterStudentId.isNotEmpty)
        .toList();
  }

  @override
  Future<ParentCurrentTourModel?> getCurrentTour({
    required String rosterStudentId,
  }) async {
    final response = await _dio.dio.get(
      '/v1/parents/children/$rosterStudentId/tours/current',
    );
    final raw = response.data['data'];
    if (raw is! Map) return null;
    final tour = ParentCurrentTourModel.fromJson(Map<String, dynamic>.from(raw));
    return tour.isEmpty ? null : tour;
  }
}
