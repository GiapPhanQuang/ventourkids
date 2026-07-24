import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:image_picker/image_picker.dart';

import '../../../../app/providers.dart';
import '../../../../shared/theme/app_theme.dart';
import '../../domain/entities/mobile_face_embedding.dart';

enum _FaceMode { enroll, attendance }

class FaceAttendancePage extends ConsumerStatefulWidget {
  const FaceAttendancePage({super.key});

  @override
  ConsumerState<FaceAttendancePage> createState() => _FaceAttendancePageState();
}

class _FaceAttendancePageState extends ConsumerState<FaceAttendancePage> {
  final _picker = ImagePicker();
  final _studentIdController = TextEditingController();
  final _schoolIdController = TextEditingController();
  final _tourIdController = TextEditingController();
  final _checkpointIdController = TextEditingController();
  final _consentRecordIdController = TextEditingController();

  _FaceMode _mode = _FaceMode.attendance;
  XFile? _selectedFile;
  bool _processing = false;
  String? _message;
  String? _error;
  FaceAttendanceCaptureResult? _attendanceResult;
  FaceEnrollmentResult? _enrollmentResult;

  @override
  void dispose() {
    _studentIdController.dispose();
    _schoolIdController.dispose();
    _tourIdController.dispose();
    _checkpointIdController.dispose();
    _consentRecordIdController.dispose();
    super.dispose();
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
      _enrollmentResult = null;
    });
  }

  Future<void> _submit() async {
    final file = _selectedFile;
    final schoolId = _schoolIdController.text.trim();
    if (file == null) {
      _setError('Vui lòng chụp hoặc chọn ảnh khuôn mặt.');
      return;
    }
    if (schoolId.isEmpty) {
      _setError('Vui lòng nhập schoolId.');
      return;
    }
    if (_mode == _FaceMode.enroll && _studentIdController.text.trim().isEmpty) {
      _setError('Vui lòng nhập studentId để đăng ký khuôn mặt.');
      return;
    }
    if (_mode == _FaceMode.attendance &&
        _tourIdController.text.trim().isEmpty) {
      _setError('Vui lòng nhập tourId để điểm danh.');
      return;
    }

    setState(() {
      _processing = true;
      _message = null;
      _error = null;
      _attendanceResult = null;
      _enrollmentResult = null;
    });

    try {
      final embedding = await ref
          .read(mobileFaceEmbeddingServiceProvider)
          .createEmbedding(file.path);
      if (_mode == _FaceMode.enroll) {
        final result = await ref
            .read(faceRemoteDataSourceProvider)
            .enroll(
              studentId: _studentIdController.text.trim(),
              schoolId: schoolId,
              consentRecordId: _optional(_consentRecordIdController),
              face: embedding,
            );
        setState(() {
          _enrollmentResult = result;
          _message =
              'Đã đăng ký khuôn mặt. Vector ${result.embeddingDimension} chiều.';
        });
        return;
      }

      final result = await ref
          .read(faceRemoteDataSourceProvider)
          .captureAttendance(
            tourId: _tourIdController.text.trim(),
            schoolId: schoolId,
            checkpointId: _optional(_checkpointIdController),
            face: embedding,
          );
      setState(() {
        _attendanceResult = result;
        _message = result.detectedStudentId == null
            ? 'Chưa tìm thấy học sinh phù hợp.'
            : 'Đã nhận diện học sinh ${result.detectedStudentId}.';
      });
    } catch (error) {
      _setError(error.toString());
    } finally {
      if (mounted) {
        setState(() => _processing = false);
      }
    }
  }

  String? _optional(TextEditingController controller) {
    final value = controller.text.trim();
    return value.isEmpty ? null : value;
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
      appBar: AppBar(title: const Text('Điểm danh khuôn mặt')),
      body: SafeArea(
        child: Align(
          alignment: Alignment.topCenter,
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 760),
            child: ListView(
              padding: const EdgeInsets.all(16),
              children: [
                _ModeSelector(
                  mode: _mode,
                  onChanged: (mode) {
                    setState(() {
                      _mode = mode;
                      _message = null;
                      _error = null;
                      _attendanceResult = null;
                      _enrollmentResult = null;
                    });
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
                _FaceForm(
                  mode: _mode,
                  schoolIdController: _schoolIdController,
                  studentIdController: _studentIdController,
                  tourIdController: _tourIdController,
                  checkpointIdController: _checkpointIdController,
                  consentRecordIdController: _consentRecordIdController,
                ),
                const SizedBox(height: 16),
                FilledButton.icon(
                  onPressed: _processing ? null : _submit,
                  icon: _processing
                      ? const SizedBox.square(
                          dimension: 18,
                          child: CircularProgressIndicator(strokeWidth: 2),
                        )
                      : Icon(
                          _mode == _FaceMode.enroll
                              ? Icons.face_retouching_natural_outlined
                              : Icons.fact_check_outlined,
                        ),
                  label: Text(
                    _processing
                        ? 'Đang xử lý...'
                        : _mode == _FaceMode.enroll
                        ? 'Đăng ký khuôn mặt'
                        : 'Điểm danh bằng khuôn mặt',
                  ),
                ),
                const SizedBox(height: 16),
                if (_message != null) _ResultBanner.success(_message!),
                if (_error != null) _ResultBanner.error(_error!),
                if (_enrollmentResult != null)
                  _EnrollmentResultView(result: _enrollmentResult!),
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

class _ModeSelector extends StatelessWidget {
  const _ModeSelector({required this.mode, required this.onChanged});

  final _FaceMode mode;
  final ValueChanged<_FaceMode> onChanged;

  @override
  Widget build(BuildContext context) {
    return SegmentedButton<_FaceMode>(
      segments: const [
        ButtonSegment(
          value: _FaceMode.attendance,
          icon: Icon(Icons.fact_check_outlined),
          label: Text('Điểm danh'),
        ),
        ButtonSegment(
          value: _FaceMode.enroll,
          icon: Icon(Icons.person_add_alt_1_outlined),
          label: Text('Đăng ký'),
        ),
      ],
      selected: {mode},
      onSelectionChanged: (values) => onChanged(values.first),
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

class _FaceForm extends StatelessWidget {
  const _FaceForm({
    required this.mode,
    required this.schoolIdController,
    required this.studentIdController,
    required this.tourIdController,
    required this.checkpointIdController,
    required this.consentRecordIdController,
  });

  final _FaceMode mode;
  final TextEditingController schoolIdController;
  final TextEditingController studentIdController;
  final TextEditingController tourIdController;
  final TextEditingController checkpointIdController;
  final TextEditingController consentRecordIdController;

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
            TextField(
              controller: schoolIdController,
              decoration: const InputDecoration(
                labelText: 'schoolId',
                prefixIcon: Icon(Icons.school_outlined),
              ),
            ),
            if (mode == _FaceMode.enroll) ...[
              const SizedBox(height: 10),
              TextField(
                controller: studentIdController,
                decoration: const InputDecoration(
                  labelText: 'studentId',
                  prefixIcon: Icon(Icons.badge_outlined),
                ),
              ),
              const SizedBox(height: 10),
              TextField(
                controller: consentRecordIdController,
                decoration: const InputDecoration(
                  labelText: 'consentRecordId (tùy chọn)',
                  prefixIcon: Icon(Icons.verified_user_outlined),
                ),
              ),
            ],
            if (mode == _FaceMode.attendance) ...[
              const SizedBox(height: 10),
              TextField(
                controller: tourIdController,
                decoration: const InputDecoration(
                  labelText: 'tourId',
                  prefixIcon: Icon(Icons.route_outlined),
                ),
              ),
              const SizedBox(height: 10),
              TextField(
                controller: checkpointIdController,
                decoration: const InputDecoration(
                  labelText: 'checkpointId (tùy chọn)',
                  prefixIcon: Icon(Icons.place_outlined),
                ),
              ),
            ],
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

class _EnrollmentResultView extends StatelessWidget {
  const _EnrollmentResultView({required this.result});

  final FaceEnrollmentResult result;

  @override
  Widget build(BuildContext context) {
    return _ResultDetails(
      rows: {
        'studentId': result.studentId,
        'profileStatus': result.profileStatus ?? '-',
        'sampleAccepted': result.sampleAccepted ? 'true' : 'false',
        'embeddingDimension': result.embeddingDimension.toString(),
      },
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
