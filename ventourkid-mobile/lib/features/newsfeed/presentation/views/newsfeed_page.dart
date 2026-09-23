import 'dart:io';

import 'package:dio/dio.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:gal/gal.dart';
import 'package:path_provider/path_provider.dart';
import 'package:share_plus/share_plus.dart';

import '../../../../app/providers.dart';
import '../../../../core/config/app_config.dart';
import '../../../../features/media/domain/entities/tour_media_item.dart';
import '../../../../features/media/presentation/views/network_video_player_page.dart';
import '../../../../shared/theme/app_theme.dart';
import '../../../../shared/utils/media_url.dart';
import '../../../../shared/widgets/app_back_leading.dart';
import '../../../../shared/widgets/media_poster_image.dart';
import '../../domain/entities/newsfeed_item.dart';

class NewsfeedPage extends ConsumerStatefulWidget {
  const NewsfeedPage({super.key, this.title});

  final String? title;

  @override
  ConsumerState<NewsfeedPage> createState() => _NewsfeedPageState();
}

class _NewsfeedPageState extends ConsumerState<NewsfeedPage> {
  List<NewsfeedItem> _items = const [];
  bool _loading = true;
  bool _loadFailed = false;

  @override
  void initState() {
    super.initState();
    Future.microtask(_reload);
  }

  Future<void> _reload() async {
    setState(() {
      _loading = true;
      _loadFailed = false;
    });
    try {
      final items = await _load();
      if (!mounted) return;
      setState(() {
        _items = items;
        _loading = false;
      });
    } on Object catch (_) {
      if (!mounted) return;
      setState(() {
        _loadFailed = true;
        _loading = false;
      });
    }
  }

  Future<List<NewsfeedItem>> _load() {
    return ref.read(newsfeedRemoteDataSourceProvider).listPublishedBlogs().then((
      posts,
    ) {
      final items = posts.map((post) => post.toFeedItem()).toList();
      items.sort((left, right) {
        final leftDate =
            left.publishedAt ?? DateTime.fromMillisecondsSinceEpoch(0);
        final rightDate =
            right.publishedAt ?? DateTime.fromMillisecondsSinceEpoch(0);
        return rightDate.compareTo(leftDate);
      });
      return items;
    });
  }

  Future<void> _refresh() => _reload();

  void _playVideo(NewsfeedItem item) {
    openTourMediaVideoByFields(
      context,
      tourId: item.tourId ?? '',
      fileUrl: item.mediaAttachments.isNotEmpty
          ? item.mediaAttachments.first.url
          : item.imageUrl,
      title: item.title,
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppTheme.surfaceLight,
      appBar: AppBar(
        leading: const RoleHomeBackLeading(),
        title: Text(widget.title ?? 'Bảng tin'),
        backgroundColor: AppTheme.surface,
        elevation: 0,
      ),
      body: SafeArea(child: _buildBody()),
    );
  }

  Widget _buildBody() {
    if (_loading && _items.isEmpty) {
      return const Center(child: CircularProgressIndicator());
    }
    return RefreshIndicator(
      onRefresh: _refresh,
      child: ListView(
        padding: const EdgeInsets.fromLTRB(16, 16, 16, 28),
        children: [
          if (_loadFailed)
            const _FeedBanner(
              icon: Icons.wifi_off_outlined,
              text: 'Chưa tải được bảng tin. Kéo xuống để thử lại.',
            ),
          if (_items.isEmpty && !_loadFailed)
            const _EmptyNewsfeed()
          else
            for (final item in _items) ...[
              _NewsfeedCard(
                item: item,
                onPlayVideo: () => _playVideo(item),
              ),
              const SizedBox(height: 12),
            ],
        ],
      ),
    );
  }
}


class _NewsfeedCard extends StatelessWidget {
  const _NewsfeedCard({required this.item, required this.onPlayVideo});

  final NewsfeedItem item;
  final VoidCallback onPlayVideo;

  @override
  Widget build(BuildContext context) {
    final isVideo = item.mediaType?.toUpperCase() == 'VIDEO';
    final imageUrl = item.imageUrl == null
        ? ''
        : resolveMediaUrl(item.imageUrl!);
    final attachments = item.mediaAttachments;
    return Material(
      color: Colors.transparent,
      borderRadius: BorderRadius.circular(AppTheme.radiusMd),
      child: Container(
        decoration: BoxDecoration(
          color: AppTheme.surface,
          borderRadius: BorderRadius.circular(AppTheme.radiusMd),
          border: Border.all(color: AppTheme.neutral200),
          boxShadow: AppTheme.shadowSm,
        ),
        clipBehavior: Clip.antiAlias,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            if (attachments.isNotEmpty)
              _FeedMediaGallery(
                attachments: attachments,
                title: item.title,
                onPlayVideo: isVideo ? onPlayVideo : null,
              )
            else if (isViewableMediaUrl(imageUrl))
              _FeedImage(
                url: imageUrl,
                isVideo: isVideo,
                onTap: isVideo
                    ? onPlayVideo
                    : () => _openFullscreenImage(
                        context,
                        NewsfeedMediaAttachment(
                          id: '${item.id}-image',
                          url: imageUrl,
                          mediaType: 'IMAGE',
                        ),
                        item.title,
                      ),
              )
            else if (isVideo)
              GestureDetector(
                onTap: onPlayVideo,
                child: const _VideoPlaceholder(),
              ),
            Padding(
              padding: const EdgeInsets.all(14),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    children: [
                      const _KindBadge(),
                      const SizedBox(width: 8),
                      Expanded(
                        child: Text(
                          _dateLabel(item.publishedAt),
                          textAlign: TextAlign.right,
                          style: Theme.of(context).textTheme.bodySmall
                              ?.copyWith(color: AppTheme.onSurfaceVariant),
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 10),
                  Text(
                    item.title,
                    style: Theme.of(context).textTheme.titleMedium?.copyWith(
                      fontWeight: FontWeight.w800,
                      color: AppTheme.onSurface,
                    ),
                  ),
                  if (item.subtitle != null && item.subtitle!.isNotEmpty) ...[
                    const SizedBox(height: 4),
                    Text(
                      item.subtitle!,
                      style: Theme.of(context).textTheme.bodySmall?.copyWith(
                        color: AppTheme.onSurfaceVariant,
                      ),
                    ),
                  ],
                  if (item.body != null && item.body!.isNotEmpty) ...[
                    const SizedBox(height: 8),
                    Text(
                      item.body!,
                      maxLines: 3,
                      overflow: TextOverflow.ellipsis,
                      style: Theme.of(context).textTheme.bodyMedium?.copyWith(
                        color: AppTheme.onSurfaceVariant,
                      ),
                    ),
                  ],
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _FeedMediaGallery extends StatelessWidget {
  const _FeedMediaGallery({
    required this.attachments,
    required this.title,
    this.onPlayVideo,
  });

  final List<NewsfeedMediaAttachment> attachments;
  final String title;
  final VoidCallback? onPlayVideo;

  @override
  Widget build(BuildContext context) {
    final visibleAttachments = attachments.take(4).toList();
    final extraCount = attachments.length - visibleAttachments.length;
    if (visibleAttachments.length == 1) {
      return AspectRatio(
        aspectRatio: 16 / 9,
        child: _FeedMediaTile(
          attachment: visibleAttachments.first,
          title: title,
          onPlayVideo: onPlayVideo,
        ),
      );
    }
    return GridView.builder(
      padding: EdgeInsets.zero,
      shrinkWrap: true,
      physics: const NeverScrollableScrollPhysics(),
      itemCount: visibleAttachments.length,
      gridDelegate: const SliverGridDelegateWithFixedCrossAxisCount(
        crossAxisCount: 2,
        crossAxisSpacing: 2,
        mainAxisSpacing: 2,
      ),
      itemBuilder: (context, index) {
        return _FeedMediaTile(
          attachment: visibleAttachments[index],
          title: title,
          extraCount: index == visibleAttachments.length - 1 ? extraCount : 0,
          onPlayVideo: onPlayVideo,
        );
      },
    );
  }
}

class _FeedMediaTile extends StatelessWidget {
  const _FeedMediaTile({
    required this.attachment,
    required this.title,
    this.extraCount = 0,
    this.onPlayVideo,
  });

  final NewsfeedMediaAttachment attachment;
  final String title;
  final int extraCount;
  final VoidCallback? onPlayVideo;

  @override
  Widget build(BuildContext context) {
    final posterSource = attachment.isVideo
        ? attachment.thumbnailUrl
        : attachment.displayUrl;
    final canPreview = hasMediaPoster(posterSource);
    final canOpenImage = canPreview && !attachment.isVideo;
    final badge = _mediaAttachmentBadge(attachment);
    return GestureDetector(
      behavior: HitTestBehavior.opaque,
      onTap: attachment.isVideo
          ? onPlayVideo
          : canOpenImage
          ? () => _openFullscreenImage(context, attachment, title)
          : null,
      child: Stack(
        fit: StackFit.expand,
        children: [
          if (canPreview)
            MediaPosterImage(
              source: posterSource,
              fallback: const _MediaFallback(),
            )
          else
            const _MediaFallback(),
          if (attachment.isVideo)
            const Center(
              child: DecoratedBox(
                decoration: BoxDecoration(
                  color: Colors.black45,
                  shape: BoxShape.circle,
                ),
                child: Padding(
                  padding: EdgeInsets.all(8),
                  child: Icon(
                    Icons.play_arrow_rounded,
                    color: Colors.white,
                    size: 38,
                  ),
                ),
              ),
            ),
          if (canOpenImage)
            const Positioned(
              right: 8,
              top: 8,
              child: DecoratedBox(
                decoration: BoxDecoration(
                  color: Colors.black45,
                  shape: BoxShape.circle,
                ),
                child: Padding(
                  padding: EdgeInsets.all(6),
                  child: Icon(
                    Icons.fullscreen_rounded,
                    color: Colors.white,
                    size: 18,
                  ),
                ),
              ),
            ),
          if (badge != null)
            Positioned(
              left: 8,
              right: 8,
              bottom: 8,
              child: _MediaBadge(label: badge),
            ),
          if (extraCount > 0)
            Positioned.fill(
              child: ColoredBox(
                color: Colors.black54,
                child: Center(
                  child: Text(
                    '+$extraCount',
                    style: Theme.of(context).textTheme.headlineMedium?.copyWith(
                      color: Colors.white,
                      fontWeight: FontWeight.w900,
                    ),
                  ),
                ),
              ),
            ),
        ],
      ),
    );
  }
}

class _MediaBadge extends StatelessWidget {
  const _MediaBadge({required this.label});

  final String label;

  @override
  Widget build(BuildContext context) {
    return DecoratedBox(
      decoration: BoxDecoration(
        color: Colors.black.withValues(alpha: 0.62),
        borderRadius: BorderRadius.circular(8),
      ),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 5),
        child: Text(
          label,
          maxLines: 1,
          overflow: TextOverflow.ellipsis,
          style: Theme.of(context).textTheme.labelSmall?.copyWith(
            color: Colors.white,
            fontWeight: FontWeight.w800,
          ),
        ),
      ),
    );
  }
}

class _FeedImage extends StatelessWidget {
  const _FeedImage({required this.url, required this.isVideo, this.onTap});

  final String url;
  final bool isVideo;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      onTap: onTap,
      child: AspectRatio(
        aspectRatio: 16 / 9,
        child: Stack(
          fit: StackFit.expand,
          children: [
            MediaPosterImage(
              source: url,
              fallback: const _ImageFallback(),
            ),
            if (isVideo)
              const Center(
                child: Icon(
                  Icons.play_circle_fill_rounded,
                  color: Colors.white,
                  size: 56,
                ),
              ),
            if (onTap != null)
              const Positioned(
                right: 8,
                top: 8,
                child: DecoratedBox(
                  decoration: BoxDecoration(
                    color: Colors.black45,
                    shape: BoxShape.circle,
                  ),
                  child: Padding(
                    padding: EdgeInsets.all(6),
                    child: Icon(
                      Icons.fullscreen_rounded,
                      color: Colors.white,
                      size: 18,
                    ),
                  ),
                ),
              ),
          ],
        ),
      ),
    );
  }
}

class _FullscreenImagePage extends StatelessWidget {
  const _FullscreenImagePage({
    required this.url,
    required this.title,
    required this.attachment,
  });

  final String url;
  final String title;
  final NewsfeedMediaAttachment attachment;

  @override
  Widget build(BuildContext context) {
    final details = [
      if (attachment.caption?.trim().isNotEmpty == true)
        attachment.caption!.trim(),
      if (_mediaAttachmentBadge(attachment) != null)
        _mediaAttachmentBadge(attachment)!,
    ];
    return Scaffold(
      backgroundColor: Colors.black,
      appBar: AppBar(
        backgroundColor: Colors.black,
        foregroundColor: Colors.white,
        leading: buildAppBackLeading(context, color: Colors.white),
        title: Text(title, maxLines: 1, overflow: TextOverflow.ellipsis),
      ),
      body: SafeArea(
        child: Stack(
          children: [
            Positioned.fill(
              child: InteractiveViewer(
                minScale: 0.8,
                maxScale: 4,
                child: Center(
                  child: Image.network(
                    url,
                    fit: BoxFit.contain,
                    loadingBuilder: (context, child, progress) {
                      if (progress == null) return child;
                      return const _ImageLoading();
                    },
                    errorBuilder: (context, error, stackTrace) =>
                        const _ImageFallback(),
                  ),
                ),
              ),
            ),
            if (details.isNotEmpty)
              Positioned(
                left: 16,
                right: 16,
                bottom: 16,
                child: DecoratedBox(
                  decoration: BoxDecoration(
                    color: Colors.black.withValues(alpha: 0.68),
                    borderRadius: BorderRadius.circular(8),
                  ),
                  child: Padding(
                    padding: const EdgeInsets.all(12),
                    child: Text(
                      details.join('\n'),
                      style: Theme.of(context).textTheme.bodyMedium?.copyWith(
                        color: Colors.white,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ),
                ),
              ),
          ],
        ),
      ),
    );
  }
}

void _openFullscreenImage(
  BuildContext context,
  NewsfeedMediaAttachment attachment,
  String title,
) {
  final url = resolveMediaUrl(attachment.displayUrl);
  if (!isViewableMediaUrl(url) || attachment.isVideo) return;
  Navigator.of(context).push(
    MaterialPageRoute<void>(
      builder: (_) =>
          _FullscreenImagePage(url: url, title: title, attachment: attachment),
    ),
  );
}

String? _mediaAttachmentBadge(NewsfeedMediaAttachment attachment) {
  final label = attachment.studentLabel;
  TourMediaFaceMatch? match;
  for (final item in attachment.faceMatches) {
    if (item.matchStatus.toUpperCase() == 'MATCHED') {
      match = item;
      break;
    }
  }
  final confidence = match == null ? null : _formatConfidence(match.confidence);
  if (label == null || label.isEmpty) {
    return confidence == null ? null : 'Khuôn mặt trùng khớp $confidence';
  }
  return confidence == null ? label : '$label • trùng khớp $confidence';
}

String? _formatConfidence(double value) {
  if (value <= 0) return null;
  final percent = value > 1 ? value.round() : (value * 100).round();
  return '$percent%';
}

class _VideoPlaceholder extends StatelessWidget {
  const _VideoPlaceholder();

  @override
  Widget build(BuildContext context) {
    return const AspectRatio(
      aspectRatio: 16 / 9,
      child: ColoredBox(
        color: Colors.black12,
        child: Center(child: Icon(Icons.play_circle_outline_rounded, size: 54)),
      ),
    );
  }
}

class _MediaFallback extends StatelessWidget {
  const _MediaFallback();

  @override
  Widget build(BuildContext context) {
    return const ColoredBox(
      color: Colors.black12,
      child: Center(child: Icon(Icons.perm_media_outlined)),
    );
  }
}

class _ImageFallback extends StatelessWidget {
  const _ImageFallback();

  @override
  Widget build(BuildContext context) {
    return const ColoredBox(
      color: Colors.black12,
      child: Center(child: Icon(Icons.broken_image_outlined)),
    );
  }
}

class _ImageLoading extends StatelessWidget {
  const _ImageLoading();

  @override
  Widget build(BuildContext context) {
    return const ColoredBox(
      color: Colors.black12,
      child: Center(
        child: SizedBox.square(
          dimension: 22,
          child: CircularProgressIndicator(strokeWidth: 2),
        ),
      ),
    );
  }
}

class _KindBadge extends StatelessWidget {
  const _KindBadge();

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
      decoration: BoxDecoration(
        color: AppTheme.secondary.withValues(alpha: 0.12),
        borderRadius: BorderRadius.circular(999),
      ),
      child: Text(
        'Bài viết',
        style: Theme.of(context).textTheme.labelSmall?.copyWith(
          color: AppTheme.secondary,
          fontWeight: FontWeight.w800,
        ),
      ),
    );
  }
}

class _FeedBanner extends StatelessWidget {
  const _FeedBanner({required this.icon, required this.text});

  final IconData icon;
  final String text;

  @override
  Widget build(BuildContext context) {
    return Container(
      margin: const EdgeInsets.only(bottom: 12),
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: AppTheme.surfaceContainer,
        borderRadius: BorderRadius.circular(8),
      ),
      child: Row(
        children: [
          Icon(icon, color: AppTheme.onSurfaceVariant),
          const SizedBox(width: 10),
          Expanded(child: Text(text)),
        ],
      ),
    );
  }
}

class _EmptyNewsfeed extends StatelessWidget {
  const _EmptyNewsfeed();

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(18),
      decoration: BoxDecoration(
        color: AppTheme.surface,
        borderRadius: BorderRadius.circular(AppTheme.radiusMd),
        border: Border.all(color: AppTheme.neutral200),
        boxShadow: AppTheme.shadowSm,
      ),
      child: const Column(
        children: [
          Icon(Icons.article_outlined, size: 40),
          SizedBox(height: 10),
          Text(
            'Chưa có bài viết',
            style: TextStyle(fontWeight: FontWeight.w800),
          ),
          SizedBox(height: 4),
          Text(
            'Bài viết bảng tin sẽ xuất hiện tại đây.',
            textAlign: TextAlign.center,
          ),
        ],
      ),
    );
  }
}

String _dateLabel(DateTime? value) {
  if (value == null) return '';
  final local = value.toLocal();
  return '${local.day.toString().padLeft(2, '0')}/${local.month.toString().padLeft(2, '0')}/${local.year}';
}

Future<void> downloadMediaToDevice(
  BuildContext context,
  String rawUrl, {
  Dio? dio,
}) async {
  final url = resolveMediaUrl(rawUrl);
  if (!isViewableMediaUrl(url)) {
    ScaffoldMessenger.of(context).showSnackBar(
      const SnackBar(content: Text('Đường dẫn tệp media không hợp lệ.')),
    );
    return;
  }

  ScaffoldMessenger.of(context).showSnackBar(
    const SnackBar(content: Text('Đang tải media về thư viện ảnh...')),
  );

  File? tempFile;
  var deferTempDelete = false;
  try {
    final uri = Uri.parse(url);
    final apiHost = Uri.tryParse(AppConfig.apiBaseUrl)?.host;
    // Presigned S3 URLs reject Authorization headers — only use app Dio for API hosts.
    final useAuthenticatedClient =
        dio != null && apiHost != null && uri.host == apiHost;
    final client = useAuthenticatedClient
        ? dio
        : Dio(
            BaseOptions(
              connectTimeout: const Duration(seconds: 30),
              receiveTimeout: const Duration(minutes: 2),
              sendTimeout: const Duration(minutes: 2),
              headers: const {'Accept': '*/*'},
            ),
          );

    final tempDir = await getTemporaryDirectory();
    final lower = url.toLowerCase();
    final looksLikeVideo =
        lower.contains('.mp4') ||
        lower.contains('.mov') ||
        lower.contains('.webm') ||
        lower.contains('/video');
    final ext = looksLikeVideo ? 'mp4' : 'jpg';
    final savePath =
        '${tempDir.path}/ventourkid_${DateTime.now().millisecondsSinceEpoch}.$ext';
    tempFile = File(savePath);

    final response = await client.download(
      url,
      savePath,
      options: Options(
        followRedirects: true,
        validateStatus: (status) =>
            status != null && status >= 200 && status < 400,
      ),
    );

    final length = await tempFile.length();
    if (length < 32) {
      throw StateError('Downloaded media file is empty');
    }

    final contentType =
        response.headers.value('content-type')?.toLowerCase() ?? '';
    var isVideo = looksLikeVideo || contentType.startsWith('video/');
    if (!isVideo) {
      try {
        final header = await tempFile.openRead(0, 12).first;
        isVideo = _looksLikeMp4(header);
      } catch (_) {}
    }

    final savedToGallery = await _trySaveMediaToGallery(
      path: savePath,
      isVideo: isVideo,
    );

    if (!context.mounted) return;
    ScaffoldMessenger.of(context).hideCurrentSnackBar();

    if (savedToGallery) {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(
            isVideo
                ? 'Đã lưu video vào thư viện ảnh.'
                : 'Đã lưu ảnh vào thư viện ảnh.',
          ),
          backgroundColor: AppTheme.accentGreen,
        ),
      );
      return;
    }

    // Plugin native chưa gắn (hot restart sau khi thêm `gal`) → mở share sheet.
    deferTempDelete = true;
    final mime = isVideo ? 'video/mp4' : 'image/jpeg';
    await SharePlus.instance.share(
      ShareParams(
        files: [
          XFile(savePath, mimeType: mime, name: 'ventourkid_media.$ext'),
        ],
        subject: 'VentourKids media',
        text: 'Lưu media VentourKids vào thư viện ảnh hoặc Files.',
      ),
    );
    if (!context.mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      const SnackBar(
        content: Text(
          'Đã mở chia sẻ tệp. Chọn “Lưu vào ảnh/Files” để giữ trên máy.',
        ),
      ),
    );
  } on GalException catch (error) {
    debugPrint('downloadMediaToDevice GalException: ${error.type}');
    if (!context.mounted) return;
    ScaffoldMessenger.of(context).hideCurrentSnackBar();
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(content: Text(_galErrorMessage(error))),
    );
  } on DioException catch (error) {
    debugPrint(
      'downloadMediaToDevice DioException: status=${error.response?.statusCode} '
      'type=${error.type} message=${error.message} url=$url',
    );
    if (!context.mounted) return;
    ScaffoldMessenger.of(context).hideCurrentSnackBar();
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(content: Text(_dioDownloadErrorMessage(error))),
    );
  } catch (error, stack) {
    debugPrint('downloadMediaToDevice failed: $error\n$stack');
    if (!context.mounted) return;
    ScaffoldMessenger.of(context).hideCurrentSnackBar();
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(
          kDebugMode
              ? 'Không thể tải media về máy: $error'
              : 'Không thể tải media về máy. Vui lòng thử lại.',
        ),
      ),
    );
  } finally {
    if (!deferTempDelete) {
      final file = tempFile;
      if (file != null && await file.exists()) {
        try {
          await file.delete();
        } catch (_) {}
      }
    }
  }
}

/// Returns `true` when saved via `gal`. Returns `false` when the native plugin
/// is missing (needs a full app rebuild). Throws [GalException] for real gal errors.
Future<bool> _trySaveMediaToGallery({
  required String path,
  required bool isVideo,
}) async {
  try {
    final hasAccess = await Gal.hasAccess();
    if (!hasAccess) {
      final granted = await Gal.requestAccess();
      if (!granted) {
        throw GalException(
          type: GalExceptionType.accessDenied,
          platformException: PlatformException(code: 'ACCESS_DENIED'),
          stackTrace: StackTrace.current,
        );
      }
    }
    if (isVideo) {
      try {
        await Gal.putVideo(path, album: 'VentourKids');
      } on GalException {
        await Gal.putVideo(path);
      }
    } else {
      try {
        await Gal.putImage(path, album: 'VentourKids');
      } on GalException {
        await Gal.putImage(path);
      }
    }
    return true;
  } on MissingPluginException catch (error) {
    debugPrint('gal plugin missing, falling back to share: $error');
    return false;
  }
}

bool _looksLikeMp4(List<int> header) {
  if (header.length < 8) return false;
  // ISO BMFF: bytes 4..7 often "ftyp"
  return header.length >= 8 &&
      header[4] == 0x66 &&
      header[5] == 0x74 &&
      header[6] == 0x79 &&
      header[7] == 0x70;
}

String _galErrorMessage(GalException error) {
  return switch (error.type) {
    GalExceptionType.accessDenied =>
      'Ứng dụng chưa được cấp quyền lưu vào thư viện ảnh.',
    GalExceptionType.notEnoughSpace => 'Máy không còn đủ dung lượng để lưu media.',
    GalExceptionType.notSupportedFormat =>
      'Định dạng media không được thư viện ảnh hỗ trợ.',
    GalExceptionType.unexpected =>
      'Không lưu được vào thư viện ảnh. Vui lòng thử lại.',
  };
}

String _dioDownloadErrorMessage(DioException error) {
  final status = error.response?.statusCode;
  if (status == 403 || status == 401) {
    return 'Link media đã hết hạn hoặc không có quyền tải. Mở lại bảng tin rồi thử lại.';
  }
  if (status == 404) {
    return 'Không tìm thấy tệp media trên máy chủ.';
  }
  if (error.type == DioExceptionType.connectionTimeout ||
      error.type == DioExceptionType.receiveTimeout ||
      error.type == DioExceptionType.sendTimeout) {
    return 'Tải media quá lâu. Kiểm tra mạng rồi thử lại.';
  }
  if (error.type == DioExceptionType.connectionError) {
    return 'Không kết nối được máy chủ media. Kiểm tra mạng rồi thử lại.';
  }
  return 'Không thể tải media về máy. Vui lòng thử lại.';
}
