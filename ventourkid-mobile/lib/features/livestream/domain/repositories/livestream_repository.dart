abstract interface class LivestreamRepository {
  Future<String> startLivestream({required String tourId});
  Future<void> stopLivestream({required String tourId});
}
