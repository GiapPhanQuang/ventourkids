import 'dart:async';
import 'dart:io';

import 'package:camera/camera.dart';
import 'package:flutter/material.dart';

import '../../../../shared/theme/app_theme.dart';
import '../../data/services/face_timing_log.dart';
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
    this.requiredStableFrames = 2,
    this.scanInterval = const Duration(milliseconds: 1100),
    this.normalizeCapture = true,
    this.relaxedDetection = false,
    this.continuousMode = false,
    this.captureCooldown = const Duration(milliseconds: 2000),
  });

  final MobileFaceEmbeddingService faceService;
  final MobileFacePose pose;

  /// [stableDetectedAt] is the moment this capture's face was confirmed stable — the caller can
  /// diff it against when a result is finally shown to measure/display end-to-end latency.
  final FutureOr<void> Function(
    XFile file,
    MobileFaceDetectionResult detection,
    DateTime stableDetectedAt,
  )
  onCaptured;
  final bool enabled;
  final String? title;
  final String? subtitle;
  final int requiredStableFrames;
  final Duration scanInterval;
  final bool normalizeCapture;
  final bool relaxedDetection;

  /// When true (attendance scanning), the camera/detection loop never stops after a capture —
  /// [onCaptured] is fired without waiting for it to finish, and scanning for the *next* face
  /// resumes immediately (subject to [captureCooldown]). When false (default — face enrollment's
  /// one-shot-per-pose flow), behavior is unchanged: capture, stop, wait for the caller.
  final bool continuousMode;

  /// In [continuousMode], minimum time after a capture before another auto-capture can fire —
  /// avoids resubmitting the same still-in-frame face on literally the next scan tick.
  final Duration captureCooldown;

  @override
  State<LiveFaceCapturePanel> createState() => _LiveFaceCapturePanelState();
}

class _LiveFaceCapturePanelState extends State<LiveFaceCapturePanel> {
  CameraController? _controller;
  Timer? _timer;
  List<CameraDescription> _cameras = const [];
  int? _selectedCameraIndex;
  bool _initializing = true;
  bool _analyzingFrame = false;
  bool _capturing = false;
  bool _completed = false;
  bool _switchingCamera = false;
  int _cameraStartToken = 0;
  int _stableFrames = 0;
  DateTime _lastFrameScanAt = DateTime.fromMillisecondsSinceEpoch(0);
  String _status = 'Đang mở camera...';

  // Live tracking-box state. Drawn whenever a face is detected, in BOTH continuous and one-shot
  // mode — it's populated from the exact same per-scan detection result that already drives
  // _status, so it costs nothing extra and isn't gated to continuousMode (that gate was an
  // arbitrary leftover from when the box was first built only for the attendance screen).
  // _liveBoxLocked (green/"captured") is still continuousMode-only, since only continuous mode has
  // a cooldown-after-capture concept for it to represent.
  Rect? _liveBoxFraction;
  bool _liveBoxMirror = false;
  bool _liveBoxLocked = false;
  DateTime? _cooldownUntil;

  /// Set once this session hits a real CameraX/Camera2 "can't bind ImageAnalysis + ImageCapture
  /// at the same time" failure (see _captureConfirmedFace). Not all Android hardware levels
  /// guarantee that combo (LEGACY caps at 2 concurrent streams; our continuous-stream + capture
  /// needs 3) — see KTBMS-FACE-IMP-007 §6.3. Rather than assume it in advance, we try streaming
  /// first and only retreat to the periodic-snapshot loop for the rest of this camera session once
  /// we've actually observed the combo fail on this device.
  bool _streamCaptureUnsupported = false;

  bool get _inCooldown {
    final until = _cooldownUntil;
    return until != null && DateTime.now().isBefore(until);
  }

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
      // Now that the tracking box isn't gated to continuousMode (see below), clear any box left
      // over from the pose that just finished — otherwise it'd flash briefly at the old position
      // before the next scan tick corrects it.
      _liveBoxFraction = null;
      if (widget.enabled) {
        _startScanLoop();
      } else {
        unawaited(_stopScanLoop());
      }
    }
  }

  Future<void> _startCamera() async {
    final startToken = ++_cameraStartToken;
    await _stopScanLoop();
    _streamCaptureUnsupported = false;
    setState(() {
      _initializing = true;
      _status = 'Đang mở camera...';
    });

    final oldController = _controller;
    _controller = null;
    if (oldController != null) {
      await oldController.dispose();
      await Future<void>.delayed(const Duration(milliseconds: 150));
    }

    try {
      final cameras = await availableCameras();
      if (cameras.isEmpty) {
        throw CameraException('NO_CAMERA', 'Không tìm thấy camera trên máy.');
      }
      _cameras = cameras;
      final cameraIndex = _resolveCameraIndex(cameras);
      _selectedCameraIndex = cameraIndex;
      final selectedCamera = cameras[cameraIndex];
      CameraController? controller;
      Object? lastError;
      // `low` used to be tried first as a defensive move against CameraX "no supported surface
      // combination" errors from combining Preview + ImageAnalysis (stream) + ImageCapture (3
      // concurrent use cases — not guaranteed on LEGACY-level hardware, see
      // KTBMS-FACE-IMP-007 §6.3). That risk no longer applies: Android has since been permanently
      // reverted off startImageStream (see _startScanLoop), so this controller only ever needs
      // Preview + ImageCapture (2 use cases), which is broadly guaranteed at any resolution. `low`
      // was confirmed on-device to mean an actual 240x320 capture — too small for reliable face
      // landmark detection and for the 112x112 ONNX alignment crop — so `medium` goes first now,
      // with `low` kept only as a last-resort fallback for a device that genuinely can't do better.
      for (final preset in const [
        ResolutionPreset.medium,
        ResolutionPreset.low,
      ]) {
        controller = CameraController(
          selectedCamera,
          preset,
          enableAudio: false,
          imageFormatGroup: Platform.isAndroid
              ? ImageFormatGroup.nv21
              : ImageFormatGroup.bgra8888,
        );
        try {
          await controller.initialize();
          lastError = null;
          break;
        } on Object catch (error) {
          lastError = error;
          await controller.dispose();
          controller = null;
          if (!_looksLikeSurfaceCombinationError(error)) {
            break;
          }
          await Future<void>.delayed(const Duration(milliseconds: 200));
        }
      }
      if (controller == null) {
        throw lastError ??
            CameraException('CAMERA_INIT_FAILED', 'Không mở được camera.');
      }
      if (!mounted) {
        await controller.dispose();
        return;
      }
      if (startToken != _cameraStartToken) {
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
        _status = _cameraErrorMessage(error);
      });
    }
  }

  void _startScanLoop() {
    _timer?.cancel();
    final controller = _controller;
    if (!widget.enabled ||
        _completed ||
        controller == null ||
        !controller.value.isInitialized ||
        controller.value.isStreamingImages) {
      return;
    }
    // Android stays on the periodic-snapshot loop (NOT startImageStream), by design, not by
    // omission. Two independent Android-only problems were found here, not just one:
    // (1) hardware: some CameraX/Camera2 hardware levels don't guarantee ImageAnalysis (stream) +
    //     ImageCapture (takePicture, still needed for the actual capture) running at once — see
    //     KTBMS-FACE-IMP-007 §6.3;
    // (2) rotation: _inputImageRotation() below depends on `controller.value.deviceOrientation`,
    //     which is unreliable/stale on Android CameraX in practice — verified on a real device:
    //     the detection "hot zone" was shifted off-center and flickered ready/not-ready between
    //     consecutive frames, i.e. wrong per-frame rotation math, not a detection-threshold issue.
    //     assessImage() (used by the fallback loop, on the takePicture() JPEG) doesn't hit this —
    //     it reads orientation from EXIF via img.bakeOrientation(), which is reliable.
    // A "try streaming, catch surface-combination errors, retreat" attempt at problem (1) was
    // tried and reverted after (2) surfaced on-device; both would need a real Android device to
    // debug iteratively, which isn't available here, so Android intentionally does not attempt
    // startImageStream at all. iOS is unaffected by either problem and keeps continuous streaming.
    if (Platform.isAndroid || _streamCaptureUnsupported) {
      _startFallbackCaptureLoop();
      return;
    }
    _lastFrameScanAt = DateTime.fromMillisecondsSinceEpoch(0);
    unawaited(
      controller.startImageStream(_onCameraImage).catchError((Object error) {
        if (!mounted || _completed) return;
        if (_looksLikeSurfaceCombinationError(error)) {
          _streamCaptureUnsupported = true;
        }
        _startFallbackCaptureLoop();
      }),
    );
  }

  void _startFallbackCaptureLoop() {
    _timer?.cancel();
    if (!widget.enabled || _completed) return;
    _timer = Timer.periodic(
      const Duration(milliseconds: 2200),
      (_) => _scanFileOnce(),
    );
    unawaited(
      Future<void>.delayed(const Duration(milliseconds: 650)).then((_) {
        if (mounted && widget.enabled && !_completed) {
          return _scanFileOnce();
        }
      }),
    );
  }

  int _resolveCameraIndex(List<CameraDescription> cameras) {
    final selected = _selectedCameraIndex;
    if (selected != null && selected >= 0 && selected < cameras.length) {
      return selected;
    }
    final frontIndex = cameras.indexWhere(
      (camera) => camera.lensDirection == CameraLensDirection.front,
    );
    return frontIndex >= 0 ? frontIndex : 0;
  }

  Future<void> _switchCamera() async {
    if (_switchingCamera || _cameras.length < 2) return;
    setState(() {
      _switchingCamera = true;
      _completed = false;
      _stableFrames = 0;
      _selectedCameraIndex =
          ((_selectedCameraIndex ?? _resolveCameraIndex(_cameras)) + 1) %
          _cameras.length;
    });
    try {
      await _startCamera();
    } finally {
      if (mounted) {
        setState(() => _switchingCamera = false);
      }
    }
  }

  void _onCameraImage(CameraImage image) {
    final controller = _controller;
    if (!mounted ||
        !widget.enabled ||
        _completed ||
        _capturing ||
        _analyzingFrame ||
        controller == null ||
        !controller.value.isInitialized) {
      return;
    }

    final now = DateTime.now();
    if (now.difference(_lastFrameScanAt) < widget.scanInterval) {
      return;
    }
    _lastFrameScanAt = now;
    _analyzingFrame = true;
    unawaited(
      _assessCameraFrame(image).whenComplete(() => _analyzingFrame = false),
    );
  }

  Future<void> _assessCameraFrame(CameraImage image) async {
    final controller = _controller;
    if (controller == null) return;
    try {
      final detection = await widget.faceService.assessCameraImage(
        image,
        camera: controller.description,
        deviceOrientation: controller.value.deviceOrientation,
        pose: widget.pose,
        relaxed: widget.relaxedDetection,
      );
      if (!mounted || detection == null) return;

      _updateLiveBox(detection);
      _setStatus(detection.message);
      if (!detection.ready) {
        _stableFrames = 0;
        return;
      }

      _stableFrames += 1;
      if (_stableFrames < widget.requiredStableFrames) return;
      if (widget.continuousMode && _inCooldown) {
        // Face is still confidently in frame right after a capture — hold, don't resubmit.
        _stableFrames = widget.requiredStableFrames;
        return;
      }
      await _captureConfirmedFace(detection);
    } on Object catch (error) {
      if (!mounted) return;
      _stableFrames = 0;
      _setStatus('Đang thử lại: ${_cameraErrorMessage(error)}');
    }
  }

  Future<void> _scanFileOnce() async {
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
        relaxed: widget.relaxedDetection,
        mirror: controller.description.lensDirection == CameraLensDirection.front,
      );
      if (!mounted) return;

      _updateLiveBox(detection, extraSetState: () => _status = detection.message);
      if (detection.ready) {
        _stableFrames += 1;
        final readyToCapture =
            _stableFrames >= widget.requiredStableFrames &&
            !(widget.continuousMode && _inCooldown);
        if (readyToCapture) {
          final stableDetectedAt = DateTime.now();
          FaceTimingLog.mark(
            stableDetectedAt,
            'stable face confirmed (periodic-loop photo already in hand)',
          );
          await _finishWithCapturedFile(file, detection, stableDetectedAt);
          return;
        }
        if (widget.continuousMode) {
          _stableFrames = _stableFrames.clamp(0, widget.requiredStableFrames);
        }
      } else {
        _stableFrames = 0;
      }
      await _deleteQuietly(file.path);
    } on Object catch (error) {
      if (!mounted) return;
      setState(() => _status = 'Đang thử lại: ${_cameraErrorMessage(error)}');
      if (file != null) {
        await _deleteQuietly(file.path);
      }
    } finally {
      _capturing = false;
    }
  }

  /// Repaints the live tracking box; optionally folds in another field change ([extraSetState])
  /// so callers avoid a second setState just to also update [_status].
  void _updateLiveBox(
    MobileFaceDetectionResult detection, {
    VoidCallback? extraSetState,
  }) {
    if (!mounted) return;
    setState(() {
      _liveBoxFraction = detection.boundingBoxFraction;
      _liveBoxMirror = detection.mirror;
      // Keep showing "locked" (green) for the whole cooldown after a capture — don't let the
      // next few analyzed frames flip it back to the plain white "still searching" box.
      _liveBoxLocked = widget.continuousMode && _inCooldown;
      extraSetState?.call();
    });
  }

  Future<void> _captureConfirmedFace(
    MobileFaceDetectionResult detection,
  ) async {
    final controller = _controller;
    if (_capturing ||
        (!widget.continuousMode && _completed) ||
        controller == null ||
        !controller.value.isInitialized) {
      return;
    }
    final stableDetectedAt = DateTime.now();
    FaceTimingLog.mark(stableDetectedAt, 'stable face confirmed (stream path)');

    _capturing = true;
    if (!widget.continuousMode) {
      _completed = true;
    }
    XFile? file;
    try {
      if (!widget.continuousMode) {
        await _stopScanLoop();
      }
      if (!mounted) return;
      _setStatus('Đã phát hiện khuôn mặt ổn định.');
      if (!widget.continuousMode) {
        await Future<void>.delayed(const Duration(milliseconds: 120));
      }
      file = await controller.takePicture();
      FaceTimingLog.mark(stableDetectedAt, 'takePicture() done');
      await _finishWithCapturedFile(file, detection, stableDetectedAt);
    } on Object catch (error) {
      _completed = false;
      _stableFrames = 0;
      if (file != null) {
        await _deleteQuietly(file.path);
      }
      // Continuous mode calls takePicture() while the stream is still running (see class doc on
      // continuousMode) — this is exactly the combo some Android hardware can't bind. Detect that
      // specific failure here (as opposed to a generic camera hiccup) and permanently retreat this
      // session to the periodic-snapshot loop instead of just reporting an error and retrying the
      // same unsupported combo on the next stable-face tick.
      if (widget.continuousMode && _looksLikeSurfaceCombinationError(error)) {
        _streamCaptureUnsupported = true;
        if (!mounted) return;
        _setStatus('Đang chuyển sang chế độ quét tương thích hơn với máy này...');
        await _stopScanLoop();
        if (mounted && widget.enabled && !_completed) {
          _startFallbackCaptureLoop();
        }
        return;
      }
      if (!mounted) return;
      _setStatus('Đang thử lại: ${_cameraErrorMessage(error)}');
      if (!widget.continuousMode) {
        _startScanLoop();
      }
    } finally {
      _capturing = false;
    }
  }

  Future<void> _finishWithCapturedFile(
    XFile file,
    MobileFaceDetectionResult detection,
    DateTime stableDetectedAt,
  ) async {
    if (widget.continuousMode) {
      // Lock the box green + start the cooldown right away, then keep scanning — do NOT await
      // onCaptured here, so the caller's network/embedding round-trip never blocks the next
      // detection cycle (that was the actual cause of the "khựng lại" stall).
      if (mounted) {
        setState(() {
          _liveBoxLocked = true;
          _status = 'Đang xử lý phía sau — vẫn có thể quét tiếp.';
        });
      }
      _cooldownUntil = DateTime.now().add(widget.captureCooldown);
      _stableFrames = 0;
      unawaited(_deliverCapture(file, detection, stableDetectedAt));
      return;
    }

    _completed = true;
    await _stopScanLoop();
    if (mounted) {
      _setStatus('Đã phát hiện khuôn mặt ổn định.');
    }
    await _deliverCapture(file, detection, stableDetectedAt);
  }

  Future<void> _deliverCapture(
    XFile file,
    MobileFaceDetectionResult detection,
    DateTime stableDetectedAt,
  ) async {
    XFile capturedFile = file;
    if (widget.normalizeCapture) {
      final normalizedPath = await widget.faceService.normalizeJpegForUpload(
        file.path,
      );
      FaceTimingLog.mark(stableDetectedAt, 'normalizeJpegForUpload() done');
      capturedFile = normalizedPath == file.path ? file : XFile(normalizedPath);
      if (normalizedPath != file.path) {
        await _deleteQuietly(file.path);
      }
    }
    FaceTimingLog.mark(
      stableDetectedAt,
      'handing off to onCaptured (embedding/network stage begins)',
    );
    await widget.onCaptured(capturedFile, detection, stableDetectedAt);
  }

  Future<void> _stopScanLoop() async {
    _timer?.cancel();
    _timer = null;
    final controller = _controller;
    if (controller == null || !controller.value.isStreamingImages) return;
    try {
      await controller.stopImageStream();
    } catch (_) {}
  }

  void _setStatus(String message) {
    if (!mounted || _status == message) return;
    setState(() => _status = message);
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
    _cameraStartToken += 1;
    _timer?.cancel();
    final controller = _controller;
    if (controller?.value.isStreamingImages == true) {
      unawaited(controller!.stopImageStream().catchError((_) {}));
    }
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
                    if (_cameras.length > 1)
                      Positioned(
                        top: 10,
                        right: 10,
                        child: IconButton.filledTonal(
                          tooltip: 'Đổi camera',
                          onPressed:
                              _initializing || _capturing || _switchingCamera
                              ? null
                              : _switchCamera,
                          icon: _switchingCamera
                              ? const SizedBox.square(
                                  dimension: 18,
                                  child: CircularProgressIndicator(
                                    strokeWidth: 2,
                                  ),
                                )
                              : const Icon(Icons.flip_camera_ios_rounded),
                        ),
                      ),
                    if (_liveBoxFraction == null)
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
                    if (_liveBoxFraction != null)
                      _LiveFaceBox(
                        fraction: _liveBoxFraction!,
                        mirror: _liveBoxMirror,
                        locked: _liveBoxLocked,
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
                          style: Theme.of(context).textTheme.bodyMedium
                              ?.copyWith(
                                color: Colors.white,
                                fontWeight: FontWeight.w700,
                                height: 1.35,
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

/// Draws a rectangle tracking the currently-detected face over the camera preview.
///
/// [fraction] is 0..1 relative to the analyzed image's own width/height (see
/// [MobileFaceDetectionResult.boundingBoxFraction]) — mapped here onto this widget's actual
/// rendered size via [LayoutBuilder], so it works regardless of the camera's native resolution.
/// This mapping assumes the analyzed image and the previewed camera feed share the same aspect
/// ratio (true for this panel's `CameraPreview`, which is not independently cropped) — exact
/// pixel alignment (especially the [mirror] flip on a front camera) should be confirmed on a
/// real device; if it looks off, that's the first place to check.
class _LiveFaceBox extends StatelessWidget {
  const _LiveFaceBox({
    required this.fraction,
    required this.mirror,
    required this.locked,
  });

  final Rect fraction;
  final bool mirror;
  final bool locked;

  @override
  Widget build(BuildContext context) {
    return LayoutBuilder(
      builder: (context, constraints) {
        final width = constraints.maxWidth;
        final height = constraints.maxHeight;
        if (!width.isFinite || !height.isFinite) {
          return const SizedBox.shrink();
        }
        final left = mirror ? 1 - fraction.right : fraction.left;
        final rect = Rect.fromLTWH(
          (left * width).clamp(0, width),
          (fraction.top * height).clamp(0, height),
          (fraction.width * width).clamp(0, width),
          (fraction.height * height).clamp(0, height),
        );
        final color = locked ? AppTheme.accentGreen : Colors.white;
        // AnimatedPositioned/Positioned MUST be a direct child of a Stack in the render tree —
        // LayoutBuilder is itself a RenderObjectWidget, so returning AnimatedPositioned straight
        // from its builder (as this used to do) put LayoutBuilder's render object between it and
        // the outer Stack, which throws "Incorrect use of ParentDataWidget" at layout time and
        // silently fails to render anything. Wrapping in our own inner Stack here gives
        // AnimatedPositioned the direct Stack parent it needs.
        return Stack(
          children: [
            AnimatedPositioned(
              duration: const Duration(milliseconds: 150),
              curve: Curves.easeOut,
              left: rect.left,
              top: rect.top,
              width: rect.width,
              height: rect.height,
              child: IgnorePointer(
                child: DecoratedBox(
                  decoration: BoxDecoration(
                    border: Border.all(
                      color: color.withValues(alpha: 0.92),
                      width: locked ? 3 : 2,
                    ),
                    borderRadius: BorderRadius.circular(12),
                  ),
                ),
              ),
            ),
          ],
        );
      },
    );
  }
}

bool _looksLikeSurfaceCombinationError(Object error) {
  final text = error.toString().toLowerCase();
  return text.contains('surface combination') ||
      text.contains('usecase') ||
      text.contains('camera2') ||
      text.contains('camerax');
}

String _cameraErrorMessage(Object error) {
  final text = error.toString().toLowerCase();
  if (text.contains('no supported surface combination') ||
      text.contains('surface combination')) {
    return 'Camera của thiết bị không hỗ trợ cấu hình xem trước hiện tại. Ứng dụng đã thử hạ chất lượng camera, vui lòng đóng màn hình rồi mở lại.';
  }
  if (text.contains('cameraaccessdenied') || text.contains('permission')) {
    return 'Ứng dụng chưa có quyền camera. Vui lòng cấp quyền camera rồi thử lại.';
  }
  if (text.contains('no_camera')) {
    return 'Không tìm thấy camera trên thiết bị.';
  }
  return 'Không mở được camera. Vui lòng đóng màn hình rồi thử lại.';
}
