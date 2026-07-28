import 'dart:async';
import 'dart:io';

import 'package:camera/camera.dart';
import 'package:flutter/material.dart';

import '../../../../shared/theme/app_theme.dart';
import '../../data/services/mobile_face_embedding_service.dart';

class LiveFaceCapturePanel extends StatefulWidget {
  const LiveFaceCapturePanel({
    super.key,
    required this.faceService,
    required this.pose,
    required this.onCaptured,
    this.enabled = true,
    this.title,
    this.subtitle,
  });

  final MobileFaceEmbeddingService faceService;
  final MobileFacePose pose;
  final FutureOr<void> Function(XFile file, MobileFaceDetectionResult detection)
  onCaptured;
  final bool enabled;
  final String? title;
  final String? subtitle;

  @override
  State<LiveFaceCapturePanel> createState() => _LiveFaceCapturePanelState();
}

class _LiveFaceCapturePanelState extends State<LiveFaceCapturePanel> {
  CameraController? _controller;
  Timer? _timer;
  bool _initializing = true;
  bool _capturing = false;
  bool _completed = false;
  int _stableFrames = 0;
  String _status = 'Đang mở camera...';

  @override
  void initState() {
    super.initState();
    _startCamera();
  }

  @override
  void didUpdateWidget(covariant LiveFaceCapturePanel oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.pose != widget.pose || oldWidget.enabled != widget.enabled) {
      _completed = false;
      _stableFrames = 0;
      _status = widget.enabled ? 'Đưa mặt vào khung hình.' : 'Đang tạm dừng.';
      if (widget.enabled) {
        _startScanLoop();
      } else {
        _timer?.cancel();
      }
    }
  }

  Future<void> _startCamera() async {
    setState(() {
      _initializing = true;
      _status = 'Đang mở camera...';
    });
    try {
      final cameras = await availableCameras();
      if (cameras.isEmpty) {
        throw CameraException('NO_CAMERA', 'Không tìm thấy camera trên máy.');
      }
      final frontCamera = cameras.firstWhere(
        (camera) => camera.lensDirection == CameraLensDirection.front,
        orElse: () => cameras.first,
      );
      final controller = CameraController(
        frontCamera,
        ResolutionPreset.medium,
        enableAudio: false,
        imageFormatGroup: ImageFormatGroup.jpeg,
      );
      await controller.initialize();
      if (!mounted) {
        await controller.dispose();
        return;
      }
      setState(() {
        _controller = controller;
        _initializing = false;
        _status = 'Đưa mặt vào khung hình.';
      });
      _startScanLoop();
    } on Object catch (error) {
      if (!mounted) return;
      setState(() {
        _initializing = false;
        _status = 'Không mở được camera: $error';
      });
    }
  }

  void _startScanLoop() {
    _timer?.cancel();
    if (!widget.enabled || _completed) return;
    _timer = Timer.periodic(const Duration(milliseconds: 850), (_) {
      _scanOnce();
    });
  }

  Future<void> _scanOnce() async {
    final controller = _controller;
    if (!mounted ||
        !widget.enabled ||
        _completed ||
        _capturing ||
        controller == null ||
        !controller.value.isInitialized ||
        controller.value.isTakingPicture) {
      return;
    }

    _capturing = true;
    XFile? file;
    try {
      file = await controller.takePicture();
      final detection = await widget.faceService.assessImage(
        file.path,
        pose: widget.pose,
      );
      if (!mounted) return;

      setState(() => _status = detection.message);
      if (detection.ready) {
        _stableFrames += 1;
        if (_stableFrames >= 2) {
          _completed = true;
          _timer?.cancel();
          setState(() => _status = 'Đã phát hiện khuôn mặt ổn định.');
          final normalizedPath = await widget.faceService
              .normalizeJpegForUpload(file.path);
          final capturedFile = normalizedPath == file.path
              ? file
              : XFile(normalizedPath);
          if (normalizedPath != file.path) {
            await _deleteQuietly(file.path);
          }
          await widget.onCaptured(capturedFile, detection);
          return;
        }
      } else {
        _stableFrames = 0;
      }
      await _deleteQuietly(file.path);
    } on Object catch (error) {
      if (!mounted) return;
      setState(() => _status = 'Đang thử lại: $error');
      if (file != null) {
        await _deleteQuietly(file.path);
      }
    } finally {
      _capturing = false;
    }
  }

  Future<void> _deleteQuietly(String path) async {
    try {
      final file = File(path);
      if (await file.exists()) {
        await file.delete();
      }
    } catch (_) {
      // Best effort cleanup for discarded probe frames.
    }
  }

  @override
  void dispose() {
    _timer?.cancel();
    _controller?.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final controller = _controller;
    return DecoratedBox(
      decoration: BoxDecoration(
        color: AppTheme.surfaceLowest,
        borderRadius: BorderRadius.circular(8),
        border: Border.all(color: AppTheme.outlineVariant),
      ),
      child: Padding(
        padding: const EdgeInsets.all(12),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            if (widget.title != null) ...[
              Text(
                widget.title!,
                style: const TextStyle(
                  fontWeight: FontWeight.w800,
                  fontSize: 16,
                ),
              ),
              if (widget.subtitle != null) ...[
                const SizedBox(height: 4),
                Text(
                  widget.subtitle!,
                  style: const TextStyle(
                    color: AppTheme.onSurfaceVariant,
                    fontSize: 13,
                  ),
                ),
              ],
              const SizedBox(height: 12),
            ],
            AspectRatio(
              aspectRatio: 3 / 4,
              child: ClipRRect(
                borderRadius: BorderRadius.circular(8),
                child: Stack(
                  fit: StackFit.expand,
                  children: [
                    if (_initializing ||
                        controller == null ||
                        !controller.value.isInitialized)
                      const ColoredBox(
                        color: AppTheme.surfaceContainer,
                        child: Center(child: CircularProgressIndicator()),
                      )
                    else
                      CameraPreview(controller),
                    Center(
                      child: FractionallySizedBox(
                        widthFactor: 0.72,
                        heightFactor: 0.58,
                        child: DecoratedBox(
                          decoration: BoxDecoration(
                            border: Border.all(
                              color: Colors.white.withValues(alpha: 0.86),
                              width: 2,
                            ),
                            borderRadius: BorderRadius.circular(999),
                          ),
                        ),
                      ),
                    ),
                    Align(
                      alignment: Alignment.bottomCenter,
                      child: Container(
                        width: double.infinity,
                        padding: const EdgeInsets.all(12),
                        color: Colors.black.withValues(alpha: 0.52),
                        child: Text(
                          _status,
                          textAlign: TextAlign.center,
                          style: const TextStyle(
                            color: Colors.white,
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                      ),
                    ),
                  ],
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
