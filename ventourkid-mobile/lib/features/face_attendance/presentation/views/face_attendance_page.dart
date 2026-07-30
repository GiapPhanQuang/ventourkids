import 'dart:io';

import 'package:camera/camera.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../app/providers.dart';
import '../../../../core/network/api_exception.dart';
import '../../../../features/attendance/domain/entities/offline_attendance.dart';
import '../../../../shared/theme/app_theme.dart';
import '../../../../shared/widgets/app_back_leading.dart';
import '../../data/services/mobile_face_embedding_service.dart';
import '../../domain/entities/mobile_face_embedding.dart';
import '../widgets/live_face_capture_panel.dart';

class FaceAttendancePage extends ConsumerStatefulWidget {
  const FaceAttendancePage({
    super.key,
    this.initialTourId,
    this.initialCheckpointId,
  });

  final String? initialTourId;
  final String? initialCheckpointId;

  @override
  ConsumerState<FaceAttendancePage> createState() => _FaceAttendancePageState();
}

class _FaceAttendancePageState extends ConsumerState<FaceAttendancePage> {
  List<AttendanceTour> _tours = const [];
  List<AttendanceCheckpoint> _checkpoints = const [];
  List<AttendanceStudent> _students = const [];
  AttendanceSessionDraft? _activeSession;
  String? _selectedTourId;
  String? _selectedCheckpointId;
  XFile? _capturedFile;
  bool _loadingTours = true;
  bool _loadingCheckpoints = false;
  bool _loadingStudents = false;
  bool _processing = false;
  int _scanRound = 0;
  String? _message;
  String? _error;
  FaceAttendanceCaptureResult? _attendanceResult;

  @override
  void initState() {
    super.initState();
    Future.microtask(_loadTours);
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

  Future<void> _selectTour(String tourId, {required bool refresh}) {
    return Future.wait([
      _loadCheckpoints(tourId, refresh: refresh),
      _loadStudents(tourId, refresh: refresh),
    ]);
  }

  Future<void> _loadCheckpoints(String tourId, {required bool refresh}) async {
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
      _checkpoints = const [];
      _error = null;
      _attendanceResult = null;
      _capturedFile = null;
      _scanRound += 1;
    });

    final cachedCheckpoints = await repository.getCachedCheckpoints(tourId);
    if (mounted && cachedCheckpoints.isNotEmpty) {
      setState(() {
        _checkpoints = cachedCheckpoints;
        _selectedCheckpointId = _checkpointOrFirst(
          _selectedCheckpointId ??
              (_activeSession?.tourId == tourId
                  ? _activeSession?.checkpointId
                  : widget.initialCheckpointId),
          cachedCheckpoints,
        );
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
        _selectedCheckpointId = _checkpointOrFirst(
          _selectedCheckpointId ??
              (_activeSession?.tourId == tourId
                  ? _activeSession?.checkpointId
                  : widget.initialCheckpointId),
          checkpoints,
        );
      });
    } on Object catch (error) {
      if (!mounted) return;
      setState(() {
        _message = cachedCheckpoints.isNotEmpty
            ? 'Đang dùng checkpoint đã lưu trên máy.'
            : _message;
        _error = cachedCheckpoints.isEmpty
            ? _friendlyError(error, fallback: 'Chưa tải được checkpoint.')
            : null;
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
      _students = const [];
      _error = null;
    });

    final cachedStudents = await repository.getCachedStudents(tourId);
    if (mounted && cachedStudents.isNotEmpty) {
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
      if (!mounted) return;
      setState(() => _students = students);
    } on Object catch (error) {
      if (!mounted) return;
      setState(() {
        _message = cachedStudents.isNotEmpty
            ? 'Đang dùng roster đã lưu trên máy.'
            : _message;
        _error = cachedStudents.isEmpty
            ? _friendlyError(error, fallback: 'Chưa tải được roster.')
            : null;
      });
    } finally {
      if (mounted) {
        setState(() => _loadingStudents = false);
      }
    }
  }

  Future<void> _onAutoCaptured(
    XFile file,
    MobileFaceDetectionResult detection,
  ) async {
    if (!mounted || _processing) return;
    await _submitCaptured(file);
  }

  Future<void> _submitCaptured(XFile file) async {
    final tour = _selectedTour;
    final checkpointId = _selectedCheckpointId;
    if (tour == null) {
      _setError('Chọn tour trước khi điểm danh.');
      await _deleteQuietly(file.path);
      return;
    }
    if (checkpointId == null || checkpointId.isEmpty) {
      _setError('Chọn checkpoint trước khi điểm danh.');
      await _deleteQuietly(file.path);
      return;
    }

    setState(() {
      _processing = true;
      _capturedFile = file;
      _message =
          'Đã phát hiện khuôn mặt. Đang tạo mã nhận diện trên thiết bị...';
      _error = null;
      _attendanceResult = null;
    });

    try {
      final result = await _captureAttendance(file, tour, checkpointId);
      if (!mounted) return;
      final accepted = _isAttendanceAccepted(result);
      final matchedStudent = _studentForResult(result);
      setState(() {
        _attendanceResult = accepted ? result : null;
        _message = accepted
            ? '${matchedStudent?.fullName ?? 'Học sinh'}${matchedStudent?.className == null ? '' : ' - lớp ${matchedStudent!.className}'} đã quét thành công. Chuẩn bị quét học sinh tiếp theo.'
            : null;
        _error = accepted ? null : _attendanceResultMessage(result);
        if (!accepted) {
          _capturedFile = null;
          _scanRound += 1;
        }
      });
      if (accepted) {
        Future<void>.delayed(const Duration(milliseconds: 1400), () {
          if (mounted && !_processing) {
            _resetScan();
          }
        });
      }
      if (!accepted) {
        await _deleteQuietly(file.path);
      }
    } on Object catch (error) {
      if (!mounted) return;
      _setError(_friendlyError(error, fallback: 'Chưa điểm danh được.'));
    } finally {
      if (mounted) {
        setState(() => _processing = false);
      }
    }
  }

  Future<FaceAttendanceCaptureResult> _captureAttendance(
    XFile file,
    AttendanceTour tour,
    String checkpointId,
  ) async {
    final faceRemote = ref.read(faceRemoteDataSourceProvider);
    final activeSessionId = _activeServerSessionId;
    if (Platform.isAndroid) {
      if (mounted) {
        setState(() {
          _message = 'Đang gửi ảnh lên InsightFace để xác thực...';
        });
      }
      return await faceRemote.captureAttendanceImage(
        tourId: tour.tourId,
        schoolId: tour.schoolId,
        checkpointId: checkpointId,
        attendanceSessionId: activeSessionId,
        imagePath: file.path,
        topK: 1,
      );
    }
    try {
      final face = await ref
          .read(mobileFaceEmbeddingServiceProvider)
          .createEmbedding(file.path);
      if (mounted) {
        setState(() {
          _message = 'Đang đối chiếu khuôn mặt với roster...';
        });
      }
      return await faceRemote.captureAttendance(
        tourId: tour.tourId,
        schoolId: tour.schoolId,
        checkpointId: checkpointId,
        attendanceSessionId: activeSessionId,
        face: face,
        topK: 1,
      );
    } on Object catch (error) {
      if (!_shouldFallbackToImageCapture(error)) {
        rethrow;
      }
      if (mounted) {
        setState(() {
          _message = 'Đang gửi ảnh lên InsightFace để xác thực...';
        });
      }
      return await faceRemote.captureAttendanceImage(
        tourId: tour.tourId,
        schoolId: tour.schoolId,
        checkpointId: checkpointId,
        attendanceSessionId: activeSessionId,
        imagePath: file.path,
        topK: 1,
      );
    }
  }

  Future<void> _resetScan() async {
    final oldFile = _capturedFile;
    if (oldFile != null) {
      await _deleteQuietly(oldFile.path);
    }
    if (!mounted) return;
    setState(() {
      _capturedFile = null;
      _attendanceResult = null;
      _error = null;
      _message = null;
      _scanRound += 1;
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

    for (final student in _students) {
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
    if (value == 'LOW_CONFIDENCE') {
      return 'Khuôn mặt gần giống học sinh trong roster nhưng chưa đủ chắc chắn để điểm danh. Vui lòng quét lại với mặt rõ hơn.';
    }
    if (value == 'NOT_MATCHED') {
      return 'Chưa tìm thấy học sinh phù hợp trong roster của tour này.';
    }
    return 'Chưa điểm danh được. Vui lòng quét lại.';
  }

  void _setError(String message) {
    setState(() {
      _error = message;
      _message = null;
      _processing = false;
    });
  }

  @override
  Widget build(BuildContext context) {
    final canScan =
        !_loadingTours &&
        !_loadingCheckpoints &&
        !_loadingStudents &&
        !_processing &&
        _selectedTour != null &&
        _selectedCheckpointId != null &&
        _attendanceResult == null;
    final matchedStudent = _studentForResult(_attendanceResult);

    return Scaffold(
      backgroundColor: AppTheme.surfaceLight,
      appBar: AppBar(
        leading: buildAppBackLeading(context),
        title: const Text('Điểm danh khuôn mặt'),
        actions: [
          IconButton(
            tooltip: 'Tải lại tour',
            onPressed: _loadingTours || _processing ? null : _loadTours,
            icon: _loadingTours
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
            child: ListView(
              padding: const EdgeInsets.all(16),
              children: [
                _TourCheckpointPanel(
                  tours: _tours,
                  checkpoints: _checkpoints,
                  selectedTourId: _selectedTourId,
                  selectedCheckpointId: _selectedCheckpointId,
                  loadingTours: _loadingTours,
                  loadingCheckpoints: _loadingCheckpoints,
                  onTourChanged: (tourId) {
                    if (tourId == null) return;
                    _selectTour(tourId, refresh: true);
                  },
                  onCheckpointChanged: (checkpointId) {
                    setState(() {
                      _selectedCheckpointId = checkpointId;
                      _attendanceResult = null;
                      _capturedFile = null;
                      _scanRound += 1;
                    });
                  },
                ),
                const SizedBox(height: 16),
                if (_attendanceResult == null && !_processing)
                  LiveFaceCapturePanel(
                    key: ValueKey('attendance-$_scanRound'),
                    faceService: ref.watch(mobileFaceEmbeddingServiceProvider),
                    pose: MobileFacePose.center,
                    enabled: canScan,
                    normalizeCapture: !Platform.isAndroid,
                    title: 'Tự quét khuôn mặt',
                    subtitle:
                        'Đưa một học sinh vào khung. ML Kit tự chụp khi mặt ổn định, backend sẽ gọi InsightFace để nhận diện.',
                    onCaptured: _onAutoCaptured,
                  ),
                if (_processing) ...[
                  const SizedBox(height: 12),
                  _ProcessingStatusCard(message: _message),
                  const SizedBox(height: 8),
                  const LinearProgressIndicator(),
                ],
                if (_loadingStudents) ...[
                  const SizedBox(height: 12),
                  const LinearProgressIndicator(),
                ],
                if (_capturedFile != null && !_processing) ...[
                  const SizedBox(height: 12),
                  _CapturedImagePreview(file: _capturedFile!),
                ],
                const SizedBox(height: 16),
                if (_message != null && !_processing)
                  _ResultBanner.success(_message!),
                if (_error != null) _ResultBanner.error(_error!),
                if (_attendanceResult != null) ...[
                  _AttendanceResultView(student: matchedStudent),
                  const SizedBox(height: 12),
                  FilledButton.icon(
                    onPressed: _resetScan,
                    icon: const Icon(Icons.camera_alt_outlined),
                    label: const Text('Quét học sinh tiếp theo'),
                  ),
                ],
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class _TourCheckpointPanel extends StatelessWidget {
  const _TourCheckpointPanel({
    required this.tours,
    required this.checkpoints,
    required this.selectedTourId,
    required this.selectedCheckpointId,
    required this.loadingTours,
    required this.loadingCheckpoints,
    required this.onTourChanged,
    required this.onCheckpointChanged,
  });

  final List<AttendanceTour> tours;
  final List<AttendanceCheckpoint> checkpoints;
  final String? selectedTourId;
  final String? selectedCheckpointId;
  final bool loadingTours;
  final bool loadingCheckpoints;
  final ValueChanged<String?> onTourChanged;
  final ValueChanged<String?> onCheckpointChanged;

  @override
  Widget build(BuildContext context) {
    return DecoratedBox(
      decoration: BoxDecoration(
        color: AppTheme.surfaceLowest,
        borderRadius: BorderRadius.circular(8),
        border: Border.all(color: AppTheme.outlineVariant),
      ),
      child: Padding(
        padding: const EdgeInsets.all(12),
        child: Column(
          children: [
            DropdownButtonFormField<String>(
              isExpanded: true,
              key: ValueKey(
                'face-tour-${selectedTourId ?? 'none'}-${tours.length}',
              ),
              initialValue:
                  selectedTourId != null &&
                      tours.any((tour) => tour.tourId == selectedTourId)
                  ? selectedTourId
                  : null,
              decoration: InputDecoration(
                labelText: 'Tour đang quản lý',
                prefixIcon: loadingTours
                    ? const Padding(
                        padding: EdgeInsets.all(12),
                        child: SizedBox.square(
                          dimension: 18,
                          child: CircularProgressIndicator(strokeWidth: 2),
                        ),
                      )
                    : const Icon(Icons.route_outlined),
              ),
              items: tours
                  .map(
                    (tour) => DropdownMenuItem(
                      value: tour.tourId,
                      child: Text(
                        [
                          tour.tourName,
                          if (tour.schoolName != null) tour.schoolName!,
                        ].join(' - '),
                        overflow: TextOverflow.ellipsis,
                      ),
                    ),
                  )
                  .toList(),
              onChanged: loadingTours ? null : onTourChanged,
            ),
            const SizedBox(height: 10),
            DropdownButtonFormField<String>(
              isExpanded: true,
              key: ValueKey(
                'face-checkpoint-${selectedCheckpointId ?? 'none'}-${checkpoints.length}',
              ),
              initialValue:
                  selectedCheckpointId != null &&
                      checkpoints.any(
                        (checkpoint) =>
                            checkpoint.checkpointId == selectedCheckpointId,
                      )
                  ? selectedCheckpointId
                  : null,
              decoration: InputDecoration(
                labelText: 'Checkpoint',
                prefixIcon: loadingCheckpoints
                    ? const Padding(
                        padding: EdgeInsets.all(12),
                        child: SizedBox.square(
                          dimension: 18,
                          child: CircularProgressIndicator(strokeWidth: 2),
                        ),
                      )
                    : const Icon(Icons.place_outlined),
              ),
              items: checkpoints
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
              onChanged: loadingCheckpoints ? null : onCheckpointChanged,
            ),
          ],
        ),
      ),
    );
  }
}

class _ProcessingStatusCard extends StatelessWidget {
  const _ProcessingStatusCard({required this.message});

  final String? message;

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    return DecoratedBox(
      decoration: BoxDecoration(
        color: AppTheme.surfaceLowest,
        borderRadius: BorderRadius.circular(8),
        border: Border.all(color: AppTheme.outlineVariant),
      ),
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Row(
          children: [
            const SizedBox(
              width: 28,
              height: 28,
              child: CircularProgressIndicator(strokeWidth: 2.5),
            ),
            const SizedBox(width: 12),
            Expanded(
              child: Text(
                message ?? 'Đang xử lý ảnh điểm danh...',
                style: textTheme.bodyMedium?.copyWith(
                  fontWeight: FontWeight.w600,
                  height: 1.35,
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _CapturedImagePreview extends StatelessWidget {
  const _CapturedImagePreview({required this.file});

  final XFile file;

  @override
  Widget build(BuildContext context) {
    return ClipRRect(
      borderRadius: BorderRadius.circular(8),
      child: AspectRatio(
        aspectRatio: 16 / 9,
        child: Image.file(File(file.path), fit: BoxFit.cover),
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

class _AttendanceResultView extends StatelessWidget {
  const _AttendanceResultView({required this.student});

  final AttendanceStudent? student;

  @override
  Widget build(BuildContext context) {
    final matchedStudent = student;
    if (matchedStudent == null) {
      return const _ResultDetails(rows: {'Trạng thái': 'Điểm danh thành công'});
    }

    return _ResultDetails(
      rows: {
        'Họ tên': matchedStudent.fullName,
        if (_hasText(matchedStudent.studentCode))
          'Mã học sinh': matchedStudent.studentCode!,
        if (_hasText(matchedStudent.className))
          'Lớp': matchedStudent.className!,
        if (_hasText(matchedStudent.gender))
          'Giới tính': matchedStudent.gender!,
        if (matchedStudent.dateOfBirth != null)
          'Ngày sinh': _formatDate(matchedStudent.dateOfBirth!),
      },
    );
  }
}

class _ResultDetails extends StatelessWidget {
  const _ResultDetails({required this.rows});

  final Map<String, String> rows;

  @override
  Widget build(BuildContext context) {
    return DecoratedBox(
      decoration: BoxDecoration(
        color: AppTheme.surfaceLowest,
        borderRadius: BorderRadius.circular(8),
        border: Border.all(color: AppTheme.outlineVariant),
      ),
      child: Padding(
        padding: const EdgeInsets.all(12),
        child: Column(
          children: rows.entries
              .map(
                (entry) => Padding(
                  padding: const EdgeInsets.symmetric(vertical: 4),
                  child: Row(
                    children: [
                      SizedBox(
                        width: 150,
                        child: Text(
                          entry.key,
                          style: const TextStyle(fontWeight: FontWeight.w600),
                        ),
                      ),
                      Expanded(child: Text(entry.value)),
                    ],
                  ),
                ),
              )
              .toList(),
        ),
      ),
    );
  }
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

bool _shouldFallbackToImageCapture(Object error) {
  if (error is MobileFaceEmbeddingException) {
    return true;
  }
  final normalized = error.toString().toLowerCase();
  return normalized.contains('onnx') ||
      normalized.contains('landmark') ||
      normalized.contains('align face') ||
      normalized.contains('embedding');
}

bool _hasText(String? value) => value != null && value.trim().isNotEmpty;

String _formatDate(DateTime date) {
  final local = date.toLocal();
  final day = local.day.toString().padLeft(2, '0');
  final month = local.month.toString().padLeft(2, '0');
  return '$day/$month/${local.year}';
}
