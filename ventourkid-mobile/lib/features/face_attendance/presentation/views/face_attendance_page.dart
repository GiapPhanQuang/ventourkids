import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:image_picker/image_picker.dart';

import '../../../../app/providers.dart';
import '../../../../features/attendance/domain/entities/offline_attendance.dart';
import '../../../../shared/theme/app_theme.dart';
import '../../domain/entities/mobile_face_embedding.dart';

class FaceAttendancePage extends ConsumerStatefulWidget {
  const FaceAttendancePage({super.key});

  @override
  ConsumerState<FaceAttendancePage> createState() => _FaceAttendancePageState();
}

class _FaceAttendancePageState extends ConsumerState<FaceAttendancePage> {
  final _picker = ImagePicker();

  List<AttendanceTour> _tours = const [];
  List<AttendanceCheckpoint> _checkpoints = const [];
  String? _selectedTourId;
  String? _selectedCheckpointId;
  XFile? _selectedFile;
  bool _loadingTours = true;
  bool _loadingCheckpoints = false;
  bool _processing = false;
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
      final tours = await repository.refreshTours();
      if (!mounted) return;
      final selectedTourId = _tourOrFirst(_selectedTourId, tours);
      setState(() {
        _tours = tours;
        _selectedTourId = selectedTourId;
        _message = null;
      });
      if (selectedTourId != null) {
        await _loadCheckpoints(selectedTourId, refresh: true);
      }
    } on Object catch (error) {
      final cachedTours = await repository.getCachedTours();
      if (!mounted) return;
      final selectedTourId = _tourOrFirst(_selectedTourId, cachedTours);
      setState(() {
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
        await _loadCheckpoints(selectedTourId, refresh: false);
      }
    } finally {
      if (mounted) {
        setState(() => _loadingTours = false);
      }
    }
  }

  Future<void> _loadCheckpoints(String tourId, {required bool refresh}) async {
    final repository = ref.read(offlineAttendanceRepositoryProvider);
    setState(() {
      _loadingCheckpoints = true;
      _selectedTourId = tourId;
      _selectedCheckpointId = null;
      _checkpoints = const [];
      _error = null;
    });

    final cachedCheckpoints = await repository.getCachedCheckpoints(tourId);
    if (mounted && cachedCheckpoints.isNotEmpty) {
      setState(() {
        _checkpoints = cachedCheckpoints;
        _selectedCheckpointId = _checkpointOrFirst(null, cachedCheckpoints);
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
        _selectedCheckpointId = _checkpointOrFirst(null, checkpoints);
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

  Future<void> _pick(ImageSource source) async {
    final file = await _picker.pickImage(
      source: source,
      imageQuality: 88,
      maxWidth: 1600,
    );
    if (file == null) return;
    setState(() {
      _selectedFile = file;
      _message = null;
      _error = null;
      _attendanceResult = null;
    });
  }

  Future<void> _submit() async {
    final file = _selectedFile;
    final tour = _selectedTour;
    final checkpointId = _selectedCheckpointId;
    if (tour == null) {
      _setError('Chọn tour trước khi điểm danh.');
      return;
    }
    if (checkpointId == null || checkpointId.isEmpty) {
      _setError('Chọn checkpoint trước khi điểm danh.');
      return;
    }
    if (file == null) {
      _setError('Vui lòng chụp hoặc chọn ảnh khuôn mặt.');
      return;
    }

    setState(() {
      _processing = true;
      _message = null;
      _error = null;
      _attendanceResult = null;
    });

    try {
      final embedding = await ref
          .read(mobileFaceEmbeddingServiceProvider)
          .createEmbedding(file.path);
      final result = await ref
          .read(faceRemoteDataSourceProvider)
          .captureAttendance(
            tourId: tour.tourId,
            schoolId: tour.schoolId,
            checkpointId: checkpointId,
            face: embedding,
          );
      setState(() {
        _attendanceResult = result;
        _message = result.detectedStudentId == null
            ? 'Chưa tìm thấy học sinh phù hợp.'
            : 'Đã nhận diện học sinh ${result.detectedStudentId}.';
      });
    } on Object catch (error) {
      _setError(_friendlyError(error, fallback: 'Chưa điểm danh được.'));
    } finally {
      if (mounted) {
        setState(() => _processing = false);
      }
    }
  }

  AttendanceTour? get _selectedTour {
    for (final tour in _tours) {
      if (tour.tourId == _selectedTourId) return tour;
    }
    return null;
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
    return Scaffold(
      backgroundColor: AppTheme.surfaceLight,
      appBar: AppBar(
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
                    _loadCheckpoints(tourId, refresh: true);
                  },
                  onCheckpointChanged: (checkpointId) {
                    setState(() => _selectedCheckpointId = checkpointId);
                  },
                ),
                const SizedBox(height: 16),
                _CapturePanel(
                  selectedFile: _selectedFile,
                  processing: _processing,
                  onCamera: () => _pick(ImageSource.camera),
                  onGallery: () => _pick(ImageSource.gallery),
                  onClear: () => setState(() => _selectedFile = null),
                ),
                const SizedBox(height: 16),
                FilledButton.icon(
                  onPressed: _processing || _loadingTours ? null : _submit,
                  icon: _processing
                      ? const SizedBox.square(
                          dimension: 18,
                          child: CircularProgressIndicator(strokeWidth: 2),
                        )
                      : const Icon(Icons.fact_check_outlined),
                  label: Text(
                    _processing ? 'Đang xử lý...' : 'Điểm danh bằng khuôn mặt',
                  ),
                ),
                const SizedBox(height: 16),
                if (_message != null) _ResultBanner.success(_message!),
                if (_error != null) _ResultBanner.error(_error!),
                if (_attendanceResult != null)
                  _AttendanceResultView(result: _attendanceResult!),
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

class _CapturePanel extends StatelessWidget {
  const _CapturePanel({
    required this.selectedFile,
    required this.processing,
    required this.onCamera,
    required this.onGallery,
    required this.onClear,
  });

  final XFile? selectedFile;
  final bool processing;
  final VoidCallback onCamera;
  final VoidCallback onGallery;
  final VoidCallback onClear;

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
            if (selectedFile == null)
              const AspectRatio(
                aspectRatio: 16 / 9,
                child: ColoredBox(
                  color: AppTheme.surfaceContainer,
                  child: Center(child: Icon(Icons.face_6_outlined, size: 56)),
                ),
              )
            else
              ClipRRect(
                borderRadius: BorderRadius.circular(8),
                child: Stack(
                  children: [
                    AspectRatio(
                      aspectRatio: 16 / 9,
                      child: Image.file(
                        File(selectedFile!.path),
                        fit: BoxFit.cover,
                      ),
                    ),
                    Positioned(
                      right: 8,
                      top: 8,
                      child: IconButton.filledTonal(
                        tooltip: 'Bỏ ảnh',
                        onPressed: processing ? null : onClear,
                        icon: const Icon(Icons.close_rounded),
                      ),
                    ),
                  ],
                ),
              ),
            const SizedBox(height: 12),
            Row(
              children: [
                Expanded(
                  child: OutlinedButton.icon(
                    onPressed: processing ? null : onGallery,
                    icon: const Icon(Icons.photo_library_outlined),
                    label: const Text('Thư viện'),
                  ),
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: FilledButton.icon(
                    onPressed: processing ? null : onCamera,
                    icon: const Icon(Icons.photo_camera_outlined),
                    label: const Text('Chụp ảnh'),
                  ),
                ),
              ],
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
    return Container(
      margin: const EdgeInsets.only(bottom: 12),
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: backgroundColor,
        borderRadius: BorderRadius.circular(8),
      ),
      child: Row(
        children: [
          Icon(icon, color: foregroundColor),
          const SizedBox(width: 10),
          Expanded(child: Text(message)),
        ],
      ),
    );
  }
}

class _AttendanceResultView extends StatelessWidget {
  const _AttendanceResultView({required this.result});

  final FaceAttendanceCaptureResult result;

  @override
  Widget build(BuildContext context) {
    return _ResultDetails(
      rows: {
        'result': result.result,
        'detectedStudentId': result.detectedStudentId ?? '-',
        'confidence': '${(result.confidence * 100).toStringAsFixed(1)}%',
        'candidates': result.candidates.length.toString(),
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
  final text = error.toString();
  if (text.trim().isEmpty) return fallback;
  if (text.contains('SocketException') ||
      text.contains('connection') ||
      text.contains('timed out')) {
    return '$fallback Kiểm tra mạng rồi thử lại.';
  }
  return text.replaceFirst('Exception: ', '');
}
