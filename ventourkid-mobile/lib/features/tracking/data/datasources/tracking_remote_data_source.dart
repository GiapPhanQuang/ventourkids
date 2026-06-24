import 'package:dio/dio.dart';
import '../../../../core/network/dio_client.dart';

class TrackingRemoteDataSource {
  final DioClient _dioClient;

  TrackingRemoteDataSource(this._dioClient);

  Future<Response> sendTelemetry(Map<String, dynamic> payload) async {
    return _dioClient.dio.post('/v1/tracking/location', data: payload);
  }

  Future<Response> getVehicleLocation(String tourId) async {
    return _dioClient.dio.get('/v1/tracking/tours/$tourId/vehicle');
  }

  Future<Response> getTargetLocation(String targetId) async {
    return _dioClient.dio.get('/v1/tracking/target/$targetId');
  }

  Future<Response> getRawLocation(String trackerId) async {
    return _dioClient.dio.get('/v1/tracking/raw/$trackerId');
  }
}
