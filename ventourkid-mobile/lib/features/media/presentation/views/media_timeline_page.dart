import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:image_picker/image_picker.dart';

import '../../../../app/providers.dart';
import '../../../../shared/theme/app_theme.dart';
import '../../domain/entities/tour_media_item.dart';

class MediaTimelinePage extends ConsumerStatefulWidget {
  const MediaTimelinePage({super.key, required this.tourId});

  final String tourId;

  @override
  ConsumerState<MediaTimelinePage> createState() => _MediaTimelinePageState();
}

class _MediaTimelinePageState extends ConsumerState<MediaTimelinePage> {
  static const _filters = ['ALL', 'MY_CHILD', 'PHOTOS', 'VIDEOS'];
  final _picker = ImagePicker();
  final _studentIdController = TextEditingController();
  final _captionController = TextEditingController();
  String _filter = 'ALL';
  late Future<List<TourMediaItem>> _future;
  bool _uploading = false;

  @override
  void initState() {
    super.initState();
    _future = _load();
  }

  @override
  void dispose() {
    _studentIdController.dispose();
    _captionController.dispose();
    super.dispose();
  }

  Future<List<TourMediaItem>> _load() {
    return ref.read(mediaRemoteDataSourceProvider).getTimeline(
          tourId: widget.tourId,
          filter: _filter,
          studentId: _filter == 'MY_CHILD' ? _studentIdController.text : null,
        );
  }

  void _reload() {
    setState(() {
      _future = _load();
    });
  }

  Future<void> _pickGalleryAndUpload() async {
    final file = await _picker.pickMedia();
    await _uploadPickedFile(file);
  }

  Future<void> _pickCameraAndUpload() async {
    final file = await _picker.pickImage(source: ImageSource.camera);
    await _uploadPickedFile(file);
  }

  Future<void> _uploadPickedFile(XFile? file) async {
    if (file == null) return;
    setState(() => _uploading = true);
    try {
      await ref.read(mediaRemoteDataSourceProvider).upload(
            tourId: widget.tourId,
            path: file.path,
            caption: _captionController.text,
          );
      if (!mounted) return;
      _captionController.clear();
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Media uploaded for review.')),
      );
      _reload();
    } catch (_) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Cannot upload media.')),
      );
    } finally {
      if (mounted) setState(() => _uploading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppTheme.surfaceLight,
      appBar: AppBar(
        title: const Text('Media Timeline'),
        leading: IconButton(
          icon: const Icon(Icons.arrow_back_rounded),
          onPressed: () => context.pop(),
        ),
        actions: [
          IconButton(
            tooltip: 'Refresh',
            onPressed: _reload,
            icon: const Icon(Icons.refresh_rounded),
          ),
        ],
      ),
      body: SafeArea(
        child: Center(
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 760),
            child: Column(
              children: [
                _Toolbar(
                  filters: _filters,
                  selected: _filter,
                  studentIdController: _studentIdController,
                  captionController: _captionController,
                  uploading: _uploading,
                  onFilterChanged: (value) {
                    setState(() => _filter = value);
                    _reload();
                  },
                  onStudentChanged: _reload,
                  onPickGallery: _pickGalleryAndUpload,
                  onPickCamera: _pickCameraAndUpload,
                ),
                Expanded(
                  child: FutureBuilder<List<TourMediaItem>>(
                    future: _future,
                    builder: (context, snapshot) {
                      if (snapshot.connectionState == ConnectionState.waiting) {
                        return const Center(child: CircularProgressIndicator());
                      }
                      final items = snapshot.data ?? const [];
                      if (items.isEmpty) {
                        return const Center(
                          child: Text('No approved media available.'),
                        );
                      }
                      return RefreshIndicator(
                        onRefresh: () async => _reload(),
                        child: GridView.builder(
                          padding: const EdgeInsets.all(16),
                          gridDelegate:
                              const SliverGridDelegateWithMaxCrossAxisExtent(
                            maxCrossAxisExtent: 240,
                            mainAxisSpacing: 12,
                            crossAxisSpacing: 12,
                            childAspectRatio: 0.78,
                          ),
                          itemCount: items.length,
                          itemBuilder: (context, index) =>
                              _MediaTile(item: items[index]),
                        ),
                      );
                    },
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class _Toolbar extends StatelessWidget {
  const _Toolbar({
    required this.filters,
    required this.selected,
    required this.studentIdController,
    required this.captionController,
    required this.uploading,
    required this.onFilterChanged,
    required this.onStudentChanged,
    required this.onPickGallery,
    required this.onPickCamera,
  });

  final List<String> filters;
  final String selected;
  final TextEditingController studentIdController;
  final TextEditingController captionController;
  final bool uploading;
  final ValueChanged<String> onFilterChanged;
  final VoidCallback onStudentChanged;
  final VoidCallback onPickGallery;
  final VoidCallback onPickCamera;

  @override
  Widget build(BuildContext context) {
    return Material(
      color: AppTheme.surfaceLowest,
      elevation: 1,
      child: Padding(
        padding: const EdgeInsets.fromLTRB(16, 12, 16, 12),
        child: Column(
          children: [
            SegmentedButton<String>(
              segments: filters
                  .map(
                    (filter) => ButtonSegment<String>(
                      value: filter,
                      label: Text(filter.replaceAll('_', ' ')),
                    ),
                  )
                  .toList(),
              selected: {selected},
              onSelectionChanged: (values) => onFilterChanged(values.first),
            ),
            if (selected == 'MY_CHILD') ...[
              const SizedBox(height: 10),
              TextField(
                controller: studentIdController,
                decoration: const InputDecoration(
                  labelText: 'Student ID',
                  prefixIcon: Icon(Icons.face_retouching_natural_outlined),
                ),
                onSubmitted: (_) => onStudentChanged(),
              ),
            ],
            const SizedBox(height: 10),
            TextField(
              controller: captionController,
              decoration: const InputDecoration(
                labelText: 'Caption',
                prefixIcon: Icon(Icons.notes_rounded),
              ),
            ),
            const SizedBox(height: 10),
            Row(
              children: [
                Expanded(
                  child: OutlinedButton.icon(
                    onPressed: uploading ? null : onPickGallery,
                    icon: const Icon(Icons.photo_library_outlined),
                    label: const Text('Gallery'),
                  ),
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: FilledButton.icon(
                    onPressed: uploading ? null : onPickCamera,
                    icon: const Icon(Icons.photo_camera_outlined),
                    label: const Text('Camera'),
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

class _MediaTile extends StatelessWidget {
  const _MediaTile({required this.item});

  final TourMediaItem item;

  @override
  Widget build(BuildContext context) {
    final bestMatch = item.faceMatches.isEmpty ? null : item.faceMatches.first;
    return ClipRRect(
      borderRadius: BorderRadius.circular(8),
      child: DecoratedBox(
        decoration: BoxDecoration(
          color: AppTheme.surfaceLowest,
          border: Border.all(color: AppTheme.outlineVariant),
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Expanded(
              child: item.mediaType == 'VIDEO'
                  ? const ColoredBox(
                      color: Colors.black12,
                      child: Icon(Icons.play_circle_outline_rounded, size: 48),
                    )
                  : Image.network(
                      item.fileUrl,
                      fit: BoxFit.cover,
                      errorBuilder: (_, __, ___) => const ColoredBox(
                        color: Colors.black12,
                        child: Icon(Icons.broken_image_outlined),
                      ),
                    ),
            ),
            Padding(
              padding: const EdgeInsets.all(10),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    item.caption?.isNotEmpty == true
                        ? item.caption!
                        : item.mediaType,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: Theme.of(context).textTheme.labelLarge,
                  ),
                  const SizedBox(height: 4),
                  Text(
                    bestMatch == null
                        ? item.faceProcessingStatus
                        : '${bestMatch.studentDisplayName ?? bestMatch.studentId} ${(bestMatch.confidence * 100).round()}%',
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: Theme.of(context).textTheme.bodySmall?.copyWith(
                          color: AppTheme.onSurfaceVariant,
                        ),
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}
