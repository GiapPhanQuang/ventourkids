import '../../data/models/livestream_token_model.dart';

abstract interface class LivestreamRepository {
  Future<LivestreamTokenModel> startLivestream({
    required String tourId,
    required String title,
    String? description,
    String? thumbnailUrl,
  });
  Future<void> stopLivestream({required String tourId});
  Future<void> sendInteraction({
    required String sessionId,
    required String type,
    required String payload,
    String? senderName,
    String? senderRole,
  });
}
