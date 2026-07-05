class TourMediaItem {
  const TourMediaItem({
    required this.id,
    required this.tourId,
    required this.fileUrl,
    required this.mediaType,
    required this.status,
    required this.faceProcessingStatus,
    required this.createdAt,
    required this.faceMatches,
    this.caption,
  });

  final String id;
  final String tourId;
  final String fileUrl;
  final String mediaType;
  final String status;
  final String faceProcessingStatus;
  final DateTime? createdAt;
  final String? caption;
  final List<TourMediaFaceMatch> faceMatches;

  factory TourMediaItem.fromJson(Map<String, dynamic> json) {
    final matches = json['faceMatches'];
    return TourMediaItem(
      id: json['id']?.toString() ?? '',
      tourId: json['tourId']?.toString() ?? '',
      fileUrl: json['fileUrl']?.toString() ?? '',
      mediaType: json['mediaType']?.toString() ?? 'IMAGE',
      status: json['status']?.toString() ?? 'PENDING_REVIEW',
      faceProcessingStatus:
          json['faceProcessingStatus']?.toString() ?? 'NOT_REQUIRED',
      caption: json['caption']?.toString(),
      createdAt: DateTime.tryParse(json['createdAt']?.toString() ?? ''),
      faceMatches: matches is List
          ? matches
                .whereType<Map<String, dynamic>>()
                .map(TourMediaFaceMatch.fromJson)
                .toList()
          : const [],
    );
  }
}

class TourMediaFaceMatch {
  const TourMediaFaceMatch({
    required this.studentId,
    required this.confidence,
    required this.matchStatus,
    this.studentDisplayName,
  });

  final String? studentId;
  final String? studentDisplayName;
  final double confidence;
  final String matchStatus;

  factory TourMediaFaceMatch.fromJson(Map<String, dynamic> json) {
    return TourMediaFaceMatch(
      studentId: json['studentId']?.toString(),
      studentDisplayName: json['studentDisplayName']?.toString(),
      confidence: double.tryParse(json['confidence']?.toString() ?? '') ?? 0,
      matchStatus: json['matchStatus']?.toString() ?? 'UNKNOWN',
    );
  }
}
