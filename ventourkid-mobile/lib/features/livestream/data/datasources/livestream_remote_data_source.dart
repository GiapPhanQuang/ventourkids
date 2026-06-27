import '../models/livestream_token_model.dart';

abstract interface class LivestreamRemoteDataSource {
  Future<LivestreamTokenModel> startLivestream({required String tourId});
  Future<void> stopLivestream({required String tourId});
}
