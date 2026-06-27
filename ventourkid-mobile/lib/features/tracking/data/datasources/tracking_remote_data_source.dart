import 'package:dio/dio.dart';

import '../../../../core/network/dio_client.dart';

class TrackingRemoteDataSource {
  TrackingRemoteDataSource(this._dioClient);

  final DioClient _dioClient;

  Future<Response<dynamic>> getVehicleLocation(String operationPlanId) {
    return _dioClient.dio.get(
      '/api/v1/tracking/locations',
      queryParameters: {'operationPlanId': operationPlanId},
    );
  }

  Future<Response<dynamic>> getTargetLocation(String assignmentId) {
    return _dioClient.dio.get('/api/v1/tracking/locations/$assignmentId');
  }

  Future<Response<dynamic>> getRawLocation() {
    return _dioClient.dio.get(
      '/api/v1/tracking/raw-telemetry',
      options: Options(headers: {'X-Audit-Reason': 'tracking-dashboard-access'}),
    );
  }
}
