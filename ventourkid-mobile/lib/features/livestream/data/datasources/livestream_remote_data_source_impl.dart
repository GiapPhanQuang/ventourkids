import '../../../../core/network/dio_client.dart';
import '../models/livestream_token_model.dart';
import 'livestream_remote_data_source.dart';

class LivestreamRemoteDataSourceImpl implements LivestreamRemoteDataSource {
  LivestreamRemoteDataSourceImpl(this._dio);

  final DioClient _dio;

  @override
  Future<LivestreamTokenModel> startLivestream({required String tourId}) async {
    final response = await _dio.dio.post('/v1/livestreams/start', data: {
      'tourId': tourId,
    });
    return LivestreamTokenModel.fromJson(response.data);
  }

  @override
  Future<void> stopLivestream({required String tourId}) async {
    await _dio.dio.post('/v1/livestreams/stop', data: {
      'tourId': tourId,
    });
  }
}
