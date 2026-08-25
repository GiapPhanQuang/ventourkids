import 'package:flutter_test/flutter_test.dart';
import 'package:ventourkid_mobile/features/attendance/data/datasources/offline_attendance_data_source.dart';
import 'package:ventourkid_mobile/features/attendance/domain/entities/offline_attendance.dart';
import 'package:ventourkid_mobile/features/attendance/domain/entities/tour_attendance_history.dart';
import 'package:ventourkid_mobile/features/face_attendance/domain/entities/mobile_face_embedding.dart';

void main() {
  group('OfflineAttendanceRepository.syncPending', () {
    test(
      'creates a server session before syncing local offline marks',
      () async {
        final localSession = _session('local-1');
        final serverSession = _session('server-1');
        final mark = _mark(attendanceSessionId: 'local-1');
        final remote = _FakeAttendanceRemoteDataSource(
          serverSession: serverSession,
        );
        final local = _FakeAttendanceLocalDataSource(
          activeSession: localSession,
          queue: [mark],
        );
        final repository = OfflineAttendanceRepository(
          remote: remote,
          local: local,
        );

        final summary = await repository.syncPending();

        expect(remote.startedSessions, hasLength(1));
        expect(remote.syncedRecords.single.attendanceSessionId, 'server-1');
        expect(local.activeSession?.sessionId, 'server-1');
        expect(await local.getQueue(), isEmpty);
        expect(summary.synced, 1);
      },
    );

    test(
      'syncs existing server session marks without creating a session',
      () async {
        final serverSession = _session('server-1');
        final mark = _mark(attendanceSessionId: 'server-1');
        final remote = _FakeAttendanceRemoteDataSource(
          serverSession: serverSession,
        );
        final local = _FakeAttendanceLocalDataSource(
          activeSession: serverSession,
          queue: [mark],
        );
        final repository = OfflineAttendanceRepository(
          remote: remote,
          local: local,
        );

        final summary = await repository.syncPending();

        expect(remote.startedSessions, isEmpty);
        expect(remote.syncedRecords.single.attendanceSessionId, 'server-1');
        expect(await local.getQueue(), isEmpty);
        expect(summary.synced, 1);
      },
    );
  });

  group('OfflineAttendanceRepository.getTourItinerary', () {
    test('caches the fetched itinerary locally so it can be read offline later', () async {
      final itinerary = _itinerary();
      final remote = _FakeAttendanceRemoteDataSource(
        serverSession: _session('server-1'),
        itineraryToReturn: itinerary,
      );
      final local = _FakeAttendanceLocalDataSource(
        activeSession: null,
        queue: const [],
      );
      final repository = OfflineAttendanceRepository(
        remote: remote,
        local: local,
      );

      final result = await repository.getTourItinerary('tour-1');

      expect(result, same(itinerary));
      expect(await repository.getCachedItinerary('tour-1'), same(itinerary));
    });
  });

  group('OfflineAttendanceRepository.startSession (offline fallback)', () {
    test(
      'reuses an already-active matching OPEN session instead of minting a new local one',
      () async {
        final existingSession = _session('local-existing');
        final remote = _FakeAttendanceRemoteDataSource(
          serverSession: _session('server-1'),
          startSessionError: Exception('SocketException: Failed host lookup'),
        );
        final local = _FakeAttendanceLocalDataSource(
          activeSession: existingSession,
          queue: const [],
        );
        final repository = OfflineAttendanceRepository(
          remote: remote,
          local: local,
        );

        final result = await repository.startSession(
          planItemId: 'plan-item-1',
          tourId: 'tour-1',
          checkpointId: 'checkpoint-1',
          operationVehicleId: 'vehicle-1',
        );

        // Must be the SAME session already active — not a freshly minted 'local-<timestamp>'
        // one — otherwise every mark already queued against 'local-existing' becomes invisible
        // (OfflineAttendancePage._marksByStudent filters strictly by the active session id) and
        // later syncs as an orphaned, fragmented batch. This is the regression this test guards.
        expect(result.sessionId, 'local-existing');
        expect(remote.startedSessions, isEmpty);
      },
    );

    test(
      'mints a new local session when no matching active session exists offline',
      () async {
        final remote = _FakeAttendanceRemoteDataSource(
          serverSession: _session('server-1'),
          startSessionError: Exception('SocketException: Failed host lookup'),
        );
        final local = _FakeAttendanceLocalDataSource(
          activeSession: null,
          queue: const [],
        );
        final repository = OfflineAttendanceRepository(
          remote: remote,
          local: local,
        );

        final result = await repository.startSession(
          planItemId: 'plan-item-1',
          tourId: 'tour-1',
          checkpointId: 'checkpoint-1',
          operationVehicleId: 'vehicle-1',
        );

        expect(result.sessionId, startsWith('local-'));
        expect(result.status, 'OPEN');
      },
    );
  });

  group('OfflineAttendanceRepository session results caching', () {
    test('caches the fetched session results locally so they survive an offline page rebuild', () async {
      final results = _results('server-1');
      final remote = _FakeAttendanceRemoteDataSource(
        serverSession: _session('server-1'),
        sessionResultsToReturn: results,
      );
      final local = _FakeAttendanceLocalDataSource(
        activeSession: null,
        queue: const [],
      );
      final repository = OfflineAttendanceRepository(
        remote: remote,
        local: local,
      );

      final fetched = await repository.getSessionResults('server-1');

      expect(fetched, same(results));
      expect(await repository.getCachedSessionResults('server-1'), same(results));
    });

    test(
      'cacheSessionResults() persists an in-memory patch immediately, without a network round-trip',
      () async {
        final remote = _FakeAttendanceRemoteDataSource(
          serverSession: _session('server-1'),
        );
        final local = _FakeAttendanceLocalDataSource(
          activeSession: null,
          queue: const [],
        );
        final repository = OfflineAttendanceRepository(
          remote: remote,
          local: local,
        );
        final patched = _results('server-1');

        await repository.cacheSessionResults(patched);

        // No sessionResultsToReturn configured on the fake remote — if this had gone through
        // getSessionResults() instead, it would have thrown UnimplementedError.
        expect(await repository.getCachedSessionResults('server-1'), same(patched));
      },
    );
  });
}

AttendanceSessionResults _results(String sessionId) {
  return AttendanceSessionResults(
    sessionId: sessionId,
    status: 'OPEN',
    summary: const {'PRESENT': 1},
    records: const [
      AttendanceRecordItem(rosterStudentId: 'student-1', status: 'PRESENT'),
    ],
  );
}

GuideTourItinerary _itinerary() {
  return const GuideTourItinerary(
    tourId: 'tour-1',
    myVehicleIds: ['vehicle-1'],
    vehicles: [GuideTourVehicle(id: 'vehicle-1', label: 'Xe 29A-123.45')],
    checkpoints: [
      GuideTourItineraryCheckpoint(
        id: 'checkpoint-1',
        sortOrder: 0,
        kind: 'PICKUP',
        name: 'Trường học',
      ),
    ],
    items: [
      GuideTourItineraryItem(
        planItemId: 'plan-item-1',
        itemKind: 'ATTENDANCE',
        title: 'Điểm danh lên xe',
        sortOrder: 0,
        required: true,
        executionStatus: 'NOT_STARTED',
        completed: false,
        checkpointId: 'checkpoint-1',
      ),
    ],
    operationVehicleId: 'vehicle-1',
  );
}

AttendanceSessionDraft _session(String id) {
  return AttendanceSessionDraft(
    sessionId: id,
    planItemId: 'plan-item-1',
    tourId: 'tour-1',
    checkpointId: 'checkpoint-1',
    operationVehicleId: 'vehicle-1',
    status: 'OPEN',
    studentCount: 1,
    startedAt: DateTime.utc(2026, 8, 2),
    sessionName: 'Offline checkpoint',
    sessionType: 'MANUAL',
  );
}

OfflineAttendanceMark _mark({required String attendanceSessionId}) {
  return OfflineAttendanceMark(
    localId: 'mark-1',
    attendanceSessionId: attendanceSessionId,
    planItemId: 'plan-item-1',
    rosterStudentId: 'student-1',
    finalStatus: 'PRESENT',
    recordedAt: DateTime.utc(2026, 8, 2, 1),
    reason: 'Mobile offline attendance',
    studentName: 'Student One',
    tourId: 'tour-1',
    checkpointId: 'checkpoint-1',
  );
}

class _FakeAttendanceRemoteDataSource implements AttendanceRemoteDataSource {
  _FakeAttendanceRemoteDataSource({
    required this.serverSession,
    this.itineraryToReturn,
    this.startSessionError,
    this.sessionResultsToReturn,
  });

  final AttendanceSessionDraft serverSession;
  final startedSessions = <AttendanceSessionDraft>[];
  final syncedRecords = <OfflineAttendanceMark>[];

  @override
  Future<AttendanceSessionDraft> startSession({
    required String planItemId,
    required String tourId,
    required String checkpointId,
    required String operationVehicleId,
    String? sessionName,
    String sessionType = 'MANUAL',
    List<String> groupIds = const [],
  }) async {
    final error = startSessionError;
    if (error != null) throw error;
    startedSessions.add(serverSession);
    return serverSession;
  }

  /// When set, startSession() throws this instead of succeeding — used to simulate the
  /// offline fallback path in OfflineAttendanceRepository.startSession().
  Object? startSessionError;

  @override
  Future<OfflineSyncSummary> syncOffline(
    List<OfflineAttendanceMark> records, {
    List<OfflineSyncCommand> commands = const [],
  }) async {
    syncedRecords.addAll(records);
    return OfflineSyncSummary(
      synced: records.length,
      conflicts: 0,
      records: records
          .map(
            (record) => OfflineSyncRecordResult(
              attendanceSessionId: record.attendanceSessionId,
              rosterStudentId: record.rosterStudentId,
              result: 'SYNCED',
            ),
          )
          .toList(),
      commands: const [],
    );
  }

  @override
  Future<AttendanceSessionResults> closeSession(String sessionId) {
    throw UnimplementedError();
  }

  @override
  Future<Map<String, dynamic>> completeCheckpoint({
    required String tourId,
    required String operationVehicleId,
    required String checkpointId,
  }) {
    throw UnimplementedError();
  }

  @override
  Future<Map<String, dynamic>> confirmManualArrival({
    required String tourId,
    required String operationVehicleId,
    required String checkpointId,
    required String reason,
  }) {
    throw UnimplementedError();
  }

  @override
  Future<PreTripChecklist> getPreTripChecklist(String tourId) =>
      throw UnimplementedError();

  @override
  Future<PreTripChecklist> updatePreTripChecklist({
    required String tourId,
    required List<PreTripChecklistItem> items,
    required bool confirm,
  }) => throw UnimplementedError();

  @override
  Future<VehicleInspectionOtpResult> sendVehicleInspectionOtp({
    required String tourId,
    required String planItemId,
    String? operationVehicleId,
  }) => throw UnimplementedError();

  @override
  Future<VehicleInspectionConfirmResult> confirmVehicleInspection({
    required String tourId,
    required String planItemId,
    required String otpCode,
    required Map<String, bool> checks,
    String? operationVehicleId,
  }) => throw UnimplementedError();

  @override
  Future<ActualHeadcountView> getActualHeadcount({
    required String tourId,
    required String planItemId,
    required String operationVehicleId,
  }) => throw UnimplementedError();

  @override
  Future<ActualHeadcountView> submitActualHeadcount({
    required String tourId,
    required String planItemId,
    required String operationVehicleId,
    required int studentCount,
    required int teacherCount,
    required int parentCount,
    required String photoPath,
    String? photoFilename,
  }) => throw UnimplementedError();

  AttendanceSessionResults? sessionResultsToReturn;

  @override
  Future<AttendanceSessionResults> getSessionResults(String sessionId) async {
    final results = sessionResultsToReturn;
    if (results == null) throw UnimplementedError();
    return results;
  }

  @override
  Future<TourAttendanceHistory> getTourAttendanceHistory(
    String tourId, {
    String? planItemId,
    String? checkpointId,
  }) {
    throw UnimplementedError();
  }

  GuideTourItinerary? itineraryToReturn;

  @override
  Future<GuideTourItinerary> getTourItinerary(String tourId) async {
    final itinerary = itineraryToReturn;
    if (itinerary == null) throw UnimplementedError();
    return itinerary;
  }

  @override
  Future<List<AttendanceTour>> listActiveTours() {
    throw UnimplementedError();
  }

  @override
  Future<List<AttendanceTour>> listUpcomingTours({int days = 30}) {
    throw UnimplementedError();
  }

  @override
  Future<List<AttendanceTour>> listTourHistory({int days = 30}) {
    throw UnimplementedError();
  }

  @override
  Future<List<AttendanceCheckpoint>> listCheckpoints(String tourId) {
    throw UnimplementedError();
  }

  @override
  Future<List<OfflineFaceTemplate>> listFaceTemplates(String tourId) {
    throw UnimplementedError();
  }

  @override
  Future<List<AttendanceSessionSummary>> listSessions(String tourId) {
    throw UnimplementedError();
  }

  @override
  Future<List<AttendanceStudent>> listStudents(
    String tourId, {
    String? operationVehicleId,
  }) {
    throw UnimplementedError();
  }

  @override
  Future<List<FieldFoodAllergyAlert>> listFoodAllergyAlerts(String tourId) {
    throw UnimplementedError();
  }

  @override
  Future<AttendanceRecordItem> overrideRecord({
    required String sessionId,
    required String rosterStudentId,
    required String finalStatus,
    String? checkpointId,
    required String reason,
  }) {
    throw UnimplementedError();
  }
}

class _FakeAttendanceLocalDataSource implements AttendanceLocalDataSource {
  _FakeAttendanceLocalDataSource({
    required this.activeSession,
    required List<OfflineAttendanceMark> queue,
  }) : _queue = [...queue];

  AttendanceSessionDraft? activeSession;
  List<OfflineAttendanceMark> _queue;

  @override
  Future<void> applySyncSummary(OfflineSyncSummary summary) async {
    final syncedKeys = summary.records
        .where((record) => record.result == 'SYNCED')
        .map((record) => record.syncKey)
        .toSet();
    _queue = _queue
        .where((record) => !syncedKeys.contains(record.syncKey))
        .toList();
  }

  @override
  Future<void> clearActiveSession() async {
    activeSession = null;
  }

  @override
  Future<AttendanceSessionDraft?> getActiveSession() async {
    return activeSession;
  }

  @override
  Future<List<OfflineAttendanceMark>> getPendingQueue({
    String? sessionId,
  }) async {
    return _queue
        .where(
          (record) =>
              record.isPendingSync &&
              (sessionId == null || record.attendanceSessionId == sessionId),
        )
        .toList();
  }

  @override
  Future<List<OfflineAttendanceMark>> getQueue() async {
    return [..._queue];
  }

  @override
  Future<List<OfflineSyncCommand>> getCommandQueue() async => const [];

  @override
  Future<List<OfflineSyncCommand>> getPendingCommands({String? sessionId}) async =>
      const [];

  @override
  Future<void> replacePendingSessionId({
    required String localSessionId,
    required AttendanceSessionDraft serverSession,
  }) async {
    _queue = _queue
        .map(
          (record) => record.attendanceSessionId == localSessionId
              ? record.copyWith(attendanceSessionId: serverSession.sessionId)
              : record,
        )
        .toList();
    if (activeSession?.sessionId == localSessionId) {
      activeSession = serverSession;
    }
  }

  @override
  Future<void> saveActiveSession(AttendanceSessionDraft session) async {
    activeSession = session;
  }

  @override
  Future<void> upsertMark(OfflineAttendanceMark mark) async {
    _queue.add(mark);
  }

  @override
  Future<void> upsertCommand(OfflineSyncCommand command) async {}

  @override
  Future<List<AttendanceCheckpoint>> getCachedCheckpoints(String tourId) {
    throw UnimplementedError();
  }

  @override
  Future<List<OfflineFaceTemplate>> getCachedFaceTemplates(String tourId) {
    throw UnimplementedError();
  }

  @override
  Future<List<AttendanceStudent>> getCachedStudents(
    String tourId, {
    String? operationVehicleId,
  }) async => const [];

  @override
  Future<List<AttendanceTour>> getCachedTours() {
    throw UnimplementedError();
  }

  @override
  Future<void> saveCheckpoints(
    String tourId,
    List<AttendanceCheckpoint> checkpoints,
  ) {
    throw UnimplementedError();
  }

  @override
  Future<void> saveFaceTemplates(
    String tourId,
    List<OfflineFaceTemplate> templates,
  ) {
    throw UnimplementedError();
  }

  @override
  Future<void> saveStudents(
    String tourId,
    List<AttendanceStudent> students, {
    String? operationVehicleId,
  }) {
    throw UnimplementedError();
  }

  @override
  Future<void> saveTours(List<AttendanceTour> tours) {
    throw UnimplementedError();
  }

  final Map<String, GuideTourItinerary> savedItineraries = {};

  @override
  Future<GuideTourItinerary?> getCachedItinerary(String tourId) async {
    return savedItineraries[tourId];
  }

  @override
  Future<void> saveItinerary(String tourId, GuideTourItinerary itinerary) async {
    savedItineraries[tourId] = itinerary;
  }

  final Map<String, AttendanceSessionResults> savedSessionResults = {};

  @override
  Future<AttendanceSessionResults?> getCachedSessionResults(
    String sessionId,
  ) async {
    return savedSessionResults[sessionId];
  }

  @override
  Future<void> saveSessionResults(
    String sessionId,
    AttendanceSessionResults results,
  ) async {
    savedSessionResults[sessionId] = results;
  }
}
