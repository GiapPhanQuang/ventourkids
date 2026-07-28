import 'dart:io';

import 'package:file_picker/file_picker.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:image_picker/image_picker.dart';

import '../../../../app/providers.dart';
import '../../../../shared/theme/app_theme.dart';
import '../../domain/entities/tour_media_item.dart';
import '../widgets/media_activity_panel.dart';

class MediaTimelinePage extends ConsumerStatefulWidget {
  const MediaTimelinePage({super.key, required this.tourId});

  final String tourId;

  @override
  ConsumerState<MediaTimelinePage> createState() => _MediaTimelinePageState();
}

class _MediaTimelinePageState extends ConsumerState<MediaTimelinePage> {
  static const _filters = ['ALL', 'MY_CHILD', 'PHOTOS', 'VIDEOS'];
  static const _allowedMediaExtensions = [
    'jpg',
    'jpeg',
    'png',
    'webp',
    'mp4',
    'mov',
    'webm',
  ];
  final _picker = ImagePicker();
  final _studentNameController = TextEditingController();
  final _captionController = TextEditingController();
  String _filter = 'ALL';
  late Future<List<TourMediaItem>> _future;
  bool _uploading = false;
  _SelectedMediaFile? _selectedFile;

  String get _studentFilterName => _studentNameController.text.trim();

  @override
  void initState() {
    super.initState();
    _future = _load();
  }

  @override
  void dispose() {
    _studentNameController.dispose();
    _captionController.dispose();
    super.dispose();
  }

  Future<List<TourMediaItem>> _load() {
    if (_filter == 'MY_CHILD' && _studentFilterName.isEmpty) {
      return Future.value(const []);
    }
    return ref
        .read(mediaRemoteDataSourceProvider)
        .getTimeline(
          tourId: widget.tourId,
          filter: _filter,
          studentName: _filter == 'MY_CHILD' ? _studentFilterName : null,
        );
  }

  void _reload() {
    setState(() {
      _future = _load();
    });
  }

  Future<void> _pickGallery() async {
    final result = await FilePicker.pickFiles(
      type: FileType.custom,
      allowedExtensions: _allowedMediaExtensions,
      allowMultiple: false,
    );
    final file = result?.files.single;
    if (file == null) return;
    if (file.path == null || file.path!.isEmpty) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Không thể đọc tệp media đã chọn.')),
      );
      return;
    }
    _selectFile(
      _SelectedMediaFile(
        path: file.path!,
        name: file.name,
        isVideo: _isVideoName(file.name),
      ),
    );
  }

  Future<void> _pickCamera() async {
    final file = await _picker.pickImage(
      source: ImageSource.camera,
      imageQuality: 88,
      maxWidth: 1600,
    );
    _selectXFile(file, isVideo: false);
  }

  Future<void> _recordVideo() async {
    final file = await _picker.pickVideo(
      source: ImageSource.camera,
      maxDuration: const Duration(minutes: 2),
    );
    _selectXFile(file, isVideo: true);
  }

  void _selectXFile(XFile? file, {required bool isVideo}) {
    if (file == null) return;
    _selectFile(
      _SelectedMediaFile(
        path: file.path,
        name: file.name.isNotEmpty ? file.name : _filenameFromPath(file.path),
        isVideo: isVideo,
      ),
    );
  }

  void _selectFile(_SelectedMediaFile file) {
    setState(() => _selectedFile = file);
  }

  String _filenameFromPath(String path) {
    final segments = File(path).uri.pathSegments;
    return segments.isEmpty ? 'media-upload' : segments.last;
  }

  bool _isVideoName(String name) {
    final lower = name.toLowerCase();
    return lower.endsWith('.mp4') ||
        lower.endsWith('.mov') ||
        lower.endsWith('.webm');
  }

  Future<void> _uploadSelectedFile() async {
    final file = _selectedFile;
    if (file == null) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Vui lòng chọn media trước khi tải lên.')),
      );
      return;
    }
    setState(() => _uploading = true);
    try {
      await ref
          .read(mediaRemoteDataSourceProvider)
          .upload(
            tourId: widget.tourId,
            path: file.path,
            filename: file.name,
            caption: _captionController.text.trim(),
          );
      if (!mounted) return;
      setState(() {
        _selectedFile = null;
        _captionController.clear();
      });
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text(
            'Đã tải media lên. Media đang chờ duyệt và xử lý theo chính sách.',
          ),
        ),
      );
      _reload();
    } catch (_) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text('Không thể tải media lên. Vui lòng thử lại.'),
        ),
      );
    } finally {
      if (mounted) setState(() => _uploading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return DefaultTabController(
      length: 2,
      child: Scaffold(
        backgroundColor: AppTheme.surfaceLight,
        appBar: AppBar(
          title: const Text('Thư viện ảnh chuyến đi'),
          leading: IconButton(
            icon: const Icon(Icons.arrow_back_rounded),
            onPressed: () => context.pop(),
          ),
          actions: [
            IconButton(
              tooltip: 'Làm mới',
              onPressed: _reload,
              icon: const Icon(Icons.refresh_rounded),
            ),
          ],
          bottom: const TabBar(
            tabs: [
              Tab(icon: Icon(Icons.photo_library_outlined), text: 'Thu vien'),
              Tab(icon: Icon(Icons.route_outlined), text: 'Di chuyen'),
            ],
          ),
        ),
        body: SafeArea(
          child: Center(
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 760),
              child: TabBarView(
                children: [
                  Column(
                    children: [
                      _Toolbar(
                        filters: _filters,
                        selected: _filter,
                        studentNameController: _studentNameController,
                        captionController: _captionController,
                        selectedFile: _selectedFile,
                        uploading: _uploading,
                        onFilterChanged: (value) {
                          setState(() => _filter = value);
                          _reload();
                        },
                        onStudentChanged: _reload,
                        onPickGallery: _pickGallery,
                        onPickCamera: _pickCamera,
                        onRecordVideo: _recordVideo,
                        onClearSelectedFile: () =>
                            setState(() => _selectedFile = null),
                        onUpload: _uploadSelectedFile,
                      ),
                      Expanded(
                        child: FutureBuilder<List<TourMediaItem>>(
                          future: _future,
                          builder: (context, snapshot) {
                            if (snapshot.connectionState ==
                                ConnectionState.waiting) {
                              return const Center(
                                child: CircularProgressIndicator(),
                              );
                            }
                            final items = snapshot.data ?? const [];
                            if (items.isEmpty) {
                              return Center(
                                child: Padding(
                                  padding: const EdgeInsets.all(24),
                                  child: Text(
                                    _filter == 'MY_CHILD' &&
                                            _studentFilterName.isEmpty
                                        ? 'Nhập tên học sinh để tìm ảnh đã được InsightFace nhận diện.'
                                        : 'Chưa có ảnh đã duyệt trong chuyến đi này.',
                                    textAlign: TextAlign.center,
                                  ),
                                ),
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
                  MediaActivityPanel(tourId: widget.tourId),
                ],
              ),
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
    required this.studentNameController,
    required this.captionController,
    required this.selectedFile,
    required this.uploading,
    required this.onFilterChanged,
    required this.onStudentChanged,
    required this.onPickGallery,
    required this.onPickCamera,
    required this.onRecordVideo,
    required this.onClearSelectedFile,
    required this.onUpload,
  });

  final List<String> filters;
  final String selected;
  final TextEditingController studentNameController;
  final TextEditingController captionController;
  final _SelectedMediaFile? selectedFile;
  final bool uploading;
  final ValueChanged<String> onFilterChanged;
  final VoidCallback onStudentChanged;
  final VoidCallback onPickGallery;
  final VoidCallback onPickCamera;
  final VoidCallback onRecordVideo;
  final VoidCallback onClearSelectedFile;
  final VoidCallback onUpload;

  String _filterLabel(String filter) => switch (filter) {
    'ALL' => 'Tất cả',
    'MY_CHILD' => 'Con của tôi',
    'PHOTOS' => 'Ảnh',
    'VIDEOS' => 'Video',
    _ => filter,
  };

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
                      label: Text(_filterLabel(filter)),
                    ),
                  )
                  .toList(),
              selected: {selected},
              onSelectionChanged: (values) => onFilterChanged(values.first),
            ),
            if (selected == 'MY_CHILD') ...[
              const SizedBox(height: 10),
              TextField(
                controller: studentNameController,
                decoration: const InputDecoration(
                  labelText: 'Tên học sinh',
                  helperText:
                      'Tìm theo tên học sinh trong kết quả InsightFace.',
                  prefixIcon: Icon(Icons.face_retouching_natural_outlined),
                  suffixIcon: Icon(Icons.search_rounded),
                ),
                onSubmitted: (_) => onStudentChanged(),
              ),
            ],
            const SizedBox(height: 10),
            TextField(
              controller: captionController,
              decoration: const InputDecoration(
                labelText: 'Chú thích media',
                prefixIcon: Icon(Icons.notes_rounded),
              ),
            ),
            const SizedBox(height: 10),
            if (selectedFile != null) ...[
              _SelectedMediaPreview(
                file: selectedFile!,
                onClear: uploading ? null : onClearSelectedFile,
              ),
              const SizedBox(height: 10),
            ],
            Row(
              children: [
                Expanded(
                  child: OutlinedButton.icon(
                    onPressed: uploading ? null : onPickGallery,
                    icon: const Icon(Icons.photo_library_outlined),
                    label: const Text('Thư viện'),
                  ),
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: FilledButton.icon(
                    onPressed: uploading ? null : onPickCamera,
                    icon: const Icon(Icons.photo_camera_outlined),
                    label: const Text('Chụp ảnh'),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 8),
            SizedBox(
              width: double.infinity,
              child: OutlinedButton.icon(
                onPressed: uploading ? null : onRecordVideo,
                icon: const Icon(Icons.videocam_outlined),
                label: const Text('Quay video'),
              ),
            ),
            const SizedBox(height: 10),
            SizedBox(
              width: double.infinity,
              child: FilledButton.icon(
                onPressed: uploading || selectedFile == null ? null : onUpload,
                icon: uploading
                    ? const SizedBox.square(
                        dimension: 18,
                        child: CircularProgressIndicator(strokeWidth: 2),
                      )
                    : const Icon(Icons.cloud_upload_outlined),
                label: Text(
                  uploading
                      ? 'Đang tải media...'
                      : 'Tải media lên để chờ duyệt',
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _SelectedMediaFile {
  const _SelectedMediaFile({
    required this.path,
    required this.name,
    required this.isVideo,
  });

  final String path;
  final String name;
  final bool isVideo;
}

class _SelectedMediaPreview extends StatelessWidget {
  const _SelectedMediaPreview({required this.file, required this.onClear});

  final _SelectedMediaFile file;
  final VoidCallback? onClear;

  @override
  Widget build(BuildContext context) {
    return ClipRRect(
      borderRadius: BorderRadius.circular(8),
      child: Stack(
        children: [
          AspectRatio(
            aspectRatio: 16 / 9,
            child: file.isVideo
                ? ColoredBox(
                    color: Colors.black12,
                    child: Center(
                      child: Padding(
                        padding: const EdgeInsets.all(16),
                        child: Column(
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            const Icon(
                              Icons.play_circle_outline_rounded,
                              size: 48,
                            ),
                            const SizedBox(height: 8),
                            Text(
                              file.name,
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              textAlign: TextAlign.center,
                            ),
                          ],
                        ),
                      ),
                    ),
                  )
                : Image.file(
                    File(file.path),
                    fit: BoxFit.cover,
                    errorBuilder: (context, error, stackTrace) =>
                        const ColoredBox(
                          color: Colors.black12,
                          child: Center(
                            child: Icon(Icons.broken_image_outlined),
                          ),
                        ),
                  ),
          ),
          Positioned(
            right: 8,
            top: 8,
            child: IconButton.filledTonal(
              tooltip: 'Bỏ media đã chọn',
              onPressed: onClear,
              icon: const Icon(Icons.close_rounded),
            ),
          ),
        ],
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
                      errorBuilder: (context, error, stackTrace) =>
                          const ColoredBox(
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
                        : item.mediaType == 'VIDEO'
                        ? 'Video chuyến đi'
                        : 'Ảnh chuyến đi',
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: Theme.of(context).textTheme.labelLarge,
                  ),
                  const SizedBox(height: 4),
                  Text(
                    bestMatch == null
                        ? _faceStatusLabel(item.faceProcessingStatus)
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

  String _faceStatusLabel(String status) => switch (status) {
    'PROCESSING' => 'Đang phân loại khuôn mặt',
    'COMPLETED' => 'Đã phân loại khuôn mặt',
    'FAILED' => 'Không phân loại được khuôn mặt',
    _ => 'Chưa yêu cầu phân loại',
  };
}
