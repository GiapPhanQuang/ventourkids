import '../../../../core/network/dio_client.dart';
import '../models/livestream_token_model.dart';
import 'livestream_remote_data_source.dart';

class LivestreamRemoteDataSourceImpl implements LivestreamRemoteDataSource {
  LivestreamRemoteDataSourceImpl(this._dio);

  final DioClient _dio;

  @override
  Future<LivestreamTokenModel> startLivestream({
    required String tourId,
    required String title,
    String? description,
    String? thumbnailUrl,
  }) async {
    final response = await _dio.dio.post(
      '/api/v1/livestreams/start',
      data: {
        'tourId': tourId,
        'title': title,
        // ignore: use_null_aware_elements
        if (description != null) 'description': description,
        // ignore: use_null_aware_elements
        if (thumbnailUrl != null) 'thumbnailUrl': thumbnailUrl,
      },
    );
    return LivestreamTokenModel.fromJson(response.data['data']);
  }

  @override
  Future<void> stopLivestream({required String tourId}) async {
    await _dio.dio.post('/api/v1/livestreams/$tourId/stop');
  }

  @override
  Future<void> sendInteraction({
    required String sessionId,
    required String type,
    required String payload,
    String? senderName,
    String? senderRole,
  }) async {
    await _dio.dio.post(
      '/api/v1/livestreams/interactions',
      data: {
        'sessionId': sessionId,
        'type': type,
        'payload': payload,
        // ignore: use_null_aware_elements
        if (senderName != null) 'senderName': senderName,
        // ignore: use_null_aware_elements
        if (senderRole != null) 'senderRole': senderRole,
      },
    );
  }
}
