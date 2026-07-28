import 'package:connectivity_plus/connectivity_plus.dart';
import 'package:flutter/material.dart';
import 'package:flutter_animate/flutter_animate.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:iconsax_flutter/iconsax_flutter.dart';

import '../../../../app/providers.dart';
import '../../../../shared/theme/app_theme.dart';
import '../../../attendance/domain/entities/offline_attendance.dart';

class GuideDashboardPage extends ConsumerStatefulWidget {
  const GuideDashboardPage({super.key});

  @override
  ConsumerState<GuideDashboardPage> createState() => _GuideDashboardPageState();
}

class _GuideDashboardPageState extends ConsumerState<GuideDashboardPage> {
  List<AttendanceTour> _tours = const [];
  String? _selectedTourId;
  bool _loadingTours = true;
  String? _tourError;

  @override
  void initState() {
    super.initState();
    Future.microtask(_loadTours);
  }

  Future<void> _loadTours() async {
    final repository = ref.read(offlineAttendanceRepositoryProvider);
    setState(() {
      _loadingTours = true;
      _tourError = null;
    });
    try {
      final tours = await repository.refreshTours();
      if (!mounted) return;
      setState(() {
        _tours = tours;
        _selectedTourId = _tourOrFirst(_selectedTourId, tours);
      });
    } on Object catch (error) {
      final cachedTours = await repository.getCachedTours();
      if (!mounted) return;
      setState(() {
        _tours = cachedTours;
        _selectedTourId = _tourOrFirst(_selectedTourId, cachedTours);
        _tourError = cachedTours.isEmpty
            ? error.toString().replaceFirst('Exception: ', '')
            : 'Đang dùng danh sách tour đã lưu trên máy.';
      });
    } finally {
      if (mounted) {
        setState(() => _loadingTours = false);
      }
    }
  }

  String? get _activeTourId =>
      _selectedTourId ?? (_tours.isEmpty ? null : _tours.first.tourId);

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppTheme.surfaceLight,
      appBar: AppBar(
        title: const Text(
          'Bảng điều khiển Hướng dẫn viên',
          style: TextStyle(fontWeight: FontWeight.w700),
        ),
        elevation: 0,
        backgroundColor: AppTheme.surface,
        actions: [
          IconButton(icon: const Icon(Iconsax.notification), onPressed: () {}),
          IconButton(
            icon: const Icon(Iconsax.profile_circle),
            onPressed: () {},
          ),
          IconButton(
            icon: const Icon(Iconsax.logout),
            onPressed: () => _logout(context, ref),
          ),
        ],
      ),
      body: RefreshIndicator(
        onRefresh: _loadTours,
        child: SingleChildScrollView(
          physics: const AlwaysScrollableScrollPhysics(),
          padding: const EdgeInsets.all(16.0),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const Text(
                'Tour đang quản lý',
                style: TextStyle(fontSize: 18, fontWeight: FontWeight.bold),
              ),
              const SizedBox(height: 16),
              _buildTourSection(),
              const SizedBox(height: 24),
              const Text(
                'Công cụ nghiệp vụ',
                style: TextStyle(fontSize: 18, fontWeight: FontWeight.bold),
              ),
              const SizedBox(height: 16),
              GridView.count(
                shrinkWrap: true,
                physics: const NeverScrollableScrollPhysics(),
                crossAxisCount: 2,
                mainAxisSpacing: 16,
                crossAxisSpacing: 16,
                childAspectRatio: 1.2,
                children: [
                  _buildActionCard(
                    title: 'Điểm danh',
                    icon: Iconsax.user_tick,
                    gradient: LinearGradient(
                      colors: [Colors.blue.shade400, Colors.blue.shade700],
                      begin: Alignment.topLeft,
                      end: Alignment.bottomRight,
                    ),
                    onTap: () => _showAttendanceOptions(context),
                  ),
                  _buildActionCard(
                    title: 'Phát sóng Livestream',
                    icon: Iconsax.video_play,
                    gradient: LinearGradient(
                      colors: [Colors.red.shade400, Colors.pink.shade600],
                      begin: Alignment.topLeft,
                      end: Alignment.bottomRight,
                    ),
                    onTap: () =>
                        _openTourScopedRoute(context, '/livestream/setup'),
                  ),
                  _buildActionCard(
                    title: 'Ảnh chuyến đi',
                    icon: Iconsax.gallery,
                    gradient: LinearGradient(
                      colors: [Colors.indigo.shade400, Colors.cyan.shade600],
                      begin: Alignment.topLeft,
                      end: Alignment.bottomRight,
                    ),
                    onTap: () =>
                        _openTourScopedRoute(context, '/media/timeline'),
                  ),
                  _buildActionCard(
                    title: 'Quản lý lịch trình',
                    icon: Iconsax.map,
                    gradient: LinearGradient(
                      colors: [Colors.green.shade400, Colors.teal.shade600],
                      begin: Alignment.topLeft,
                      end: Alignment.bottomRight,
                    ),
                    onTap: () => context.push('/tracking'),
                  ),
                  _buildActionCard(
                    title: 'Báo cáo sự cố',
                    icon: Iconsax.warning_2,
                    gradient: LinearGradient(
                      colors: [
                        Colors.orange.shade400,
                        Colors.deepOrange.shade600,
                      ],
                      begin: Alignment.topLeft,
                      end: Alignment.bottomRight,
                    ),
                    onTap: () =>
                        _openTourScopedRoute(context, '/incident/list'),
                  ),
                ],
              ).animate().fadeIn(duration: 400.ms).slideY(begin: 0.1, end: 0),
            ],
          ),
        ),
      ),
    );
  }

  void _openTourScopedRoute(BuildContext context, String route) {
    final tourId = _activeTourId;
    if (tourId == null || tourId.isEmpty) {
      ScaffoldMessenger.of(context)
        ..hideCurrentSnackBar()
        ..showSnackBar(
          const SnackBar(content: Text('Chưa có tour đang quản lý.')),
        );
      return;
    }
    context.push('$route?tourId=$tourId');
  }

  Future<void> _showAttendanceOptions(BuildContext context) {
    final tourId = _activeTourId;
    return showModalBottomSheet<void>(
      context: context,
      showDragHandle: true,
      backgroundColor: AppTheme.surfaceLowest,
      builder: (sheetContext) => SafeArea(
        child: Padding(
          padding: const EdgeInsets.fromLTRB(16, 0, 16, 20),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Text(
                'Chọn kiểu điểm danh',
                style: Theme.of(
                  context,
                ).textTheme.titleLarge?.copyWith(fontWeight: FontWeight.w800),
              ),
              const SizedBox(height: 12),
              ListTile(
                leading: const Icon(Icons.face_retouching_natural_outlined),
                title: const Text('Khuôn mặt'),
                subtitle: const Text(
                  'Có mạng quét qua server, mất mạng tự dùng ONNX offline',
                ),
                onTap: () async {
                  Navigator.of(sheetContext).pop();
                  if (tourId == null || tourId.isEmpty) {
                    _showNoActiveTour(context);
                    return;
                  }
                  final connection = await Connectivity().checkConnectivity();
                  final isOnline = connection.any(
                    (result) => result != ConnectivityResult.none,
                  );
                  if (!context.mounted) return;
                  final route = isOnline
                      ? Uri(
                          path: '/face-attendance',
                          queryParameters: {'tourId': tourId},
                        ).toString()
                      : Uri(
                          path: '/attendance/offline',
                          queryParameters: {'mode': 'face', 'tourId': tourId},
                        ).toString();
                  context.push(route);
                },
              ),
              ListTile(
                leading: const Icon(Icons.fact_check_outlined),
                title: const Text('Thủ công'),
                subtitle: const Text(
                  'Xem danh sách học sinh và cập nhật trạng thái',
                ),
                onTap: () {
                  Navigator.of(sheetContext).pop();
                  if (tourId == null || tourId.isEmpty) {
                    _showNoActiveTour(context);
                    return;
                  }
                  context.push(
                    Uri(
                      path: '/attendance/offline',
                      queryParameters: {'mode': 'manual', 'tourId': tourId},
                    ).toString(),
                  );
                },
              ),
            ],
          ),
        ),
      ),
    );
  }

  void _showNoActiveTour(BuildContext context) {
    ScaffoldMessenger.of(context)
      ..hideCurrentSnackBar()
      ..showSnackBar(
        const SnackBar(content: Text('Chưa có tour đang hoạt động.')),
      );
  }

  Widget _buildTourSection() {
    if (_loadingTours) {
      return Container(
        height: 120,
        decoration: BoxDecoration(
          color: AppTheme.surface,
          borderRadius: BorderRadius.circular(8),
          border: Border.all(color: AppTheme.neutral200),
        ),
        child: const Center(child: CircularProgressIndicator()),
      );
    }
    if (_tours.isEmpty) {
      return Container(
        padding: const EdgeInsets.all(16),
        decoration: BoxDecoration(
          color: AppTheme.surface,
          borderRadius: BorderRadius.circular(8),
          border: Border.all(color: AppTheme.neutral200),
        ),
        child: Row(
          children: [
            const Icon(Icons.route_outlined, color: AppTheme.onSurfaceVariant),
            const SizedBox(width: 10),
            Expanded(child: Text(_tourError ?? 'Chưa có tour đang quản lý.')),
            IconButton(
              tooltip: 'Tải lại',
              onPressed: _loadTours,
              icon: const Icon(Icons.refresh_rounded),
            ),
          ],
        ),
      );
    }
    return Column(
      children: [
        for (final tour in _tours) ...[
          _buildTourCard(tour),
          const SizedBox(height: 10),
        ],
        if (_tourError != null)
          Align(
            alignment: Alignment.centerLeft,
            child: Text(
              _tourError!,
              style: const TextStyle(
                color: AppTheme.onSurfaceVariant,
                fontSize: 12,
              ),
            ),
          ),
      ],
    );
  }

  Widget _buildTourCard(AttendanceTour tour) {
    final selected = tour.tourId == _activeTourId;
    return Material(
      color: AppTheme.surface,
      borderRadius: BorderRadius.circular(8),
      child: InkWell(
        onTap: () => setState(() => _selectedTourId = tour.tourId),
        borderRadius: BorderRadius.circular(8),
        child: Container(
          padding: const EdgeInsets.all(16),
          decoration: BoxDecoration(
            borderRadius: BorderRadius.circular(8),
            border: Border.all(
              color: selected ? AppTheme.neutral950 : AppTheme.neutral200,
            ),
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 8,
                      vertical: 4,
                    ),
                    decoration: BoxDecoration(
                      color: AppTheme.neutral950,
                      borderRadius: BorderRadius.circular(999),
                    ),
                    child: Text(
                      tour.status,
                      style: const TextStyle(
                        color: Colors.white,
                        fontSize: 10,
                        fontWeight: FontWeight.bold,
                      ),
                    ),
                  ),
                  const Spacer(),
                  if (selected)
                    const Icon(Icons.check_circle, color: AppTheme.accentGreen),
                ],
              ),
              const SizedBox(height: 12),
              Text(
                tour.tourName,
                style: const TextStyle(
                  fontSize: 16,
                  fontWeight: FontWeight.bold,
                ),
              ),
              const SizedBox(height: 4),
              Text(
                [
                  if (tour.schoolName != null) tour.schoolName!,
                  if (tour.tourDate != null)
                    '${tour.tourDate!.day}/${tour.tourDate!.month}/${tour.tourDate!.year}',
                ].join(' - '),
              ),
              const SizedBox(height: 8),
              Row(
                children: [
                  const Icon(Icons.groups_outlined, size: 16),
                  const SizedBox(width: 6),
                  Text('${tour.rosterCount} học sinh'),
                ],
              ),
            ],
          ),
        ),
      ),
    );
  }

  Widget _buildActionCard({
    required String title,
    required IconData icon,
    required Gradient gradient,
    required VoidCallback onTap,
  }) {
    return Container(
      decoration: BoxDecoration(
        gradient: gradient,
        borderRadius: BorderRadius.circular(20),
        boxShadow: [
          BoxShadow(
            color: gradient.colors.last.withValues(alpha: 0.4),
            blurRadius: 12,
            offset: const Offset(0, 6),
          ),
        ],
      ),
      child: Material(
        color: Colors.transparent,
        child: InkWell(
          onTap: onTap,
          borderRadius: BorderRadius.circular(20),
          highlightColor: Colors.white.withValues(alpha: 0.2),
          splashColor: Colors.white.withValues(alpha: 0.2),
          child: Padding(
            padding: const EdgeInsets.all(16.0),
            child: Column(
              mainAxisAlignment: MainAxisAlignment.center,
              children: [
                Container(
                  padding: const EdgeInsets.all(12),
                  decoration: BoxDecoration(
                    color: Colors.white.withValues(alpha: 0.25),
                    shape: BoxShape.circle,
                  ),
                  child: Icon(icon, size: 32, color: Colors.white),
                ),
                const SizedBox(height: 12),
                Text(
                  title,
                  textAlign: TextAlign.center,
                  style: const TextStyle(
                    fontWeight: FontWeight.w700,
                    fontSize: 14,
                    color: Colors.white,
                    letterSpacing: 0,
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }

  Future<void> _logout(BuildContext context, WidgetRef ref) async {
    final success = await ref.read(authViewModelProvider.notifier).logout();
    if (context.mounted && success) {
      context.go('/login');
      return;
    }
    if (context.mounted) {
      final message = ref.read(authViewModelProvider).errorMessage;
      ScaffoldMessenger.of(context)
        ..hideCurrentSnackBar()
        ..showSnackBar(
          SnackBar(content: Text(message ?? 'Không thể đăng xuất.')),
        );
    }
  }
}

String? _tourOrFirst(String? tourId, List<AttendanceTour> tours) {
  if (tourId != null && tours.any((tour) => tour.tourId == tourId)) {
    return tourId;
  }
  return tours.isEmpty ? null : tours.first.tourId;
}
