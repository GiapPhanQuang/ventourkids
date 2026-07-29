class LivestreamReplaySession {
  const LivestreamReplaySession({
    required this.id,
    required this.tourId,
    this.operationPlanItemId,
    this.title,
    this.description,
    this.thumbnailUrl,
    this.startedAt,
    this.endedAt,
    required this.durationSeconds,
    required this.hasRecording,
  });

  factory LivestreamReplaySession.fromJson(Map<String, dynamic> json) {
    return LivestreamReplaySession(
      id: json['id'] as String,
      tourId: json['tourId'] as String,
      operationPlanItemId: json['operationPlanItemId'] as String?,
      title: json['title'] as String?,
      description: json['description'] as String?,
      thumbnailUrl: json['thumbnailUrl'] as String?,
      startedAt: json['startedAt'] as String?,
      endedAt: json['endedAt'] as String?,
      durationSeconds: (json['durationSeconds'] as num?)?.toInt() ?? -1,
      hasRecording: json['hasRecording'] as bool? ?? false,
    );
  }

  final String id;
  final String tourId;
  final String? operationPlanItemId;
  final String? title;
  final String? description;
  final String? thumbnailUrl;
  final String? startedAt;
  final String? endedAt;
  final int durationSeconds;
  final bool hasRecording;

  String get displayTitle => title?.trim().isNotEmpty == true
      ? title!.trim()
      : 'Phiên phát sóng không có tiêu đề';
}

class LivestreamReplayUrl {
  const LivestreamReplayUrl({
    required this.sessionId,
    required this.presignedUrl,
    this.expiresAt,
    this.title,
    this.startedAt,
    this.endedAt,
    required this.durationSeconds,
  });

  factory LivestreamReplayUrl.fromJson(Map<String, dynamic> json) {
    return LivestreamReplayUrl(
      sessionId: json['sessionId'] as String,
      presignedUrl: json['presignedUrl'] as String,
      expiresAt: json['expiresAt'] as String?,
      title: json['title'] as String?,
      startedAt: json['startedAt'] as String?,
      endedAt: json['endedAt'] as String?,
      durationSeconds: (json['durationSeconds'] as num?)?.toInt() ?? -1,
    );
  }

  final String sessionId;
  final String presignedUrl;
  final String? expiresAt;
  final String? title;
  final String? startedAt;
  final String? endedAt;
  final int durationSeconds;
}
