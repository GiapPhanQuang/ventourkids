import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:image_picker/image_picker.dart';

import '../../../../app/providers.dart';
import '../../../../shared/theme/app_theme.dart';
import '../../domain/entities/mobile_face_embedding.dart';

// ─── Page ────────────────────────────────────────────────────────────────────

class ParentFaceEnrollPage extends ConsumerStatefulWidget {
  const ParentFaceEnrollPage({
    super.key,
    required this.studentId,
    required this.schoolId,
    this.studentName,
    this.consentRecordId,
  });

  final String studentId;
  final String schoolId;
  final String? studentName;
  final String? consentRecordId;

  @override
  ConsumerState<ParentFaceEnrollPage> createState() =>
      _ParentFaceEnrollPageState();
}

class _ParentFaceEnrollPageState extends ConsumerState<ParentFaceEnrollPage> {
  final _picker = ImagePicker();

  XFile? _selectedFile;
  bool _processing = false;
  _EnrollStep _step = _EnrollStep.capture;
  String? _error;
  FaceEnrollmentResult? _result;

  Future<void> _pick(ImageSource source) async {
    final file = await _picker.pickImage(
      source: source,
      imageQuality: 90,
      maxWidth: 1600,
    );
    if (file == null) return;
    setState(() {
      _selectedFile = file;
      _error = null;
      _result = null;
      _step = _EnrollStep.confirm;
    });
  }

  Future<void> _submit() async {
    final file = _selectedFile;
    if (file == null) {
      _setError('Vui lòng chọn hoặc chụp ảnh khuôn mặt học sinh.');
      return;
    }

    setState(() {
      _processing = true;
      _error = null;
      _step = _EnrollStep.processing;
    });

    try {
      // 1. Extract face embedding on-device
      final embedding = await ref
          .read(mobileFaceEmbeddingServiceProvider)
          .createEmbedding(file.path);

      // 2. Submit to backend
      final result = await ref.read(faceRemoteDataSourceProvider).enroll(
        studentId: widget.studentId,
        schoolId: widget.schoolId,
        face: embedding,
        consentRecordId: widget.consentRecordId,
      );

      if (!mounted) return;
      setState(() {
        _result = result;
        _step = _EnrollStep.success;
      });
    } on Object catch (error) {
      if (!mounted) return;
      _setError(_friendlyError(error));
      setState(() => _step = _EnrollStep.confirm);
    } finally {
      if (mounted) setState(() => _processing = false);
    }
  }

  void _reset() {
    setState(() {
      _selectedFile = null;
      _error = null;
      _result = null;
      _step = _EnrollStep.capture;
    });
  }

  void _setError(String msg) {
    setState(() {
      _error = msg;
      _processing = false;
    });
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final name = widget.studentName ?? 'Học sinh';

    return Scaffold(
      backgroundColor: AppTheme.surfaceLight,
      appBar: AppBar(
        backgroundColor: AppTheme.surface,
        elevation: 1,
        shadowColor: Colors.black.withValues(alpha: 0.10),
        title: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            const Text(
              'Đăng ký khuôn mặt',
              style: TextStyle(fontSize: 17, fontWeight: FontWeight.w700),
            ),
            Text(
              name,
              style: theme.textTheme.bodySmall?.copyWith(
                color: AppTheme.onSurfaceVariant,
              ),
            ),
          ],
        ),
      ),
      body: SafeArea(
        child: Align(
          alignment: Alignment.topCenter,
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 560),
            child: ListView(
              padding: const EdgeInsets.fromLTRB(16, 20, 16, 32),
              children: [
                // ── Step indicator ──────────────────────────────────────────
                _StepIndicator(current: _step),
                const SizedBox(height: 24),

                // ── Guidance banner ─────────────────────────────────────────
                if (_step == _EnrollStep.capture ||
                    _step == _EnrollStep.confirm)
                  _GuidanceBanner(step: _step),
                if (_step == _EnrollStep.capture ||
                    _step == _EnrollStep.confirm)
                  const SizedBox(height: 16),

                // ── Image preview / placeholder ─────────────────────────────
                if (_step != _EnrollStep.success)
                  _FaceImagePanel(
                    file: _selectedFile,
                    processing: _processing,
                    onClear: _reset,
                  ),

                if (_step != _EnrollStep.success) const SizedBox(height: 16),

                // ── Capture buttons ─────────────────────────────────────────
                if (_step == _EnrollStep.capture)
                  _CaptureButtons(
                    onCamera: () => _pick(ImageSource.camera),
                    onGallery: () => _pick(ImageSource.gallery),
                  ),

                // ── Confirm & submit ────────────────────────────────────────
                if (_step == _EnrollStep.confirm) ...[
                  FilledButton.icon(
                    key: const Key('btn-enroll-submit'),
                    onPressed: _processing ? null : _submit,
                    icon: _processing
                        ? const SizedBox.square(
                            dimension: 18,
                            child: CircularProgressIndicator(
                              strokeWidth: 2,
                              color: Colors.white,
                            ),
                          )
                        : const Icon(Icons.face_retouching_natural_rounded),
                    label: Text(
                      _processing ? 'Đang xử lý...' : 'Đăng ký khuôn mặt',
                    ),
                    style: FilledButton.styleFrom(
                      minimumSize: const Size.fromHeight(50),
                    ),
                  ),
                  const SizedBox(height: 10),
                  OutlinedButton.icon(
                    onPressed: _processing ? null : _reset,
                    icon: const Icon(Icons.replay_rounded),
                    label: const Text('Chọn ảnh khác'),
                    style: OutlinedButton.styleFrom(
                      minimumSize: const Size.fromHeight(46),
                    ),
                  ),
                ],

                // ── Processing step ─────────────────────────────────────────
                if (_step == _EnrollStep.processing)
                  const _ProcessingPanel(),

                // ── Success step ────────────────────────────────────────────
                if (_step == _EnrollStep.success && _result != null)
                  _SuccessPanel(
                    result: _result!,
                    studentName: name,
                    onEnrollAnother: _reset,
                    onDone: () => Navigator.of(context).pop(true),
                  ),

                // ── Error banner ────────────────────────────────────────────
                if (_error != null) ...[
                  const SizedBox(height: 12),
                  _ErrorBanner(message: _error!),
                ],

                // ── Policy note ─────────────────────────────────────────────
                if (_step == _EnrollStep.capture) ...[
                  const SizedBox(height: 20),
                  const _PolicyNote(),
                ],
              ],
            ),
          ),
        ),
      ),
    );
  }
}

// ─── Enum ─────────────────────────────────────────────────────────────────────

enum _EnrollStep { capture, confirm, processing, success }

// ─── Step indicator ────────────────────────────────────────────────────────────

class _StepIndicator extends StatelessWidget {
  const _StepIndicator({required this.current});

  final _EnrollStep current;

  static const _labels = ['Chọn ảnh', 'Xác nhận', 'Xử lý', 'Hoàn tất'];
  static const _steps = _EnrollStep.values;

  @override
  Widget build(BuildContext context) {
    final currentIndex = _steps.indexOf(current);
    return Row(
      children: List.generate(_steps.length * 2 - 1, (i) {
        if (i.isOdd) {
          final stepIndex = i ~/ 2;
          final done = stepIndex < currentIndex;
          return Expanded(
            child: Container(
              height: 2,
              color: done ? AppTheme.secondary : AppTheme.outlineVariant,
            ),
          );
        }
        final stepIndex = i ~/ 2;
        final isDone = stepIndex < currentIndex;
        final isActive = stepIndex == currentIndex;
        final color =
            isDone || isActive ? AppTheme.secondary : AppTheme.outlineVariant;
        return Column(
          children: [
            AnimatedContainer(
              duration: const Duration(milliseconds: 250),
              width: 28,
              height: 28,
              decoration: BoxDecoration(
                color: isDone || isActive ? color : Colors.transparent,
                border: Border.all(color: color, width: 2),
                shape: BoxShape.circle,
              ),
              child: Center(
                child: isDone
                    ? const Icon(
                        Icons.check_rounded,
                        size: 14,
                        color: Colors.white,
                      )
                    : Text(
                        '${stepIndex + 1}',
                        style: TextStyle(
                          fontSize: 12,
                          fontWeight: FontWeight.w700,
                          color:
                              isActive ? Colors.white : AppTheme.outlineVariant,
                        ),
                      ),
              ),
            ),
            const SizedBox(height: 4),
            Text(
              _labels[stepIndex],
              style: TextStyle(
                fontSize: 10,
                fontWeight:
                    isActive ? FontWeight.w700 : FontWeight.w400,
                color: isActive
                    ? AppTheme.secondary
                    : AppTheme.onSurfaceVariant,
              ),
            ),
          ],
        );
      }),
    );
  }
}

// ─── Guidance banner ───────────────────────────────────────────────────────────

class _GuidanceBanner extends StatelessWidget {
  const _GuidanceBanner({required this.step});

  final _EnrollStep step;

  @override
  Widget build(BuildContext context) {
    final (icon, title, body) = switch (step) {
      _EnrollStep.capture => (
          Icons.tips_and_updates_outlined,
          'Hướng dẫn chụp ảnh',
          'Chụp ảnh khuôn mặt nhìn thẳng, đủ ánh sáng và không che khuất. Chỉ có một khuôn mặt trong ảnh.',
        ),
      _EnrollStep.confirm => (
          Icons.check_circle_outline_rounded,
          'Kiểm tra ảnh trước khi đăng ký',
          'Đảm bảo khuôn mặt rõ ràng, không bị mờ hay tối. Nhấn "Đăng ký khuôn mặt" để tiếp tục.',
        ),
      _ => (Icons.info_outline_rounded, '', ''),
    };
    if (title.isEmpty) return const SizedBox.shrink();
    return Container(
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: AppTheme.secondaryContainer.withValues(alpha: 0.45),
        borderRadius: BorderRadius.circular(12),
        border: Border.all(
          color: AppTheme.secondary.withValues(alpha: 0.25),
        ),
      ),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Icon(icon, color: AppTheme.secondary, size: 20),
          const SizedBox(width: 10),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  title,
                  style: const TextStyle(
                    fontWeight: FontWeight.w700,
                    color: AppTheme.secondary,
                    fontSize: 13,
                  ),
                ),
                const SizedBox(height: 3),
                Text(body, style: const TextStyle(fontSize: 13, height: 1.4)),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

// ─── Face image panel ──────────────────────────────────────────────────────────

class _FaceImagePanel extends StatelessWidget {
  const _FaceImagePanel({
    required this.file,
    required this.processing,
    required this.onClear,
  });

  final XFile? file;
  final bool processing;
  final VoidCallback onClear;

  @override
  Widget build(BuildContext context) {
    return AspectRatio(
      aspectRatio: 3 / 4,
      child: ClipRRect(
        borderRadius: BorderRadius.circular(16),
        child: file == null
            ? _PlaceholderFace()
            : Stack(
                fit: StackFit.expand,
                children: [
                  Image.file(File(file!.path), fit: BoxFit.cover),
                  if (!processing)
                    Positioned(
                      right: 10,
                      top: 10,
                      child: IconButton.filledTonal(
                        tooltip: 'Xoá ảnh',
                        onPressed: onClear,
                        icon: const Icon(Icons.close_rounded),
                      ),
                    ),
                  if (processing)
                    Container(
                      color: Colors.black.withValues(alpha: 0.45),
                      child: const Center(
                        child: CircularProgressIndicator(color: Colors.white),
                      ),
                    ),
                ],
              ),
      ),
    );
  }
}

class _PlaceholderFace extends StatelessWidget {
  @override
  Widget build(BuildContext context) {
    return Container(
      decoration: BoxDecoration(
        color: AppTheme.surfaceContainer,
        border: Border.all(
          color: AppTheme.outlineVariant,
          width: 2,
          strokeAlign: BorderSide.strokeAlignInside,
        ),
        borderRadius: BorderRadius.circular(16),
      ),
      child: Column(
        mainAxisAlignment: MainAxisAlignment.center,
        children: [
          Icon(
            Icons.face_6_outlined,
            size: 72,
            color: AppTheme.onSurfaceVariant.withValues(alpha: 0.55),
          ),
          const SizedBox(height: 12),
          Text(
            'Chưa có ảnh',
            style: TextStyle(
              color: AppTheme.onSurfaceVariant.withValues(alpha: 0.7),
              fontWeight: FontWeight.w500,
            ),
          ),
          const SizedBox(height: 4),
          Text(
            'Chụp hoặc chọn từ thư viện',
            style: TextStyle(
              fontSize: 12,
              color: AppTheme.onSurfaceVariant.withValues(alpha: 0.5),
            ),
          ),
        ],
      ),
    );
  }
}

// ─── Capture buttons ───────────────────────────────────────────────────────────

class _CaptureButtons extends StatelessWidget {
  const _CaptureButtons({required this.onCamera, required this.onGallery});

  final VoidCallback onCamera;
  final VoidCallback onGallery;

  @override
  Widget build(BuildContext context) {
    return Row(
      children: [
        Expanded(
          child: OutlinedButton.icon(
            key: const Key('btn-enroll-gallery'),
            onPressed: onGallery,
            icon: const Icon(Icons.photo_library_outlined),
            label: const Text('Thư viện'),
            style: OutlinedButton.styleFrom(
              minimumSize: const Size.fromHeight(50),
            ),
          ),
        ),
        const SizedBox(width: 12),
        Expanded(
          child: FilledButton.icon(
            key: const Key('btn-enroll-camera'),
            onPressed: onCamera,
            icon: const Icon(Icons.camera_alt_outlined),
            label: const Text('Chụp ảnh'),
            style: FilledButton.styleFrom(
              minimumSize: const Size.fromHeight(50),
            ),
          ),
        ),
      ],
    );
  }
}

// ─── Processing panel ──────────────────────────────────────────────────────────

class _ProcessingPanel extends StatelessWidget {
  const _ProcessingPanel();

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(vertical: 32, horizontal: 24),
      decoration: BoxDecoration(
        color: AppTheme.surfaceLowest,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: AppTheme.outlineVariant),
      ),
      child: Column(
        children: [
          const SizedBox.square(
            dimension: 48,
            child: CircularProgressIndicator(strokeWidth: 3),
          ),
          const SizedBox(height: 20),
          const Text(
            'Đang phân tích khuôn mặt...',
            style: TextStyle(fontWeight: FontWeight.w600, fontSize: 16),
          ),
          const SizedBox(height: 6),
          Text(
            'Hệ thống đang trích xuất đặc trưng khuôn mặt\nvà gửi lên máy chủ để lưu trữ an toàn.',
            textAlign: TextAlign.center,
            style: TextStyle(
              color: AppTheme.onSurfaceVariant,
              fontSize: 13,
              height: 1.5,
            ),
          ),
        ],
      ),
    );
  }
}

// ─── Success panel ─────────────────────────────────────────────────────────────

class _SuccessPanel extends StatelessWidget {
  const _SuccessPanel({
    required this.result,
    required this.studentName,
    required this.onEnrollAnother,
    required this.onDone,
  });

  final FaceEnrollmentResult result;
  final String studentName;
  final VoidCallback onEnrollAnother;
  final VoidCallback onDone;

  @override
  Widget build(BuildContext context) {
    return Column(
      children: [
        Container(
          width: double.infinity,
          padding: const EdgeInsets.symmetric(vertical: 36, horizontal: 24),
          decoration: BoxDecoration(
            color: AppTheme.accentGreen.withValues(alpha: 0.08),
            borderRadius: BorderRadius.circular(16),
            border: Border.all(
              color: AppTheme.accentGreen.withValues(alpha: 0.30),
            ),
          ),
          child: Column(
            children: [
              Container(
                width: 72,
                height: 72,
                decoration: BoxDecoration(
                  color: AppTheme.accentGreen.withValues(alpha: 0.15),
                  shape: BoxShape.circle,
                ),
                child: const Icon(
                  Icons.check_circle_rounded,
                  color: AppTheme.accentGreen,
                  size: 40,
                ),
              ),
              const SizedBox(height: 16),
              const Text(
                'Đăng ký thành công!',
                style: TextStyle(
                  fontSize: 20,
                  fontWeight: FontWeight.w800,
                  color: AppTheme.accentGreen,
                ),
              ),
              const SizedBox(height: 6),
              Text(
                'Khuôn mặt của $studentName\nđã được lưu vào hệ thống.',
                textAlign: TextAlign.center,
                style: const TextStyle(fontSize: 14, height: 1.5),
              ),
            ],
          ),
        ),
        const SizedBox(height: 16),
        _EnrollResultDetails(result: result),
        const SizedBox(height: 20),
        FilledButton.icon(
          key: const Key('btn-enroll-done'),
          onPressed: onDone,
          icon: const Icon(Icons.check_rounded),
          label: const Text('Hoàn tất'),
          style: FilledButton.styleFrom(
            minimumSize: const Size.fromHeight(50),
          ),
        ),
        const SizedBox(height: 10),
        OutlinedButton.icon(
          key: const Key('btn-enroll-another'),
          onPressed: onEnrollAnother,
          icon: const Icon(Icons.add_a_photo_outlined),
          label: const Text('Thêm ảnh khác'),
          style: OutlinedButton.styleFrom(
            minimumSize: const Size.fromHeight(46),
          ),
        ),
      ],
    );
  }
}

class _EnrollResultDetails extends StatelessWidget {
  const _EnrollResultDetails({required this.result});

  final FaceEnrollmentResult result;

  @override
  Widget build(BuildContext context) {
    final rows = <String, String>{
      'Trạng thái': result.sampleAccepted ? 'Đã chấp nhận ✓' : 'Đang chờ xét duyệt',
      if (result.profileStatus != null) 'Profile': result.profileStatus!,
      'Số chiều embedding': '${result.embeddingDimension}',
      if (result.embeddingId != null)
        'Embedding ID': result.embeddingId!.length > 8
            ? '${result.embeddingId!.substring(0, 8)}…'
            : result.embeddingId!,
    };
    return Container(
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: AppTheme.surfaceLowest,
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: AppTheme.outlineVariant),
      ),
      child: Column(
        children: rows.entries
            .map(
              (e) => Padding(
                padding: const EdgeInsets.symmetric(vertical: 5),
                child: Row(
                  children: [
                    SizedBox(
                      width: 160,
                      child: Text(
                        e.key,
                        style: const TextStyle(
                          fontWeight: FontWeight.w600,
                          fontSize: 13,
                        ),
                      ),
                    ),
                    Expanded(
                      child: Text(e.value, style: const TextStyle(fontSize: 13)),
                    ),
                  ],
                ),
              ),
            )
            .toList(),
      ),
    );
  }
}

// ─── Error banner ──────────────────────────────────────────────────────────────

class _ErrorBanner extends StatelessWidget {
  const _ErrorBanner({required this.message});

  final String message;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: AppTheme.errorContainer.withValues(alpha: 0.35),
        borderRadius: BorderRadius.circular(12),
      ),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          const Icon(Icons.error_outline, color: AppTheme.accentRed),
          const SizedBox(width: 10),
          Expanded(
            child: Text(
              message,
              style: const TextStyle(fontSize: 13, height: 1.4),
            ),
          ),
        ],
      ),
    );
  }
}

// ─── Policy note ───────────────────────────────────────────────────────────────

class _PolicyNote extends StatelessWidget {
  const _PolicyNote();

  @override
  Widget build(BuildContext context) {
    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Icon(
          Icons.lock_outline,
          size: 14,
          color: AppTheme.onSurfaceVariant.withValues(alpha: 0.6),
        ),
        const SizedBox(width: 6),
        Expanded(
          child: Text(
            'Dữ liệu khuôn mặt được mã hoá và chỉ dùng để nhận diện điểm danh trong phạm vi tour học. Nhà trường quản lý toàn bộ quyền truy cập.',
            style: TextStyle(
              fontSize: 11,
              height: 1.45,
              color: AppTheme.onSurfaceVariant.withValues(alpha: 0.65),
            ),
          ),
        ),
      ],
    );
  }
}

// ─── Helpers ───────────────────────────────────────────────────────────────────

String _friendlyError(Object error) {
  final text = error.toString();
  if (text.contains('Không phát hiện khuôn mặt') ||
      text.contains('Ảnh có nhiều khuôn mặt') ||
      text.contains('Face landmarks')) {
    return text.replaceFirst('Exception: ', '');
  }
  if (text.contains('SocketException') ||
      text.contains('connection') ||
      text.contains('timed out')) {
    return 'Lỗi kết nối mạng. Kiểm tra lại mạng rồi thử lại.';
  }
  if (text.contains('401') || text.contains('Unauthorized')) {
    return 'Phiên đăng nhập hết hạn. Vui lòng đăng nhập lại.';
  }
  if (text.contains('403') || text.contains('Forbidden')) {
    return 'Bạn không có quyền đăng ký khuôn mặt cho học sinh này.';
  }
  return text.replaceFirst('Exception: ', '');
}
