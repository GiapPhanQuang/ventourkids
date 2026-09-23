import 'dart:async';
import 'dart:io';
import 'dart:math' as math;

import 'package:camera/camera.dart';
import 'package:connectivity_plus/connectivity_plus.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:intl/intl.dart';

import '../../../../app/providers.dart';
import '../../../../core/network/api_exception.dart';
import '../../../face_attendance/data/services/mobile_face_embedding_service.dart';
import '../../../face_attendance/domain/entities/mobile_face_embedding.dart';
import '../../../face_attendance/presentation/widgets/live_face_capture_panel.dart';
import '../../../../shared/theme/app_theme.dart';
import '../../../../shared/widgets/app_back_leading.dart';
import '../../domain/entities/offline_attendance.dart';

enum OfflineAttendanceMode { face, manual }

enum _AttendanceContentView { scanner, students }

class OfflineAttendancePage extends ConsumerStatefulWidget {
  const OfflineAttendancePage({
    super.key,
    this.initialTourId,
    this.initialMode = OfflineAttendanceMode.manual,
    this.initialPlanItemId,
    this.initialCheckpointId,
    this.initialVehicleId,
    this.initialSessionName,
    this.autoStartSession = false,
    this.fromItinerary = false,
  });

  final String? initialTourId;
  final OfflineAttendanceMode initialMode;
  final String? initialPlanItemId;
  final String? initialCheckpointId;
  final String? initialVehicleId;
  final String? initialSessionName;
  final bool autoStartSession;
  final bool fromItinerary;

  @override
  ConsumerState<OfflineAttendancePage> createState() =>
      _OfflineAttendancePageState();
}

class _OfflineAttendancePageState extends ConsumerState<OfflineAttendancePage> {
  static const String _outOfVehicleAttendanceMessage =
      'Học sinh được nhận diện không thuộc xe đang điểm danh. Vui lòng chọn đúng xe hoặc quét học sinh trong xe này.';

  final _searchController = TextEditingController();
  final _sessionNameController = TextEditingController();

  List<AttendanceTour> _tours = const [];
  List<AttendanceCheckpoint> _checkpoints = const [];
  List<AttendanceSessionSummary> _sessions = const [];
  List<AttendanceStudent> _students = const [];
  List<OfflineFaceTemplate> _faceTemplates = const [];
  List<OfflineAttendanceMark> _queue = const [];
  List<OfflineSyncCommand> _commands = const [];
  AttendanceSessionResults? _sessionResults;
  AttendanceSessionDraft? _activeSession;
  String? _selectedTourId;
  String? _selectedPlanItemId;
  String? _selectedCheckpointId;
  String? _selectedVehicleId;
  bool _loading = true;
  bool _loadingCheckpoints = false;
  bool _loadingStudents = false;
  bool _loadingFaceTemplates = false;
  bool _loadingResults = false;
  bool _startingSession = false;
  bool _closingSession = false;
  bool _syncing = false;
  bool _hasConnection = true;
  int _faceScanRound = 0;
  // Continuous scanning (mirrors face_attendance_page's online design, now unified into this one
  // screen for both online and offline): the camera never stops for a capture to finish
  // processing — each capture runs in the background and reports its own result via a SnackBar
  // instead of hiding the live camera behind a single blocking result card.
  int _inFlightCaptures = 0;
  late OfflineAttendanceMode _mode;
  _AttendanceContentView _contentView = _AttendanceContentView.students;
  StreamSubscription<List<ConnectivityResult>>? _connectivitySubscription;
  String? _message;
  String? _error;

  @override
  void initState() {
    super.initState();
    _mode = widget.initialMode;
    _contentView = widget.initialMode == OfflineAttendanceMode.face
        ? _AttendanceContentView.scanner
        : _AttendanceContentView.students;
    _connectivitySubscription = Connectivity().onConnectivityChanged.listen(
      _handleConnectivityChanged,
    );
    Future.microtask(_bootstrap);
  }

  @override
  void dispose() {
    _connectivitySubscription?.cancel();
    _searchController.dispose();
    _sessionNameController.dispose();
    super.dispose();
  }

  Future<void> _bootstrap() async {
    await _refreshConnectivity();
    await _loadLocalSnapshot();
    await _refreshTours(showSuccess: false);
    if (_hasConnection) {
      unawaited(_autoSyncPending());
    }
    if (widget.fromItinerary) {
      await _prepareItineraryLaunch();
    }
    final sessionId = _activeSession?.sessionId;
    if (_hasConnection && sessionId != null && sessionId.isNotEmpty) {
      await _loadSessionResults();
    }
    if (mounted) {
      setState(() => _loading = false);
    }
  }

  Future<void> _prepareItineraryLaunch() async {
    final tourId = widget.initialTourId;
    final planItemId = widget.initialPlanItemId;
    if (tourId == null ||
        tourId.isEmpty ||
        planItemId == null ||
        planItemId.isEmpty) {
      return;
    }

    // _prepareItineraryLaunch is only ever reached via _bootstrap() after several awaited calls
    // (_refreshConnectivity/_loadLocalSnapshot/_refreshTours) — plenty of time for the guide to
    // navigate away (e.g. straight back to the itinerary) before this runs. This guard must come
    // BEFORE any use of _sessionNameController below, not just before the setState further down —
    // dispose() has already torn down the controller by then, so writing to `.text` throws "A
    // TextEditingController was used after being disposed", not just the setState() error.
    if (!mounted) return;

    if ((widget.initialSessionName ?? '').trim().isNotEmpty) {
      _sessionNameController.text = widget.initialSessionName!.trim();
    }

    // Drop local session only when it belongs to a different tour/checkpoint/vehicle.
    // A matching CLOSED session must stay so re-entry still shows the latest marks; treating
    // status != OPEN as "stale" used to wipe results right after the guide closed the session.
    final stale = _activeSession;
    final staleMismatch =
        stale != null &&
        (stale.tourId != tourId ||
            stale.planItemId != planItemId ||
            (widget.initialCheckpointId != null &&
                widget.initialCheckpointId!.isNotEmpty &&
                stale.checkpointId != widget.initialCheckpointId) ||
            (widget.initialVehicleId != null &&
                widget.initialVehicleId!.isNotEmpty &&
                stale.operationVehicleId != widget.initialVehicleId));

    setState(() {
      if (staleMismatch) {
        _activeSession = null;
        // _sessionResults is keyed to whatever session _activeSession pointed at — a session from
        // a DIFFERENT checkpoint (see _loadLocalSnapshot's matching cachedActiveSession/
        // _sessionResults pair). Clearing it alongside _activeSession, rather than only on the
        // next successful _loadSessionResults() fetch, closes the window where a rebuild in
        // between could still render the previous checkpoint's marks via _recordsByStudent.
        _sessionResults = null;
      }
      _selectedTourId = tourId;
      _selectedPlanItemId = planItemId;
      _selectedCheckpointId = widget.initialCheckpointId;
      _selectedVehicleId = widget.initialVehicleId;
    });

    await Future.wait([
      _loadCheckpoints(tourId, refresh: true),
      _loadStudents(tourId, refresh: true),
      _loadSessions(tourId),
    ]);

    if (!mounted) return;

    final checkpoint = _checkpoints
        .where((item) => item.planItemId == planItemId)
        .firstOrNull;
    setState(() {
      _selectedPlanItemId = planItemId;
      _selectedCheckpointId =
          widget.initialCheckpointId ?? checkpoint?.checkpointId;
      if (widget.initialVehicleId != null &&
          widget.initialVehicleId!.isNotEmpty) {
        _selectedVehicleId = widget.initialVehicleId;
      } else {
        _selectedVehicleId = _vehicleOrFirst(_selectedVehicleId, _students);
      }
      if (_sessionNameController.text.trim().isEmpty) {
        _sessionNameController.text = checkpoint?.name ?? 'Phiên điểm danh';
      }
    });

    if (!widget.autoStartSession) return;

    // Recognizes (never creates) an already-open session for this exact tour/planItem/checkpoint/
    // vehicle, so re-entering this screen (back out to itinerary, tap back in) doesn't force the
    // guide to lose sight of a session they already started. This must stay read-only: opening a
    // session is now ALWAYS an explicit tap on "Mở phiên" (_startSession(), wired to its own
    // button) — auto-creating one here used to silently mint a BRAND NEW session on entry whenever
    // none of the checks below matched (e.g. right after the guide had just closed the previous
    // one), which orphaned in-progress marks (see _marksByStudent, filtered strictly by
    // _activeSession.sessionId) and, worse, could leave the title showing "Đóng phiên" (i.e. a
    // session IS open) while the roster below still rendered the stale all-absent snapshot of the
    // session that was just closed — because _sessionResults hadn't caught up yet. Removing the
    // auto-create removes that whole class of stale-session-identity bugs; the guide now always
    // sees the true state (open, closed, or none) and decides explicitly when to open a new one.
    if (_activeSession?.status.toUpperCase() == 'OPEN') {
      final cachedSession = _activeSession!;
      // The cached copy can go stale in ways this client never learns about on its own — closed
      // from another device/account, or a leftover bad value from before OfflineAttendanceRepository
      // .closeSession() started persisting CLOSED locally. _sessions was just freshly fetched
      // above (_loadSessions), so cross-check the cached "OPEN" claim against it instead of
      // trusting the cache blindly — that blind trust is exactly what let the itinerary correctly
      // show "Hoàn thành" while this screen still opened straight to "Đóng phiên".
      final hasReliableServerSessionList =
          _hasConnection && !cachedSession.sessionId.startsWith('local-');
      final stillOpenOnServer = _sessionsForSelectedCheckpoint.any(
        (session) =>
            session.sessionId == cachedSession.sessionId &&
            session.status.toUpperCase() == 'OPEN',
      );
      if (!hasReliableServerSessionList || stillOpenOnServer) {
        if (mounted) {
          setState(() {
            _message = 'Phiên điểm danh đang mở theo lịch trình.';
          });
        }
        return;
      }

      // Server disagrees — correct both the in-memory state and the persisted cache so this
      // doesn't keep resurfacing on every re-entry.
      final corrected = AttendanceSessionDraft(
        sessionId: cachedSession.sessionId,
        planItemId: cachedSession.planItemId,
        tourId: cachedSession.tourId,
        checkpointId: cachedSession.checkpointId,
        operationVehicleId: cachedSession.operationVehicleId,
        status: 'CLOSED',
        studentCount: cachedSession.studentCount,
        startedAt: cachedSession.startedAt,
        closedAt: cachedSession.closedAt ?? DateTime.now().toUtc(),
        sessionName: cachedSession.sessionName,
        sessionType: cachedSession.sessionType,
      );
      unawaited(
        ref
            .read(offlineAttendanceRepositoryProvider)
            .saveActiveSession(corrected),
      );
      if (mounted) {
        setState(() => _activeSession = corrected);
      }
    }

    // A checkpoint can have more than one OPEN session at once — one per vehicle (a stale one
    // left open from a previous test/run, plus today's). Only auto-adopt a session whose own
    // recorded vehicle actually matches the vehicle currently selected here; otherwise a leftover
    // OPEN session from a DIFFERENT vehicle gets silently reused as "this vehicle's active
    // session", so online face captures then get matched/scoped against the wrong roster while
    // the UI still shows the right vehicle selected (see AttendanceSessionSummary.operationVehicleId).
    // Sessions from before this field existed report it as null — still adopted, same as before.
    final existingOpen = _sessionsForSelectedCheckpoint
        .where(
          (session) =>
              session.status.toUpperCase() == 'OPEN' &&
              (session.operationVehicleId == null ||
                  session.operationVehicleId!.isEmpty ||
                  _selectedVehicleId == null ||
                  _selectedVehicleId!.isEmpty ||
                  session.operationVehicleId == _selectedVehicleId),
        )
        .firstOrNull;
    if (existingOpen != null) {
      await _selectSession(existingOpen);
      if (mounted) {
        setState(() {
          _message = 'Phiên điểm danh đang mở theo lịch trình.';
        });
      }
      return;
    }

    // No OPEN session: surface the latest CLOSED marks for this vehicle so re-entry
    // shows history instead of a blank roster. "Mở lại phiên" reopens that same session.
    final latestClosed = _sessionsForSelectedCheckpoint
        .where(
          (session) =>
              session.status.toUpperCase() == 'CLOSED' &&
              (session.operationVehicleId == null ||
                  session.operationVehicleId!.isEmpty ||
                  _selectedVehicleId == null ||
                  _selectedVehicleId!.isEmpty ||
                  session.operationVehicleId == _selectedVehicleId),
        )
        .toList();
    latestClosed.sort((a, b) {
      final aAt = a.closedAt ?? a.startedAt ?? DateTime.fromMillisecondsSinceEpoch(0);
      final bAt = b.closedAt ?? b.startedAt ?? DateTime.fromMillisecondsSinceEpoch(0);
      return bAt.compareTo(aAt);
    });
    final closedToShow = latestClosed.firstOrNull;
    if (closedToShow != null) {
      await _selectSession(closedToShow);
    }
  }

  Future<void> _refreshConnectivity() async {
    final results = await Connectivity().checkConnectivity();
    _handleConnectivityChanged(results);
  }

  void _handleConnectivityChanged(List<ConnectivityResult> results) {
    final connected = results.any((result) {
      return result != ConnectivityResult.none;
    });
    if (!mounted) {
      _hasConnection = connected;
      return;
    }
    // Deliberately does NOT reset _contentView back to `students` here. The
    // offline scanner view is already gated by `!_hasConnection` at render
    // time (see `showFaceScanner`/`showStudentList` in build()), so forcing
    // it here was redundant — and its only real effect was to make the
    // guide's chosen scanner view "stick" as students the next time the
    // signal flaps, forcing a manual re-tap of "Quét offline" on every
    // reconnect in a weak-signal area / moving vehicle.
    setState(() {
      _hasConnection = connected;
    });
    if (connected) {
      final sessionId = _activeSession?.sessionId;
      if (sessionId != null && sessionId.isNotEmpty) {
        unawaited(_loadSessionResults());
      }
      unawaited(_autoSyncPending());
    }
  }

  Future<void> _loadLocalSnapshot() async {
    final repository = ref.read(offlineAttendanceRepositoryProvider);
    // Storage is scoped per (tourId, planItemId) — see AttendanceLocalDataSource.getActiveSession
    // — so there is no longer a single app-wide slot to accidentally read a DIFFERENT checkpoint's
    // session/results from (the root cause behind several earlier bugs here). When opened from the
    // itinerary the checkpoint is always already known up front (widget.initialPlanItemId, from
    // the router); the non-itinerary manual entry path has no specific checkpoint yet at
    // bootstrap, so there is nothing meaningful to restore until the guide picks one.
    final tourIdForActiveSession = widget.initialTourId;
    final planItemIdForActiveSession = widget.initialPlanItemId;
    final activeSession =
        (tourIdForActiveSession != null &&
            tourIdForActiveSession.isNotEmpty &&
            planItemIdForActiveSession != null &&
            planItemIdForActiveSession.isNotEmpty)
        ? await repository.getActiveSession(
            tourId: tourIdForActiveSession,
            planItemId: planItemIdForActiveSession,
          )
        : null;
    final tours = await repository.getCachedTours();
    final selectedTourId =
        activeSession?.tourId ??
        widget.initialTourId ??
        _selectedTourId ??
        (tours.isNotEmpty ? tours.first.tourId : null);
    final checkpoints = selectedTourId == null
        ? const <AttendanceCheckpoint>[]
        : await repository.getCachedCheckpoints(selectedTourId);
    final selectedPlanItemId =
        activeSession?.planItemId ??
        _planItemOrFirst(_selectedPlanItemId, checkpoints);
    final selectedCheckpointId =
        activeSession?.checkpointId ??
        checkpoints
            .where((item) => item.planItemId == selectedPlanItemId)
            .firstOrNull
            ?.checkpointId;
    final vehicleId =
        activeSession?.operationVehicleId ??
        widget.initialVehicleId ??
        _selectedVehicleId;
    final students = selectedTourId == null
        ? const <AttendanceStudent>[]
        : await repository.getCachedStudents(
            selectedTourId,
            operationVehicleId: vehicleId,
          );
    final faceTemplates = selectedTourId == null
        ? const <OfflineFaceTemplate>[]
        : await repository.getCachedFaceTemplates(
            selectedTourId,
            operationVehicleId: vehicleId,
          );
    final queue = await repository.getQueue();
    final commands = await repository.getCommandQueue();
    // Marks made while ONLINE never touch _queue at all (patched straight into in-memory session
    // results — see _patchRecordLocally); this cache is their only way to survive a widget
    // rebuild (backing out to the itinerary and tapping back in) while offline, when there's no
    // way to re-fetch them from the server. Restored here unconditionally (not gated on
    // connectivity) — _loadSessionResults() below still overwrites it with fresher data whenever
    // a network fetch is actually possible.
    final cachedSessionResults = activeSession == null
        ? null
        : await repository.getCachedSessionResults(activeSession.sessionId);

    if (!mounted) return;
    setState(() {
      _activeSession = activeSession;
      _tours = tours;
      _checkpoints = checkpoints;
      _selectedTourId = selectedTourId;
      _selectedPlanItemId = selectedPlanItemId;
      _selectedCheckpointId = selectedCheckpointId;
      _selectedVehicleId =
          activeSession?.operationVehicleId ??
          _vehicleOrFirst(_selectedVehicleId, students);
      _students = students;
      _faceTemplates = faceTemplates;
      _queue = queue;
      _commands = commands;
      if (cachedSessionResults != null) {
        _sessionResults = cachedSessionResults;
      }
    });
  }

  Future<void> _refreshTours({bool showSuccess = true}) async {
    final repository = ref.read(offlineAttendanceRepositoryProvider);
    try {
      final tours = await repository.refreshTours();
      final selectedTourId = _tourOrFirst(
        _selectedTourId ?? widget.initialTourId,
        tours,
      );
      if (!mounted) return;
      setState(() {
        _tours = tours;
        _selectedTourId = selectedTourId;
        _message = showSuccess ? 'Đã cập nhật danh sách tour.' : _message;
        _error = null;
      });
      if (selectedTourId != null) {
        // _prepareItineraryLaunch() (called right after this, in _bootstrap(),
        // whenever it will actually run — see the same guard mirrored below)
        // unconditionally re-fetches checkpoints/students/sessions for
        // widget.initialTourId and its result always wins (it runs second and
        // does its own setState). Loading them here too was pure duplicate
        // network traffic that caused a visible loading flicker on open.
        final loadTripDetails =
            !widget.fromItinerary ||
            (widget.initialTourId ?? '').isEmpty ||
            (widget.initialPlanItemId ?? '').isEmpty;
        await Future.wait([
          if (loadTripDetails) ...[
            _loadCheckpoints(selectedTourId, refresh: true),
            _loadSessions(selectedTourId),
            _loadStudents(selectedTourId, refresh: true),
          ],
          _loadFaceTemplates(selectedTourId, refresh: true),
        ]);
      }
    } on Object {
      if (!mounted) return;
      setState(() {
        _message = _tours.isNotEmpty
            ? 'Đang dùng dữ liệu tour đã lưu trên máy.'
            : null;
        _error = _tours.isEmpty ? 'Chưa tải được tour để điểm danh.' : null;
      });
    }
  }

  Future<void> _loadCheckpoints(String tourId, {required bool refresh}) async {
    final repository = ref.read(offlineAttendanceRepositoryProvider);
    setState(() {
      _loadingCheckpoints = true;
      _selectedTourId = tourId;
      _error = null;
    });

    final cachedCheckpoints = await repository.getCachedCheckpoints(tourId);
    if (mounted) {
      setState(() {
        _checkpoints = cachedCheckpoints;
        _selectAttendanceItem(cachedCheckpoints, tourId);
      });
    }

    if (!refresh) {
      if (mounted) {
        setState(() => _loadingCheckpoints = false);
      }
      return;
    }

    try {
      final checkpoints = await repository.refreshCheckpoints(tourId);
      if (!mounted) return;
      setState(() {
        _checkpoints = checkpoints;
        _selectAttendanceItem(checkpoints, tourId);
      });
    } on Object {
      if (!mounted) return;
      setState(() {
        _message = cachedCheckpoints.isNotEmpty
            ? 'Đang dùng checkpoint đã lưu trên máy.'
            : _message;
        _error = cachedCheckpoints.isEmpty ? 'Chưa tải được checkpoint.' : null;
      });
    } finally {
      if (mounted) {
        setState(() => _loadingCheckpoints = false);
      }
    }
  }

  void _selectAttendanceItem(List<AttendanceCheckpoint> items, String tourId) {
    final planItemId = _activeSession?.tourId == tourId
        ? _activeSession?.planItemId
        : _planItemOrFirst(_selectedPlanItemId, items);
    final selected = items
        .where((item) => item.planItemId == planItemId)
        .firstOrNull;
    _selectedPlanItemId = selected?.planItemId;
    _selectedCheckpointId = selected?.checkpointId;
  }

  Future<void> _loadStudents(String tourId, {required bool refresh}) async {
    final repository = ref.read(offlineAttendanceRepositoryProvider);
    final vehicleId = _selectedVehicleId;
    setState(() {
      _loadingStudents = true;
      _selectedTourId = tourId;
      _error = null;
    });

    final cachedStudents = await repository.getCachedStudents(
      tourId,
      operationVehicleId: vehicleId,
    );
    if (mounted) {
      setState(() {
        _students = cachedStudents;
        _selectedVehicleId = _vehicleOrFirst(
          _selectedVehicleId,
          cachedStudents,
        );
      });
    }

    if (!refresh) {
      if (mounted) {
        setState(() => _loadingStudents = false);
      }
      return;
    }

    try {
      final students = await repository.refreshStudents(
        tourId,
        operationVehicleId: vehicleId,
      );
      final queue = await repository.getQueue();
      if (!mounted) return;
      setState(() {
        _students = students;
        _selectedVehicleId = _vehicleOrFirst(_selectedVehicleId, students);
        _queue = queue;
        _message = 'Đã cập nhật roster ${students.length} học sinh.';
      });
    } on Object {
      if (!mounted) return;
      setState(() {
        _message = cachedStudents.isNotEmpty
            ? 'Đang dùng roster đã lưu trên máy.'
            : null;
        _error = cachedStudents.isEmpty ? 'Chưa tải được roster.' : null;
      });
    } finally {
      if (mounted) {
        setState(() => _loadingStudents = false);
      }
    }
  }

  Future<void> _loadSessions(String tourId) async {
    if (!_hasConnection) {
      if (mounted) {
        setState(() => _sessions = const []);
      }
      return;
    }
    final repository = ref.read(offlineAttendanceRepositoryProvider);
    try {
      final sessions = await repository.refreshSessions(tourId);
      if (!mounted) return;
      setState(() => _sessions = sessions);
    } on Object catch (error) {
      if (!mounted) return;
      setState(() {
        _error = _friendlyError(
          error,
          fallback: 'Chưa tải được danh sách session điểm danh.',
        );
      });
    }
  }

  Future<void> _loadFaceTemplates(
    String tourId, {
    required bool refresh,
  }) async {
    final repository = ref.read(offlineAttendanceRepositoryProvider);
    // Scoped to the vehicle this screen is already on — see FaceVectorService
    // .listOfflineFaceTemplates's comment: downloading every student's biometric vector for the
    // whole tour was both unnecessary (bigger on-device search space, slower) and more data than
    // the device needs to hold.
    final vehicleId = _selectedVehicleId;
    setState(() {
      _loadingFaceTemplates = true;
      _selectedTourId = tourId;
      _error = null;
    });

    final cachedTemplates = await repository.getCachedFaceTemplates(
      tourId,
      operationVehicleId: vehicleId,
    );
    if (mounted) {
      setState(() => _faceTemplates = cachedTemplates);
    }

    if (!refresh) {
      if (mounted) {
        setState(() => _loadingFaceTemplates = false);
      }
      return;
    }

    try {
      final templates = await repository.refreshFaceTemplates(
        tourId,
        operationVehicleId: vehicleId,
      );
      if (!mounted) return;
      setState(() {
        _faceTemplates = templates;
        if (_mode == OfflineAttendanceMode.face) {
          _message = 'Đã tải ${templates.length} mẫu khuôn mặt offline.';
        }
      });
    } on Object {
      if (!mounted) return;
      setState(() {
        _message = cachedTemplates.isNotEmpty
            ? 'Đang dùng mẫu khuôn mặt đã lưu trên máy.'
            : _message;
        _error = cachedTemplates.isEmpty && _mode == OfflineAttendanceMode.face
            ? 'Chưa tải được mẫu khuôn mặt để điểm danh khuôn mặt offline.'
            : null;
      });
    } finally {
      if (mounted) {
        setState(() => _loadingFaceTemplates = false);
      }
    }
  }

  Future<void> _startSession({OfflineAttendanceMode? mode}) async {
    final tourId = _selectedTourId;
    final planItemId = _selectedPlanItemId;
    final checkpointId = _selectedCheckpointId;
    final vehicleId = _selectedVehicleId;
    if (tourId == null || tourId.isEmpty) {
      _setError('Chọn tour trước khi mở phiên điểm danh.');
      return;
    }
    if (checkpointId == null || checkpointId.isEmpty) {
      _setError('Chọn checkpoint trước khi mở phiên điểm danh.');
      return;
    }
    if (vehicleId == null || vehicleId.isEmpty) {
      _setError('Chọn xe trước khi mở phiên điểm danh.');
      return;
    }
    if (planItemId == null || planItemId.isEmpty) {
      _setError('Mốc điểm danh chưa được nối với kế hoạch vận hành.');
      return;
    }

    setState(() {
      _startingSession = true;
      _message = null;
      _error = null;
    });

    final reopeningClosed = _sessionClosed;

    try {
      final session = await ref
          .read(offlineAttendanceRepositoryProvider)
          .startSession(
            planItemId: planItemId,
            tourId: tourId,
            checkpointId: checkpointId,
            operationVehicleId: vehicleId,
            sessionName: _sessionNameController.text,
            sessionType: _sessionType(mode ?? _mode),
          );
      final queue = await ref
          .read(offlineAttendanceRepositoryProvider)
          .getQueue();
      if (!mounted) return;
      setState(() {
        _activeSession = session;
        _queue = queue;
        _mode = mode ?? _mode;
        // showFaceScanner (see build()) is `_mode == face && _contentView == scanner` — the stray
        // `&& !_hasConnection` here used to matter when there was a separate online-only face
        // screen, but now that online+offline both scan in-page, gating on connectivity meant
        // opening a NEW session while online (in face mode) flipped _contentView to `students`
        // while the tab still showed `face` selected: the roster list rendered under a
        // still-highlighted face tab. Reported 2026-08-26 — repro: closed session's checkpoint →
        // face tab → "Mở phiên mới" while online.
        _contentView = _mode == OfflineAttendanceMode.face
            ? _AttendanceContentView.scanner
            : _AttendanceContentView.students;
        _message = reopeningClosed
            ? 'Đã mở lại phiên điểm danh — giữ kết quả trước đó để chỉnh sửa.'
            : 'Đã mở phiên điểm danh cho ${session.studentCount} học sinh.';
      });
      if (_hasConnection) {
        await _loadSessions(tourId);
        await _loadSessionResults();
      }
    } on Object catch (error) {
      _setError(
        _friendlyError(error, fallback: 'Chưa mở được phiên điểm danh.'),
      );
    } finally {
      if (mounted) {
        setState(() => _startingSession = false);
      }
    }
  }

  Future<void> _selectSession(AttendanceSessionSummary summary) async {
    final tourId = _selectedTourId;
    if (tourId == null) return;
    final checkpoint =
        _checkpoints
            .where(
              (item) =>
                  item.planItemId ==
                  (summary.planItemId ?? _selectedPlanItemId),
            )
            .firstOrNull ??
        _checkpoints
            .where((item) => item.checkpointId == summary.checkpointId)
            .firstOrNull;
    final session = AttendanceSessionDraft(
      sessionId: summary.sessionId,
      planItemId:
          summary.planItemId ??
          checkpoint?.planItemId ??
          _selectedPlanItemId ??
          '',
      tourId: tourId,
      checkpointId: summary.checkpointId,
      // Trust the backend's own record of which vehicle this session belongs to over whatever
      // happens to be selected locally right now — see AttendanceSessionSummary.operationVehicleId.
      // Only falls back to the local selection for sessions from before that field existed.
      operationVehicleId:
          summary.operationVehicleId ?? _selectedVehicleId ?? '',
      status: summary.status,
      studentCount: _filteredStudents.length,
      startedAt: summary.startedAt ?? DateTime.now().toUtc(),
      sessionName: summary.sessionName,
      sessionType: summary.sessionType,
    );
    try {
      final results = await ref
          .read(offlineAttendanceRepositoryProvider)
          .getSessionResults(summary.sessionId);
      if (!mounted) return;
      setState(() {
        _activeSession = session;
        _selectedPlanItemId =
            summary.planItemId ?? checkpoint?.planItemId ?? _selectedPlanItemId;
        _selectedCheckpointId = summary.checkpointId;
        _sessionResults = results;
        _mode = (summary.sessionType ?? '').toUpperCase() == 'FACE'
            ? OfflineAttendanceMode.face
            : OfflineAttendanceMode.manual;
        _contentView = _AttendanceContentView.students;
        _message = summary.status.toUpperCase() == 'CLOSED'
            ? 'Session đã kết thúc. Danh sách bên dưới là kết quả đã chốt.'
            : 'Đã chọn session điểm danh.';
        _error = null;
      });
    } on Object catch (error) {
      _setError(
        _friendlyError(error, fallback: 'Chưa tải được session điểm danh.'),
      );
    }
  }

  Future<void> _closeSession() async {
    final session = _activeSession;
    if (session == null || session.sessionId.isEmpty) {
      _setError('Chọn hoặc mở session trước khi kết thúc.');
      return;
    }
    // Fail fast, client-side, before even attempting the network call/offline queue — matches
    // the backend's ATT-010 refusal (closeSession() no longer auto-marks PENDING students ABSENT
    // and closes anyway; every student must be explicitly accounted for first). Checking here too
    // avoids queuing a close that would only fail hours later, once synced, when offline.
    if (_pendingStudentCount > 0) {
      _setError(
        'Bạn cần điểm danh hết học sinh trước khi đóng phiên (còn $_pendingStudentCount em chưa điểm danh).',
      );
      return;
    }
    setState(() {
      _closingSession = true;
      _message = null;
      _error = null;
    });
    if (!_hasConnection || session.sessionId.startsWith('local-')) {
      await _queueCloseSession(session);
      if (mounted) {
        setState(() => _closingSession = false);
      }
      return;
    }
    try {
      final results = await ref
          .read(offlineAttendanceRepositoryProvider)
          .closeSession(session);
      if (!mounted) return;
      setState(() {
        _sessionResults = results;
        _activeSession = AttendanceSessionDraft(
          sessionId: session.sessionId,
          planItemId: session.planItemId,
          tourId: session.tourId,
          checkpointId: session.checkpointId,
          operationVehicleId: session.operationVehicleId,
          status: 'CLOSED',
          studentCount: session.studentCount,
          startedAt: session.startedAt,
          sessionName: session.sessionName,
          sessionType: session.sessionType,
        );
        // Backend now refuses to close while any student is still PENDING (ATT-010) instead of
        // auto-marking them ABSENT — reaching this line means every student was already
        // accounted for before the tap.
        _message = 'Đã đóng phiên. Danh sách bên dưới là kết quả đã chốt.';
      });
      await _loadSessions(session.tourId);
    } on Object catch (error) {
      if (_looksOffline(error)) {
        if (mounted) {
          setState(() => _hasConnection = false);
        }
        await _queueCloseSession(session);
      } else {
        _setError(
          _friendlyError(error, fallback: 'Chưa kết thúc được session.'),
        );
      }
    } finally {
      if (mounted) {
        setState(() => _closingSession = false);
      }
    }
  }

  Future<void> _queueCloseSession(AttendanceSessionDraft session) async {
    await ref
        .read(offlineAttendanceRepositoryProvider)
        .queueCloseSession(session);
    final commands = await ref
        .read(offlineAttendanceRepositoryProvider)
        .getCommandQueue();
    final activeSession = await ref
        .read(offlineAttendanceRepositoryProvider)
        .getActiveSession(
          tourId: session.tourId,
          planItemId: session.planItemId,
        );
    if (!mounted) return;
    setState(() {
      _commands = commands;
      _activeSession = activeSession ?? _activeSession;
      _message =
          'Đã lưu lệnh đóng phiên trên máy. Khi có mạng, app sẽ đồng bộ bản ghi và đóng phiên trên server.';
      _error = null;
    });
  }

  Future<void> _handleManualStudentStatusSelected(
    AttendanceStudent student,
    String status,
  ) async {
    final normalizedStatus = status.toUpperCase();
    String? reason;
    if (_mode == OfflineAttendanceMode.manual && normalizedStatus == 'ABSENT') {
      reason = await _showAbsentReasonDialog(student);
      if (reason == null) return;
    }
    if (!mounted) return;
    await _markStudent(student, normalizedStatus, reason: reason);
  }

  Future<String?> _showAbsentReasonDialog(AttendanceStudent student) async {
    return showDialog<String>(
      context: context,
      barrierDismissible: false,
      builder: (dialogContext) =>
          _AbsentReasonDialog(studentName: student.fullName),
    );
  }

  /// Replaces (or inserts/removes) one student's record in [_sessionResults] without
  /// re-fetching the whole session — keeps [_recordsByStudent]/[_statusForStudent] in
  /// sync for optimistic updates and for reconciling with the server's response.
  /// Passing `record: null` removes any locally-patched entry (used to roll back an
  /// optimistic update after a real failure).
  void _patchRecordLocally(
    String rosterStudentId,
    AttendanceRecordItem? record,
  ) {
    if (!mounted) return;
    final current = _sessionResults;
    if (current == null) return;
    final records = [...current.records];
    final index = records.indexWhere(
      (r) => r.rosterStudentId == rosterStudentId,
    );
    if (record == null) {
      if (index < 0) return;
      records.removeAt(index);
    } else if (index >= 0) {
      records[index] = record;
    } else {
      records.add(record);
    }
    final updated = AttendanceSessionResults(
      sessionId: current.sessionId,
      status: current.status,
      summary: current.summary,
      records: records,
    );
    setState(() => _sessionResults = updated);
    // Cache every patch right away, not just full getSessionResults() fetches — a mark made
    // while ONLINE only ever lives in this in-memory object otherwise (see
    // getCachedSessionResults' doc comment). If the guide backs out to the itinerary before any
    // full refresh happens, the cache must already reflect the tap that just landed.
    unawaited(
      ref
          .read(offlineAttendanceRepositoryProvider)
          .cacheSessionResults(updated),
    );
  }

  Future<void> _markStudent(
    AttendanceStudent student,
    String status, {
    String? reason,
  }) async {
    final session = _activeSession;
    if (session == null || session.tourId != _selectedTourId) {
      _setError('Mở phiên điểm danh cho tour này trước.');
      return;
    }
    if (session.status.toUpperCase() == 'CLOSED') {
      _setError(
        'Phiên đã đóng — không thể sửa Có/Vắng. Nhấn «Mở lại phiên» để chỉnh sửa kết quả gần nhất.',
      );
      return;
    }

    // Optimistic update: reflect the tap in the UI immediately, before the network
    // call resolves — the record already exists (seeded PENDING at session start),
    // so this is a reconciled overwrite, reverted below only on a real (non-offline)
    // failure. This is what actually fixes the felt latency; the network call below
    // still happens, just no longer blocks the visible tick.
    final previousRecord = _recordsByStudent[student.rosterStudentId];
    _patchRecordLocally(
      student.rosterStudentId,
      AttendanceRecordItem(
        rosterStudentId: student.rosterStudentId,
        status: status,
        checkpointId: previousRecord?.checkpointId ?? _selectedCheckpointId,
        studentName: previousRecord?.studentName ?? student.fullName,
        method: 'MANUAL_OVERRIDE',
        overrideReason: reason ?? previousRecord?.overrideReason,
      ),
    );

    // Same guard as _closeSession(): _hasConnection alone isn't enough — a session opened
    // while briefly offline (or raced with its own startSession() call) still carries a
    // 'local-...' placeholder id until _materializeLocalSessionsBeforeSync() swaps it for a
    // real server UUID during the next sync. Sending that placeholder straight to
    // PUT .../records/{rosterStudentId}/override throws a UUID parse error server-side
    // (MethodArgumentTypeMismatchException) instead of ever reaching the offline queue below.
    if (_hasConnection && !session.sessionId.startsWith('local-')) {
      try {
        final updated = await ref
            .read(offlineAttendanceRepositoryProvider)
            .overrideRecord(
              sessionId: session.sessionId,
              rosterStudentId: student.rosterStudentId,
              finalStatus: status,
              checkpointId: _selectedCheckpointId,
              reason: reason ?? 'Cập nhật thủ công từ mobile',
            );
        if (!mounted) return;
        // Reconcile with the server's own record instead of re-fetching the whole
        // session — the override response already carries everything needed.
        _patchRecordLocally(student.rosterStudentId, updated);
        setState(() {
          _message =
              '${student.fullName}: ${_statusLabel(status)} đã cập nhật.';
          _error = null;
        });
        return;
      } on Object catch (error) {
        if (!_looksOffline(error)) {
          if (mounted) {
            _patchRecordLocally(student.rosterStudentId, previousRecord);
          }
          _setError(
            _friendlyError(error, fallback: 'Chưa cập nhật được điểm danh.'),
          );
          return;
        }
        if (mounted) {
          setState(() => _hasConnection = false);
        }
      }
    }

    await ref
        .read(offlineAttendanceRepositoryProvider)
        .markStudent(
          session: session,
          student: student,
          finalStatus: status,
          reason: reason,
        );
    final queue = await ref
        .read(offlineAttendanceRepositoryProvider)
        .getQueue();
    if (!mounted) return;
    setState(() {
      _queue = queue;
      _message = '${student.fullName}: ${_statusLabel(status)} đã lưu cục bộ.';
      _error = null;
    });
  }

  Future<void> _loadSessionResults() async {
    final sessionId = _activeSession?.sessionId;
    // Same 'local-' guard as _closeSession()/_markStudent() — this session may have been
    // restored from the local snapshot before its startSession() ever synced to the server, in
    // which case sessionId is still a placeholder and GET .../results/{sessionId} would 400 on
    // the UUID parse rather than actually loading anything.
    if (sessionId == null ||
        sessionId.isEmpty ||
        !_hasConnection ||
        sessionId.startsWith('local-')) {
      return;
    }
    // Called both from a mounted-guarded context (_handleConnectivityChanged) and directly from
    // _bootstrap()'s tail end, after several of its own awaits with no fresh mounted check right
    // before this call — so this entry-point setState needs its own guard too (see the same
    // "setState() called after dispose()" note on _prepareItineraryLaunch above).
    if (!mounted) return;
    setState(() {
      _loadingResults = true;
      _error = null;
    });
    try {
      final results = await ref
          .read(offlineAttendanceRepositoryProvider)
          .getSessionResults(sessionId);
      if (!mounted) return;
      setState(() => _sessionResults = results);
    } on Object catch (error) {
      if (!mounted) return;
      if (_looksOffline(error)) {
        setState(() {
          _hasConnection = false;
          _message = 'Thiết bị mất kết nối. Đã chuyển sang chế độ offline.';
        });
      } else {
        setState(() {
          _error = _friendlyError(
            error,
            fallback: 'Chưa tải được trạng thái điểm danh.',
          );
        });
      }
    } finally {
      if (mounted) {
        setState(() => _loadingResults = false);
      }
    }
  }

  // Unified capture entry point: the camera stays live continuously (LiveFaceCapturePanel's
  // continuousMode — see _OfflineFaceModeView below) regardless of connectivity. Each capture is
  // handed off in the background (not awaited by the caller) so scanning never pauses for a
  // result; the match itself branches on _hasConnection — server-side (authoritative, matches the
  // full enrolled roster) when online, on-device against the cached templates when offline — but
  // both report through the same SnackBar-based _showFaceResultSnackBar, matching what used to be
  // the online-only face_attendance_page's UX.
  Future<void> _onFaceCaptured(
    XFile file,
    MobileFaceDetectionResult detection,
    DateTime stableDetectedAt,
  ) async {
    if (!mounted) return;
    final session = _activeSession;
    if (session == null || session.tourId != _selectedTourId) {
      await _deleteQuietly(file.path);
      _showFaceResultSnackBar(
        'Mở phiên điểm danh trước khi quét khuôn mặt.',
        isError: true,
      );
      return;
    }

    setState(() => _inFlightCaptures += 1);
    try {
      if (_hasConnection) {
        await _submitOnlineFaceCapture(file, session);
      } else {
        await _submitOfflineFaceCapture(file, session);
      }
    } finally {
      await _deleteQuietly(file.path);
      if (mounted) {
        setState(() => _inFlightCaptures -= 1);
      }
    }
  }

  Future<void> _submitOnlineFaceCapture(
    XFile file,
    AttendanceSessionDraft session,
  ) async {
    final tourId = _selectedTourId;
    final checkpointId = _selectedCheckpointId;
    if (tourId == null || checkpointId == null || checkpointId.isEmpty) {
      _showFaceResultSnackBar(
        'Thiếu thông tin tour/checkpoint. Kiểm tra lại lựa chọn.',
        isError: true,
      );
      return;
    }
    AttendanceTour? tour;
    for (final candidate in _tours) {
      if (candidate.tourId == tourId) {
        tour = candidate;
        break;
      }
    }

    try {
      final face = await ref
          .read(mobileFaceEmbeddingServiceProvider)
          .createEmbedding(file.path);
      final result = await ref
          .read(faceRemoteDataSourceProvider)
          .captureAttendance(
            tourId: tourId,
            schoolId: tour?.schoolId,
            checkpointId: checkpointId,
            attendanceSessionId: session.sessionId.startsWith('local-')
                ? null
                : session.sessionId,
            face: face,
            topK: 1,
          );
      if (!mounted) return;
      final matchedStudent = _studentForFaceResult(result);
      final recognized = _isFaceAttendanceAccepted(result);
      if (recognized && matchedStudent != null) {
        final className = matchedStudent.className;
        _showFaceResultSnackBar(
          '${matchedStudent.fullName}${className == null ? '' : ' - lớp $className'} đã điểm danh.',
        );
        unawaited(_loadSessionResults());
      } else {
        final message = recognized && matchedStudent == null
            ? _outOfVehicleAttendanceMessage
            : _faceAttendanceResultMessage(result);
        _showFaceResultSnackBar(message, isError: true);
      }
    } on Object catch (error) {
      if (!mounted) return;
      _showFaceResultSnackBar(
        _friendlyError(error, fallback: 'Chưa quét được khuôn mặt.'),
        isError: true,
      );
    }
  }

  Future<void> _submitOfflineFaceCapture(
    XFile file,
    AttendanceSessionDraft session,
  ) async {
    if (_faceTemplates.isEmpty) {
      _showFaceResultSnackBar(
        'Chưa có mẫu khuôn mặt offline cho tour này.',
        isError: true,
      );
      return;
    }
    try {
      final probe = await ref
          .read(mobileFaceEmbeddingServiceProvider)
          .createEmbedding(file.path);
      final match = _bestFaceMatch(probe.embedding);
      if (match == null || match.score < 0.72) {
        _showFaceResultSnackBar(
          'Không tìm thấy học sinh phù hợp trong cache offline.',
          isError: true,
        );
        return;
      }
      final student = _studentByRosterId(match.template.rosterStudentId);
      if (student == null) {
        _showFaceResultSnackBar(
          'Mẫu khuôn mặt không khớp roster đã cache.',
          isError: true,
        );
        return;
      }

      await ref
          .read(offlineAttendanceRepositoryProvider)
          .markStudent(
            session: session,
            student: student,
            finalStatus: 'PRESENT',
          );
      final queue = await ref
          .read(offlineAttendanceRepositoryProvider)
          .getQueue();
      if (!mounted) return;
      setState(() => _queue = queue);
      final className = student.className;
      _showFaceResultSnackBar(
        '${student.fullName}${className == null ? '' : ' - lớp $className'} đã điểm danh (offline).',
      );
    } on Object catch (error) {
      if (!mounted) return;
      _showFaceResultSnackBar(
        _friendlyError(error, fallback: 'Chưa quét được khuôn mặt.'),
        isError: true,
      );
    }
  }

  void _showFaceResultSnackBar(String message, {bool isError = false}) {
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        duration: Duration(seconds: isError ? 4 : 3),
        backgroundColor: isError ? AppTheme.accentRed : AppTheme.accentGreen,
        content: Text(
          message,
          style: const TextStyle(
            color: Colors.white,
            fontWeight: FontWeight.w600,
          ),
        ),
      ),
    );
  }

  // _students is already scoped to _selectedVehicleId (see _loadStudents' operationVehicleId
  // param) — equivalent to face_attendance_page's old _studentsForVehicle.
  AttendanceStudent? _studentForFaceResult(
    FaceAttendanceCaptureResult? result,
  ) {
    if (result == null) return null;
    final ids = <String>{
      if (result.detectedStudentId != null) result.detectedStudentId!,
      for (final candidate in result.candidates) ...[
        if (candidate.rosterStudentId != null) candidate.rosterStudentId!,
        candidate.studentId,
      ],
    }.where((id) => id.trim().isNotEmpty).toSet();
    for (final student in _students) {
      if (ids.contains(student.rosterStudentId)) return student;
    }
    return null;
  }

  bool _isFaceAttendanceAccepted(FaceAttendanceCaptureResult result) {
    final value = result.result.toUpperCase();
    return value == 'MATCHED' ||
        (value == 'LOW_CONFIDENCE' && result.confidence >= 0.60);
  }

  String _faceAttendanceResultMessage(FaceAttendanceCaptureResult result) {
    final value = result.result.toUpperCase();
    if (value == 'OUT_OF_VEHICLE') {
      return _outOfVehicleAttendanceMessage;
    }
    if (value == 'LOW_CONFIDENCE') {
      return 'Khuôn mặt gần giống học sinh trong roster nhưng chưa đủ chắc chắn để điểm danh. '
          'Vui lòng quét lại với mặt rõ hơn.';
    }
    if (value == 'NOT_MATCHED') {
      return 'Chưa tìm thấy học sinh phù hợp trong roster của tour này.';
    }
    return 'Chưa điểm danh được. Vui lòng quét lại.';
  }

  Future<void> _deleteQuietly(String path) async {
    try {
      final file = File(path);
      if (await file.exists()) {
        await file.delete();
      }
    } catch (_) {}
  }

  Future<void> _autoSyncPending() async {
    if (_syncing || !_hasConnection) return;
    final repository = ref.read(offlineAttendanceRepositoryProvider);
    final pendingRecords = await repository.getPendingQueue();
    final pendingCommands = await repository.getPendingCommands();
    if (!mounted ||
        !_hasConnection ||
        _syncing ||
        (pendingRecords.isEmpty && pendingCommands.isEmpty)) {
      return;
    }
    await _syncPending(showSnackBar: false, automatic: true);
  }

  Future<void> _syncPending({
    bool showSnackBar = true,
    bool automatic = false,
  }) async {
    final repository = ref.read(offlineAttendanceRepositoryProvider);
    final pending =
        (await repository.getPendingQueue()).length +
        (await repository.getPendingCommands()).length;
    if (pending == 0) {
      if (!automatic && mounted) {
        setState(() {
          _message = 'Không có bản ghi chờ đồng bộ.';
          _error = null;
        });
      }
      return;
    }

    if (!mounted) return;
    setState(() {
      _syncing = true;
      _message = null;
      _error = null;
    });

    try {
      final summary = await repository.syncPending();
      final queue = await repository.getQueue();
      final commands = await repository.getCommandQueue();
      final syncTourId = _selectedTourId;
      final syncPlanItemId = _selectedPlanItemId;
      final activeSession =
          (syncTourId != null &&
              syncTourId.isNotEmpty &&
              syncPlanItemId != null &&
              syncPlanItemId.isNotEmpty)
          ? await repository.getActiveSession(
              tourId: syncTourId,
              planItemId: syncPlanItemId,
            )
          : null;
      if (!mounted) return;
      setState(() {
        _queue = queue;
        _commands = commands;
        _activeSession = activeSession ?? _activeSession;
      });
      // A just-synced mark is removed from the local queue right away (see
      // applySyncSummary/_marksByStudent), but _statusForStudent's next fallback —
      // _recordsByStudent, sourced from _sessionResults — is still whatever was fetched before
      // this sync. Nothing else refreshes it, so the student's tick visibly disappears for a few
      // seconds until some unrelated event reloads the page (e.g. exiting to the itinerary and
      // tapping back in re-runs the full bootstrap). Refresh it here, before announcing success,
      // so there's no gap and no risk of this call's own transient _message/_error clobbering the
      // sync-result message set below.
      if (_hasConnection) {
        await _loadSessionResults();
      }
      if (!mounted) return;
      setState(() {
        _message = automatic
            ? 'Đã tự động đồng bộ ${summary.synced} bản ghi, ${summary.conflicts} xung đột.'
            : 'Đã đồng bộ ${summary.synced} bản ghi, ${summary.conflicts} xung đột.';
        _error = null;
      });
      if (!showSnackBar || !mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(
            'Đồng bộ xong: ${summary.synced} bản ghi'
            '${summary.conflicts > 0 ? ', ${summary.conflicts} xung đột' : ''}.',
          ),
        ),
      );
    } on Object catch (error) {
      _setError(
        _friendlyError(
          error,
          fallback: 'Chưa đồng bộ được. Bản ghi vẫn lưu trên máy.',
        ),
      );
    } finally {
      if (mounted) {
        setState(() => _syncing = false);
      }
    }
  }

  void _setError(String message) {
    if (!mounted) return;
    setState(() {
      _error = message;
      _message = null;
    });
  }

  List<AttendanceStudent> get _filteredStudents {
    final vehicleId = _selectedVehicleId;
    Iterable<AttendanceStudent> source = _students;
    if (vehicleId != null && vehicleId.isNotEmpty) {
      source = source.where(
        (student) => student.operationVehicleId == vehicleId,
      );
    }
    final query = _searchController.text.trim().toLowerCase();
    if (query.isEmpty) return source.toList();
    return source.where((student) {
      final haystack = [
        student.fullName,
        student.studentCode ?? '',
        student.className ?? '',
      ].join(' ').toLowerCase();
      return haystack.contains(query);
    }).toList();
  }

  Map<String, OfflineAttendanceMark> get _marksByStudent {
    final sessionId = _activeSession?.sessionId;
    return {
      for (final mark in _queue)
        if (mark.attendanceSessionId == sessionId) mark.rosterStudentId: mark,
    };
  }

  Map<String, AttendanceRecordItem> get _recordsByStudent {
    final results = _sessionResults;
    // Guard against showing results fetched for a DIFFERENT session — e.g. right after
    // _startSession()/_selectSession() sets a new _activeSession while offline, before
    // _loadSessionResults() has had a chance to run for it (it's skipped entirely while
    // offline). Without this check, a student marked in a previous session could appear
    // (wrongly) marked in a brand new one just because _sessionResults hadn't been cleared yet.
    if (results == null || results.sessionId != _activeSession?.sessionId) {
      return const {};
    }
    return {
      for (final record in results.records)
        if (record.rosterStudentId.isNotEmpty) record.rosterStudentId: record,
    };
  }

  List<AttendanceSessionSummary> get _sessionsForSelectedCheckpoint {
    final planItemId = (_selectedPlanItemId ?? '').trim();
    final checkpointId = _selectedCheckpointId;
    return _sessions.where((session) {
      final sessionPlanItemId = (session.planItemId ?? '').trim();
      if (planItemId.isNotEmpty) {
        if (sessionPlanItemId.isNotEmpty) {
          return sessionPlanItemId == planItemId;
        }
        if (checkpointId == null || session.checkpointId != checkpointId) {
          return false;
        }
        final itemsAtCheckpoint = _checkpoints
            .where((item) => item.checkpointId == checkpointId)
            .length;
        return itemsAtCheckpoint <= 1;
      }
      return checkpointId != null &&
          checkpointId.isNotEmpty &&
          session.checkpointId == checkpointId;
    }).toList();
  }

  int get _pendingCount =>
      _queue.where((record) => record.isPendingSync).length +
      _commands.where((command) => command.isPendingSync).length;

  int get _conflictCount =>
      _queue.where((record) => !record.isPendingSync).length +
      _commands.where((command) => !command.isPendingSync).length;

  // Reuses _statusForStudent (not a separate _hasConnection-gated calculation, which was the
  // same bug as _statusForStudent itself had — see its comment) so the count shown in
  // _StatusPanel/"Đã điểm danh x/n em" never disagrees with what each student's row actually
  // displays, online or offline.
  int get _markedCount => _students
      .where((student) => _statusForStudent(student) != 'PENDING')
      .length;

  int get _presentCount => _students
      .where((student) => _statusForStudent(student) == 'PRESENT')
      .length;

  int get _absentCount => _students
      .where((student) => _statusForStudent(student) == 'ABSENT')
      .length;

  int get _pendingStudentCount => _students.length - _markedCount;

  // Roster students who actually have a face enrolled — the population the face scanner can ever
  // possibly recognize. _faceTemplates is already scoped to the selected vehicle (see
  // _loadFaceTemplates); intersecting with _students means a stray/stale template for a roster row
  // that no longer exists on this vehicle can't inflate the count.
  Set<String> get _faceEnrolledStudentIds {
    final enrolledIds = _faceTemplates
        .map((template) => template.rosterStudentId)
        .toSet();
    return _students
        .map((student) => student.rosterStudentId)
        .where(enrolledIds.contains)
        .toSet();
  }

  // Denominator for the face-scanner's "$markedCount/$total em" counter — how many of the roster
  // have a face enrolled, not the whole roster. A student with no enrolled face can never be
  // recognized by this scanner no matter what, so counting them against the total here would read
  // as the scanner failing on them instead of just having nothing to match.
  int get _faceEnrolledStudentCount => _faceEnrolledStudentIds.length;

  // Matching numerator — marked count restricted to the same enrolled population as
  // _faceEnrolledStudentCount, so this specific counter never shows more marked than its own
  // total (e.g. "9/8") just because some OTHER, non-enrolled student got marked manually.
  int get _faceEnrolledMarkedCount {
    final enrolledIds = _faceEnrolledStudentIds;
    return _students
        .where(
          (student) =>
              enrolledIds.contains(student.rosterStudentId) &&
              _statusForStudent(student) != 'PENDING',
        )
        .length;
  }

  bool get _canMark =>
      _activeSession != null &&
      _activeSession!.tourId == _selectedTourId &&
      _activeSession!.status.toUpperCase() == 'OPEN';

  bool get _sessionClosed =>
      _activeSession != null &&
      _activeSession!.tourId == _selectedTourId &&
      _activeSession!.status.toUpperCase() == 'CLOSED';

  // Continuous mode (see _onFaceCaptured) doesn't need to gate on a single in-flight capture or
  // "last recognized student" the way the old blocking flow did — the camera panel manages its
  // own per-capture cooldown internally.
  bool get _canFaceScan =>
      _mode == OfflineAttendanceMode.face &&
      _canMark &&
      !_loading &&
      !_loadingStudents;

  bool get _showFaceControls => _mode == OfflineAttendanceMode.face;

  /// Itinerary "session open" UI must match [_canMark], otherwise Có/Vắng stay
  /// disabled while "Mở phiên" is hidden (stale OPEN session from another tour).
  bool get _itinerarySessionOpen => widget.fromItinerary && _canMark;

  String _statusForStudent(AttendanceStudent student) {
    final localMark = _marksByStudent[student.rosterStudentId];
    if (localMark != null && localMark.isPendingSync) {
      return _normalizeAttendanceStatus(localMark.finalStatus);
    }
    // No _hasConnection gate here (removed — was the actual bug): a student marked while
    // online (via _markStudent()'s `overrideRecord` path, patched straight into
    // _sessionResults — never queued locally at all, see _patchRecordLocally) would otherwise
    // vanish back to "PENDING" the instant the device lost signal, even though the confirmed
    // record was sitting right there in memory the whole time. Staleness is now guarded by
    // _recordsByStudent itself checking the result's sessionId against the current active
    // session, not by whether we happen to be connected right this moment.
    final onlineRecord = _recordsByStudent[student.rosterStudentId];
    if (onlineRecord != null) {
      return _normalizeAttendanceStatus(onlineRecord.status);
    }
    return _normalizeAttendanceStatus(localMark?.finalStatus ?? 'PENDING');
  }

  String? _absentReasonForStudent(AttendanceStudent student) {
    final localMark = _marksByStudent[student.rosterStudentId];
    if (_normalizeAttendanceStatus(localMark?.finalStatus ?? '') == 'ABSENT') {
      final localReason = localMark?.reason.trim();
      if (localReason != null && localReason.isNotEmpty) return localReason;
    }

    final onlineRecord = _recordsByStudent[student.rosterStudentId];
    if (_hasConnection &&
        onlineRecord != null &&
        _normalizeAttendanceStatus(onlineRecord.status) == 'ABSENT') {
      final onlineReason = onlineRecord.overrideReason?.trim();
      if (onlineReason != null && onlineReason.isNotEmpty) {
        return onlineReason;
      }
    }

    return null;
  }

  bool _pendingSyncForStudent(AttendanceStudent student) {
    return _marksByStudent[student.rosterStudentId]?.isPendingSync == true;
  }

  AttendanceStudent? _studentByRosterId(String rosterStudentId) {
    for (final student in _students) {
      if (student.rosterStudentId == rosterStudentId) return student;
    }
    return null;
  }

  _FaceTemplateMatch? _bestFaceMatch(List<double> embedding) {
    _FaceTemplateMatch? best;
    for (final template in _faceTemplates) {
      final score = _cosineSimilarity(embedding, template.embedding);
      if (score == null) continue;
      if (best == null || score > best.score) {
        best = _FaceTemplateMatch(template: template, score: score);
      }
    }
    return best;
  }

  List<String> get _vehicleIds {
    final ids = _students
        .map((student) => student.operationVehicleId)
        .whereType<String>()
        .where((id) => id.isNotEmpty)
        .toSet()
        .toList();
    final selected = _selectedVehicleId;
    if (selected != null && selected.isNotEmpty && !ids.contains(selected)) {
      ids.insert(0, selected);
    }
    return ids;
  }

  String _vehicleDisplayLabel(String vehicleId) {
    for (final student in _students) {
      if (student.operationVehicleId == vehicleId) {
        final label = student.vehicleLabel?.trim();
        if (label != null && label.isNotEmpty) {
          return label;
        }
      }
    }
    if (vehicleId.length >= 8) {
      return 'Xe ${vehicleId.substring(0, 8)}';
    }
    return 'Xe $vehicleId';
  }

  @override
  Widget build(BuildContext context) {
    AttendanceTour? selectedTour;
    for (final tour in _tours) {
      if (tour.tourId == _selectedTourId) {
        selectedTour = tour;
        break;
      }
    }
    final filteredStudents = _filteredStudents;
    final marksByStudent = _marksByStudent;
    // Both now unified under the same in-page camera regardless of connectivity (see
    // _onFaceCaptured) — showStudentList no longer force-shows the roster just because the
    // device is online: that used to be the only way to reach the manual Có/Vắng buttons while a
    // separate online-only scanner screen existed, and it was also what let a manual "Vắng" tap
    // slip past the reason-dialog check (_mode == manual) while still nominally in face mode.
    final showFaceScanner =
        _mode == OfflineAttendanceMode.face &&
        _contentView == _AttendanceContentView.scanner;
    final showStudentList =
        _mode == OfflineAttendanceMode.manual ||
        _contentView == _AttendanceContentView.students;

    return Scaffold(
      backgroundColor: AppTheme.surfaceLight,
      appBar: AppBar(
        leading: buildAppBackLeading(context),
        title: Text(_hasConnection ? 'Điểm danh' : 'Điểm danh offline'),
        actions: [
          IconButton(
            tooltip: 'Đồng bộ bản ghi offline',
            onPressed: (_syncing || !_hasConnection) ? null : _syncPending,
            icon: _syncing
                ? const SizedBox.square(
                    dimension: 20,
                    child: CircularProgressIndicator(strokeWidth: 2),
                  )
                : const Icon(Icons.sync_rounded),
          ),
        ],
      ),
      body: SafeArea(
        child: Align(
          alignment: Alignment.topCenter,
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 760),
            // Column + Expanded (not Scaffold.bottomNavigationBar) so the sticky footer below
            // works regardless of whether this page owns the full screen or is embedded inside a
            // parent shell with its own bottom nav — bottomNavigationBar only sizes correctly
            // against the nearest Scaffold's own bounds, and got mis-measured when nested (footer
            // rendered at the top of this page's slice instead of pinned to its bottom).
            child: Column(
              children: [
                Expanded(
                  child: RefreshIndicator(
                    onRefresh: () => _refreshTours(),
                    child: ListView(
                      padding: const EdgeInsets.all(16),
                      children: [
                        _StatusPanel(
                          session: _activeSession,
                          selectedTourName: selectedTour?.tourName,
                          pendingCount: _pendingCount,
                          conflictCount: _conflictCount,
                          markedCount: _markedCount,
                          studentCount: filteredStudents.length,
                          presentCount: _presentCount,
                          absentCount: _absentCount,
                          pendingStudentCount: _pendingStudentCount,
                        ),
                        const SizedBox(height: 12),
                        if (_itinerarySessionOpen) ...[
                          _ItinerarySessionBanner(
                            sessionName:
                                _sessionNameController.text.trim().isEmpty
                                ? 'Phiên điểm danh'
                                : _sessionNameController.text.trim(),
                          ),
                          const SizedBox(height: 12),
                        ],
                        _ConnectionModeBanner(
                          hasConnection: _hasConnection,
                          pendingCount: _pendingCount,
                        ),
                        const SizedBox(height: 12),
                        if (!widget.fromItinerary)
                          _Panel(
                            child: Column(
                              children: [
                                // Tour/checkpoint/vehicle/session-name are all pre-filled and locked
                                // (onChanged: null / readOnly) whenever opened from the itinerary — which
                                // is the ONLY way into this screen in the current app (no route pushes
                                // here without fromItinerary=true). Showing 4 full-height dropdown-styled
                                // fields the guide can never actually interact with was pure scroll-past
                                // friction between them and the student list / scan button. The tour name
                                // is still shown up top in _StatusPanel's title; the checkpoint/session
                                // name reappears once a session is open via _ItinerarySessionBanner —
                                // nothing here is silently lost, just not repeated a 3rd time as inert
                                // form fields. Kept intact (unchanged) for the non-itinerary direct-entry
                                // case, where these are genuinely the only way to pick them.
                                if (!widget.fromItinerary) ...[
                                  DropdownButtonFormField<String>(
                                    isExpanded: true,
                                    key: ValueKey(
                                      'attendance-tour-${_selectedTourId ?? 'none'}-${_tours.length}',
                                    ),
                                    initialValue:
                                        _selectedTourId != null &&
                                            _tours.any(
                                              (tour) =>
                                                  tour.tourId ==
                                                  _selectedTourId,
                                            )
                                        ? _selectedTourId
                                        : null,
                                    decoration: const InputDecoration(
                                      labelText: 'Tour',
                                      prefixIcon: Icon(Icons.route_outlined),
                                    ),
                                    items: _tours
                                        .map(
                                          (tour) => DropdownMenuItem(
                                            value: tour.tourId,
                                            child: Text(
                                              tour.tourName,
                                              overflow: TextOverflow.ellipsis,
                                            ),
                                          ),
                                        )
                                        .toList(),
                                    onChanged: _loading || widget.fromItinerary
                                        ? null
                                        : (tourId) {
                                            if (tourId == null) return;
                                            Future.wait([
                                              _loadCheckpoints(
                                                tourId,
                                                refresh: true,
                                              ),
                                              _loadSessions(tourId),
                                              _loadStudents(
                                                tourId,
                                                refresh: true,
                                              ),
                                              _loadFaceTemplates(
                                                tourId,
                                                refresh: true,
                                              ),
                                            ]);
                                          },
                                  ),
                                  const SizedBox(height: 10),
                                  DropdownButtonFormField<String>(
                                    isExpanded: true,
                                    key: ValueKey(
                                      'attendance-plan-item-${_selectedPlanItemId ?? 'none'}-${_checkpoints.length}',
                                    ),
                                    initialValue:
                                        _selectedPlanItemId != null &&
                                            _checkpoints.any(
                                              (item) =>
                                                  item.planItemId ==
                                                  _selectedPlanItemId,
                                            )
                                        ? _selectedPlanItemId
                                        : null,
                                    decoration: InputDecoration(
                                      labelText: 'Lịch điểm danh',
                                      prefixIcon: _loadingCheckpoints
                                          ? const Padding(
                                              padding: EdgeInsets.all(12),
                                              child: SizedBox.square(
                                                dimension: 18,
                                                child:
                                                    CircularProgressIndicator(
                                                      strokeWidth: 2,
                                                    ),
                                              ),
                                            )
                                          : const Icon(Icons.place_outlined),
                                    ),
                                    items: _checkpoints
                                        .map(
                                          (checkpoint) => DropdownMenuItem(
                                            value: checkpoint.planItemId,
                                            child: Text(
                                              '${checkpoint.sortOrder + 1}. ${checkpoint.name} (${checkpoint.kind})',
                                              overflow: TextOverflow.ellipsis,
                                            ),
                                          ),
                                        )
                                        .toList(),
                                    onChanged:
                                        _loadingCheckpoints ||
                                            widget.fromItinerary
                                        ? null
                                        : (planItemId) {
                                            final selected = _checkpoints
                                                .where(
                                                  (item) =>
                                                      item.planItemId ==
                                                      planItemId,
                                                )
                                                .firstOrNull;
                                            setState(() {
                                              _selectedPlanItemId = planItemId;
                                              _selectedCheckpointId =
                                                  selected?.checkpointId;
                                              _sessionResults = null;
                                            });
                                          },
                                  ),
                                  const SizedBox(height: 10),
                                  DropdownButtonFormField<String>(
                                    isExpanded: true,
                                    initialValue:
                                        _vehicleIds.contains(_selectedVehicleId)
                                        ? _selectedVehicleId
                                        : null,
                                    decoration: const InputDecoration(
                                      labelText: 'Xe điểm danh',
                                      prefixIcon: Icon(
                                        Icons.directions_bus_outlined,
                                      ),
                                    ),
                                    items: _vehicleIds
                                        .map(
                                          (vehicleId) => DropdownMenuItem(
                                            value: vehicleId,
                                            child: Text(
                                              _vehicleDisplayLabel(vehicleId),
                                              overflow: TextOverflow.ellipsis,
                                            ),
                                          ),
                                        )
                                        .toList(),
                                    onChanged:
                                        _loadingStudents || widget.fromItinerary
                                        ? null
                                        : (vehicleId) {
                                            setState(() {
                                              _selectedVehicleId = vehicleId;
                                            });
                                            final tourId = _selectedTourId;
                                            if (tourId != null &&
                                                vehicleId != null) {
                                              _loadStudents(
                                                tourId,
                                                refresh: true,
                                              );
                                            }
                                          },
                                  ),
                                  const SizedBox(height: 10),
                                  TextField(
                                    controller: _sessionNameController,
                                    readOnly: widget.fromItinerary,
                                    decoration: const InputDecoration(
                                      labelText: 'Tên session',
                                      prefixIcon: Icon(
                                        Icons.edit_note_outlined,
                                      ),
                                    ),
                                  ),
                                  const SizedBox(height: 10),
                                ],
                              ],
                            ),
                          ),
                        const SizedBox(height: 12),
                        if (_showFaceControls) ...[
                          Row(
                            children: [
                              Expanded(
                                child: FilledButton.icon(
                                  onPressed: () {
                                    setState(() {
                                      _contentView =
                                          _AttendanceContentView.scanner;
                                      _faceScanRound += 1;
                                    });
                                  },
                                  icon: const Icon(Icons.camera_alt_outlined),
                                  label: Text(
                                    _hasConnection
                                        ? 'Quét khuôn mặt'
                                        : 'Quét offline',
                                  ),
                                ),
                              ),
                              if (_contentView ==
                                  _AttendanceContentView.scanner) ...[
                                const SizedBox(width: 8),
                                IconButton.outlined(
                                  tooltip: 'Xem danh sách',
                                  onPressed: () {
                                    setState(() {
                                      _contentView =
                                          _AttendanceContentView.students;
                                    });
                                  },
                                  icon: const Icon(Icons.groups_outlined),
                                ),
                              ],
                            ],
                          ),
                          const SizedBox(height: 12),
                        ],
                        if (_message != null) _Banner.success(_message!),
                        if (_error != null) _Banner.error(_error!),
                        if (showFaceScanner)
                          _OfflineFaceModeView(
                            key: ValueKey('offline-face-$_faceScanRound'),
                            faceService: ref.watch(
                              mobileFaceEmbeddingServiceProvider,
                            ),
                            enabled: _canFaceScan,
                            hasConnection: _hasConnection,
                            inFlightCaptures: _inFlightCaptures,
                            activeSession: _activeSession,
                            templateCount: _faceTemplates.length,
                            onCaptured: _onFaceCaptured,
                            // Unlike _StatusPanel's "$markedCount/$studentCount" chip up top (which
                            // counts the WHOLE vehicle roster), both numbers here are restricted to
                            // students who actually have a face enrolled — see _faceEnrolledMarkedCount
                            // /_faceEnrolledStudentCount. A student who was never enrolled can't be
                            // recognized by this scanner no matter what, so counting them against the
                            // total would make the scanner look like it's failing on them instead of
                            // just having nothing to match.
                            markedCount: _faceEnrolledMarkedCount,
                            totalCount: _faceEnrolledStudentCount,
                          ),
                        if (showStudentList) ...[
                          _Panel(
                            child: TextField(
                              controller: _searchController,
                              onChanged: (_) => setState(() {}),
                              decoration: const InputDecoration(
                                labelText: 'Tìm học sinh',
                                prefixIcon: Icon(Icons.search_rounded),
                              ),
                            ),
                          ),
                          const SizedBox(height: 12),
                          if (_loadingResults) ...[
                            const LinearProgressIndicator(),
                            const SizedBox(height: 12),
                          ],
                          if (_loading)
                            const _LoadingBlock()
                          else if (filteredStudents.isEmpty)
                            const _EmptyBlock()
                          else ...[
                            if (!_canMark) ...[
                              Material(
                                color: _sessionClosed
                                    ? AppTheme.accentGreen.withValues(
                                        alpha: 0.10,
                                      )
                                    : const Color(0xFFFFF7ED),
                                borderRadius: BorderRadius.circular(12),
                                child: Padding(
                                  padding: const EdgeInsets.all(12),
                                  child: Row(
                                    crossAxisAlignment:
                                        CrossAxisAlignment.start,
                                    children: [
                                      Icon(
                                        _sessionClosed
                                            ? Icons.lock_outline_rounded
                                            : Icons.info_outline_rounded,
                                        size: 18,
                                        color: _sessionClosed
                                            ? AppTheme.accentGreen
                                            : const Color(0xFF9A3412),
                                      ),
                                      const SizedBox(width: 8),
                                      Expanded(
                                        child: Text(
                                          _sessionClosed
                                              ? 'Phiên đã đóng — đang xem kết quả đã chốt. '
                                                    'Không thể sửa Có / Vắng trên phiên này.'
                                              : 'Chưa có phiên đang mở — nhấn «Mở phiên» ở trên '
                                                    'rồi mới chọn Có / Vắng.',
                                          style: TextStyle(
                                            color: _sessionClosed
                                                ? const Color(0xFF047857)
                                                : const Color(0xFF9A3412),
                                            fontSize: 13,
                                            height: 1.35,
                                            fontWeight: FontWeight.w600,
                                          ),
                                        ),
                                      ),
                                    ],
                                  ),
                                ),
                              ),
                              const SizedBox(height: 10),
                            ],
                            ListView.separated(
                              shrinkWrap: true,
                              physics: const NeverScrollableScrollPhysics(),
                              itemCount: filteredStudents.length,
                              separatorBuilder: (context, index) =>
                                  const SizedBox(height: 10),
                              itemBuilder: (context, index) {
                                final student = filteredStudents[index];
                                return _StudentTile(
                                  student: student,
                                  status: _statusForStudent(student),
                                  absentReason: _absentReasonForStudent(
                                    student,
                                  ),
                                  pendingSync: _pendingSyncForStudent(student),
                                  syncResult:
                                      marksByStudent[student.rosterStudentId]
                                          ?.syncResult,
                                  enabled: _canMark,
                                  onStatusSelected: (status) =>
                                      _handleManualStudentStatusSelected(
                                        student,
                                        status,
                                      ),
                                );
                              },
                            ),
                          ],
                        ],
                      ],
                    ),
                  ),
                ),
                // Pinned as a second Column item below the scrollable list — not
                // Scaffold.bottomNavigationBar, which only sizes correctly against the nearest
                // Scaffold's own bounds and mis-measured this page when it's embedded inside a parent
                // shell that has its own bottom nav (rendered at the top of this page's slice instead
                // of pinned to the bottom) — so mode/roster/session controls stay reachable without
                // scrolling back up past a long student list, regardless of how this page is hosted.
                Container(
                  padding: const EdgeInsets.fromLTRB(16, 10, 16, 10),
                  decoration: BoxDecoration(
                    color: AppTheme.surfaceLowest,
                    border: Border(
                      top: BorderSide(color: AppTheme.outlineVariant),
                    ),
                  ),
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      SizedBox(
                        width: double.infinity,
                        child: SegmentedButton<OfflineAttendanceMode>(
                          selected: {_mode},
                          onSelectionChanged: (values) {
                            if (values.isEmpty) return;
                            setState(() {
                              _mode = values.first;
                              _contentView = _mode == OfflineAttendanceMode.face
                                  ? _AttendanceContentView.scanner
                                  : _AttendanceContentView.students;
                            });
                          },
                          segments: const [
                            ButtonSegment(
                              value: OfflineAttendanceMode.face,
                              icon: Icon(Icons.face_retouching_natural),
                              label: Text('Khuôn mặt'),
                            ),
                            ButtonSegment(
                              value: OfflineAttendanceMode.manual,
                              icon: Icon(Icons.fact_check_outlined),
                              label: Text('Thủ công'),
                            ),
                          ],
                        ),
                      ),
                      const SizedBox(height: 10),
                      Row(
                        children: [
                          Expanded(
                            child: OutlinedButton.icon(
                              onPressed:
                                  (_loadingStudents ||
                                      _loadingFaceTemplates ||
                                      _selectedTourId == null)
                                  ? null
                                  : () => Future.wait([
                                      _loadStudents(
                                        _selectedTourId!,
                                        refresh: true,
                                      ),
                                      _loadFaceTemplates(
                                        _selectedTourId!,
                                        refresh: true,
                                      ),
                                    ]),
                              icon: _loadingStudents || _loadingFaceTemplates
                                  ? const SizedBox.square(
                                      dimension: 18,
                                      child: CircularProgressIndicator(
                                        strokeWidth: 2,
                                      ),
                                    )
                                  : const Icon(Icons.download_done_outlined),
                              label: const Text('Tải roster'),
                            ),
                          ),
                          const SizedBox(width: 8),
                          if (!_itinerarySessionOpen)
                            Expanded(
                              child: FilledButton.icon(
                                onPressed: _startingSession
                                    ? null
                                    : () => _startSession(mode: _mode),
                                icon: _startingSession
                                    ? const SizedBox.square(
                                        dimension: 18,
                                        child: CircularProgressIndicator(
                                          strokeWidth: 2,
                                        ),
                                      )
                                    : const Icon(Icons.play_circle_outline),
                                label: Text(
                                  _sessionClosed
                                      ? 'Mở lại phiên'
                                      : 'Mở phiên',
                                ),
                              ),
                            ),
                          if (!_itinerarySessionOpen) const SizedBox(width: 8),
                          if (_itinerarySessionOpen || _canMark)
                            Expanded(
                              child: FilledButton.icon(
                                onPressed: (_closingSession || !_canMark)
                                    ? null
                                    : _closeSession,
                                icon: _closingSession
                                    ? const SizedBox.square(
                                        dimension: 18,
                                        child: CircularProgressIndicator(
                                          strokeWidth: 2,
                                        ),
                                      )
                                    : const Icon(Icons.stop_circle_outlined),
                                label: const Text('Đóng phiên'),
                              ),
                            )
                          else
                            IconButton.outlined(
                              tooltip: 'Kết thúc session',
                              onPressed: (_closingSession || !_canMark)
                                  ? null
                                  : _closeSession,
                              icon: _closingSession
                                  ? const SizedBox.square(
                                      dimension: 18,
                                      child: CircularProgressIndicator(
                                        strokeWidth: 2,
                                      ),
                                    )
                                  : const Icon(Icons.stop_circle_outlined),
                            ),
                        ],
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class _StatusPanel extends StatelessWidget {
  const _StatusPanel({
    required this.session,
    required this.selectedTourName,
    required this.pendingCount,
    required this.conflictCount,
    required this.markedCount,
    required this.studentCount,
    required this.presentCount,
    required this.absentCount,
    required this.pendingStudentCount,
  });

  final AttendanceSessionDraft? session;
  final String? selectedTourName;
  final int pendingCount;
  final int conflictCount;
  final int markedCount;
  final int studentCount;
  final int presentCount;
  final int absentCount;
  final int pendingStudentCount;

  @override
  Widget build(BuildContext context) {
    final startedAt = session?.startedAt;
    return _Panel(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Icon(
                session == null
                    ? Icons.radio_button_unchecked
                    : Icons.check_circle_outline,
                color: session == null
                    ? AppTheme.onSurfaceVariant
                    : AppTheme.accentGreen,
              ),
              const SizedBox(width: 10),
              Expanded(
                child: Text(
                  session == null
                      ? 'Chưa mở phiên điểm danh'
                      : selectedTourName ?? 'Phiên đang mở',
                  style: Theme.of(context).textTheme.titleMedium?.copyWith(
                    fontWeight: FontWeight.w800,
                  ),
                ),
              ),
            ],
          ),
          if (startedAt != null) ...[
            const SizedBox(height: 6),
            Text(
              'Bắt đầu ${DateFormat('HH:mm dd/MM').format(startedAt.toLocal())}',
              style: Theme.of(
                context,
              ).textTheme.bodySmall?.copyWith(color: AppTheme.onSurfaceVariant),
            ),
          ],
          const SizedBox(height: 12),
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: [
              _MetricChip(
                label: 'Đã điểm danh',
                value: '$markedCount/$studentCount',
              ),
              _MetricChip(
                label: 'Có mặt',
                value: '$presentCount em',
                color: AppTheme.accentGreen,
              ),
              _MetricChip(
                label: 'Vắng mặt',
                value: '$absentCount em',
                color: AppTheme.accentRed,
              ),
              _MetricChip(
                label: 'Chưa điểm danh',
                value: '$pendingStudentCount em',
                color: AppTheme.onSurfaceVariant,
              ),
              _MetricChip(label: 'Chờ đồng bộ', value: '$pendingCount'),
              _MetricChip(label: 'Xung đột', value: '$conflictCount'),
            ],
          ),
        ],
      ),
    );
  }
}

class _ItinerarySessionBanner extends StatelessWidget {
  const _ItinerarySessionBanner({required this.sessionName});

  final String sessionName;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: AppTheme.accentGreen.withValues(alpha: 0.12),
        borderRadius: BorderRadius.circular(8),
        border: Border.all(color: AppTheme.accentGreen.withValues(alpha: 0.35)),
      ),
      child: Row(
        children: [
          const Icon(Icons.play_circle_fill, color: AppTheme.accentGreen),
          const SizedBox(width: 10),
          Expanded(
            child: Text(
              'Phiên điểm danh đang mở theo lịch trình: $sessionName',
              style: const TextStyle(fontWeight: FontWeight.w700, height: 1.4),
            ),
          ),
        ],
      ),
    );
  }
}

class _ConnectionModeBanner extends StatelessWidget {
  const _ConnectionModeBanner({
    required this.hasConnection,
    required this.pendingCount,
  });

  final bool hasConnection;
  final int pendingCount;

  @override
  Widget build(BuildContext context) {
    final color = hasConnection ? AppTheme.accentGreen : AppTheme.accentOrange;
    final message = hasConnection
        ? pendingCount > 0
              ? 'Đang online. Có $pendingCount bản ghi offline chờ đồng bộ.'
              : 'Đang online. Điểm danh thủ công cập nhật trực tiếp lên server.'
        : 'Thiết bị đang offline. Nhận diện khuôn mặt ngay trên máy, dữ liệu sẽ đồng bộ khi có mạng.';

    return Container(
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: color.withValues(alpha: 0.12),
        borderRadius: BorderRadius.circular(8),
        border: Border.all(color: color.withValues(alpha: 0.22)),
      ),
      child: Row(
        children: [
          Icon(
            hasConnection
                ? Icons.cloud_done_outlined
                : Icons.cloud_off_outlined,
            color: color,
          ),
          const SizedBox(width: 10),
          Expanded(
            child: Text(
              message,
              style: Theme.of(context).textTheme.bodyMedium?.copyWith(
                color: color,
                fontWeight: FontWeight.w700,
              ),
            ),
          ),
        ],
      ),
    );
  }
}

// Unified face-scan panel (used both online and offline — see _onFaceCaptured). Continuous
// scanning: the camera never stops for a capture to finish processing (matches what used to be
// face_attendance_page's online-only UX) — each capture reports its own result via SnackBar
// (_showFaceResultSnackBar) instead of hiding the camera behind a single blocking result card.
class _OfflineFaceModeView extends StatelessWidget {
  const _OfflineFaceModeView({
    super.key,
    required this.faceService,
    required this.enabled,
    required this.hasConnection,
    required this.inFlightCaptures,
    required this.activeSession,
    required this.templateCount,
    required this.onCaptured,
    required this.markedCount,
    required this.totalCount,
  });

  final MobileFaceEmbeddingService faceService;
  final bool enabled;
  final bool hasConnection;
  final int inFlightCaptures;
  final AttendanceSessionDraft? activeSession;
  final int templateCount;
  final void Function(
    XFile file,
    MobileFaceDetectionResult detection,
    DateTime stableDetectedAt,
  )
  onCaptured;

  /// Same numbers as _StatusPanel's "Đã điểm danh" chip, kept visible here too — that chip
  /// scrolls out of view once the camera card fills the screen during active scanning.
  final int markedCount;
  final int totalCount;

  @override
  Widget build(BuildContext context) {
    return Column(
      children: [
        _Panel(
          child: Row(
            children: [
              Icon(
                hasConnection
                    ? Icons.cloud_upload_outlined
                    : Icons.offline_bolt_outlined,
              ),
              const SizedBox(width: 10),
              Expanded(
                child: Text(
                  activeSession == null
                      ? 'Chọn tour đã tải roster trước đó, rồi mở phiên để quét khuôn mặt.'
                      : (hasConnection
                            ? 'Đang so khớp trên server (chính xác nhất, dùng toàn bộ dữ liệu đã enroll).'
                            : 'Nhận diện ngay trên máy. Đã lưu $templateCount mẫu khuôn mặt.'),
                ),
              ),
            ],
          ),
        ),
        if (activeSession != null) ...[
          const SizedBox(height: 8),
          Row(
            children: [
              const Icon(
                Icons.fact_check_outlined,
                size: 18,
                color: AppTheme.onSurfaceVariant,
              ),
              const SizedBox(width: 8),
              // Spelled out explicitly (not just "$markedCount/$totalCount") so it reads as its
              // own population, not a typo/undercount against _StatusPanel's whole-roster chip up
              // top — totalCount here is students who HAVE a face enrolled, see
              // _faceEnrolledStudentCount's comment for why that's the right denominator.
              Expanded(
                child: Text(
                  'Đã điểm danh $markedCount/$totalCount em (có khuôn mặt để điểm danh)',
                  style: Theme.of(
                    context,
                  ).textTheme.bodyMedium?.copyWith(fontWeight: FontWeight.w700),
                ),
              ),
            ],
          ),
        ],
        const SizedBox(height: 12),
        LiveFaceCapturePanel(
          faceService: faceService,
          pose: MobileFacePose.center,
          enabled: enabled,
          continuousMode: true,
          normalizeCapture: true,
          title: 'Tự quét khuôn mặt',
          subtitle: inFlightCaptures > 0
              ? 'Đang xử lý $inFlightCaptures lượt quét — vẫn có thể đưa học sinh tiếp theo vào khung.'
              : 'Đưa từng học sinh vào khung. Camera luôn quét — không cần chờ giữa các lượt.',
          onCaptured: onCaptured,
        ),
      ],
    );
  }
}

class _StudentTile extends StatelessWidget {
  const _StudentTile({
    required this.student,
    required this.status,
    required this.absentReason,
    required this.pendingSync,
    required this.syncResult,
    required this.enabled,
    required this.onStatusSelected,
  });

  final AttendanceStudent student;
  final String status;
  final String? absentReason;
  final bool pendingSync;
  final String? syncResult;
  final bool enabled;
  final ValueChanged<String> onStatusSelected;

  @override
  Widget build(BuildContext context) {
    final normalizedStatus = status.toUpperCase();
    final displayAbsentReason = normalizedStatus == 'ABSENT'
        ? absentReason?.trim()
        : null;
    final selected = normalizedStatus == 'PENDING'
        ? <String>{}
        : {normalizedStatus};
    return _Panel(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const CircleAvatar(
                radius: 18,
                backgroundColor: AppTheme.surfaceContainerHigh,
                child: Icon(Icons.person_outline, size: 20),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      student.fullName,
                      style: Theme.of(context).textTheme.titleMedium?.copyWith(
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                    const SizedBox(height: 2),
                    Text(
                      [
                        if (student.className != null) student.className!,
                        if (student.studentCode != null) student.studentCode!,
                      ].join(' · '),
                      style: Theme.of(context).textTheme.bodySmall?.copyWith(
                        color: AppTheme.onSurfaceVariant,
                      ),
                    ),
                  ],
                ),
              ),
              _StatusChip(status: normalizedStatus),
            ],
          ),
          if (pendingSync) ...[
            const SizedBox(height: 8),
            Row(
              children: [
                const Icon(
                  Icons.cloud_upload_outlined,
                  size: 16,
                  color: AppTheme.onSurfaceVariant,
                ),
                const SizedBox(width: 6),
                Text(
                  'Chờ đồng bộ',
                  style: Theme.of(context).textTheme.bodySmall?.copyWith(
                    color: AppTheme.onSurfaceVariant,
                    fontWeight: FontWeight.w700,
                  ),
                ),
              ],
            ),
          ],
          if (syncResult != null) ...[
            const SizedBox(height: 8),
            _ConflictText(result: syncResult!),
          ],
          if (displayAbsentReason != null &&
              displayAbsentReason.isNotEmpty) ...[
            const SizedBox(height: 8),
            Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                const Icon(
                  Icons.notes_outlined,
                  size: 16,
                  color: AppTheme.onSurfaceVariant,
                ),
                const SizedBox(width: 6),
                Expanded(
                  child: Text(
                    'Lý do vắng: $displayAbsentReason',
                    style: Theme.of(context).textTheme.bodySmall?.copyWith(
                      color: AppTheme.onSurfaceVariant,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                ),
              ],
            ),
          ],
          const SizedBox(height: 12),
          SizedBox(
            width: double.infinity,
            child: SegmentedButton<String>(
              emptySelectionAllowed: true,
              selected: selected,
              onSelectionChanged: enabled
                  ? (values) {
                      if (values.isNotEmpty) {
                        onStatusSelected(values.first);
                      }
                    }
                  : null,
              segments: const [
                ButtonSegment(
                  value: 'PRESENT',
                  icon: Icon(Icons.check_rounded),
                  label: Text('Có'),
                ),
                ButtonSegment(
                  value: 'ABSENT',
                  icon: Icon(Icons.close_rounded),
                  label: Text('Vắng'),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _Panel extends StatelessWidget {
  const _Panel({required this.child});

  final Widget child;

  @override
  Widget build(BuildContext context) {
    return DecoratedBox(
      decoration: BoxDecoration(
        color: AppTheme.surfaceLowest,
        borderRadius: BorderRadius.circular(8),
        border: Border.all(color: AppTheme.outlineVariant),
      ),
      child: Padding(padding: const EdgeInsets.all(12), child: child),
    );
  }
}

class _MetricChip extends StatelessWidget {
  const _MetricChip({required this.label, required this.value, this.color});

  final String label;
  final String value;
  final Color? color;

  @override
  Widget build(BuildContext context) {
    final tint = color;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 8),
      decoration: BoxDecoration(
        color: tint == null
            ? AppTheme.surfaceContainer
            : tint.withValues(alpha: 0.12),
        borderRadius: BorderRadius.circular(999),
      ),
      child: Text(
        '$label $value',
        style: Theme.of(context).textTheme.labelMedium?.copyWith(
          fontWeight: FontWeight.w800,
          color: tint,
        ),
      ),
    );
  }
}

class _StatusChip extends StatelessWidget {
  const _StatusChip({required this.status});

  final String status;

  @override
  Widget build(BuildContext context) {
    final color = switch (status) {
      'PRESENT' => AppTheme.accentGreen,
      'ABSENT' => AppTheme.accentRed,
      'PENDING' => AppTheme.onSurfaceVariant,
      _ => AppTheme.onSurfaceVariant,
    };
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 5),
      decoration: BoxDecoration(
        color: color.withValues(alpha: 0.12),
        borderRadius: BorderRadius.circular(999),
      ),
      child: Text(
        _statusLabel(status),
        style: Theme.of(context).textTheme.labelSmall?.copyWith(
          color: color,
          fontWeight: FontWeight.w800,
        ),
      ),
    );
  }
}

class _ConflictText extends StatelessWidget {
  const _ConflictText({required this.result});

  final String result;

  @override
  Widget build(BuildContext context) {
    return Row(
      children: [
        const Icon(Icons.error_outline, size: 16, color: AppTheme.accentOrange),
        const SizedBox(width: 6),
        Expanded(
          child: Text(
            result,
            style: Theme.of(context).textTheme.bodySmall?.copyWith(
              color: AppTheme.accentOrange,
              fontWeight: FontWeight.w700,
            ),
          ),
        ),
      ],
    );
  }
}

class _Banner extends StatelessWidget {
  const _Banner._({
    required this.message,
    required this.icon,
    required this.color,
  });

  factory _Banner.success(String message) {
    return _Banner._(
      message: message,
      icon: Icons.check_circle_outline,
      color: AppTheme.accentGreen,
    );
  }

  factory _Banner.error(String message) {
    return _Banner._(
      message: message,
      icon: Icons.error_outline,
      color: AppTheme.accentRed,
    );
  }

  final String message;
  final IconData icon;
  final Color color;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(bottom: 12),
      child: Container(
        padding: const EdgeInsets.all(12),
        decoration: BoxDecoration(
          color: color.withValues(alpha: 0.12),
          borderRadius: BorderRadius.circular(8),
        ),
        child: Row(
          children: [
            Icon(icon, color: color),
            const SizedBox(width: 10),
            Expanded(child: Text(message)),
          ],
        ),
      ),
    );
  }
}

class _LoadingBlock extends StatelessWidget {
  const _LoadingBlock();

  @override
  Widget build(BuildContext context) {
    return const _Panel(
      child: SizedBox(
        height: 96,
        child: Center(child: CircularProgressIndicator()),
      ),
    );
  }
}

class _EmptyBlock extends StatelessWidget {
  const _EmptyBlock();

  @override
  Widget build(BuildContext context) {
    return const _Panel(
      child: SizedBox(
        height: 96,
        child: Center(child: Text('Chưa có roster trên máy.')),
      ),
    );
  }
}

String _statusLabel(String status) {
  return switch (_normalizeAttendanceStatus(status)) {
    'PRESENT' => 'Có mặt',
    'ABSENT' => 'Vắng',
    'PENDING' => 'Chờ điểm danh',
    _ => status,
  };
}

String _normalizeAttendanceStatus(String status) {
  final normalized = status.toUpperCase();
  return normalized == 'LATE' ? 'ABSENT' : normalized;
}

String _sessionType(OfflineAttendanceMode mode) {
  return switch (mode) {
    OfflineAttendanceMode.face => 'FACE',
    OfflineAttendanceMode.manual => 'MANUAL',
  };
}

double? _cosineSimilarity(List<double> left, List<double> right) {
  if (left.isEmpty || left.length != right.length) return null;
  var dot = 0.0;
  var leftNorm = 0.0;
  var rightNorm = 0.0;
  for (var i = 0; i < left.length; i++) {
    dot += left[i] * right[i];
    leftNorm += left[i] * left[i];
    rightNorm += right[i] * right[i];
  }
  if (leftNorm == 0 || rightNorm == 0) return null;
  return dot / (math.sqrt(leftNorm) * math.sqrt(rightNorm));
}

class _FaceTemplateMatch {
  const _FaceTemplateMatch({required this.template, required this.score});

  final OfflineFaceTemplate template;
  final double score;
}

String? _tourOrFirst(String? tourId, List<AttendanceTour> tours) {
  if (tourId != null && tours.any((tour) => tour.tourId == tourId)) {
    return tourId;
  }
  return tours.isEmpty ? null : tours.first.tourId;
}

String _friendlyError(Object error, {required String fallback}) {
  final apiException = ApiException.maybeFrom(error);
  final text = (apiException?.message ?? error.toString()).trim();
  if (text.trim().isEmpty) return fallback;
  final normalized = text.toLowerCase();
  if (normalized.contains('no face detected') ||
      normalized.contains('face not detected') ||
      normalized.contains('không phát hiện khuôn mặt')) {
    return 'Không phát hiện khuôn mặt trong ảnh điểm danh. Vui lòng đưa mặt học sinh vào khung rồi quét lại.';
  }
  if (_looksOffline(error)) {
    return '$fallback Kiểm tra mạng rồi thử sync lại.';
  }
  return text
      .replaceFirst('Exception: ', '')
      .replaceFirst(RegExp(r'^DioException \[[^\]]+\]:\s*'), '')
      .split('\n')
      .first
      .trim();
}

bool _looksOffline(Object error) {
  final text = error.toString().toLowerCase();
  return text.contains('socketexception') ||
      text.contains('connection') ||
      text.contains('timed out') ||
      text.contains('network') ||
      text.contains('failed host lookup') ||
      text.contains('connection refused') ||
      text.contains('connection reset');
}

String? _planItemOrFirst(
  String? planItemId,
  List<AttendanceCheckpoint> checkpoints,
) {
  if (planItemId != null &&
      checkpoints.any((checkpoint) => checkpoint.planItemId == planItemId)) {
    return planItemId;
  }
  return checkpoints.isEmpty ? null : checkpoints.first.planItemId;
}

String? _vehicleOrFirst(String? vehicleId, List<AttendanceStudent> students) {
  final ids = students
      .map((student) => student.operationVehicleId)
      .whereType<String>()
      .where((id) => id.isNotEmpty)
      .toSet();
  if (vehicleId != null && ids.contains(vehicleId)) {
    return vehicleId;
  }
  return ids.isEmpty ? null : ids.first;
}

class _AbsentReasonDialog extends StatefulWidget {
  const _AbsentReasonDialog({required this.studentName});

  final String studentName;

  @override
  State<_AbsentReasonDialog> createState() => _AbsentReasonDialogState();
}

class _AbsentReasonDialogState extends State<_AbsentReasonDialog> {
  late final TextEditingController _controller;
  var _canSubmit = false;

  @override
  void initState() {
    super.initState();
    _controller = TextEditingController();
  }

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: const Text('Lý do vắng mặt'),
      content: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text('Nhập lý do vắng mặt cho ${widget.studentName}.'),
          const SizedBox(height: 12),
          TextField(
            controller: _controller,
            autofocus: true,
            minLines: 2,
            maxLines: 4,
            textInputAction: TextInputAction.newline,
            decoration: const InputDecoration(
              labelText: 'Lý do',
              hintText: 'Ví dụ: Phụ huynh báo nghỉ, đến muộn...',
              border: OutlineInputBorder(),
            ),
            onChanged: (value) {
              final nextCanSubmit = value.trim().isNotEmpty;
              if (nextCanSubmit != _canSubmit) {
                setState(() => _canSubmit = nextCanSubmit);
              }
            },
          ),
        ],
      ),
      actions: [
        TextButton(
          onPressed: () => Navigator.of(context).pop(),
          child: const Text('Hủy'),
        ),
        FilledButton(
          onPressed: _canSubmit
              ? () => Navigator.of(context).pop(_controller.text.trim())
              : null,
          child: const Text('Lưu lý do'),
        ),
      ],
    );
  }
}
