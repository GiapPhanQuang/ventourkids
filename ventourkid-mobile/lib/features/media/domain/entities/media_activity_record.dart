import 'dart:convert';

class ActivityCoordinate {
  const ActivityCoordinate(this.latitude, this.longitude);

  final double latitude;
  final double longitude;
}

class MediaActivityRecord {
  const MediaActivityRecord({
    required this.id,
    required this.tourId,
    required this.startedAt,
    required this.endedAt,
    required this.distanceMeters,
    required this.points,
  });

  final String id;
  final String tourId;
  final DateTime startedAt;
  final DateTime endedAt;
  final double distanceMeters;
  final List<ActivityCoordinate> points;

  Duration get duration => endedAt.difference(startedAt);

  double get distanceKm => distanceMeters / 1000;

  double? get paceSecondsPerKm {
    if (distanceMeters <= 0) return null;
    return duration.inSeconds / distanceKm;
  }

  Map<String, dynamic> toJson() {
    return {
      'id': id,
      'tourId': tourId,
      'startedAt': startedAt.toIso8601String(),
      'endedAt': endedAt.toIso8601String(),
      'distanceMeters': distanceMeters,
      'points': points
          .map((point) => {'lat': point.latitude, 'lng': point.longitude})
          .toList(),
    };
  }

  factory MediaActivityRecord.fromJson(Map<String, dynamic> json) {
    final pointsJson = json['points'];
    return MediaActivityRecord(
      id: json['id']?.toString() ?? '',
      tourId: json['tourId']?.toString() ?? '',
      startedAt:
          DateTime.tryParse(json['startedAt']?.toString() ?? '') ??
          DateTime.now(),
      endedAt:
          DateTime.tryParse(json['endedAt']?.toString() ?? '') ??
          DateTime.now(),
      distanceMeters:
          double.tryParse(json['distanceMeters']?.toString() ?? '') ?? 0,
      points: pointsJson is List
          ? pointsJson
                .whereType<Map<String, dynamic>>()
                .map(
                  (point) => ActivityCoordinate(
                    double.tryParse(point['lat']?.toString() ?? '') ?? 0,
                    double.tryParse(point['lng']?.toString() ?? '') ?? 0,
                  ),
                )
                .where((point) => point.latitude != 0 || point.longitude != 0)
                .toList()
          : const [],
    );
  }

  static List<MediaActivityRecord> decodeList(String? raw) {
    if (raw == null || raw.isEmpty) return const [];
    final data = jsonDecode(raw);
    if (data is! List) return const [];
    return data
        .whereType<Map<String, dynamic>>()
        .map(MediaActivityRecord.fromJson)
        .toList();
  }

  static String encodeList(List<MediaActivityRecord> records) {
    return jsonEncode(records.map((record) => record.toJson()).toList());
  }
}
