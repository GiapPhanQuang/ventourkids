import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:video_player/video_player.dart';
import 'package:wakelock_plus/wakelock_plus.dart';

import '../../../../shared/theme/app_theme.dart';
import '../../../../shared/utils/media_url.dart';
import '../../../../shared/widgets/app_back_leading.dart';
import '../../domain/entities/tour_media_item.dart';

void openTourMediaVideo(
  BuildContext context, {
  required TourMediaItem item,
  String? tourId,
}) {
  openTourMediaVideoByFields(
    context,
    tourId: tourId ?? item.tourId,
    livestreamSessionId: item.livestreamSessionId,
    fileUrl: item.fileUrl,
    title: item.caption,
  );
}

void openTourMediaVideoByFields(
  BuildContext context, {
  required String tourId,
  String? livestreamSessionId,
  String? fileUrl,
  String? title,
}) {
  final sessionId = livestreamSessionId?.trim() ?? '';
  if (sessionId.isNotEmpty) {
    context.push(
      '/livestream/replay/$sessionId',
      extra: {
        'tourId': tourId,
        'title': title,
      },
    );
    return;
  }
  final url = resolveMediaUrl(fileUrl ?? '');
  if (!isViewableMediaUrl(url)) {
    ScaffoldMessenger.of(context).showSnackBar(
      const SnackBar(content: Text('Chưa phát được video này.')),
    );
    return;
  }
  Navigator.of(context).push(
    MaterialPageRoute<void>(
      builder: (_) => NetworkVideoPlayerPage(
        url: url,
        title: title,
      ),
    ),
  );
}

class NetworkVideoPlayerPage extends StatefulWidget {
  const NetworkVideoPlayerPage({
    super.key,
    required this.url,
    this.title,
  });

  final String url;
  final String? title;

  @override
  State<NetworkVideoPlayerPage> createState() => _NetworkVideoPlayerPageState();
}

class _NetworkVideoPlayerPageState extends State<NetworkVideoPlayerPage> {
  VideoPlayerController? _controller;
  String? _errorMessage;
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    WakelockPlus.enable();
    _load();
  }

  @override
  void dispose() {
    _controller?.dispose();
    WakelockPlus.disable();
    super.dispose();
  }

  Future<void> _load() async {
    setState(() {
      _loading = true;
      _errorMessage = null;
    });
    try {
      final controller = VideoPlayerController.networkUrl(Uri.parse(widget.url));
      await controller.initialize();
      controller.addListener(() {
        if (mounted) setState(() {});
      });
      if (!mounted) {
        await controller.dispose();
        return;
      }
      await _controller?.dispose();
      _controller = controller;
      setState(() => _loading = false);
    } catch (_) {
      if (!mounted) return;
      setState(() {
        _loading = false;
        _errorMessage = 'Không thể tải video. Vui lòng thử lại.';
      });
    }
  }

  void _togglePlay() {
    final controller = _controller;
    if (controller == null || !controller.value.isInitialized) return;
    if (controller.value.isPlaying) {
      controller.pause();
    } else {
      controller.play();
    }
    setState(() {});
  }

  String _formatTime(Duration duration) {
    final seconds = duration.inSeconds;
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
    final controller = _controller;
    final title = widget.title?.trim().isNotEmpty == true
        ? widget.title!.trim()
        : 'Video chuyến đi';
    return Scaffold(
      backgroundColor: AppTheme.surfaceLight,
      appBar: AppBar(
        leading: buildAppBackLeading(context, fallbackRoute: '/newsfeed'),
        title: Text(title),
      ),
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : _errorMessage != null
          ? Center(
              child: Padding(
                padding: const EdgeInsets.all(32),
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    const Icon(Icons.error_outline_rounded, size: 56),
                    const SizedBox(height: 16),
                    Text(_errorMessage!, textAlign: TextAlign.center),
                    const SizedBox(height: 20),
                    FilledButton.icon(
                      onPressed: _load,
                      icon: const Icon(Icons.refresh_rounded),
                      label: const Text('Thử lại'),
                    ),
                  ],
                ),
              ),
            )
          : controller == null || !controller.value.isInitialized
          ? const Center(child: Text('Không thể khởi tạo trình phát.'))
          : Column(
              children: [
                AspectRatio(
                  aspectRatio: controller.value.aspectRatio == 0
                      ? 16 / 9
                      : controller.value.aspectRatio,
                  child: Stack(
                    alignment: Alignment.center,
                    children: [
                      VideoPlayer(controller),
                      if (!controller.value.isPlaying)
                        IconButton.filled(
                          style: IconButton.styleFrom(
                            backgroundColor: AppTheme.primary.withValues(
                              alpha: 0.85,
                            ),
                            foregroundColor: Colors.white,
                            iconSize: 48,
                          ),
                          onPressed: _togglePlay,
                          icon: const Icon(Icons.play_arrow_rounded),
                        ),
                    ],
                  ),
                ),
                Padding(
                  padding: const EdgeInsets.all(16),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      VideoProgressIndicator(
                        controller,
                        allowScrubbing: true,
                        colors: VideoProgressColors(
                          playedColor: AppTheme.primary,
                          bufferedColor: AppTheme.primary.withValues(
                            alpha: 0.4,
                          ),
                          backgroundColor: AppTheme.outlineVariant,
                        ),
                      ),
                      const SizedBox(height: 8),
                      Row(
                        children: [
                          IconButton(
                            onPressed: _togglePlay,
                            icon: Icon(
                              controller.value.isPlaying
                                  ? Icons.pause_rounded
                                  : Icons.play_arrow_rounded,
                            ),
                          ),
                          Text(
                            '${_formatTime(controller.value.position)} / ${_formatTime(controller.value.duration)}',
                            style: const TextStyle(
                              fontFamily: 'monospace',
                              fontWeight: FontWeight.w600,
                            ),
                          ),
                        ],
                      ),
                    ],
                  ),
                ),
              ],
            ),
    );
  }
}
