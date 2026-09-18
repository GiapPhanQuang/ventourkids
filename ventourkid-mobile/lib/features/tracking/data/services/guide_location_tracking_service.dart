import 'dart:async';

import 'package:geolocator/geolocator.dart';

import '../../../attendance/data/datasources/offline_attendance_data_source.dart';
import '../../../attendance/domain/entities/offline_attendance.dart';
import '../datasources/tracking_remote_data_source.dart';

/// Tours that should broadcast the guide phone while the day is running.
List<String> liveTourIdsForGuideTracking(List<AttendanceTour> tours) {
  return tours
      .where((tour) => !tour.isCompleted && !tour.isUpcomingPrepOnly)
      .map((tour) => tour.tourId.trim())
      .where((id) => id.isNotEmpty)
      .toList(growable: false);
}

/// Sends HDV GPS for the active tour for as long as the session lasts —
/// not only while the Tracking tab is open.
class GuideLocationTrackingService {
  GuideLocationTrackingService({
    required TrackingRemoteDataSource remote,
    required OfflineAttendanceRepository tours,
    required Future<String?> Function() readRole,
  }) : _remote = remote,
       _tours = tours,
       _readRole = readRole;

  final TrackingRemoteDataSource _remote;
  final OfflineAttendanceRepository _tours;
  final Future<String?> Function() _readRole;

  StreamSubscription<Position>? _positionSub;
  Timer? _heartbeat;
  Timer? _tourRefresh;
  List<String> _planIds = const [];
  bool _starting = false;
  DateTime? _lastFixAt;

  DateTime? get lastFixAt => _lastFixAt;

  Future<void> sync() async {
    final role = await _readRole();
    if (role != 'TOUR_GUIDE') {
      await stop();
      return;
    }

    final planIds = await _resolveLivePlanIds();
    if (planIds.isEmpty) {
      await stop();
      return;
    }

    final samePlans =
        _planIds.length == planIds.length &&
        _planIds.toSet().containsAll(planIds);
    if (_positionSub != null && samePlans) {
      return;
    }

    await _start(planIds);
  }

  Future<void> stop() async {
    await _positionSub?.cancel();
    _positionSub = null;
    _heartbeat?.cancel();
    _heartbeat = null;
    _tourRefresh?.cancel();
    _tourRefresh = null;
    _planIds = const [];
    _starting = false;
  }

  Future<List<String>> _resolveLivePlanIds() async {
    List<AttendanceTour> tours;
    try {
      tours = await _tours.refreshTours();
    } on Object {
      tours = await _tours.getCachedTours();
    }
    return liveTourIdsForGuideTracking(tours);
  }

  Future<void> _start(List<String> planIds) async {
    if (_starting) return;
    _starting = true;
    try {
      final enabled = await Geolocator.isLocationServiceEnabled();
      if (!enabled) return;

      var permission = await Geolocator.checkPermission();
      if (permission == LocationPermission.denied) {
        permission = await Geolocator.requestPermission();
      }
      if (permission == LocationPermission.denied ||
          permission == LocationPermission.deniedForever) {
        return;
      }

      await _positionSub?.cancel();
      _planIds = List<String>.unmodifiable(planIds);

      await _sendCurrentPosition();

      _positionSub = Geolocator.getPositionStream(
        locationSettings: const LocationSettings(
          accuracy: LocationAccuracy.high,
          distanceFilter: 15,
        ),
      ).listen(
        _broadcast,
        onError: (_) {},
        cancelOnError: false,
      );

      _heartbeat?.cancel();
      _heartbeat = Timer.periodic(const Duration(seconds: 40), (_) {
        unawaited(_sendCurrentPosition());
      });

      _tourRefresh?.cancel();
      _tourRefresh = Timer.periodic(const Duration(minutes: 3), (_) {
        unawaited(sync());
      });
    } finally {
      _starting = false;
    }
  }

  /// One-shot lock attempt before itinerary actions (does not bypass GPS-off).
  Future<void> tryRefreshFix() async {
    await _sendCurrentPosition();
  }

  Future<void> _sendCurrentPosition() async {
    try {
      final position = await Geolocator.getCurrentPosition(
        locationSettings: const LocationSettings(
          accuracy: LocationAccuracy.high,
          timeLimit: Duration(seconds: 8),
        ),
      );
      _broadcast(position);
    } on Object {
      // Permission or GPS unavailable — next heartbeat retries.
    }
  }

  static const _freshness = Duration(seconds: 90);

  void _broadcast(Position position) {
    final timestamp = position.timestamp;
    if (DateTime.now().difference(timestamp) > _freshness) {
      return;
    }
    _lastFixAt = timestamp;
    for (final planId in _planIds) {
      unawaited(
        _remote
            .postTelemetry(
              planId,
              position.latitude,
              position.longitude,
              position.accuracy,
              100,
              recordedAt: timestamp,
            )
            .then((_) {}, onError: (_) {}),
      );
    }
  }
}
