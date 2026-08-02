import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:share_plus/share_plus.dart';

import '../../../../app/providers.dart';
import '../../../../shared/theme/app_theme.dart';
import '../../../../shared/utils/media_url.dart';
import '../../../../shared/widgets/app_back_leading.dart';
import '../../domain/entities/newsfeed_item.dart';
import '../../domain/entities/newsfeed_metadata.dart';

enum _NewsfeedFilter { all, media, blog }

class NewsfeedPage extends ConsumerStatefulWidget {
  const NewsfeedPage({
    super.key,
    this.tourId,
    this.title,
    this.actorLabel,
    this.studentId,
    this.studentName,
  });

  final String? tourId;
  final String? title;
  final String? actorLabel;
  final String? studentId;
  final String? studentName;

  @override
  ConsumerState<NewsfeedPage> createState() => _NewsfeedPageState();
}

class _NewsfeedPageState extends ConsumerState<NewsfeedPage> {
  late Future<List<NewsfeedItem>> _future;
  Map<String, NewsfeedItemMetadata> _metadata = const {};
  _NewsfeedFilter _filter = _NewsfeedFilter.all;

  bool get _hasTourId => widget.tourId != null && widget.tourId!.isNotEmpty;
  bool get _hasChildFilter =>
      widget.studentId?.trim().isNotEmpty == true ||
      widget.studentName?.trim().isNotEmpty == true;
  String get _actorLabel => widget.actorLabel?.trim().isNotEmpty == true
      ? widget.actorLabel!.trim()
      : 'Bạn';

  @override
  void initState() {
    super.initState();
    _future = _load();
    Future.microtask(_loadMetadata);
  }

  Future<void> _loadMetadata() async {
    final metadata = await ref
        .read(newsfeedMetadataLocalDataSourceProvider)
        .getAll();
    if (!mounted) return;
    setState(() => _metadata = metadata);
  }

  Future<List<NewsfeedItem>> _load() async {
    final mediaFuture = _hasTourId
        ? ref
              .read(mediaRemoteDataSourceProvider)
              .getTimeline(
                tourId: widget.tourId!,
                filter: _hasChildFilter ? 'MY_CHILD' : 'ALL',
                studentId: widget.studentId,
                studentName: widget.studentName,
              )
              .then((items) => items.map(NewsfeedItem.fromMedia).toList())
              .catchError((_) => <NewsfeedItem>[])
        : Future<List<NewsfeedItem>>.value(const []);
    final blogFuture = ref
        .read(newsfeedRemoteDataSourceProvider)
        .listPublishedBlogs()
        .then((posts) => posts.map((post) => post.toFeedItem()).toList())
        .catchError((_) => <NewsfeedItem>[]);

    final results = await Future.wait([mediaFuture, blogFuture]);
    final items = [...results[0], ...results[1]];
    items.sort((left, right) {
      final leftDate =
          left.publishedAt ?? DateTime.fromMillisecondsSinceEpoch(0);
      final rightDate =
          right.publishedAt ?? DateTime.fromMillisecondsSinceEpoch(0);
      return rightDate.compareTo(leftDate);
    });
    return items;
  }

  Future<void> _refresh() async {
    final next = _load();
    setState(() => _future = next);
    await Future.wait([next, _loadMetadata()]);
  }

  NewsfeedItemMetadata _metadataFor(String itemId) {
    return _metadata[itemId] ?? const NewsfeedItemMetadata();
  }

  void _setMetadata(String itemId, NewsfeedItemMetadata metadata) {
    setState(() {
      _metadata = {..._metadata, itemId: metadata};
    });
  }

  Future<void> _toggleLike(NewsfeedItem item) async {
    final metadata = await ref
        .read(newsfeedMetadataLocalDataSourceProvider)
        .toggleLike(item.id);
    if (!mounted) return;
    _setMetadata(item.id, metadata);
  }

  Future<void> _shareItem(NewsfeedItem item) async {
    final url = item.imageUrl == null ? null : resolveMediaUrl(item.imageUrl!);
    await SharePlus.instance.share(
      ShareParams(
        subject: item.title,
        text: [
          item.title,
          if (item.body != null && item.body!.isNotEmpty) item.body!,
          if (url != null && url.isNotEmpty) url,
        ].join('\n\n'),
      ),
    );
    final metadata = await ref
        .read(newsfeedMetadataLocalDataSourceProvider)
        .recordShare(item.id);
    if (!mounted) return;
    _setMetadata(item.id, metadata);
  }

  Future<void> _showComments(NewsfeedItem item) async {
    final metadata = _metadataFor(item.id);
    final next = await showModalBottomSheet<NewsfeedItemMetadata>(
      context: context,
      isScrollControlled: true,
      showDragHandle: true,
      backgroundColor: AppTheme.surfaceLowest,
      builder: (context) => _CommentsSheet(
        item: item,
        metadata: metadata,
        actorLabel: _actorLabel,
        onSubmit: (text) => ref
            .read(newsfeedMetadataLocalDataSourceProvider)
            .addComment(itemId: item.id, authorLabel: _actorLabel, text: text),
      ),
    );
    if (!mounted || next == null) return;
    _setMetadata(item.id, next);
  }

  List<NewsfeedItem> _applyFilter(List<NewsfeedItem> items) {
    return switch (_filter) {
      _NewsfeedFilter.all => items,
      _NewsfeedFilter.media =>
        items.where((item) => item.kind == NewsfeedItemKind.media).toList(),
      _NewsfeedFilter.blog =>
        items.where((item) => item.kind == NewsfeedItemKind.blog).toList(),
    };
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppTheme.surfaceLight,
      appBar: AppBar(
        leading: buildAppBackLeading(context),
        title: Text(widget.title ?? 'Newsfeed'),
        backgroundColor: AppTheme.surface,
        elevation: 0,
      ),
      body: SafeArea(
        child: FutureBuilder<List<NewsfeedItem>>(
          future: _future,
          builder: (context, snapshot) {
            if (snapshot.connectionState == ConnectionState.waiting) {
              return const Center(child: CircularProgressIndicator());
            }
            final items = _applyFilter(snapshot.data ?? const []);
            return RefreshIndicator(
              onRefresh: _refresh,
              child: ListView(
                padding: const EdgeInsets.fromLTRB(16, 16, 16, 28),
                children: [
                  _NewsfeedTabs(
                    selected: _filter,
                    onChanged: (value) => setState(() => _filter = value),
                  ),
                  const SizedBox(height: 14),
                  if (snapshot.hasError)
                    const _FeedBanner(
                      icon: Icons.wifi_off_outlined,
                      text: 'Chưa tải được newsfeed. Kéo xuống để thử lại.',
                    ),
                  if (!_hasTourId)
                    const _FeedBanner(
                      icon: Icons.info_outline_rounded,
                      text: 'Chưa có tour đang hoạt động, đang hiển thị blog.',
                    ),
                  if (items.isEmpty)
                    const _EmptyNewsfeed()
                  else
                    for (final item in items) ...[
                      _NewsfeedCard(
                        item: item,
                        metadata: _metadataFor(item.id),
                        onLike: () => _toggleLike(item),
                        onShare: () => _shareItem(item),
                        onComment: () => _showComments(item),
                      ),
                      const SizedBox(height: 12),
                    ],
                ],
              ),
            );
          },
        ),
      ),
    );
  }
}

class _NewsfeedTabs extends StatelessWidget {
  const _NewsfeedTabs({required this.selected, required this.onChanged});

  final _NewsfeedFilter selected;
  final ValueChanged<_NewsfeedFilter> onChanged;

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      width: double.infinity,
      child: SegmentedButton<_NewsfeedFilter>(
        selected: {selected},
        onSelectionChanged: (values) {
          if (values.isEmpty) return;
          onChanged(values.first);
        },
        segments: const [
          ButtonSegment(
            value: _NewsfeedFilter.all,
            icon: Icon(Icons.dynamic_feed_outlined),
            label: Text('Tất cả'),
          ),
          ButtonSegment(
            value: _NewsfeedFilter.media,
            icon: Icon(Icons.photo_library_outlined),
            label: Text('Media'),
          ),
          ButtonSegment(
            value: _NewsfeedFilter.blog,
            icon: Icon(Icons.article_outlined),
            label: Text('Blog'),
          ),
        ],
      ),
    );
  }
}

class _NewsfeedCard extends StatelessWidget {
  const _NewsfeedCard({
    required this.item,
    required this.metadata,
    required this.onLike,
    required this.onShare,
    required this.onComment,
  });

  final NewsfeedItem item;
  final NewsfeedItemMetadata metadata;
  final VoidCallback onLike;
  final VoidCallback onShare;
  final VoidCallback onComment;

  @override
  Widget build(BuildContext context) {
    final isVideo = item.mediaType?.toUpperCase() == 'VIDEO';
    final imageUrl = item.imageUrl == null
        ? ''
        : resolveMediaUrl(item.imageUrl!);
    return Material(
      color: AppTheme.surface,
      borderRadius: BorderRadius.circular(8),
      child: Container(
        decoration: BoxDecoration(
          borderRadius: BorderRadius.circular(8),
          border: Border.all(color: AppTheme.outlineVariant),
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            if (isViewableMediaUrl(imageUrl))
              _FeedImage(url: imageUrl, isVideo: isVideo)
            else if (isVideo)
              const _VideoPlaceholder(),
            Padding(
              padding: const EdgeInsets.all(14),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    children: [
                      _KindBadge(kind: item.kind),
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
                  const SizedBox(height: 12),
                  _InteractionSummary(metadata: metadata),
                  const Divider(height: 20),
                  Row(
                    children: [
                      Expanded(
                        child: _InteractionButton(
                          icon: metadata.liked
                              ? Icons.favorite_rounded
                              : Icons.favorite_border_rounded,
                          label: 'Thích',
                          active: metadata.liked,
                          onPressed: onLike,
                        ),
                      ),
                      Expanded(
                        child: _InteractionButton(
                          icon: Icons.mode_comment_outlined,
                          label: 'Bình luận',
                          onPressed: onComment,
                        ),
                      ),
                      Expanded(
                        child: _InteractionButton(
                          icon: Icons.ios_share_rounded,
                          label: 'Chia sẻ',
                          onPressed: onShare,
                        ),
                      ),
                    ],
                  ),
                  if (metadata.comments.isNotEmpty) ...[
                    const SizedBox(height: 10),
                    _CommentPreview(comment: metadata.comments.first),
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

class _InteractionSummary extends StatelessWidget {
  const _InteractionSummary({required this.metadata});

  final NewsfeedItemMetadata metadata;

  @override
  Widget build(BuildContext context) {
    final parts = [
      '${metadata.likeCount} lượt thích',
      '${metadata.commentCount} bình luận',
      '${metadata.shareCount} chia sẻ',
    ];
    return Text(
      parts.join(' · '),
      style: Theme.of(
        context,
      ).textTheme.bodySmall?.copyWith(color: AppTheme.onSurfaceVariant),
    );
  }
}

class _InteractionButton extends StatelessWidget {
  const _InteractionButton({
    required this.icon,
    required this.label,
    required this.onPressed,
    this.active = false,
  });

  final IconData icon;
  final String label;
  final VoidCallback onPressed;
  final bool active;

  @override
  Widget build(BuildContext context) {
    final color = active ? AppTheme.accentRed : AppTheme.onSurfaceVariant;
    return TextButton.icon(
      onPressed: onPressed,
      icon: Icon(icon, size: 18, color: color),
      label: Text(
        label,
        overflow: TextOverflow.ellipsis,
        style: TextStyle(color: color, fontWeight: FontWeight.w700),
      ),
    );
  }
}

class _CommentPreview extends StatelessWidget {
  const _CommentPreview({required this.comment});

  final NewsfeedComment comment;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.all(10),
      decoration: BoxDecoration(
        color: AppTheme.surfaceContainer,
        borderRadius: BorderRadius.circular(8),
      ),
      child: RichText(
        maxLines: 2,
        overflow: TextOverflow.ellipsis,
        text: TextSpan(
          style: Theme.of(
            context,
          ).textTheme.bodySmall?.copyWith(color: AppTheme.onSurface),
          children: [
            TextSpan(
              text: '${comment.authorLabel}: ',
              style: const TextStyle(fontWeight: FontWeight.w800),
            ),
            TextSpan(text: comment.text),
          ],
        ),
      ),
    );
  }
}

class _CommentsSheet extends StatefulWidget {
  const _CommentsSheet({
    required this.item,
    required this.metadata,
    required this.actorLabel,
    required this.onSubmit,
  });

  final NewsfeedItem item;
  final NewsfeedItemMetadata metadata;
  final String actorLabel;
  final Future<NewsfeedItemMetadata> Function(String text) onSubmit;

  @override
  State<_CommentsSheet> createState() => _CommentsSheetState();
}

class _CommentsSheetState extends State<_CommentsSheet> {
  final _controller = TextEditingController();
  late NewsfeedItemMetadata _metadata;
  bool _submitting = false;

  @override
  void initState() {
    super.initState();
    _metadata = widget.metadata;
  }

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    final text = _controller.text.trim();
    if (text.isEmpty || _submitting) return;
    setState(() => _submitting = true);
    try {
      final metadata = await widget.onSubmit(text);
      if (!mounted) return;
      setState(() {
        _metadata = metadata;
        _controller.clear();
      });
    } finally {
      if (mounted) setState(() => _submitting = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final bottomInset = MediaQuery.of(context).viewInsets.bottom;
    return SafeArea(
      child: Padding(
        padding: EdgeInsets.fromLTRB(16, 0, 16, bottomInset + 16),
        child: ConstrainedBox(
          constraints: BoxConstraints(
            maxHeight: MediaQuery.of(context).size.height * 0.82,
          ),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Row(
                children: [
                  Expanded(
                    child: Text(
                      'Bình luận',
                      style: Theme.of(context).textTheme.titleLarge?.copyWith(
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ),
                  IconButton(
                    tooltip: 'Đóng',
                    onPressed: () => Navigator.of(context).pop(_metadata),
                    icon: const Icon(Icons.close_rounded),
                  ),
                ],
              ),
              Text(
                widget.item.title,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: Theme.of(context).textTheme.bodyMedium?.copyWith(
                  color: AppTheme.onSurfaceVariant,
                ),
              ),
              const SizedBox(height: 12),
              Flexible(
                child: _metadata.comments.isEmpty
                    ? const Center(child: Text('Chưa có bình luận.'))
                    : ListView.separated(
                        shrinkWrap: true,
                        itemCount: _metadata.comments.length,
                        separatorBuilder: (context, index) =>
                            const SizedBox(height: 8),
                        itemBuilder: (context, index) {
                          final comment = _metadata.comments[index];
                          return _CommentTile(comment: comment);
                        },
                      ),
              ),
              const SizedBox(height: 12),
              Row(
                children: [
                  Expanded(
                    child: TextField(
                      controller: _controller,
                      minLines: 1,
                      maxLines: 3,
                      textInputAction: TextInputAction.send,
                      onSubmitted: (_) => _submit(),
                      decoration: InputDecoration(
                        hintText: '${widget.actorLabel} viết bình luận...',
                        border: const OutlineInputBorder(),
                      ),
                    ),
                  ),
                  const SizedBox(width: 8),
                  IconButton.filled(
                    tooltip: 'Gửi bình luận',
                    onPressed: _submitting ? null : _submit,
                    icon: _submitting
                        ? const SizedBox.square(
                            dimension: 18,
                            child: CircularProgressIndicator(strokeWidth: 2),
                          )
                        : const Icon(Icons.send_rounded),
                  ),
                ],
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _CommentTile extends StatelessWidget {
  const _CommentTile({required this.comment});

  final NewsfeedComment comment;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: AppTheme.surface,
        borderRadius: BorderRadius.circular(8),
        border: Border.all(color: AppTheme.outlineVariant),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Expanded(
                child: Text(
                  comment.authorLabel,
                  style: Theme.of(
                    context,
                  ).textTheme.labelLarge?.copyWith(fontWeight: FontWeight.w800),
                ),
              ),
              Text(
                _dateLabel(comment.createdAt),
                style: Theme.of(context).textTheme.bodySmall?.copyWith(
                  color: AppTheme.onSurfaceVariant,
                ),
              ),
            ],
          ),
          const SizedBox(height: 6),
          Text(comment.text),
        ],
      ),
    );
  }
}

class _FeedImage extends StatelessWidget {
  const _FeedImage({required this.url, required this.isVideo});

  final String url;
  final bool isVideo;

  @override
  Widget build(BuildContext context) {
    return AspectRatio(
      aspectRatio: 16 / 9,
      child: Stack(
        fit: StackFit.expand,
        children: [
          Image.network(
            url,
            fit: BoxFit.cover,
            loadingBuilder: (context, child, progress) {
              if (progress == null) return child;
              return const _ImageLoading();
            },
            errorBuilder: (context, error, stackTrace) =>
                const _ImageFallback(),
          ),
          if (isVideo)
            const Center(
              child: Icon(
                Icons.play_circle_fill_rounded,
                color: Colors.white,
                size: 56,
              ),
            ),
        ],
      ),
    );
  }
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
  const _KindBadge({required this.kind});

  final NewsfeedItemKind kind;

  @override
  Widget build(BuildContext context) {
    final isBlog = kind == NewsfeedItemKind.blog;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
      decoration: BoxDecoration(
        color: (isBlog ? AppTheme.secondary : AppTheme.accentGreen).withValues(
          alpha: 0.12,
        ),
        borderRadius: BorderRadius.circular(999),
      ),
      child: Text(
        isBlog ? 'Blog' : 'Media',
        style: Theme.of(context).textTheme.labelSmall?.copyWith(
          color: isBlog ? AppTheme.secondary : AppTheme.accentGreen,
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
        borderRadius: BorderRadius.circular(8),
        border: Border.all(color: AppTheme.outlineVariant),
      ),
      child: const Column(
        children: [
          Icon(Icons.dynamic_feed_outlined, size: 40),
          SizedBox(height: 10),
          Text(
            'Chưa có bài đăng',
            style: TextStyle(fontWeight: FontWeight.w800),
          ),
          SizedBox(height: 4),
          Text(
            'Media đã duyệt và bài viết blog sẽ xuất hiện tại đây.',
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
