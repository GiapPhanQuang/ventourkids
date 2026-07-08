import 'dart:convert';
import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:iconsax_flutter/iconsax_flutter.dart';
import 'package:image/image.dart' as img;
import 'package:image_picker/image_picker.dart';
import 'package:livekit_client/livekit_client.dart';
import 'package:permission_handler/permission_handler.dart';

import '../../../../app/providers.dart';

class GuideLiveSetupPage extends ConsumerStatefulWidget {
  const GuideLiveSetupPage({super.key, required this.tourId});

  final String tourId;

  @override
  ConsumerState<GuideLiveSetupPage> createState() => _GuideLiveSetupPageState();
}

class _GuideLiveSetupPageState extends ConsumerState<GuideLiveSetupPage> {
  bool _permissionsGranted = false;
  bool _isRequesting = true;

  final _titleController = TextEditingController();
  final _descriptionController = TextEditingController();
  final _formKey = GlobalKey<FormState>();

  LocalVideoTrack? _previewVideoTrack;
  LocalAudioTrack? _previewAudioTrack;

  String? _thumbnailBase64;
  final ImagePicker _picker = ImagePicker();

  @override
  void initState() {
    super.initState();
    _requestPermissions();
  }

  @override
  void dispose() {
    _titleController.dispose();
    _descriptionController.dispose();
    super.dispose();
  }

  Future<void> _requestPermissions() async {
    setState(() => _isRequesting = true);
    final statuses = await [Permission.camera, Permission.microphone].request();

    if (statuses[Permission.camera] == PermissionStatus.permanentlyDenied ||
        statuses[Permission.microphone] == PermissionStatus.permanentlyDenied) {
      await openAppSettings();
    }

    final granted =
        statuses[Permission.camera] == PermissionStatus.granted &&
        statuses[Permission.microphone] == PermissionStatus.granted;

    if (granted && _previewVideoTrack == null) {
      try {
        _previewVideoTrack = await LocalVideoTrack.createCameraTrack(
          const CameraCaptureOptions(params: VideoParametersPresets.h1080_169),
        );
        _previewAudioTrack = await LocalAudioTrack.create();
      } catch (e) {
        debugPrint('Cannot start camera preview: $e');
      }
    }

    setState(() {
      _permissionsGranted = granted;
      _isRequesting = false;
    });
  }

  Future<void> _pickImage(ImageSource source) async {
    try {
      final XFile? image = await _picker.pickImage(source: source);
      if (image == null) return;

      setState(() => _isRequesting = true);

      final bytes = await File(image.path).readAsBytes();
      final decodedImage = img.decodeImage(bytes);
      if (decodedImage == null) {
        setState(() => _isRequesting = false);
        return;
      }

      // Resize to max 640 width to keep size small
      final resizedImage = img.copyResize(decodedImage, width: 640);
      final compressedBytes = img.encodeJpg(resizedImage, quality: 60);
      final base64String = base64Encode(compressedBytes);

      setState(() {
        _thumbnailBase64 = base64String;
        _isRequesting = false;
      });
    } catch (e) {
      debugPrint('Error picking image: $e');
      setState(() => _isRequesting = false);
    }
  }

  Future<void> _startStream() async {
    if (!_formKey.currentState!.validate()) return;

    final success = await ref
        .read(livestreamViewModelProvider.notifier)
        .startLivestream(
          widget.tourId,
          _titleController.text.trim(),
          _descriptionController.text.trim().isEmpty
              ? null
              : _descriptionController.text.trim(),
          _thumbnailBase64,
        );

    if (success && mounted) {
      context.pushReplacement(
        '/livestream/active',
        extra: {
          'tourId': widget.tourId,
          'title': _titleController.text.trim(),
          'videoTrack': _previewVideoTrack,
          'audioTrack': _previewAudioTrack,
        },
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final state = ref.watch(livestreamViewModelProvider);

    return Scaffold(
      backgroundColor: Colors.black,
      appBar: AppBar(
        title: const Text(
          'Chuẩn bị Livestream',
          style: TextStyle(color: Colors.white),
        ),
        backgroundColor: Colors.transparent,
        elevation: 0,
        iconTheme: const IconThemeData(color: Colors.white),
      ),
      extendBodyBehindAppBar: true,
      body: Stack(
        fit: StackFit.expand,
        children: [
          if (_previewVideoTrack != null)
            VideoTrackRenderer(_previewVideoTrack!)
          else
            Container(color: Colors.black),

          SafeArea(
            child: Center(
              child: _isRequesting
                  ? const CircularProgressIndicator(color: Colors.white)
                  : _buildSetupPreview(state),
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildSetupPreview(dynamic state) {
    return Padding(
      padding: const EdgeInsets.all(24.0),
      child: Column(
        children: [
          Expanded(
            child: SingleChildScrollView(
              child: Form(
                key: _formKey,
                child: Column(
                  children: [
                    if (_previewVideoTrack == null)
                      const Icon(
                        Iconsax.video_circle_copy,
                        size: 80,
                        color: Colors.blue,
                      ),
                    const SizedBox(height: 16),
                    const Text(
                      'Chuẩn bị phát sóng',
                      style: TextStyle(
                        fontSize: 24,
                        fontWeight: FontWeight.bold,
                        color: Colors.white,
                      ),
                    ),
                    const SizedBox(height: 8),
                    const Text(
                      'Hãy đảm bảo camera và micro hoạt động tốt.',
                      textAlign: TextAlign.center,
                      style: TextStyle(color: Colors.white70),
                    ),
                    const SizedBox(height: 32),

                    TextFormField(
                      controller: _titleController,
                      style: const TextStyle(color: Colors.white),
                      decoration: InputDecoration(
                        labelText: 'Tiêu đề Livestream *',
                        labelStyle: const TextStyle(color: Colors.white70),
                        hintText: 'Ví dụ: Khám phá bảo tàng thiên nhiên...',
                        hintStyle: const TextStyle(color: Colors.white30),
                        filled: true,
                        fillColor: Colors.black54,
                        border: OutlineInputBorder(
                          borderRadius: BorderRadius.circular(12),
                        ),
                      ),
                      validator: (value) =>
                          value == null || value.trim().isEmpty
                          ? 'Vui lòng nhập tiêu đề'
                          : null,
                    ),
                    const SizedBox(height: 16),
                    TextFormField(
                      controller: _descriptionController,
                      style: const TextStyle(color: Colors.white),
                      decoration: InputDecoration(
                        labelText: 'Mô tả ngắn (tùy chọn)',
                        labelStyle: const TextStyle(color: Colors.white70),
                        filled: true,
                        fillColor: Colors.black54,
                        border: OutlineInputBorder(
                          borderRadius: BorderRadius.circular(12),
                        ),
                      ),
                      maxLines: 2,
                    ),
                    const SizedBox(height: 16),
                    _buildThumbnailPicker(),
                    const SizedBox(height: 32),

                    Container(
                      padding: const EdgeInsets.all(16),
                      decoration: BoxDecoration(
                        color: Colors.black54,
                        borderRadius: BorderRadius.circular(12),
                        border: Border.all(color: Colors.white24),
                      ),
                      child: Row(
                        children: [
                          Icon(
                            _permissionsGranted
                                ? Iconsax.tick_circle_copy
                                : Iconsax.warning_2_copy,
                            color: _permissionsGranted
                                ? Colors.green
                                : Colors.orange,
                          ),
                          const SizedBox(width: 12),
                          Expanded(
                            child: Text(
                              _permissionsGranted
                                  ? 'Đã cấp quyền Camera & Micro'
                                  : 'Chưa cấp đủ quyền!',
                              style: TextStyle(
                                fontWeight: FontWeight.w600,
                                color: _permissionsGranted
                                    ? Colors.green[800]
                                    : Colors.orange[800],
                              ),
                            ),
                          ),
                          if (!_permissionsGranted)
                            TextButton(
                              onPressed: _requestPermissions,
                              child: const Text('Cấp lại'),
                            ),
                        ],
                      ),
                    ),
                  ],
                ),
              ),
            ),
          ),

          SizedBox(
            width: double.infinity,
            height: 56,
            child: FilledButton(
              onPressed: (_permissionsGranted && !state.isLoading)
                  ? _startStream
                  : null,
              style: FilledButton.styleFrom(
                shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(12),
                ),
              ),
              child: state.isLoading
                  ? const CircularProgressIndicator(color: Colors.white)
                  : const Text(
                      'Bắt Đầu Phát',
                      style: TextStyle(
                        fontSize: 16,
                        fontWeight: FontWeight.bold,
                      ),
                    ),
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildThumbnailPicker() {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        const Text(
          'Ảnh Thumbnail (hiển thị khi chờ vào stream)',
          style: TextStyle(color: Colors.white70, fontSize: 14),
        ),
        const SizedBox(height: 8),
        Row(
          children: [
            Expanded(
              child: OutlinedButton.icon(
                onPressed: () => _pickImage(ImageSource.gallery),
                icon: const Icon(Iconsax.gallery_copy, color: Colors.white),
                label: const Text(
                  'Thư viện',
                  style: TextStyle(color: Colors.white),
                ),
                style: OutlinedButton.styleFrom(
                  side: const BorderSide(color: Colors.white30),
                  padding: const EdgeInsets.symmetric(vertical: 12),
                  shape: RoundedRectangleBorder(
                    borderRadius: BorderRadius.circular(12),
                  ),
                ),
              ),
            ),
            const SizedBox(width: 12),
            Expanded(
              child: OutlinedButton.icon(
                onPressed: () => _pickImage(ImageSource.camera),
                icon: const Icon(Iconsax.camera_copy, color: Colors.white),
                label: const Text(
                  'Chụp ảnh',
                  style: TextStyle(color: Colors.white),
                ),
                style: OutlinedButton.styleFrom(
                  side: const BorderSide(color: Colors.white30),
                  padding: const EdgeInsets.symmetric(vertical: 12),
                  shape: RoundedRectangleBorder(
                    borderRadius: BorderRadius.circular(12),
                  ),
                ),
              ),
            ),
          ],
        ),
        if (_thumbnailBase64 != null) ...[
          const SizedBox(height: 16),
          ClipRRect(
            borderRadius: BorderRadius.circular(12),
            child: Image.memory(
              base64Decode(_thumbnailBase64!),
              height: 150,
              width: double.infinity,
              fit: BoxFit.cover,
            ),
          ),
          TextButton(
            onPressed: () => setState(() => _thumbnailBase64 = null),
            child: const Text(
              'Xóa ảnh',
              style: TextStyle(color: Colors.redAccent),
            ),
          ),
        ],
      ],
    );
  }
}
