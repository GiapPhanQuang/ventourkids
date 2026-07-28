import 'dart:io';
import 'dart:math' as math;

import 'package:camera/camera.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:intl/intl.dart';

import '../../../../app/providers.dart';
import '../../../face_attendance/data/services/mobile_face_embedding_service.dart';
import '../../../face_attendance/domain/entities/mobile_face_embedding.dart';
import '../../../face_attendance/presentation/widgets/live_face_capture_panel.dart';
import '../../../../shared/theme/app_theme.dart';
import '../../domain/entities/offline_attendance.dart';

enum OfflineAttendanceMode { face, manual }

class OfflineAttendancePage extends ConsumerStatefulWidget {
  const OfflineAttendancePage({
    super.key,
    this.initialTourId,
    this.initialMode = OfflineAttendanceMode.manual,
  });

  final String? initialTourId;
  final OfflineAttendanceMode initialMode;

  @override
  ConsumerState<OfflineAttendancePage> createState() =>
      _OfflineAttendancePageState();
}

class _OfflineAttendancePageState extends ConsumerState<OfflineAttendancePage> {
  final _searchController = TextEditingController();

  List<AttendanceTour> _tours = const [];
  List<AttendanceCheckpoint> _checkpoints = const [];
  List<AttendanceStudent> _students = const [];
  List<OfflineFaceTemplate> _faceTemplates = const [];
  List<OfflineAttendanceMark> _queue = const [];
  AttendanceSessionDraft? _activeSession;
  String? _selectedTourId;
  String? _selectedCheckpointId;
  AttendanceStudent? _lastFaceStudent;
  XFile? _lastFaceFile;
  bool _loading = true;
  bool _loadingCheckpoints = false;
  bool _loadingStudents = false;
  bool _loadingFaceTemplates = false;
  bool _startingSession = false;
  bool _processingFace = false;
  bool _syncing = false;
  int _faceScanRound = 0;
  late OfflineAttendanceMode _mode;
  String? _message;
  String? _error;

  @override
  void initState() {
    super.initState();
    _mode = widget.initialMode;
    Future.microtask(_bootstrap);
  }

  @override
  void dispose() {
    _searchController.dispose();
    super.dispose();
  }

  Future<void> _bootstrap() async {
    await _loadLocalSnapshot();
    await _refreshTours(showSuccess: false);
    if (mounted) {
      setState(() => _loading = false);
    }
  }

  Future<void> _loadLocalSnapshot() async {
    final repository = ref.read(offlineAttendanceRepositoryProvider);
    final activeSession = await repository.getActiveSession();
    final tours = await repository.getCachedTours();
    final selectedTourId =
        activeSession?.tourId ??
        widget.initialTourId ??
        _selectedTourId ??
        (tours.isNotEmpty ? tours.first.tourId : null);
    final checkpoints = selectedTourId == null
        ? const <AttendanceCheckpoint>[]
        : await repository.getCachedCheckpoints(selectedTourId);
    final selectedCheckpointId =
        activeSession?.checkpointId ??
        _selectedCheckpointId ??
        _checkpointOrFirst(null, checkpoints);
    final students = selectedTourId == null
        ? const <AttendanceStudent>[]
        : await repository.getCachedStudents(selectedTourId);
    final faceTemplates = selectedTourId == null
        ? const <OfflineFaceTemplate>[]
        : await repository.getCachedFaceTemplates(selectedTourId);
    final queue = await repository.getQueue();

    if (!mounted) return;
    setState(() {
      _activeSession = activeSession;
      _tours = tours;
      _checkpoints = checkpoints;
      _selectedTourId = selectedTourId;
      _selectedCheckpointId = selectedCheckpointId;
      _students = students;
      _faceTemplates = faceTemplates;
      _queue = queue;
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
        await Future.wait([
          _loadCheckpoints(selectedTourId, refresh: true),
          _loadStudents(selectedTourId, refresh: true),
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
        _selectedCheckpointId = _activeSession?.tourId == tourId
            ? _activeSession?.checkpointId
            : _checkpointOrFirst(_selectedCheckpointId, cachedCheckpoints);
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
        _selectedCheckpointId = _activeSession?.tourId == tourId
            ? _activeSession?.checkpointId
            : _checkpointOrFirst(_selectedCheckpointId, checkpoints);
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

  Future<void> _loadStudents(String tourId, {required bool refresh}) async {
    final repository = ref.read(offlineAttendanceRepositoryProvider);
    setState(() {
      _loadingStudents = true;
      _selectedTourId = tourId;
      _error = null;
    });

    final cachedStudents = await repository.getCachedStudents(tourId);
    if (mounted) {
      setState(() => _students = cachedStudents);
    }

    if (!refresh) {
      if (mounted) {
        setState(() => _loadingStudents = false);
      }
      return;
    }

    try {
      final students = await repository.refreshStudents(tourId);
      final queue = await repository.getQueue();
      if (!mounted) return;
      setState(() {
        _students = students;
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

  Future<void> _loadFaceTemplates(
    String tourId, {
    required bool refresh,
  }) async {
    final repository = ref.read(offlineAttendanceRepositoryProvider);
    setState(() {
      _loadingFaceTemplates = true;
      _selectedTourId = tourId;
      _error = null;
    });

    final cachedTemplates = await repository.getCachedFaceTemplates(tourId);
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
      final templates = await repository.refreshFaceTemplates(tourId);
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
    final checkpointId = _selectedCheckpointId;
    if (tourId == null || tourId.isEmpty) {
      _setError('Chọn tour trước khi mở phiên điểm danh.');
      return;
    }
    if (checkpointId == null || checkpointId.isEmpty) {
      _setError('Chọn checkpoint trước khi mở phiên điểm danh.');
      return;
    }

    setState(() {
      _startingSession = true;
      _message = null;
      _error = null;
    });

    try {
      final session = await ref
          .read(offlineAttendanceRepositoryProvider)
          .startSession(
            tourId: tourId,
            checkpointId: checkpointId,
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
        _message =
            'Đã mở phiên điểm danh cho ${session.studentCount} học sinh.';
      });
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

  Future<void> _markStudent(AttendanceStudent student, String status) async {
    final session = _activeSession;
    if (session == null || session.tourId != _selectedTourId) {
      _setError('Mở phiên điểm danh cho tour này trước.');
      return;
    }

    await ref
        .read(offlineAttendanceRepositoryProvider)
        .markStudent(session: session, student: student, finalStatus: status);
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

  Future<void> _onOfflineFaceCaptured(
    XFile file,
    MobileFaceDetectionResult detection,
  ) async {
    final session = _activeSession;
    if (!mounted || _processingFace) return;
    if (session == null || session.tourId != _selectedTourId) {
      _setError('Mở phiên điểm danh trước khi quét khuôn mặt offline.');
      await _deleteQuietly(file.path);
      return;
    }
    if (_faceTemplates.isEmpty) {
      _setError('Chưa có mẫu khuôn mặt offline cho tour này.');
      await _deleteQuietly(file.path);
      return;
    }

    setState(() {
      _processingFace = true;
      _lastFaceFile = file;
      _lastFaceStudent = null;
      _message = 'Đang chạy ONNX trên máy...';
      _error = null;
    });

    try {
      final probe = await ref
          .read(mobileFaceEmbeddingServiceProvider)
          .createEmbedding(file.path);
      final match = _bestFaceMatch(probe.embedding);
      if (match == null || match.score < 0.72) {
        if (!mounted) return;
        setState(() {
          _message = null;
          _error = 'Không tìm thấy học sinh phù hợp trong cache offline.';
          _faceScanRound += 1;
        });
        return;
      }
      final student = _studentByRosterId(match.template.rosterStudentId);
      if (student == null) {
        if (!mounted) return;
        setState(() {
          _message = null;
          _error = 'Mẫu khuôn mặt không khớp roster đã cache.';
          _faceScanRound += 1;
        });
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
      setState(() {
        _queue = queue;
        _lastFaceStudent = student;
        _message = 'Điểm danh offline thành công. Sẽ đồng bộ khi có mạng.';
        _error = null;
      });
    } on Object catch (error) {
      if (!mounted) return;
      _setError(_friendlyError(error, fallback: 'Chưa quét được khuôn mặt.'));
    } finally {
      if (mounted) {
        setState(() => _processingFace = false);
      }
    }
  }

  Future<void> _resetFaceScan() async {
    final file = _lastFaceFile;
    if (file != null) {
      await _deleteQuietly(file.path);
    }
    if (!mounted) return;
    setState(() {
      _lastFaceFile = null;
      _lastFaceStudent = null;
      _message = null;
      _error = null;
      _faceScanRound += 1;
    });
  }

  Future<void> _deleteQuietly(String path) async {
    try {
      final file = File(path);
      if (await file.exists()) {
        await file.delete();
      }
    } catch (_) {}
  }

  Future<void> _syncPending() async {
    final pending = _queue.where((record) => record.isPendingSync).length;
    if (pending == 0) {
      setState(() {
        _message = 'Không có bản ghi chờ đồng bộ.';
        _error = null;
      });
      return;
    }

    setState(() {
      _syncing = true;
      _message = null;
      _error = null;
    });

    try {
      final summary = await ref
          .read(offlineAttendanceRepositoryProvider)
          .syncPending();
      final queue = await ref
          .read(offlineAttendanceRepositoryProvider)
          .getQueue();
      if (!mounted) return;
      setState(() {
        _queue = queue;
        _message =
            'Đã sync ${summary.synced} bản ghi, ${summary.conflicts} conflict.';
      });
    } on Object catch (error) {
      _setError(
        _friendlyError(
          error,
          fallback: 'Chưa sync được. Bản ghi vẫn lưu trên máy.',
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
    final query = _searchController.text.trim().toLowerCase();
    if (query.isEmpty) return _students;
    return _students.where((student) {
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

  int get _pendingCount =>
      _queue.where((record) => record.isPendingSync).length;

  int get _conflictCount =>
      _queue.where((record) => !record.isPendingSync).length;

  bool get _canMark =>
      _activeSession != null && _activeSession!.tourId == _selectedTourId;

  bool get _canFaceScan =>
      _mode == OfflineAttendanceMode.face &&
      _canMark &&
      !_loading &&
      !_loadingStudents &&
      !_loadingFaceTemplates &&
      !_processingFace &&
      _lastFaceStudent == null;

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

    return Scaffold(
      backgroundColor: AppTheme.surfaceLight,
      appBar: AppBar(
        title: const Text('Điểm danh offline'),
        actions: [
          IconButton(
            tooltip: 'Đồng bộ',
            onPressed: _syncing ? null : _syncPending,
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
                    markedCount: marksByStudent.length,
                    studentCount: _students.length,
                  ),
                  const SizedBox(height: 12),
                  _Panel(
                    child: Column(
                      children: [
                        DropdownButtonFormField<String>(
                          key: ValueKey(
                            'attendance-tour-${_selectedTourId ?? 'none'}-${_tours.length}',
                          ),
                          initialValue:
                              _selectedTourId != null &&
                                  _tours.any(
                                    (tour) => tour.tourId == _selectedTourId,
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
                          onChanged: _loading
                              ? null
                              : (tourId) {
                                  if (tourId == null) return;
                                  Future.wait([
                                    _loadCheckpoints(tourId, refresh: true),
                                    _loadStudents(tourId, refresh: true),
                                    _loadFaceTemplates(tourId, refresh: true),
                                  ]);
                                },
                        ),
                        const SizedBox(height: 10),
                        DropdownButtonFormField<String>(
                          key: ValueKey(
                            'attendance-checkpoint-${_selectedCheckpointId ?? 'none'}-${_checkpoints.length}',
                          ),
                          initialValue:
                              _selectedCheckpointId != null &&
                                  _checkpoints.any(
                                    (checkpoint) =>
                                        checkpoint.checkpointId ==
                                        _selectedCheckpointId,
                                  )
                              ? _selectedCheckpointId
                              : null,
                          decoration: InputDecoration(
                            labelText: 'Checkpoint',
                            prefixIcon: _loadingCheckpoints
                                ? const Padding(
                                    padding: EdgeInsets.all(12),
                                    child: SizedBox.square(
                                      dimension: 18,
                                      child: CircularProgressIndicator(
                                        strokeWidth: 2,
                                      ),
                                    ),
                                  )
                                : const Icon(Icons.place_outlined),
                          ),
                          items: _checkpoints
                              .map(
                                (checkpoint) => DropdownMenuItem(
                                  value: checkpoint.checkpointId,
                                  child: Text(
                                    '${checkpoint.sortOrder + 1}. ${checkpoint.name} (${checkpoint.kind})',
                                    overflow: TextOverflow.ellipsis,
                                  ),
                                ),
                              )
                              .toList(),
                          onChanged: _loadingCheckpoints
                              ? null
                              : (checkpointId) {
                                  setState(() {
                                    _selectedCheckpointId = checkpointId;
                                  });
                                },
                        ),
                        const SizedBox(height: 10),
                        SizedBox(
                          width: double.infinity,
                          child: SegmentedButton<OfflineAttendanceMode>(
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
                            selected: {_mode},
                            onSelectionChanged: _startingSession
                                ? null
                                : (values) {
                                    final mode = values.first;
                                    setState(() {
                                      _mode = mode;
                                      _lastFaceStudent = null;
                                      _lastFaceFile = null;
                                      _faceScanRound += 1;
                                    });
                                    if (mode == OfflineAttendanceMode.face &&
                                        _selectedTourId != null) {
                                      _loadFaceTemplates(
                                        _selectedTourId!,
                                        refresh: true,
                                      );
                                    }
                                  },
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
                                label: const Text('Mở phiên'),
                              ),
                            ),
                          ],
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(height: 12),
                  if (_message != null) _Banner.success(_message!),
                  if (_error != null) _Banner.error(_error!),
                  if (_mode == OfflineAttendanceMode.face)
                    _OfflineFaceModeView(
                      key: ValueKey('offline-face-$_faceScanRound'),
                      faceService: ref.watch(
                        mobileFaceEmbeddingServiceProvider,
                      ),
                      enabled: _canFaceScan,
                      processing: _processingFace,
                      activeSession: _activeSession,
                      templateCount: _faceTemplates.length,
                      student: _lastFaceStudent,
                      imageFile: _lastFaceFile,
                      onCaptured: _onOfflineFaceCaptured,
                      onNext: _resetFaceScan,
                    ),
                  if (_mode == OfflineAttendanceMode.manual) ...[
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
                    if (_loading)
                      const _LoadingBlock()
                    else if (filteredStudents.isEmpty)
                      const _EmptyBlock()
                    else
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
                            mark: marksByStudent[student.rosterStudentId],
                            enabled: _canMark,
                            onStatusSelected: (status) =>
                                _markStudent(student, status),
                          );
                        },
                      ),
                  ],
                ],
              ),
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
  });

  final AttendanceSessionDraft? session;
  final String? selectedTourName;
  final int pendingCount;
  final int conflictCount;
  final int markedCount;
  final int studentCount;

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
                label: 'Đã điểm',
                value: '$markedCount/$studentCount',
              ),
              _MetricChip(label: 'Chờ sync', value: '$pendingCount'),
              _MetricChip(label: 'Conflict', value: '$conflictCount'),
            ],
          ),
        ],
      ),
    );
  }
}

class _OfflineFaceModeView extends StatelessWidget {
  const _OfflineFaceModeView({
    super.key,
    required this.faceService,
    required this.enabled,
    required this.processing,
    required this.activeSession,
    required this.templateCount,
    required this.student,
    required this.imageFile,
    required this.onCaptured,
    required this.onNext,
  });

  final MobileFaceEmbeddingService faceService;
  final bool enabled;
  final bool processing;
  final AttendanceSessionDraft? activeSession;
  final int templateCount;
  final AttendanceStudent? student;
  final XFile? imageFile;
  final void Function(XFile file, MobileFaceDetectionResult detection)
  onCaptured;
  final VoidCallback onNext;

  @override
  Widget build(BuildContext context) {
    return Column(
      children: [
        _Panel(
          child: Row(
            children: [
              const Icon(Icons.offline_bolt_outlined),
              const SizedBox(width: 10),
              Expanded(
                child: Text(
                  activeSession == null
                      ? 'Mở phiên điểm danh FACE khi còn mạng, sau đó có thể quét offline.'
                      : 'ONNX chạy trên máy. Đã cache $templateCount mẫu khuôn mặt.',
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 12),
        if (student == null)
          LiveFaceCapturePanel(
            faceService: faceService,
            pose: MobileFacePose.center,
            enabled: enabled,
            title: 'Khuôn mặt offline',
            subtitle:
                'Camera sẽ tự chụp khi có một khuôn mặt ổn định, tạo embedding bằng ONNX và so khớp cục bộ.',
            onCaptured: onCaptured,
          ),
        if (processing) ...[
          const SizedBox(height: 12),
          const LinearProgressIndicator(),
        ],
        if (imageFile != null) ...[
          const SizedBox(height: 12),
          ClipRRect(
            borderRadius: BorderRadius.circular(8),
            child: AspectRatio(
              aspectRatio: 16 / 9,
              child: Image.file(File(imageFile!.path), fit: BoxFit.cover),
            ),
          ),
        ],
        if (student != null) ...[
          const SizedBox(height: 12),
          _StudentInfoPanel(student: student!),
          const SizedBox(height: 12),
          SizedBox(
            width: double.infinity,
            child: FilledButton.icon(
              onPressed: onNext,
              icon: const Icon(Icons.camera_alt_outlined),
              label: const Text('Quét học sinh tiếp theo'),
            ),
          ),
        ],
      ],
    );
  }
}

class _StudentInfoPanel extends StatelessWidget {
  const _StudentInfoPanel({required this.student});

  final AttendanceStudent student;

  @override
  Widget build(BuildContext context) {
    final details = [
      if (student.className != null && student.className!.trim().isNotEmpty)
        student.className!,
      if (student.studentCode != null && student.studentCode!.trim().isNotEmpty)
        student.studentCode!,
    ].join(' - ');
    return _Panel(
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          const CircleAvatar(
            radius: 22,
            backgroundColor: AppTheme.surfaceContainerHigh,
            child: Icon(Icons.person_outline),
          ),
          const SizedBox(width: 12),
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
                if (details.isNotEmpty) ...[
                  const SizedBox(height: 4),
                  Text(
                    details,
                    style: Theme.of(context).textTheme.bodySmall?.copyWith(
                      color: AppTheme.onSurfaceVariant,
                    ),
                  ),
                ],
              ],
            ),
          ),
          const Icon(Icons.check_circle_outline, color: AppTheme.accentGreen),
        ],
      ),
    );
  }
}

class _StudentTile extends StatelessWidget {
  const _StudentTile({
    required this.student,
    required this.mark,
    required this.enabled,
    required this.onStatusSelected,
  });

  final AttendanceStudent student;
  final OfflineAttendanceMark? mark;
  final bool enabled;
  final ValueChanged<String> onStatusSelected;

  @override
  Widget build(BuildContext context) {
    final selected = mark == null ? <String>{} : {mark!.finalStatus};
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
              if (mark != null) _StatusChip(status: mark!.finalStatus),
            ],
          ),
          if (mark?.syncResult != null) ...[
            const SizedBox(height: 8),
            _ConflictText(result: mark!.syncResult!),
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
                ButtonSegment(
                  value: 'LATE',
                  icon: Icon(Icons.schedule_rounded),
                  label: Text('Trễ'),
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
  const _MetricChip({required this.label, required this.value});

  final String label;
  final String value;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 8),
      decoration: BoxDecoration(
        color: AppTheme.surfaceContainer,
        borderRadius: BorderRadius.circular(999),
      ),
      child: Text(
        '$label $value',
        style: Theme.of(
          context,
        ).textTheme.labelMedium?.copyWith(fontWeight: FontWeight.w800),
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
      'LATE' => AppTheme.accentOrange,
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
  return switch (status) {
    'PRESENT' => 'Có mặt',
    'ABSENT' => 'Vắng',
    'LATE' => 'Trễ',
    _ => status,
  };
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
  final text = error.toString();
  if (text.trim().isEmpty) return fallback;
  if (text.contains('SocketException') ||
      text.contains('connection') ||
      text.contains('timed out')) {
    return '$fallback Kiểm tra mạng rồi thử sync lại.';
  }
  return text.replaceFirst('Exception: ', '');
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
