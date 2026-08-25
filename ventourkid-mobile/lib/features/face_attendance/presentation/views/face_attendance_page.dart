import 'dart:async';
import 'dart:io';

import 'package:camera/camera.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../app/providers.dart';
import '../../../../core/network/api_exception.dart';
import '../../../../features/attendance/domain/entities/offline_attendance.dart';
import '../../../../features/attendance/presentation/widgets/pre_trip_checklist_view.dart';
import '../../../../shared/theme/app_theme.dart';
import '../../../../shared/widgets/app_back_leading.dart';
import '../../data/services/face_timing_log.dart';
import '../../data/services/mobile_face_embedding_service.dart';
import '../../domain/entities/mobile_face_embedding.dart';
import '../widgets/live_face_capture_panel.dart';

class FaceAttendancePage extends ConsumerStatefulWidget {
  const FaceAttendancePage({
    super.key,
    this.initialTourId,
    this.initialCheckpointId,
    this.initialVehicleId,
    this.initialTourName,
    this.initialCheckpointLabel,
    this.initialVehicleLabel,
  });

  final String? initialTourId;
  final String? initialCheckpointId;
  final String? initialVehicleId;
  final String? initialTourName;
  final String? initialCheckpointLabel;
  final String? initialVehicleLabel;

  @override
  ConsumerState<FaceAttendancePage> createState() => _FaceAttendancePageState();
}

class _FaceAttendancePageState extends ConsumerState<FaceAttendancePage> {
  static const String _outOfVehicleAttendanceMessage =
      'Học sinh được nhận diện không thuộc xe đang điểm danh. Vui lòng chọn đúng xe hoặc quét học sinh trong xe này.';

  List<AttendanceTour> _tours = const [];
  List<AttendanceCheckpoint> _checkpoints = const [];
  List<AttendanceStudent> _students = const [];
  List<AttendanceSessionSummary> _sessions = const [];
  AttendanceSessionDraft? _activeSession;
  // Backs the "Đã điểm danh x/n em" counter — mirrors offline_attendance_page's
  // _sessionResults/_recordsByStudent/_statusForStudent/_markedCount so the running count agrees
  // with the same server truth the itinerary screen shows, not just captures made in this visit.
  AttendanceSessionResults? _sessionResults;
  PreTripChecklist? _preTripChecklist;
  String? _userRole;
  String? _selectedTourId;
  String? _selectedCheckpointId;
  String? _selectedVehicleId;
  String _tourDisplayName = '';
  String _checkpointDisplayLabel = '';
  String _vehicleDisplayLabel = '';
  int _selectionEpoch = 0;
  bool _loadingTours = true;
  bool _loadingCheckpoints = false;
  bool _loadingStudents = false;
  bool _checkingPreTrip = false;
  bool _savingPreTrip = false;
  bool _showPreTripChecklist = false;
  int _scanRound = 0;
  // Page-level info banner for tour/checkpoint/roster loading feedback — unrelated to individual
  // face-capture results, which are reported via SnackBar (see _showResultSnackBar) instead.
  String? _message;
  String? _error;

  // Continuous scanning (KTBMS-FACE-IMP-007 follow-up): the camera never stops for a capture to
  // finish processing — each capture runs in the background and reports its own result via a
  // SnackBar (Flutter queues them automatically, so several close-together captures still show
  // in order) instead of hiding the live camera behind a single blocking result screen.
  int _inFlightCaptures = 0;
  bool _switchingToOffline = false;

  @override
  void initState() {
    super.initState();
    _tourDisplayName = widget.initialTourName?.trim() ?? '';
    _checkpointDisplayLabel = widget.initialCheckpointLabel?.trim() ?? '';
    _vehicleDisplayLabel = widget.initialVehicleLabel?.trim() ?? '';
    _selectedTourId = widget.initialTourId;
    _selectedCheckpointId = widget.initialCheckpointId;
    _selectedVehicleId = widget.initialVehicleId;
    Future.microtask(_bootstrap);
    // Fire-and-forget: pay the ONNX cold-start cost (~2s, confirmed via FaceTimingLog) while the
    // user is still lining up the first student, not on their first actual scan.
    unawaited(ref.read(mobileFaceEmbeddingServiceProvider).warmUp());
  }

  Future<void> _bootstrap() async {
    if ((widget.initialTourId ?? '').isEmpty ||
        (widget.initialCheckpointId ?? '').isEmpty ||
        (widget.initialVehicleId ?? '').isEmpty) {
      if (!mounted) return;
      setState(() {
        _loadingTours = false;
        _error =
            'Chưa có thông tin phiên điểm danh. Quay lại tab thủ công để chọn tour, lịch và xe trước.';
      });
      return;
    }
    final role = (await ref.read(routeGuardsProvider).userRole)?.toUpperCase();
    if (!mounted) return;
    setState(() => _userRole = role);
    if (_requiresTeacherPreTripChecklist) {
      await _loadTeacherPreTripChecklistGate(loadAttendanceWhenConfirmed: true);
      return;
    }
    await _loadTours();
  }

  bool get _requiresTeacherPreTripChecklist => _userRole == 'TEACHER';

  Future<void> _loadTeacherPreTripChecklistGate({
    bool loadAttendanceWhenConfirmed = false,
  }) async {
    final tourId = _selectedTourId ?? widget.initialTourId;
    if (tourId == null || tourId.isEmpty) {
      await _loadTours();
      return;
    }
    setState(() {
      _checkingPreTrip = true;
      _loadingTours = true;
      _error = null;
    });
    try {
      final checklist = await ref
          .read(offlineAttendanceRepositoryProvider)
          .getPreTripChecklist(tourId);
      if (!mounted) return;
      setState(() {
        _preTripChecklist = checklist;
        _showPreTripChecklist = !checklist.confirmed;
        _checkingPreTrip = false;
        _loadingTours = !checklist.confirmed;
      });
      if (checklist.confirmed &&
          (loadAttendanceWhenConfirmed ||
              _tours.isEmpty ||
              _selectedTour == null)) {
        await _loadTours();
      } else if (!checklist.confirmed) {
        setState(() => _loadingTours = false);
      }
    } on Object catch (error) {
      if (!mounted) return;
      setState(() {
        _checkingPreTrip = false;
        _loadingTours = false;
        _error = _friendlyError(
          error,
          fallback: 'Chưa tải được checklist trước chuyến.',
        );
      });
    }
  }

  void _updatePreTripItem(String itemId, {bool? checked, String? note}) {
    final checklist = _preTripChecklist;
    if (checklist == null) return;
    setState(() {
      _preTripChecklist = checklist.copyWith(
        confirmed: checklist.confirmed && checked != false,
        items: checklist.items
            .map(
              (item) => item.id == itemId
                  ? item.copyWith(checked: checked, note: note)
                  : item,
            )
            .toList(),
      );
    });
  }

  Future<void> _savePreTripChecklist({required bool confirm}) async {
    final checklist = _preTripChecklist;
    final tourId = _selectedTourId ?? widget.initialTourId;
    if (checklist == null ||
        tourId == null ||
        tourId.isEmpty ||
        _savingPreTrip) {
      return;
    }
    if (confirm && !checklist.requiredItemsDone) {
      ScaffoldMessenger.of(context)
        ..hideCurrentSnackBar()
        ..showSnackBar(
          const SnackBar(
            content: Text(
              'Vui lòng tick đủ các mục bắt buộc trước khi điểm danh khuôn mặt.',
            ),
          ),
        );
      return;
    }

    setState(() => _savingPreTrip = true);
    try {
      final updated = await ref
          .read(offlineAttendanceRepositoryProvider)
          .updatePreTripChecklist(
            tourId: tourId,
            items: checklist.items,
            confirm: confirm,
          );
      if (!mounted) return;
      setState(() {
        _preTripChecklist = updated;
        _showPreTripChecklist = confirm ? !updated.confirmed : true;
      });
      if (confirm && updated.confirmed) {
        if (_tours.isEmpty || _selectedTour == null) {
          await _loadTours();
        } else {
          await _reloadRoster();
        }
      }
    } on Object catch (error) {
      if (!mounted) return;
      ScaffoldMessenger.of(context)
        ..hideCurrentSnackBar()
        ..showSnackBar(
          SnackBar(
            content: Text(
              _friendlyError(
                error,
                fallback: 'Chưa lưu được checklist trước chuyến.',
              ),
            ),
          ),
        );
    } finally {
      if (mounted) {
        setState(() => _savingPreTrip = false);
      }
    }
  }

  void _openPreTripChecklist() {
    if (!_requiresTeacherPreTripChecklist) return;
    if (_preTripChecklist == null || _checkingPreTrip) {
      Future.microtask(_loadTeacherPreTripChecklistGate);
      return;
    }
    setState(() => _showPreTripChecklist = true);
  }

  Future<void> _reloadRoster() async {
    final tourId = _selectedTourId;
    if (tourId == null || tourId.isEmpty) return;
    final epoch = ++_selectionEpoch;
    await Future.wait([
      _loadStudents(tourId, refresh: true, epoch: epoch),
      _loadSessions(tourId, epoch: epoch),
    ]);
    if (!mounted || epoch != _selectionEpoch) return;
    await _syncActiveSessionForSelection(epoch: epoch);
  }

  Future<void> _loadTours() async {
    final repository = ref.read(offlineAttendanceRepositoryProvider);
    setState(() {
      _loadingTours = true;
      _error = null;
    });

    try {
      final activeSession = await repository.getActiveSession();
      final tours = await repository.refreshTours();
      if (!mounted) return;
      final selectedTourId = _tourOrFirst(
        _selectedTourId ?? activeSession?.tourId ?? widget.initialTourId,
        tours,
      );
      setState(() {
        _activeSession = activeSession;
        _tours = tours;
        _selectedTourId = selectedTourId;
        _selectedCheckpointId ??=
            widget.initialCheckpointId ?? activeSession?.checkpointId;
        _selectedVehicleId =
            widget.initialVehicleId ??
            activeSession?.operationVehicleId ??
            _selectedVehicleId;
        _resolveDisplayLabels();
        _message = null;
      });
      if (selectedTourId != null) {
        await _selectTour(selectedTourId, refresh: true);
      }
    } on Object catch (error) {
      final activeSession = await repository.getActiveSession();
      final cachedTours = await repository.getCachedTours();
      if (!mounted) return;
      final selectedTourId = _tourOrFirst(
        _selectedTourId ?? activeSession?.tourId ?? widget.initialTourId,
        cachedTours,
      );
      setState(() {
        _activeSession = activeSession;
        _tours = cachedTours;
        _selectedTourId = selectedTourId;
        _selectedCheckpointId ??=
            widget.initialCheckpointId ?? activeSession?.checkpointId;
        _selectedVehicleId =
            widget.initialVehicleId ??
            activeSession?.operationVehicleId ??
            _selectedVehicleId;
        _resolveDisplayLabels();
        _message = cachedTours.isNotEmpty
            ? 'Đang dùng danh sách tour đã lưu trên máy.'
            : null;
        _error = cachedTours.isEmpty
            ? _friendlyError(
                error,
                fallback: 'Chưa tải được tour đang quản lý.',
              )
            : null;
      });
      if (selectedTourId != null) {
        await _selectTour(selectedTourId, refresh: false);
      }
    } finally {
      if (mounted) {
        setState(() => _loadingTours = false);
      }
    }
  }

  Future<void> _selectTour(String tourId, {required bool refresh}) async {
    final epoch = ++_selectionEpoch;
    await Future.wait([
      _loadCheckpoints(tourId, refresh: refresh, epoch: epoch),
      _loadStudents(tourId, refresh: refresh, epoch: epoch),
      _loadSessions(tourId, epoch: epoch),
    ]);
    if (!mounted || epoch != _selectionEpoch) return;
    await _syncActiveSessionForSelection(epoch: epoch);
  }

  void _resolveDisplayLabels() {
    final tour = _selectedTour;
    if (_tourDisplayName.isEmpty && tour != null) {
      _tourDisplayName = tour.tourName;
    }

    if (_checkpointDisplayLabel.isEmpty && _selectedCheckpointId != null) {
      final checkpoint = _checkpoints
          .where((item) => item.checkpointId == _selectedCheckpointId)
          .firstOrNull;
      if (checkpoint != null) {
        _checkpointDisplayLabel =
            '${checkpoint.sortOrder + 1}. ${checkpoint.name} (${checkpoint.kind})';
      }
    }

    if (_vehicleDisplayLabel.isEmpty && _selectedVehicleId != null) {
      final vehicleId = _selectedVehicleId!;
      if (vehicleId.isNotEmpty) {
        _vehicleDisplayLabel = vehicleId.length >= 8
            ? 'Xe ${vehicleId.substring(0, 8)}'
            : 'Xe $vehicleId';
      }
    }
  }

  Future<void> _loadSessions(String tourId, {required int epoch}) async {
    final repository = ref.read(offlineAttendanceRepositoryProvider);
    try {
      final sessions = await repository.refreshSessions(tourId);
      if (!mounted || epoch != _selectionEpoch) return;
      setState(() => _sessions = sessions);
    } on Object {
      if (!mounted || epoch != _selectionEpoch) return;
      setState(() => _sessions = const []);
    }
  }

  Future<void> _syncActiveSessionForSelection({required int epoch}) async {
    final tourId = _selectedTourId;
    final checkpointId = _selectedCheckpointId;
    if (tourId == null || checkpointId == null || checkpointId.isEmpty) {
      return;
    }

    final repository = ref.read(offlineAttendanceRepositoryProvider);
    final localSession = await repository.getActiveSession();
    if (!mounted || epoch != _selectionEpoch) return;

    final checkpoint = _checkpoints
        .where((item) => item.checkpointId == checkpointId)
        .firstOrNull;
    final openSession = _sessions
        .where(
          (session) =>
              session.checkpointId == checkpointId &&
              session.status.toUpperCase() == 'OPEN',
        )
        .firstOrNull;

    AttendanceSessionDraft? session;
    if (openSession != null) {
      session = AttendanceSessionDraft(
        sessionId: openSession.sessionId,
        planItemId: checkpoint?.planItemId ?? '',
        tourId: tourId,
        checkpointId: checkpointId,
        operationVehicleId: _selectedVehicleId ?? '',
        status: openSession.status,
        studentCount: _studentsForVehicle.length,
        startedAt: openSession.startedAt ?? DateTime.now().toUtc(),
        sessionName: openSession.sessionName,
        sessionType: openSession.sessionType,
      );
    } else if (localSession != null &&
        localSession.tourId == tourId &&
        localSession.checkpointId == checkpointId) {
      session = localSession;
      if ((_selectedVehicleId ?? '').isEmpty &&
          localSession.operationVehicleId.isNotEmpty) {
        _selectedVehicleId = localSession.operationVehicleId;
      }
    }

    if (!mounted || epoch != _selectionEpoch) return;
    setState(() => _activeSession = session);
    unawaited(_loadSessionResults());
  }

  Future<void> _loadSessionResults() async {
    final sessionId = _activeServerSessionId;
    if (sessionId == null) {
      if (mounted) setState(() => _sessionResults = null);
      return;
    }
    try {
      final results = await ref
          .read(offlineAttendanceRepositoryProvider)
          .getSessionResults(sessionId);
      if (!mounted) return;
      setState(() => _sessionResults = results);
    } on Object {
      // Best-effort: the running count is a convenience display, not the source of truth for
      // attendance itself, so a fetch failure here shouldn't interrupt or error the scan flow.
    }
  }

  Future<void> _loadCheckpoints(
    String tourId, {
    required bool refresh,
    required int epoch,
  }) async {
    final repository = ref.read(offlineAttendanceRepositoryProvider);
    final previousTourId = _selectedTourId;
    setState(() {
      _loadingCheckpoints = true;
      _selectedTourId = tourId;
      _selectedCheckpointId = previousTourId == tourId
          ? _selectedCheckpointId
          : (_activeSession?.tourId == tourId
                ? _activeSession?.checkpointId
                : widget.initialCheckpointId);
      if (previousTourId != tourId) {
        _checkpoints = const [];
      }
      _error = null;
      _scanRound += 1;
    });

    final cachedCheckpoints = await repository.getCachedCheckpoints(tourId);
    if (mounted && epoch == _selectionEpoch && cachedCheckpoints.isNotEmpty) {
      setState(() {
        _checkpoints = cachedCheckpoints;
        _selectedCheckpointId = _checkpointOrFirst(
          _selectedCheckpointId ??
              widget.initialCheckpointId ??
              (_activeSession?.tourId == tourId
                  ? _activeSession?.checkpointId
                  : null),
          cachedCheckpoints,
        );
        _resolveDisplayLabels();
      });
    }

    if (!refresh) {
      if (mounted && epoch == _selectionEpoch) {
        setState(() => _loadingCheckpoints = false);
      }
      return;
    }

    try {
      final checkpoints = await repository.refreshCheckpoints(tourId);
      if (!mounted || epoch != _selectionEpoch) return;
      setState(() {
        _checkpoints = checkpoints;
        _selectedCheckpointId = _checkpointOrFirst(
          _selectedCheckpointId ??
              widget.initialCheckpointId ??
              (_activeSession?.tourId == tourId
                  ? _activeSession?.checkpointId
                  : null),
          checkpoints,
        );
        _resolveDisplayLabels();
      });
    } on Object catch (error) {
      if (!mounted || epoch != _selectionEpoch) return;
      setState(() {
        _message = cachedCheckpoints.isNotEmpty
            ? 'Đang dùng checkpoint đã lưu trên máy.'
            : _message;
        _error = cachedCheckpoints.isEmpty
            ? _friendlyError(error, fallback: 'Chưa tải được checkpoint.')
            : null;
      });
    } finally {
      if (mounted && epoch == _selectionEpoch) {
        setState(() => _loadingCheckpoints = false);
      }
    }
  }

  Future<void> _loadStudents(
    String tourId, {
    required bool refresh,
    required int epoch,
  }) async {
    final repository = ref.read(offlineAttendanceRepositoryProvider);
    final vehicleId = _selectedVehicleId;
    setState(() {
      _loadingStudents = true;
      _selectedTourId = tourId;
      if (refresh) {
        _students = const [];
      }
      _error = null;
    });

    final cachedStudents = await repository.getCachedStudents(
      tourId,
      operationVehicleId: vehicleId,
    );
    if (mounted && epoch == _selectionEpoch && cachedStudents.isNotEmpty) {
      setState(() {
        _students = cachedStudents;
        _selectedVehicleId = _vehicleOrFirst(
          _selectedVehicleId,
          cachedStudents,
        );
      });
    }

    if (!refresh) {
      if (mounted && epoch == _selectionEpoch) {
        setState(() => _loadingStudents = false);
      }
      return;
    }

    try {
      final students = await repository.refreshStudents(
        tourId,
        operationVehicleId: vehicleId,
      );
      if (!mounted || epoch != _selectionEpoch) return;
      setState(() {
        _students = students;
        _selectedVehicleId = _vehicleOrFirst(_selectedVehicleId, students);
        _message = 'Đã tải roster ${students.length} học sinh.';
      });
    } on Object catch (error) {
      if (!mounted || epoch != _selectionEpoch) return;
      setState(() {
        _message = cachedStudents.isNotEmpty
            ? 'Đang dùng roster đã lưu trên máy.'
            : _message;
        _error = cachedStudents.isEmpty
            ? _friendlyError(error, fallback: 'Chưa tải được roster.')
            : null;
      });
    } finally {
      if (mounted && epoch == _selectionEpoch) {
        setState(() => _loadingStudents = false);
      }
    }
  }

  Future<void> _onAutoCaptured(
    XFile file,
    MobileFaceDetectionResult detection,
    DateTime stableDetectedAt,
  ) async {
    if (!mounted) return;
    // Deliberately NOT awaited by the caller (LiveFaceCapturePanel) — this runs in the background
    // while the panel keeps scanning for the next student. Multiple of these can be in flight at
    // once; each reports its own result independently via SnackBar.
    unawaited(_submitCaptured(file, stableDetectedAt));
  }

  Future<void> _submitCaptured(XFile file, DateTime stableDetectedAt) async {
    final tour = _selectedTour;
    final checkpointId = _selectedCheckpointId;
    if (tour == null || checkpointId == null || checkpointId.isEmpty) {
      await _deleteQuietly(file.path);
      _showResultSnackBar(
        'Thiếu thông tin tour/checkpoint. Quay lại tab thủ công để chọn lại.',
        isError: true,
      );
      return;
    }

    if (mounted) {
      setState(() => _inFlightCaptures += 1);
    }
    try {
      final result = await _captureAttendance(
        file,
        tour,
        checkpointId,
        stableDetectedAt,
      );
      final elapsed = DateTime.now().difference(stableDetectedAt);
      FaceTimingLog.mark(
        stableDetectedAt,
        'TOTAL stable-face -> result shown (${elapsed.inMilliseconds}ms)',
      );
      if (!mounted) return;
      final matchedStudent = _studentForResult(result);
      final recognized = _isAttendanceAccepted(result);
      final accepted = recognized && matchedStudent != null;
      if (accepted) {
        final className = matchedStudent.className;
        _showResultSnackBar(
          '${matchedStudent.fullName}${className == null ? '' : ' - lớp $className'} '
          'đã điểm danh (${elapsed.inMilliseconds}ms)',
        );
        unawaited(_loadSessionResults());
      } else {
        final errorMessage = recognized && matchedStudent == null
            ? _outOfVehicleAttendanceMessage
            : _attendanceResultMessage(result);
        _showResultSnackBar(
          '$errorMessage (${elapsed.inMilliseconds}ms)',
          isError: true,
        );
      }
    } on Object catch (error) {
      if (!mounted) return;
      if (_looksOffline(error)) {
        await _switchToOfflineFaceAttendance();
        return;
      }
      _showResultSnackBar(
        _friendlyError(error, fallback: 'Chưa điểm danh được.'),
        isError: true,
      );
    } finally {
      // Single guaranteed terminal point for this capture (success or failure) — flush whatever
      // FaceTimingLog.mark() calls were buffered across the whole pipeline (camera capture ->
      // normalize -> on-device embedding -> backend) as one contiguous block instead of each
      // printing separately and getting interleaved with native camera/ML-Kit log noise.
      FaceTimingLog.flush(stableDetectedAt);
      await _deleteQuietly(file.path);
      if (mounted) {
        setState(() => _inFlightCaptures -= 1);
      }
    }
  }

  void _showResultSnackBar(String message, {bool isError = false}) {
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        duration: Duration(seconds: isError ? 4 : 3),
        backgroundColor: isError ? AppTheme.accentRed : AppTheme.accentGreen,
        content: Text(
          message,
          style: const TextStyle(color: Colors.white, fontWeight: FontWeight.w600),
        ),
      ),
    );
  }

  Future<FaceAttendanceCaptureResult> _captureAttendance(
    XFile file,
    AttendanceTour tour,
    String checkpointId,
    DateTime stableDetectedAt,
  ) async {
    final faceRemote = ref.read(faceRemoteDataSourceProvider);
    final activeSessionId = _activeServerSessionId;

    // --- image/InsightFace server fallback: disabled 2026-08-21, kept for future re-enable ---
    // KTBMS-FACE-IMP-007 originally added this so a student with no MOBILE_ONNX vector yet (only
    // enrolled via the old server-side flow) could still be matched via the heavier server-side
    // InsightFace path during the dual-vector rollout. Turned off per product decision: attendance
    // shouldn't upload the captured photo to the server as part of the comparison flow at all —
    // this was also the single biggest latency contributor measured via FaceTimingLog (~2.7s on a
    // NOT_MATCHED retry). If this comes back, the design constraint agreed on is: (1) don't send it
    // as *the* comparison path — the vector-only path above should be the only way attendance is
    // decided; (2) if an attendance photo is ever uploaded for some other reason (record-keeping),
    // send the FULL captured frame, not a face-only crop, and send it independently/decoupled from
    // whatever decides the match result — not gating or blocking on it.
    //
    // Future<FaceAttendanceCaptureResult> captureViaImage() async {
    //   FaceTimingLog.mark(stableDetectedAt, 'image/InsightFace fallback: upload starting');
    //   final imageResult = await faceRemote.captureAttendanceImage(
    //     tourId: tour.tourId,
    //     schoolId: tour.schoolId,
    //     checkpointId: checkpointId,
    //     attendanceSessionId: activeSessionId,
    //     imagePath: file.path,
    //     topK: 1,
    //   );
    //   FaceTimingLog.mark(stableDetectedAt, 'image/InsightFace fallback: done');
    //   return imageResult;
    // }

    try {
      final face = await ref
          .read(mobileFaceEmbeddingServiceProvider)
          .createEmbedding(
            file.path,
            timingTag: stableDetectedAt,
            // This panel is always used with normalizeCapture: true (see build() below), so
            // `file` has already been through normalizeJpegForUpload() — no need to bake
            // orientation a second time.
            skipOrientationBake: true,
          );
      FaceTimingLog.mark(
        stableDetectedAt,
        'on-device embedding (ML Kit + align + ONNX) done',
      );
      final result = await faceRemote.captureAttendance(
        tourId: tour.tourId,
        schoolId: tour.schoolId,
        checkpointId: checkpointId,
        attendanceSessionId: activeSessionId,
        face: face,
        topK: 1,
      );
      FaceTimingLog.mark(
        stableDetectedAt,
        'backend vector search done: ${result.result}',
      );
      // Rollout safety net (image/InsightFace fallback on NOT_MATCHED) disabled — see the block
      // comment above captureViaImage's commented-out definition for why and how to re-enable.
      // if (result.result.toUpperCase() == 'NOT_MATCHED') {
      //   final imageResult = await captureViaImage();
      //   if (imageResult.result.toUpperCase() != 'NOT_MATCHED') {
      //     return imageResult;
      //   }
      // }
      return result;
    } on Object {
      // Image-path fallback on on-device failure disabled along with the NOT_MATCHED fallback
      // above — an on-device pipeline error now surfaces to the caller directly instead of being
      // masked by a retry through the server-image path. To re-enable, catch (error) again and:
      // if (_shouldFallbackToImageCapture(error)) {
      //   FaceTimingLog.mark(
      //     stableDetectedAt,
      //     'on-device path threw ($error) — falling back to image path',
      //   );
      //   return await captureViaImage();
      // }
      rethrow;
    }
  }

  Future<void> _switchToOfflineFaceAttendance() async {
    // Several concurrent captures can all fail with a network error near-simultaneously — only
    // the first should trigger the navigation.
    if (_switchingToOffline) return;
    _switchingToOffline = true;

    final tourId = _selectedTourId ?? widget.initialTourId;
    final checkpointId = _selectedCheckpointId ?? widget.initialCheckpointId;
    final vehicleId = _selectedVehicleId ?? widget.initialVehicleId;
    final planItemId = _activeSession?.planItemId.isNotEmpty == true
        ? _activeSession!.planItemId
        : _checkpoints
              .where((checkpoint) => checkpoint.checkpointId == checkpointId)
              .firstOrNull
              ?.planItemId;

    if (tourId == null ||
        tourId.isEmpty ||
        checkpointId == null ||
        checkpointId.isEmpty ||
        vehicleId == null ||
        vehicleId.isEmpty ||
        planItemId == null ||
        planItemId.isEmpty) {
      _switchingToOffline = false;
      _showResultSnackBar(
        'Thiết bị mất mạng nhưng chưa đủ dữ liệu cache để chuyển sang điểm danh offline.',
        isError: true,
      );
      return;
    }

    if (!mounted) return;
    ScaffoldMessenger.of(context)
      ..hideCurrentSnackBar()
      ..showSnackBar(
        const SnackBar(
          content: Text(
            'Thiết bị mất mạng. Đang chuyển sang điểm danh khuôn mặt offline.',
          ),
        ),
      );
    context.pushReplacement(
      Uri(
        path: '/attendance/offline',
        queryParameters: {
          'tourId': tourId,
          'planItemId': planItemId,
          'checkpointId': checkpointId,
          'vehicleId': vehicleId,
          'mode': 'face',
          'autoStart': 'true',
          'fromItinerary': 'true',
          if ((_activeSession?.sessionName ?? '').trim().isNotEmpty)
            'sessionName': _activeSession!.sessionName!.trim(),
        },
      ).toString(),
    );
  }

  Future<void> _deleteQuietly(String path) async {
    try {
      final file = File(path);
      if (await file.exists()) {
        await file.delete();
      }
    } catch (_) {}
  }

  AttendanceTour? get _selectedTour {
    for (final tour in _tours) {
      if (tour.tourId == _selectedTourId) return tour;
    }
    return null;
  }

  String? get _activeServerSessionId {
    final session = _activeSession;
    if (session == null ||
        session.sessionId.isEmpty ||
        session.sessionId.startsWith('local-') ||
        session.tourId != _selectedTourId ||
        session.checkpointId != _selectedCheckpointId) {
      return null;
    }
    return session.sessionId;
  }

  AttendanceStudent? _studentForResult(FaceAttendanceCaptureResult? result) {
    if (result == null) return null;
    final ids = <String>{
      if (result.detectedStudentId != null) result.detectedStudentId!,
      for (final candidate in result.candidates) ...[
        if (candidate.rosterStudentId != null) candidate.rosterStudentId!,
        candidate.studentId,
      ],
    }.where((id) => id.trim().isNotEmpty).toSet();

    for (final student in _studentsForVehicle) {
      if (ids.contains(student.rosterStudentId)) return student;
    }
    return null;
  }

  bool _isAttendanceAccepted(FaceAttendanceCaptureResult result) {
    final value = result.result.toUpperCase();
    return value == 'MATCHED' ||
        (value == 'LOW_CONFIDENCE' && result.confidence >= 0.60);
  }

  String _attendanceResultMessage(FaceAttendanceCaptureResult result) {
    final value = result.result.toUpperCase();
    if (value == 'OUT_OF_VEHICLE') {
      return _outOfVehicleAttendanceMessage;
    }
    if (value == 'LOW_CONFIDENCE') {
      return 'Khuôn mặt gần giống học sinh trong roster nhưng chưa đủ chắc chắn để điểm danh. Vui lòng quét lại với mặt rõ hơn.';
    }
    if (value == 'NOT_MATCHED') {
      return 'Chưa tìm thấy học sinh phù hợp trong roster của tour này.';
    }
    return 'Chưa điểm danh được. Vui lòng quét lại.';
  }

  List<AttendanceStudent> get _studentsForVehicle {
    final vehicleId = _selectedVehicleId;
    if (vehicleId == null || vehicleId.isEmpty) return _students;
    return _students
        .where((student) => student.operationVehicleId == vehicleId)
        .toList();
  }

  Map<String, AttendanceRecordItem> get _recordsByStudent {
    final results = _sessionResults;
    if (results == null || results.sessionId != _activeServerSessionId) {
      return const {};
    }
    return {
      for (final record in results.records) record.rosterStudentId: record,
    };
  }

  String _statusForStudent(AttendanceStudent student) {
    final record = _recordsByStudent[student.rosterStudentId];
    return (record?.status ?? 'PENDING').toUpperCase();
  }

  int get _markedCount => _studentsForVehicle
      .where((student) => _statusForStudent(student) != 'PENDING')
      .length;

  @override
  Widget build(BuildContext context) {
    final showTeacherChecklist =
        _requiresTeacherPreTripChecklist &&
        _showPreTripChecklist &&
        _preTripChecklist != null;
    final canScan =
        !showTeacherChecklist &&
        !_checkingPreTrip &&
        !_loadingTours &&
        !_loadingCheckpoints &&
        !_loadingStudents &&
        _selectedTour != null &&
        _selectedCheckpointId != null;

    return Scaffold(
      backgroundColor: AppTheme.surfaceLight,
      appBar: AppBar(
        leading: buildAppBackLeading(context),
        title: const Text('Điểm danh khuôn mặt'),
        actions: [
          if (_requiresTeacherPreTripChecklist)
            IconButton(
              tooltip: 'Checklist trước chuyến',
              onPressed: _checkingPreTrip ? null : _openPreTripChecklist,
              icon: const Icon(Icons.fact_check_outlined),
            ),
          IconButton(
            tooltip: 'Trợ lý AI',
            onPressed: () => context.push('/ai-assistant'),
            icon: const Icon(Icons.smart_toy_outlined),
          ),
          IconButton(
            tooltip: 'Tải lại roster',
            onPressed: _loadingStudents || _checkingPreTrip
                ? null
                : (_requiresTeacherPreTripChecklist && _showPreTripChecklist
                      ? _loadTeacherPreTripChecklistGate
                      : _reloadRoster),
            icon: _loadingStudents
                ? const SizedBox.square(
                    dimension: 20,
                    child: CircularProgressIndicator(strokeWidth: 2),
                  )
                : const Icon(Icons.refresh_rounded),
          ),
        ],
      ),
      body: SafeArea(
        child: Align(
          alignment: Alignment.topCenter,
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 760),
            child: _checkingPreTrip
                ? ListView(
                    physics: const AlwaysScrollableScrollPhysics(),
                    children: const [
                      SizedBox(height: 180),
                      Center(child: CircularProgressIndicator()),
                    ],
                  )
                : showTeacherChecklist
                ? PreTripChecklistView(
                    checklist: _preTripChecklist!,
                    saving: _savingPreTrip,
                    onChanged: _updatePreTripItem,
                    onSaveDraft: () => _savePreTripChecklist(confirm: false),
                    onConfirm: () => _savePreTripChecklist(confirm: true),
                    onBack: _preTripChecklist!.confirmed
                        ? () => setState(() => _showPreTripChecklist = false)
                        : null,
                    backLabel: 'Quay lại điểm danh',
                  )
                : ListView(
                    padding: const EdgeInsets.all(16),
                    children: [
                      _AttendanceContextSummary(
                        tourLabel: _tourDisplayName,
                        checkpointLabel: _checkpointDisplayLabel,
                        vehicleLabel: _vehicleDisplayLabel,
                        loadingCheckpoints: _loadingCheckpoints,
                        markedCount: _markedCount,
                        totalCount: _studentsForVehicle.length,
                      ),
                      const SizedBox(height: 16),
                      // Camera stays live continuously — the panel keeps scanning while any
                      // in-flight capture is still being processed in the background (see
                      // continuousMode doc on LiveFaceCapturePanel). key only changes on tour/
                      // checkpoint switches (_loadCheckpoints bumps _scanRound), not per capture.
                      LiveFaceCapturePanel(
                        key: ValueKey('attendance-$_scanRound'),
                        faceService: ref.watch(mobileFaceEmbeddingServiceProvider),
                        pose: MobileFacePose.center,
                        enabled: canScan,
                        continuousMode: true,
                        normalizeCapture: true,
                        title: 'Tự quét khuôn mặt',
                        subtitle: _inFlightCaptures > 0
                            ? 'Đang xử lý $_inFlightCaptures lượt quét — vẫn có thể đưa học sinh tiếp theo vào khung.'
                            : 'Đưa từng học sinh vào khung. Camera luôn quét — không cần chờ giữa các lượt.',
                        onCaptured: _onAutoCaptured,
                      ),
                      if (_loadingStudents) ...[
                        const SizedBox(height: 12),
                        const LinearProgressIndicator(),
                      ],
                      if (_message != null) ...[
                        const SizedBox(height: 16),
                        _ResultBanner.success(_message!),
                      ],
                      if (_error != null) ...[
                        const SizedBox(height: 16),
                        _ResultBanner.error(_error!),
                      ],
                    ],
                  ),
          ),
        ),
      ),
    );
  }
}

// Replaces the old 3 full-height read-only "dropdown-styled" fields (Tour / Lịch điểm danh /
// Xe điểm danh) with one compact block. This screen is only ever reached from the itinerary (via
// offline_attendance_page._openOnlineFaceScanner — see its comment), so these values are never
// editable here; stacking them as 3 InputDecorator boxes was pure scroll-past friction before the
// camera, same issue already fixed on the offline side. Also carries the "Đã điểm danh x/n em"
// counter so progress is visible without leaving the camera view.
class _AttendanceContextSummary extends StatelessWidget {
  const _AttendanceContextSummary({
    required this.tourLabel,
    required this.checkpointLabel,
    required this.vehicleLabel,
    required this.loadingCheckpoints,
    required this.markedCount,
    required this.totalCount,
  });

  final String tourLabel;
  final String checkpointLabel;
  final String vehicleLabel;
  final bool loadingCheckpoints;
  final int markedCount;
  final int totalCount;

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    final dimColor = textTheme.bodyMedium?.color?.withValues(alpha: 0.72);
    final checkpoint = checkpointLabel.trim().isEmpty
        ? '—'
        : checkpointLabel.trim();
    final vehicle = vehicleLabel.trim().isEmpty ? '—' : vehicleLabel.trim();

    return DecoratedBox(
      decoration: BoxDecoration(
        color: AppTheme.surfaceLowest,
        borderRadius: BorderRadius.circular(8),
        border: Border.all(color: AppTheme.outlineVariant),
      ),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                const Icon(Icons.route_outlined, size: 18),
                const SizedBox(width: 8),
                Expanded(
                  child: Text(
                    tourLabel.trim().isEmpty ? '—' : tourLabel.trim(),
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: textTheme.titleSmall,
                  ),
                ),
                if (loadingCheckpoints)
                  const SizedBox.square(
                    dimension: 14,
                    child: CircularProgressIndicator(strokeWidth: 2),
                  ),
              ],
            ),
            const SizedBox(height: 4),
            Text(
              '$checkpoint  •  $vehicle',
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style: textTheme.bodySmall?.copyWith(color: dimColor),
            ),
            const SizedBox(height: 8),
            Text(
              'Đã điểm danh $markedCount/$totalCount em',
              style: textTheme.bodyMedium?.copyWith(
                fontWeight: FontWeight.w700,
                color: AppTheme.accentGreen,
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _ResultBanner extends StatelessWidget {
  const _ResultBanner._({
    required this.message,
    required this.backgroundColor,
    required this.foregroundColor,
    required this.icon,
  });

  factory _ResultBanner.success(String message) {
    return _ResultBanner._(
      message: message,
      backgroundColor: AppTheme.accentGreen.withValues(alpha: 0.12),
      foregroundColor: AppTheme.accentGreen,
      icon: Icons.check_circle_outline,
    );
  }

  factory _ResultBanner.error(String message) {
    return _ResultBanner._(
      message: message,
      backgroundColor: AppTheme.errorContainer.withValues(alpha: 0.36),
      foregroundColor: AppTheme.accentRed,
      icon: Icons.error_outline,
    );
  }

  final String message;
  final Color backgroundColor;
  final Color foregroundColor;
  final IconData icon;

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    return Container(
      margin: const EdgeInsets.only(bottom: 12),
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: backgroundColor,
        borderRadius: BorderRadius.circular(8),
      ),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Icon(icon, color: foregroundColor),
          const SizedBox(width: 10),
          Expanded(
            child: Text(
              message,
              style: textTheme.bodyMedium?.copyWith(
                color: foregroundColor,
                fontWeight: FontWeight.w600,
                height: 1.35,
              ),
            ),
          ),
        ],
      ),
    );
  }
}

String? _vehicleOrFirst(String? vehicleId, List<AttendanceStudent> students) {
  if (vehicleId != null &&
      students.any((student) => student.operationVehicleId == vehicleId)) {
    return vehicleId;
  }
  for (final student in students) {
    final id = student.operationVehicleId;
    if (id != null && id.isNotEmpty) return id;
  }
  return vehicleId;
}

String? _tourOrFirst(String? tourId, List<AttendanceTour> tours) {
  if (tourId != null && tours.any((tour) => tour.tourId == tourId)) {
    return tourId;
  }
  return tours.isEmpty ? null : tours.first.tourId;
}

String? _checkpointOrFirst(
  String? checkpointId,
  List<AttendanceCheckpoint> checkpoints,
) {
  if (checkpointId != null &&
      checkpoints.any(
        (checkpoint) => checkpoint.checkpointId == checkpointId,
      )) {
    return checkpointId;
  }
  return checkpoints.isEmpty ? null : checkpoints.first.checkpointId;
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
  if (normalized.contains('landmarks are incomplete') ||
      normalized.contains('unable to align face') ||
      normalized.contains('không đọc được ảnh khuôn mặt')) {
    return 'Khuôn mặt chưa đủ rõ để tạo mã nhận diện. Vui lòng nhìn thẳng, giữ mặt trong khung rồi quét lại.';
  }
  if (normalized.contains('insightface') ||
      normalized.contains('dịch vụ insightface')) {
    return 'InsightFace chưa xử lý được ảnh điểm danh. Vui lòng thử lại, hoặc chuyển sang điểm danh thủ công nếu cần.';
  }

  if (normalized.contains('socketexception') ||
      normalized.contains('connection') ||
      normalized.contains('timed out') ||
      normalized.contains('failed host lookup')) {
    return '$fallback Kiểm tra mạng rồi thử lại.';
  }

  return text
      .replaceFirst('Exception: ', '')
      .replaceFirst(RegExp(r'^DioException \[[^\]]+\]:\s*'), '')
      .split('\n')
      .first
      .trim();
}

// Only used by the image/InsightFace fallback, disabled in _captureAttendance — see the block
// comment there. Kept (commented out, not deleted) for the same future re-enable.
// bool _shouldFallbackToImageCapture(Object error) {
//   if (error is MobileFaceEmbeddingException) {
//     return true;
//   }
//   final normalized = error.toString().toLowerCase();
//   return normalized.contains('onnx') ||
//       normalized.contains('landmark') ||
//       normalized.contains('align face') ||
//       normalized.contains('embedding');
// }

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

