import '../../data/datasources/livestream_remote_data_source.dart';
import '../../domain/repositories/livestream_repository.dart';

class LivestreamRepositoryImpl implements LivestreamRepository {
  LivestreamRepositoryImpl({required LivestreamRemoteDataSource remoteDataSource})
      : _remoteDataSource = remoteDataSource;

  final LivestreamRemoteDataSource _remoteDataSource;

  @override
  Future<String> startLivestream({required String tourId}) async {
    final model = await _remoteDataSource.startLivestream(tourId: tourId);
    return model.token;
  }

  @override
  Future<void> stopLivestream({required String tourId}) async {
    await _remoteDataSource.stopLivestream(tourId: tourId);
  }
}
