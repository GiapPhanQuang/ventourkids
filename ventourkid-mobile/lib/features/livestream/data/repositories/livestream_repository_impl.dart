import '../../data/datasources/livestream_remote_data_source.dart';
import '../../data/models/livestream_token_model.dart';
import '../../domain/repositories/livestream_repository.dart';

class LivestreamRepositoryImpl implements LivestreamRepository {
  LivestreamRepositoryImpl({required LivestreamRemoteDataSource remoteDataSource})
      : _remoteDataSource = remoteDataSource;

  final LivestreamRemoteDataSource _remoteDataSource;

  @override
  Future<LivestreamTokenModel> startLivestream({
    required String tourId,
    required String title,
    String? description,
    String? thumbnailUrl,
  }) async {
    return await _remoteDataSource.startLivestream(
      tourId: tourId,
      title: title,
      description: description,
      thumbnailUrl: thumbnailUrl,
    );
  }

  @override
  Future<void> stopLivestream({required String tourId}) async {
    await _remoteDataSource.stopLivestream(tourId: tourId);
  }

  @override
  Future<void> sendInteraction({
    required String sessionId,
    required String type,
    required String payload,
    String? senderName,
    String? senderRole,
  }) async {
    await _remoteDataSource.sendInteraction(
      sessionId: sessionId,
      type: type,
      payload: payload,
      senderName: senderName,
      senderRole: senderRole,
    );
  }
}
