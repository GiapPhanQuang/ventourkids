import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:iconsax_flutter/iconsax_flutter.dart';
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

  @override
  void initState() {
    super.initState();
    _requestPermissions();
  }

  Future<void> _requestPermissions() async {
    setState(() => _isRequesting = true);
    final statuses = await [Permission.camera, Permission.microphone].request();
    
    if (statuses[Permission.camera] == PermissionStatus.permanentlyDenied ||
        statuses[Permission.microphone] == PermissionStatus.permanentlyDenied) {
      await openAppSettings();
    }
    
    final granted = statuses[Permission.camera] == PermissionStatus.granted &&
        statuses[Permission.microphone] == PermissionStatus.granted;
        
    setState(() {
      _permissionsGranted = granted;
      _isRequesting = false;
    });
  }

  Future<void> _startStream() async {
    final success = await ref
        .read(livestreamViewModelProvider.notifier)
        .startLivestream(widget.tourId);
        
    if (success && mounted) {
      context.pushReplacement('/livestream/active', extra: widget.tourId);
    }
  }

  @override
  Widget build(BuildContext context) {
    final state = ref.watch(livestreamViewModelProvider);

    return Scaffold(
      backgroundColor: Colors.black,
      appBar: AppBar(
        title: const Text('Chuẩn bị Livestream', style: TextStyle(color: Colors.white)),
        backgroundColor: Colors.transparent,
        elevation: 0,
        iconTheme: const IconThemeData(color: Colors.white),
      ),
      body: Center(
        child: _isRequesting
            ? const CircularProgressIndicator(color: Colors.white)
            : !_permissionsGranted
                ? _buildPermissionDenied()
                : _buildSetupPreview(state.isLoading, state.errorMessage),
      ),
    );
  }

  Widget _buildPermissionDenied() {
    return Column(
      mainAxisAlignment: MainAxisAlignment.center,
      children: [
        const Icon(Iconsax.camera_slash, size: 64, color: Colors.grey),
        const SizedBox(height: 16),
        const Text(
          'Chưa cấp quyền Camera / Micro',
          style: TextStyle(color: Colors.white, fontSize: 18),
        ),
        const SizedBox(height: 24),
        ElevatedButton(
          onPressed: _requestPermissions,
          child: const Text('Yêu cầu cấp quyền lại'),
        ),
      ],
    );
  }

  Widget _buildSetupPreview(bool isLoading, String? errorMessage) {
    return Padding(
      padding: const EdgeInsets.all(24.0),
      child: Column(
        mainAxisAlignment: MainAxisAlignment.center,
        children: [
          const Icon(Iconsax.video_play, size: 80, color: Colors.redAccent),
          const SizedBox(height: 24),
          const Text(
            'Bạn đã sẵn sàng phát sóng?',
            style: TextStyle(color: Colors.white, fontSize: 22, fontWeight: FontWeight.bold),
          ),
          const SizedBox(height: 8),
          const Text(
            'Mọi người đang chờ bạn. Hãy đảm bảo ánh sáng và âm thanh tốt nhất.',
            textAlign: TextAlign.center,
            style: TextStyle(color: Colors.grey, fontSize: 14),
          ),
          const SizedBox(height: 48),
          if (errorMessage != null) ...[
            Text(errorMessage, style: const TextStyle(color: Colors.red)),
            const SizedBox(height: 16),
          ],
          SizedBox(
            width: double.infinity,
            height: 56,
            child: ElevatedButton(
              onPressed: isLoading ? null : _startStream,
              style: ElevatedButton.styleFrom(
                backgroundColor: Colors.red,
                shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(28),
                ),
              ),
              child: isLoading
                  ? const CircularProgressIndicator(color: Colors.white)
                  : const Text(
                      'BẮT ĐẦU PHÁT SÓNG',
                      style: TextStyle(fontSize: 16, fontWeight: FontWeight.bold, color: Colors.white),
                    ),
            ),
          ),
        ],
      ),
    );
  }
}
