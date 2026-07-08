class TrackerLocationViewModel {
  const TrackerLocationViewModel({
    required this.assignmentId,
    required this.targetType,
    required this.latitude,
    required this.longitude,
    required this.trackerState,
    required this.recordedAt,
    this.targetId,
    this.deviceId,
    this.accuracyMeters,
    this.batteryLevel,
    this.signalQuality,
    this.sourceType,
    this.lastSeenAgeSeconds,
  });

  final String assignmentId;
  final String targetType;
  final String? targetId;
  final String? deviceId;
  final double latitude;
  final double longitude;
  final double? accuracyMeters;
  final String trackerState;
  final int? batteryLevel;
  final int? signalQuality;
  final String? sourceType;
  final DateTime recordedAt;
  final int? lastSeenAgeSeconds;

  factory TrackerLocationViewModel.fromJson(Map<String, dynamic> json) {
    final latitude = json['latitude'];
    final longitude = json['longitude'];
    final recordedAt = json['recordedAt'];
    if (latitude is! num || longitude is! num || recordedAt is! String) {
      throw const FormatException('Tracking location is missing latitude, longitude, or recordedAt');
    }

    return TrackerLocationViewModel(
      assignmentId: json['assignmentId'] as String? ?? '',
      targetType: json['targetType'] as String? ?? 'UNKNOWN',
      targetId: json['targetId'] as String?,
      deviceId: json['deviceId'] as String?,
      latitude: latitude.toDouble(),
      longitude: longitude.toDouble(),
      accuracyMeters: (json['accuracyMeters'] as num?)?.toDouble(),
      trackerState: json['trackerState'] as String? ?? 'UNKNOWN',
      batteryLevel: (json['batteryLevel'] as num?)?.toInt(),
      signalQuality: (json['signalQuality'] as num?)?.toInt(),
      sourceType: json['sourceType'] as String?,
      recordedAt: DateTime.parse(recordedAt),
      lastSeenAgeSeconds: (json['lastSeenAgeSeconds'] as num?)?.toInt(),
    );
  }
}
