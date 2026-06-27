import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:iconsax_flutter/iconsax_flutter.dart';
import 'package:livekit_client/livekit_client.dart';
import 'package:wakelock_plus/wakelock_plus.dart';

import '../../../../app/providers.dart';

class GuideActiveStreamPage extends ConsumerStatefulWidget {
  const GuideActiveStreamPage({super.key, required this.tourId});

  final String tourId;

  @override
  ConsumerState<GuideActiveStreamPage> createState() => _GuideActiveStreamPageState();
}

class _GuideActiveStreamPageState extends ConsumerState<GuideActiveStreamPage> {
  Room? _room;
  bool _isMicEnabled = true;
  bool _isCameraEnabled = true;
  VideoTrack? _localVideoTrack;
  Timer? _durationTimer;
  int _secondsElapsed = 0;

  @override
  void initState() {
    super.initState();
    WakelockPlus.enable();
    _connectToLiveKit();
    _durationTimer = Timer.periodic(const Duration(seconds: 1), (timer) {
      if (mounted) {
        setState(() {
          _secondsElapsed++;
        });
      }
    });
  }

  @override
  void dispose() {
    _durationTimer?.cancel();
    _room?.disconnect();
    WakelockPlus.disable();
    super.dispose();
  }

  Future<void> _connectToLiveKit() async {
    final state = ref.read(livestreamViewModelProvider);
    if (state.token == null) return;

    try {
      _room = Room();
      // Replace with your actual LiveKit server URL
      const livekitUrl = 'ws://localhost:7880';
      
      await _room!.connect(livekitUrl, state.token!);
      
      await _room!.localParticipant?.setCameraEnabled(true);
      await _room!.localParticipant?.setMicrophoneEnabled(true);
      
      setState(() {
        _localVideoTrack = _room!.localParticipant?.videoTrackPublications.firstOrNull?.track as VideoTrack?;
      });
      
      _room!.addListener(_onRoomStateChanged);
    } catch (e) {
      debugPrint('LiveKit Connection Error: $e');
    }
  }

  void _onRoomStateChanged() {
    if (mounted) {
      setState(() {
        _localVideoTrack = _room?.localParticipant?.videoTrackPublications.firstOrNull?.track as VideoTrack?;
      });
    }
  }

  Future<void> _endStream() async {
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Kết thúc phát sóng?'),
        content: const Text('Bạn có chắc chắn muốn dừng livestream ngay bây giờ không?'),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(ctx, false),
            child: const Text('Hủy'),
          ),
          TextButton(
            onPressed: () => Navigator.pop(ctx, true),
            child: const Text('Kết thúc', style: TextStyle(color: Colors.red)),
          ),
        ],
      ),
    );

    if (confirmed == true && mounted) {
      await ref.read(livestreamViewModelProvider.notifier).stopLivestream(widget.tourId);
      if (mounted) {
        context.pushReplacement('/livestream/summary', extra: _secondsElapsed);
      }
    }
  }

  void _toggleMic() {
    if (_room?.localParticipant == null) return;
    setState(() {
      _isMicEnabled = !_isMicEnabled;
    });
    _room!.localParticipant!.setMicrophoneEnabled(_isMicEnabled);
  }

  void _toggleCamera() {
    if (_room?.localParticipant == null) return;
    setState(() {
      _isCameraEnabled = !_isCameraEnabled;
    });
    _room!.localParticipant!.setCameraEnabled(_isCameraEnabled);
  }
  
  void _switchCamera() async {
     // Optional: If multiple cameras exist, switch
     final tracks = _room?.localParticipant?.videoTrackPublications;
     if (tracks != null && tracks.isNotEmpty) {
        // Implement switch camera logic if needed
     }
  }

  String _formatDuration(int seconds) {
    final h = seconds ~/ 3600;
    final m = (seconds % 3600) ~/ 60;
    final s = seconds % 60;
    if (h > 0) {
      return '${h.toString().padLeft(2, '0')}:${m.toString().padLeft(2, '0')}:${s.toString().padLeft(2, '0')}';
    }
    return '${m.toString().padLeft(2, '0')}:${s.toString().padLeft(2, '0')}';
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: Colors.black,
      body: Stack(
        fit: StackFit.expand,
        children: [
          // Camera Preview
          if (_localVideoTrack != null && _isCameraEnabled)
            VideoTrackRenderer(_localVideoTrack!)
          else
            const Center(
              child: Icon(Icons.videocam_off, size: 64, color: Colors.white54),
            ),

          // Overlays
          SafeArea(
            child: Column(
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              children: [
                // Top Bar
                Padding(
                  padding: const EdgeInsets.all(16.0),
                  child: Row(
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: [
                      Container(
                        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
                        decoration: BoxDecoration(
                          color: Colors.redAccent,
                          borderRadius: BorderRadius.circular(20),
                        ),
                        child: Row(
                          children: [
                            const Icon(Icons.circle, color: Colors.white, size: 10),
                            const SizedBox(width: 6),
                            const Text(
                              'LIVE',
                              style: TextStyle(color: Colors.white, fontWeight: FontWeight.bold),
                            ),
                            const SizedBox(width: 8),
                            Text(
                              _formatDuration(_secondsElapsed),
                              style: const TextStyle(color: Colors.white, fontWeight: FontWeight.w500),
                            ),
                          ],
                        ),
                      ),
                      IconButton(
                        icon: const Icon(Icons.flip_camera_ios, color: Colors.white),
                        onPressed: _switchCamera,
                      ),
                    ],
                  ),
                ),

                // Bottom Controls
                Padding(
                  padding: const EdgeInsets.only(bottom: 32.0, left: 16, right: 16),
                  child: Row(
                    mainAxisAlignment: MainAxisAlignment.spaceEvenly,
                    children: [
                      _buildControlButton(
                        icon: _isMicEnabled ? Iconsax.microphone_2 : Iconsax.microphone_slash,
                        color: _isMicEnabled ? Colors.white24 : Colors.redAccent,
                        onPressed: _toggleMic,
                      ),
                      GestureDetector(
                        onTap: _endStream,
                        child: Container(
                          width: 64,
                          height: 64,
                          decoration: BoxDecoration(
                            shape: BoxShape.circle,
                            border: Border.all(color: Colors.redAccent, width: 4),
                          ),
                          child: Center(
                            child: Container(
                              width: 24,
                              height: 24,
                              decoration: BoxDecoration(
                                color: Colors.redAccent,
                                borderRadius: BorderRadius.circular(4),
                              ),
                            ),
                          ),
                        ),
                      ),
                      _buildControlButton(
                        icon: _isCameraEnabled ? Iconsax.video : Icons.videocam_off,
                        color: _isCameraEnabled ? Colors.white24 : Colors.redAccent,
                        onPressed: _toggleCamera,
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildControlButton({
    required IconData icon,
    required Color color,
    required VoidCallback onPressed,
  }) {
    return Container(
      decoration: BoxDecoration(
        color: color,
        shape: BoxShape.circle,
      ),
      child: IconButton(
        icon: Icon(icon, color: Colors.white),
        onPressed: onPressed,
      ),
    );
  }
}
