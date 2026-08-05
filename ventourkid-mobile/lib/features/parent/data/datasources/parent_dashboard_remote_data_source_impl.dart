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
        .map(
          (e) => LinkedChildModel.fromJson(Map<String, dynamic>.from(e as Map)),
        )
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
    final tour = ParentCurrentTourModel.fromJson(
      Map<String, dynamic>.from(raw),
    );
    return tour.isEmpty ? null : tour;
  }

  @override
  Future<ParentConsentOtpModel> sendTripConsentOtp({
    required String rosterStudentId,
    required String operationPlanId,
  }) async {
    final response = await _dio.dio.post(
      '/v1/parents/children/$rosterStudentId/trip-consents/otp',
      queryParameters: {'operationPlanId': operationPlanId},
    );
    final raw = Map<String, dynamic>.from(response.data['data'] as Map);
    return ParentConsentOtpModel.fromJson(raw);
  }

  @override
  Future<void> submitTripConsents({
    required String rosterStudentId,
    required String operationPlanId,
    required String otpCode,
    required Map<String, bool> scopes,
    required bool acceptedMandatoryTerms,
  }) async {
    await _dio.dio.post(
      '/v1/parents/children/$rosterStudentId/trip-consents',
      data: {
        'operationPlanId': operationPlanId,
        'noticeVersion': 'trip-consent-v1',
        'otpCode': otpCode,
        'scopes': scopes,
        'acceptedMandatoryTerms': acceptedMandatoryTerms,
      },
    );
  }

  @override
  Future<Map<String, bool>> getTripConsents({
    required String rosterStudentId,
    required String operationPlanId,
  }) async {
    final response = await _dio.dio.get(
      '/v1/parents/children/$rosterStudentId/trip-consents',
      queryParameters: {'operationPlanId': operationPlanId},
    );
    final rows = response.data['data'] as List<dynamic>? ?? const [];
    return {
      for (final row in rows.whereType<Map>())
        if (row['scope'] != null)
          row['scope'].toString(): row['authorized'] == true,
    };
  }

  @override
  Future<List<Map<String, dynamic>>> getTourHistory({
    required String rosterStudentId,
    int? year,
  }) async {
    final response = await _dio.dio.get(
      '/v1/parents/children/$rosterStudentId/tours/history',
      queryParameters: {if (year != null) 'year': year},
    );
    final list = response.data['data'] as List<dynamic>? ?? const [];
    return list
        .whereType<Map>()
        .map((e) => Map<String, dynamic>.from(e))
        .toList();
  }
}
