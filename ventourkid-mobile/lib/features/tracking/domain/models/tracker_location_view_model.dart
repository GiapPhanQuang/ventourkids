class TrackerLocationViewModel {
  const TrackerLocationViewModel({
    required this.assignmentId,
    required this.targetType,
    required this.latitude,
    required this.longitude,
    required this.signalStatus,
    this.deviceStatus,
    this.vehicleLabel,
    this.driverName,
    this.driverPhone,
    required this.recordedAt,
    this.targetId,
    this.deviceId,
    this.accuracyMeters,
    this.speedKph,
    this.qualityStatus,
    this.receivedAt,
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
  final double? speedKph;
  final String? qualityStatus;
  final String signalStatus;
  final String? deviceStatus;
  final String? vehicleLabel;
  final String? driverName;
  final String? driverPhone;
  final int? batteryLevel;
  final int? signalQuality;
  final String? sourceType;
  final DateTime recordedAt;
  final DateTime? receivedAt;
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
      speedKph: (json['speedKph'] as num?)?.toDouble(),
      qualityStatus: json['qualityStatus'] as String?,
      signalStatus: json['signalStatus'] as String? ?? 'UNKNOWN',
      deviceStatus: json['deviceStatus'] as String?,
      vehicleLabel: json['vehicleLabel'] as String?,
      driverName: json['driverName'] as String?,
      driverPhone: json['driverPhone'] as String?,
      batteryLevel: (json['batteryLevel'] as num?)?.toInt(),
      signalQuality: (json['signalQuality'] as num?)?.toInt(),
      sourceType: json['sourceType'] as String?,
      recordedAt: DateTime.parse(recordedAt),
      receivedAt: DateTime.tryParse(json['receivedAt']?.toString() ?? ''),
      lastSeenAgeSeconds: (json['lastSeenAgeSeconds'] as num?)?.toInt(),
    );
  }

  TrackerLocationViewModel copyWith({String? signalStatus, String? deviceStatus}) {
    return TrackerLocationViewModel(
      assignmentId: assignmentId,
      targetType: targetType,
      targetId: targetId,
      deviceId: deviceId,
      latitude: latitude,
      longitude: longitude,
      accuracyMeters: accuracyMeters,
      speedKph: speedKph,
      qualityStatus: qualityStatus,
      signalStatus: signalStatus ?? this.signalStatus,
      deviceStatus: deviceStatus,
      vehicleLabel: vehicleLabel,
      driverName: driverName,
      driverPhone: driverPhone,
      batteryLevel: batteryLevel,
      signalQuality: signalQuality,
      sourceType: sourceType,
      recordedAt: recordedAt,
      receivedAt: receivedAt,
      lastSeenAgeSeconds: lastSeenAgeSeconds,
    );
  }

  TrackerLocationViewModel mergeRealtime(Map<String, dynamic> json) {
    final merged = <String, dynamic>{
      'assignmentId': assignmentId,
      'targetType': targetType,
      'targetId': targetId,
      'deviceId': deviceId,
      'latitude': latitude,
      'longitude': longitude,
      'accuracyMeters': accuracyMeters,
      'speedKph': speedKph,
      'qualityStatus': qualityStatus,
      'signalStatus': signalStatus,
      'deviceStatus': deviceStatus,
      'vehicleLabel': vehicleLabel,
      'driverName': driverName,
      'driverPhone': driverPhone,
      'batteryLevel': batteryLevel,
      'signalQuality': signalQuality,
      'sourceType': sourceType,
      'recordedAt': recordedAt.toIso8601String(),
      'receivedAt': receivedAt?.toIso8601String(),
      'lastSeenAgeSeconds': lastSeenAgeSeconds,
      ...json,
    };
    return TrackerLocationViewModel.fromJson(merged);
  }
}

class TrackingCheckpointViewModel {
  const TrackingCheckpointViewModel({
    required this.id,
    required this.name,
    required this.checkpointType,
    required this.sequenceNo,
    this.address,
    this.latitude,
    this.longitude,
    this.locationStatus,
  });

  final String id;
  final String name;
  final String checkpointType;
  final int sequenceNo;
  final String? address;
  final double? latitude;
  final double? longitude;
  final String? locationStatus;

  factory TrackingCheckpointViewModel.fromJson(Map<String, dynamic> json) {
    return TrackingCheckpointViewModel(
      id: json['id']?.toString() ?? '',
      name: json['name']?.toString() ?? 'Checkpoint',
      checkpointType: json['checkpointType']?.toString() ?? 'DESTINATION',
      sequenceNo: (json['sequenceNo'] as num?)?.toInt() ?? 0,
      address: json['address']?.toString(),
      latitude: (json['latitude'] as num?)?.toDouble(),
      longitude: (json['longitude'] as num?)?.toDouble(),
      locationStatus: json['locationStatus']?.toString(),
    );
  }
}

class TrackingAlertViewModel {
  const TrackingAlertViewModel({
    required this.id,
    required this.type,
    required this.severity,
    required this.status,
    required this.title,
    required this.message,
  });

  final String id;
  final String type;
  final String severity;
  final String status;
  final String title;
  final String message;

  factory TrackingAlertViewModel.fromJson(Map<String, dynamic> json) {
    return TrackingAlertViewModel(
      id: json['id']?.toString() ?? '',
      type: json['type']?.toString() ?? 'UNKNOWN',
      severity: json['severity']?.toString() ?? 'INFO',
      status: json['status']?.toString() ?? 'OPEN',
      title: json['title']?.toString() ?? 'Cảnh báo',
      message: json['message']?.toString() ?? '',
    );
  }
}

class TrackingSnapshotViewModel {
  const TrackingSnapshotViewModel({
    required this.locations,
    required this.checkpoints,
    required this.alerts,
  });

  final List<TrackerLocationViewModel> locations;
  final List<TrackingCheckpointViewModel> checkpoints;
  final List<TrackingAlertViewModel> alerts;

  factory TrackingSnapshotViewModel.fromJson(Map<String, dynamic> json) {
    List<T> parseList<T>(String key, T Function(Map<String, dynamic>) parser) {
      return (json[key] as List? ?? const [])
          .whereType<Map>()
          .map((item) => parser(Map<String, dynamic>.from(item)))
          .toList(growable: false);
    }

    return TrackingSnapshotViewModel(
      locations: parseList('locations', TrackerLocationViewModel.fromJson),
      checkpoints: parseList('checkpoints', TrackingCheckpointViewModel.fromJson),
      alerts: parseList('activeAlerts', TrackingAlertViewModel.fromJson),
    );
  }
}

class TrackingOperationViewModel {
  const TrackingOperationViewModel({
    required this.operationPlanId,
    required this.status,
    this.schoolName,
    this.tourDate,
    this.vehicleCount = 0,
  });

  final String operationPlanId;
  final String status;
  final String? schoolName;
  final DateTime? tourDate;
  final int vehicleCount;

  factory TrackingOperationViewModel.fromJson(Map<String, dynamic> json) {
    return TrackingOperationViewModel(
      operationPlanId: json['operationPlanId']?.toString() ?? '',
      status: json['status']?.toString() ?? 'UNKNOWN',
      schoolName: json['schoolName']?.toString(),
      tourDate: DateTime.tryParse(json['tourDate']?.toString() ?? ''),
      vehicleCount: (json['vehicleCount'] as num?)?.toInt() ?? 0,
    );
  }
}
