class TrackerRecentFix {
  const TrackerRecentFix({
    this.latitude,
    this.longitude,
    this.accuracyMeters,
    this.recordedAt,
  });

  final double? latitude;
  final double? longitude;
  final double? accuracyMeters;
  final DateTime? recordedAt;

  factory TrackerRecentFix.fromJson(Map<String, dynamic> json) {
    return TrackerRecentFix(
      latitude: (json['latitude'] as num?)?.toDouble(),
      longitude: (json['longitude'] as num?)?.toDouble(),
      accuracyMeters: (json['accuracyMeters'] as num?)?.toDouble(),
      recordedAt: DateTime.tryParse(json['recordedAt']?.toString() ?? ''),
    );
  }
}

class TrackerLocationViewModel {
  const TrackerLocationViewModel({
    this.operationVehicleId,
    this.tourGuideId,
    this.guideName,
    this.freshness,
    this.latitude,
    this.longitude,
    this.vehicleLabel,
    this.driverName,
    this.driverPhone,
    required this.recordedAt,
    this.targetType = 'TOUR_GUIDE',
    this.accuracyMeters,
    this.qualityStatus,
    this.batteryLevel,
    this.lastSeenAgeSeconds,
    this.recentPositions = const [],
  });

  /// Preferred identity for guide-phone GPS (one row per operation vehicle).
  final String? operationVehicleId;
  final String? tourGuideId;
  final String? guideName;
  /// LIVE / LOST / ENDED from backend (STALE and UNKNOWN are treated as LOST).
  final String? freshness;

  final String targetType;
  final double? latitude;
  final double? longitude;
  final double? accuracyMeters;
  final String? qualityStatus;
  final String? vehicleLabel;
  final String? driverName;
  final String? driverPhone;
  final int? batteryLevel;
  final DateTime recordedAt;
  final int? lastSeenAgeSeconds;
  final List<TrackerRecentFix> recentPositions;

  /// Stable key for list/map selection: operationVehicleId → tourGuideId.
  String get locationKey {
    final vehicleId = operationVehicleId?.trim();
    if (vehicleId != null && vehicleId.isNotEmpty) return vehicleId;
    final guideId = tourGuideId?.trim();
    if (guideId != null && guideId.isNotEmpty) return guideId;
    return '';
  }

  bool get isGuide => targetType == 'TOUR_GUIDE';
  bool get isVehicle => targetType == 'VEHICLE';
  bool get hasCoordinates => latitude != null && longitude != null;

  String get effectiveFreshness {
    final value = freshness?.trim().toUpperCase();
    if (value == 'ONLINE' || value == 'LIVE') return 'LIVE';
    if (value == 'ENDED' || value == 'STOPPED') return 'ENDED';
    return 'LOST';
  }

  /// Live fix with a non-offline signal — battery/% only makes sense then.
  bool get hasLiveSignal {
    if (!hasCoordinates) return false;
    return effectiveFreshness == 'LIVE';
  }

  bool get showsBattery => hasLiveSignal && batteryLevel != null;

  String get freshnessLabel {
    return switch (effectiveFreshness) {
      'LIVE' => 'Có tín hiệu',
      'ENDED' => 'Đã kết thúc theo dõi',
      _ => 'Mất tín hiệu',
    };
  }

  String get displayTitle {
    if (isGuide) {
      final name = guideName?.trim();
      if (name != null && name.isNotEmpty) return name;
      if (driverName?.trim().isNotEmpty == true) return driverName!.trim();
      final label = vehicleLabel?.trim();
      if (label != null && label.isNotEmpty) return 'HDV · $label';
      return 'Hướng dẫn viên';
    }
    return vehicleLabel?.trim().isNotEmpty == true
        ? vehicleLabel!.trim()
        : 'Nhóm HDV';
  }

  factory TrackerLocationViewModel.fromJson(Map<String, dynamic> json) {
    final latitude = json['latitude'];
    final longitude = json['longitude'];
    final recordedRaw = json['recordedAt']?.toString();
    final recordedAt = DateTime.tryParse(recordedRaw ?? '') ?? DateTime.now();

    return TrackerLocationViewModel(
      operationVehicleId: json['operationVehicleId']?.toString(),
      tourGuideId: json['tourGuideId']?.toString() ?? json['targetId']?.toString(),
      guideName: json['guideName']?.toString(),
      freshness: json['freshness']?.toString(),
      targetType: json['targetType']?.toString() ?? 'TOUR_GUIDE',
      latitude: latitude is num ? latitude.toDouble() : null,
      longitude: longitude is num ? longitude.toDouble() : null,
      accuracyMeters: (json['accuracyMeters'] as num?)?.toDouble() ??
          (json['accuracy'] as num?)?.toDouble(),
      qualityStatus: json['qualityStatus']?.toString(),
      vehicleLabel: json['vehicleLabel']?.toString(),
      driverName: json['driverName']?.toString(),
      driverPhone: json['driverPhone']?.toString(),
      batteryLevel: (json['batteryLevel'] as num?)?.toInt(),
      recordedAt: recordedAt,
      lastSeenAgeSeconds: (json['lastSeenAgeSeconds'] as num?)?.toInt(),
      recentPositions: (json['recentPositions'] as List? ?? const [])
          .whereType<Map>()
          .map((item) => TrackerRecentFix.fromJson(Map<String, dynamic>.from(item)))
          .toList(growable: false),
    );
  }

  static TrackerLocationViewModel? tryParse(Map<String, dynamic> json) {
    try {
      final parsed = TrackerLocationViewModel.fromJson(json);
      if (parsed.locationKey.isEmpty) return null;
      return parsed;
    } on Object {
      return null;
    }
  }

  bool matchesKey(String? key) {
    if (key == null || key.isEmpty) return false;
    if (locationKey == key) return true;
    if (operationVehicleId == key) return true;
    if (tourGuideId == key) return true;
    return false;
  }

  TrackerLocationViewModel copyWith({
    String? freshness,
    String? vehicleLabel,
    String? guideName,
    double? latitude,
    double? longitude,
    int? batteryLevel,
  }) {
    return TrackerLocationViewModel(
      operationVehicleId: operationVehicleId,
      tourGuideId: tourGuideId,
      guideName: guideName ?? this.guideName,
      freshness: freshness ?? this.freshness,
      targetType: targetType,
      latitude: latitude ?? this.latitude,
      longitude: longitude ?? this.longitude,
      accuracyMeters: accuracyMeters,
      qualityStatus: qualityStatus,
      vehicleLabel: vehicleLabel ?? this.vehicleLabel,
      driverName: driverName,
      driverPhone: driverPhone,
      batteryLevel: batteryLevel ?? this.batteryLevel,
      recordedAt: recordedAt,
      lastSeenAgeSeconds: lastSeenAgeSeconds,
      recentPositions: recentPositions,
    );
  }

  TrackerLocationViewModel mergeRealtime(Map<String, dynamic> json) {
    final merged = <String, dynamic>{
      'operationVehicleId': operationVehicleId,
      'tourGuideId': tourGuideId,
      'guideName': guideName,
      'freshness': freshness,
      'targetType': targetType,
      'latitude': latitude,
      'longitude': longitude,
      'accuracyMeters': accuracyMeters,
      'qualityStatus': qualityStatus,
      'vehicleLabel': vehicleLabel,
      'driverName': driverName,
      'driverPhone': driverPhone,
      'batteryLevel': batteryLevel,
      'recordedAt': recordedAt.toIso8601String(),
      'lastSeenAgeSeconds': lastSeenAgeSeconds,
      ...json,
    };
    // Realtime payloads often omit freshness; a new fix is treated as LIVE.
    if (merged['latitude'] != null && merged['longitude'] != null) {
      final incomingFreshness = json['freshness']?.toString();
      if (incomingFreshness == null || incomingFreshness.isEmpty) {
        merged['freshness'] = 'LIVE';
      }
    }
    final next = TrackerLocationViewModel.fromJson(merged);
    // Stale telemetry can still carry battery% while offline — drop it.
    if (!next.hasLiveSignal && next.batteryLevel != null) {
      return TrackerLocationViewModel(
        operationVehicleId: next.operationVehicleId,
        tourGuideId: next.tourGuideId,
        guideName: next.guideName,
        freshness: next.freshness,
        targetType: next.targetType,
        latitude: next.latitude,
        longitude: next.longitude,
        accuracyMeters: next.accuracyMeters,
        qualityStatus: next.qualityStatus,
        vehicleLabel: next.vehicleLabel,
        driverName: next.driverName,
        driverPhone: next.driverPhone,
        batteryLevel: null,
        recordedAt: next.recordedAt,
        lastSeenAgeSeconds: next.lastSeenAgeSeconds,
        recentPositions: next.recentPositions,
      );
    }
    return next;
  }
}

class TrackingCheckpointVehicleArrival {
  const TrackingCheckpointVehicleArrival({
    required this.operationVehicleId,
    this.progressStatus,
    this.arrivedAt,
    this.completedAt,
  });

  final String operationVehicleId;
  final String? progressStatus;
  final DateTime? arrivedAt;
  final DateTime? completedAt;

  factory TrackingCheckpointVehicleArrival.fromJson(Map<String, dynamic> json) {
    return TrackingCheckpointVehicleArrival(
      operationVehicleId: json['operationVehicleId']?.toString() ?? '',
      progressStatus: json['progressStatus']?.toString(),
      arrivedAt: DateTime.tryParse(json['arrivedAt']?.toString() ?? ''),
      completedAt: DateTime.tryParse(json['completedAt']?.toString() ?? ''),
    );
  }

  bool get isCompleted {
    final status = progressStatus?.toUpperCase();
    return status == 'COMPLETED' || completedAt != null;
  }

  bool get isArrived {
    final status = progressStatus?.toUpperCase();
    return status == 'ARRIVED' || arrivedAt != null;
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
    this.plannedStart,
    this.vehicleArrivals = const [],
  });

  final String id;
  final String name;
  final String checkpointType;
  final int sequenceNo;
  final String? address;
  final double? latitude;
  final double? longitude;
  final String? locationStatus;
  final DateTime? plannedStart;
  final List<TrackingCheckpointVehicleArrival> vehicleArrivals;

  TrackingCheckpointViewModel copyWith({String? locationStatus}) {
    return TrackingCheckpointViewModel(
      id: id,
      name: name,
      checkpointType: checkpointType,
      sequenceNo: sequenceNo,
      address: address,
      latitude: latitude,
      longitude: longitude,
      locationStatus: locationStatus ?? this.locationStatus,
      plannedStart: plannedStart,
      vehicleArrivals: vehicleArrivals,
    );
  }

  factory TrackingCheckpointViewModel.fromJson(Map<String, dynamic> json) {
    var latitude = (json['latitude'] as num?)?.toDouble();
    var longitude = (json['longitude'] as num?)?.toDouble();
    // A legacy checkpoint import stored some school coordinates as lng/lat.
    // Latitude outside ±90 is invalid, so this correction is unambiguous.
    if (latitude != null &&
        longitude != null &&
        latitude.abs() > 90 &&
        longitude.abs() <= 90) {
      final originalLatitude = latitude;
      latitude = longitude;
      longitude = originalLatitude;
    }
    return TrackingCheckpointViewModel(
      id: json['id']?.toString() ?? '',
      name: json['name']?.toString() ?? 'Checkpoint',
      checkpointType:
          json['kind']?.toString() ??
          json['checkpointType']?.toString() ??
          'DESTINATION',
      sequenceNo:
          (json['sortOrder'] as num?)?.toInt() ??
          (json['sequenceNo'] as num?)?.toInt() ??
          0,
      address: json['address']?.toString(),
      latitude: latitude,
      longitude: longitude,
      locationStatus: json['progressStatus']?.toString() ?? json['locationStatus']?.toString(),
      plannedStart: DateTime.tryParse(json['plannedStart']?.toString() ?? ''),
      vehicleArrivals: (json['vehicleArrivals'] as List? ?? const [])
          .whereType<Map>()
          .map(
            (item) => TrackingCheckpointVehicleArrival.fromJson(
              Map<String, dynamic>.from(item),
            ),
          )
          .where((item) => item.operationVehicleId.isNotEmpty)
          .toList(growable: false),
    );
  }
}

/// Rebuild CURRENT/ARRIVED/COMPLETED/PENDING for one vehicle's arrivals.
List<TrackingCheckpointViewModel> checkpointsForVehicle(
  List<TrackingCheckpointViewModel> checkpoints,
  String? operationVehicleId,
) {
  if (operationVehicleId == null || operationVehicleId.isEmpty) {
    return checkpoints;
  }
  final sorted = [...checkpoints]
    ..sort((a, b) => a.sequenceNo.compareTo(b.sequenceNo));
  var foundActive = false;
  final result = <TrackingCheckpointViewModel>[];
  for (final checkpoint in sorted) {
    final mine = checkpoint.vehicleArrivals.where(
      (arrival) => arrival.operationVehicleId == operationVehicleId,
    );
    String status;
    if (mine.any((arrival) => arrival.isCompleted)) {
      status = 'COMPLETED';
    } else if (mine.any((arrival) => arrival.isArrived)) {
      foundActive = true;
      status = 'ARRIVED';
    } else if (!foundActive) {
      foundActive = true;
      status = 'CURRENT';
    } else {
      status = 'PENDING';
    }
    result.add(checkpoint.copyWith(locationStatus: status));
  }
  return result;
}

class TrackingAlertViewModel {
  const TrackingAlertViewModel({
    required this.id,
    required this.type,
    required this.severity,
    required this.status,
    required this.title,
    required this.message,
    this.tourGuideId,
  });

  final String id;
  final String type;
  final String severity;
  final String status;
  final String title;
  final String message;
  final String? tourGuideId;

  factory TrackingAlertViewModel.fromJson(Map<String, dynamic> json) {
    return TrackingAlertViewModel(
      id: json['id']?.toString() ?? '',
      type:
          json['alertType']?.toString() ??
          json['type']?.toString() ??
          'UNKNOWN',
      severity: json['severity']?.toString() ?? 'INFO',
      status: json['status']?.toString() ?? 'OPEN',
      title: json['title']?.toString() ?? 'Cảnh báo',
      message: json['message']?.toString() ?? '',
      tourGuideId: json['tourGuideId']?.toString(),
    );
  }
}

class TrackingSnapshotViewModel {
  const TrackingSnapshotViewModel({
    required this.locations,
    required this.checkpoints,
    required this.alerts,
    this.operationStatus,
  });

  final List<TrackerLocationViewModel> locations;
  final List<TrackingCheckpointViewModel> checkpoints;
  final List<TrackingAlertViewModel> alerts;
  final String? operationStatus;

  factory TrackingSnapshotViewModel.fromJson(Map<String, dynamic> json) {
    List<T> parseList<T>(
      String key,
      T? Function(Map<String, dynamic>) parser,
    ) {
      return (json[key] as List? ?? const [])
          .whereType<Map>()
          .map((item) => parser(Map<String, dynamic>.from(item)))
          .whereType<T>()
          .toList(growable: false);
    }

    final operationStatus = json['operationStatus']?.toString();
    final trackingEnded = _isTrackingEndedStatus(operationStatus);
    final locations = parseList('locations', TrackerLocationViewModel.tryParse)
        .map(
          (location) => trackingEnded
              ? location.copyWith(freshness: 'ENDED')
              : location,
        )
        .toList(growable: false);

    return TrackingSnapshotViewModel(
      locations: locations,
      checkpoints: parseList(
        'checkpoints',
        (map) => TrackingCheckpointViewModel.fromJson(map),
      ),
      alerts: parseList(
        'activeAlerts',
        (map) => TrackingAlertViewModel.fromJson(map),
      ),
      operationStatus: operationStatus,
    );
  }
}

bool _isTrackingEndedStatus(String? status) {
  final value = status?.trim().toUpperCase();
  return value == 'COMPLETED' || value == 'CANCELLED';
}

class TrackingOperationViewModel {
  const TrackingOperationViewModel({
    required this.operationPlanId,
    required this.status,
    this.schoolName,
    this.tourName,
    this.tourDate,
    this.vehicleCount = 0,
  });

  final String operationPlanId;
  final String status;
  final String? schoolName;
  final String? tourName;
  final DateTime? tourDate;
  final int vehicleCount;

  factory TrackingOperationViewModel.fromJson(Map<String, dynamic> json) {
    return TrackingOperationViewModel(
      operationPlanId: json['operationPlanId']?.toString() ?? '',
      status: json['status']?.toString() ?? 'UNKNOWN',
      schoolName: json['schoolName']?.toString(),
      tourName: json['tourName']?.toString(),
      tourDate: DateTime.tryParse(json['tourDate']?.toString() ?? ''),
      vehicleCount: (json['vehicleCount'] as num?)?.toInt() ?? 0,
    );
  }
}
