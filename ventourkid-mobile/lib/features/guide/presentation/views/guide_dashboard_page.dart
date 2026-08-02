import 'package:flutter/material.dart';
import 'package:flutter_animate/flutter_animate.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:iconsax_flutter/iconsax_flutter.dart';

import '../../../../app/providers.dart';
import '../../../../shared/theme/app_theme.dart';
import '../../../../shared/widgets/app_back_leading.dart';
import '../../../attendance/domain/entities/offline_attendance.dart';
import '../../../livestream/data/models/livestream_setup_models.dart';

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
    Future.microtask(() async {
      await ref.read(notificationRealtimeProvider.notifier).start();
      await _loadTours();
    });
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

  AttendanceTour? get _activeTour {
    final tourId = _activeTourId;
    if (tourId == null || tourId.isEmpty) return null;
    for (final tour in _tours) {
      if (tour.tourId == tourId) return tour;
    }
    return null;
  }

  @override
  Widget build(BuildContext context) {
    final unreadNotifications = ref
        .watch(notificationRealtimeProvider)
        .unreadCount;

    return Scaffold(
      backgroundColor: AppTheme.surfaceLight,
      appBar: AppBar(
        leading: buildAppBackLeading(context),
        title: const Text(
          'Bảng điều khiển Hướng dẫn viên',
          style: TextStyle(fontWeight: FontWeight.w700),
        ),
        elevation: 0,
        backgroundColor: AppTheme.surface,
        actions: [
          IconButton(
            icon: Badge(
              isLabelVisible: unreadNotifications > 0,
              label: Text(
                unreadNotifications > 99 ? '99+' : '$unreadNotifications',
                style: const TextStyle(fontSize: 10),
              ),
              child: const Icon(Iconsax.notification),
            ),
            onPressed: () async {
              await context.push('/notifications');
            },
          ),
          IconButton(
            tooltip: 'Hồ sơ',
            icon: const Icon(Iconsax.profile_circle),
            onPressed: () => context.push('/profile'),
          ),
          IconButton(
            icon: const Icon(Iconsax.logout),
            onPressed: () => _logout(context, ref),
          ),
        ],
      ),
      body: RefreshIndicator(
        onRefresh: () async {
          await Future.wait([
            _loadTours(),
            ref.read(notificationRealtimeProvider.notifier).refreshUnread(),
          ]);
        },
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
                // Taller tiles so 2-line titles (e.g. livestream / face enroll)
                // do not overflow on compact phones.
                childAspectRatio: 1.05,
                children: [
                  _buildActionCard(
                    title: 'Điểm danh',
                    icon: Iconsax.user_tick,
                    gradient: LinearGradient(
                      colors: [Colors.blue.shade400, Colors.blue.shade700],
                      begin: Alignment.topLeft,
                      end: Alignment.bottomRight,
                    ),
                    onTap: () =>
                        _openTourScopedRoute(context, '/attendance/offline'),
                  ),
                  _buildActionCard(
                    title: 'Phát sóng Livestream',
                    icon: Iconsax.video_play,
                    gradient: LinearGradient(
                      colors: [Colors.red.shade400, Colors.pink.shade600],
                      begin: Alignment.topLeft,
                      end: Alignment.bottomRight,
                    ),
                    onTap: () => _openLivestream(context, ref),
                  ),
                  _buildActionCard(
                    title: 'Đăng ký khuôn mặt',
                    icon: Icons.face_retouching_natural_rounded,
                    gradient: LinearGradient(
                      colors: [Colors.purple.shade400, Colors.green.shade600],
                      begin: Alignment.topLeft,
                      end: Alignment.bottomRight,
                    ),
                    onTap: () => _openFaceEnroll(context, ref),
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
                    title: 'Newsfeed',
                    icon: Icons.newspaper_outlined,
                    gradient: LinearGradient(
                      colors: [Colors.teal.shade400, Colors.blueGrey.shade700],
                      begin: Alignment.topLeft,
                      end: Alignment.bottomRight,
                    ),
                    onTap: () => _openNewsfeed(context),
                  ),
                  _buildActionCard(
                    title: 'Trợ lý AI',
                    icon: Iconsax.message_question,
                    gradient: LinearGradient(
                      colors: [
                        Colors.purple.shade400,
                        Colors.deepPurple.shade700,
                      ],
                      begin: Alignment.topLeft,
                      end: Alignment.bottomRight,
                    ),
                    onTap: () => context.push('/ai-assistant'),
                  ),
                  _buildActionCard(
                    title: 'Quản lý lịch trình',
                    icon: Iconsax.map,
                    gradient: LinearGradient(
                      colors: [Colors.green.shade400, Colors.teal.shade600],
                      begin: Alignment.topLeft,
                      end: Alignment.bottomRight,
                    ),
                    onTap: () =>
                        _openTourScopedRoute(context, '/guide/itinerary'),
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
                  _buildActionCard(
                    title: 'Đóng tour',
                    icon: Icons.flag_outlined,
                    gradient: LinearGradient(
                      colors: [Colors.deepPurple.shade400, Colors.indigo.shade700],
                      begin: Alignment.topLeft,
                      end: Alignment.bottomRight,
                    ),
                    onTap: () => _openTourScopedRoute(context, '/closing'),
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

  Future<String> _mobileActorRole(WidgetRef ref) async {
    final role = await ref.read(routeGuardsProvider).userRole;
    return role == 'TEACHER' ? 'TEACHER' : 'TOUR_GUIDE';
  }

  Future<void> _openLivestream(BuildContext context, WidgetRef ref) async {
    final role = await _mobileActorRole(ref);
    if (!context.mounted) return;
    if (role == 'TEACHER') {
      await _openTeacherLivestream(context, ref);
      return;
    }
    _openTourScopedRoute(context, '/livestream/setup');
  }

  Future<void> _openTeacherLivestream(
    BuildContext context,
    WidgetRef ref,
  ) async {
    final tourId = _activeTourId;
    if (tourId == null || tourId.isEmpty) {
      _showMessage(context, 'Chưa có tour đang quản lý.');
      return;
    }
    try {
      final sessions = await ref
          .read(livestreamRepositoryProvider)
          .getActiveLivestreams(tourId: tourId);
      if (!context.mounted) return;
      if (sessions.isEmpty) {
        _showMessage(context, 'Tour này chưa có livestream đang phát.');
        return;
      }
      if (sessions.length == 1) {
        _openLivestreamSession(context, sessions.first);
        return;
      }
      final selected = await showModalBottomSheet<ParentActiveLivestream>(
        context: context,
        showDragHandle: true,
        builder: (sheetContext) => SafeArea(
          child: ListView.separated(
            shrinkWrap: true,
            itemCount: sessions.length,
            separatorBuilder: (context, index) => const Divider(height: 1),
            itemBuilder: (_, index) {
              final session = sessions[index];
              return ListTile(
                leading: const Icon(Iconsax.video_play),
                title: Text(session.title ?? session.tourName),
                subtitle: Text(session.subtitle),
                onTap: () => Navigator.of(sheetContext).pop(session),
              );
            },
          ),
        ),
      );
      if (!context.mounted || selected == null) return;
      _openLivestreamSession(context, selected);
    } on Object catch (_) {
      if (context.mounted) {
        _showMessage(context, 'Không thể tải livestream đang phát.');
      }
    }
  }

  void _openLivestreamSession(
    BuildContext context,
    ParentActiveLivestream session,
  ) {
    context.push(
      '/livestream/watch',
      extra: {
        'tourId': session.tourId,
        'sessionId': session.sessionId,
        'title': session.title ?? session.tourName,
        'viewerRole': 'TEACHER',
        'viewerName': 'Giáo viên',
      },
    );
  }

  Future<void> _openFaceEnroll(BuildContext context, WidgetRef ref) async {
    final tour = _activeTour;
    if (tour == null || tour.tourId.isEmpty) {
      _showMessage(context, 'Chưa có tour đang quản lý.');
      return;
    }
    try {
      final students = await ref
          .read(offlineAttendanceRepositoryProvider)
          .refreshStudents(tour.tourId);
      if (!context.mounted) return;
      if (students.isEmpty) {
        _showMessage(context, 'Tour này chưa có danh sách học sinh.');
        return;
      }
      final selected = await showModalBottomSheet<AttendanceStudent>(
        context: context,
        showDragHandle: true,
        builder: (sheetContext) => SafeArea(
          child: ListView.separated(
            shrinkWrap: true,
            itemCount: students.length,
            separatorBuilder: (context, index) => const Divider(height: 1),
            itemBuilder: (_, index) {
              final student = students[index];
              return ListTile(
                leading: const Icon(Icons.face_retouching_natural_rounded),
                title: Text(student.fullName),
                subtitle: Text(student.className ?? 'Học sinh trong tour'),
                onTap: () => Navigator.of(sheetContext).pop(student),
              );
            },
          ),
        ),
      );
      if (!context.mounted || selected == null) return;
      _openFaceEnrollForStudent(context, tour, selected);
    } on Object catch (_) {
      if (context.mounted) {
        _showMessage(context, 'Không thể tải danh sách học sinh.');
      }
    }
  }

  void _openFaceEnrollForStudent(
    BuildContext context,
    AttendanceTour tour,
    AttendanceStudent student,
  ) {
    context.push(
      '/face-enroll',
      extra: {
        'studentId': student.rosterStudentId,
        'schoolId': tour.schoolId ?? '',
        'operationPlanId': tour.tourId,
        'studentName': student.fullName,
      },
    );
  }

  void _openNewsfeed(BuildContext context) {
    final tourId = _activeTourId;
    if (tourId == null || tourId.isEmpty) {
      ScaffoldMessenger.of(context)
        ..hideCurrentSnackBar()
        ..showSnackBar(
          const SnackBar(content: Text('Chưa có tour đang quản lý.')),
        );
      return;
    }
    final uri = Uri(
      path: '/newsfeed',
      queryParameters: {
        'tourId': tourId,
        'title': 'Newsfeed tour guide',
        'actor': 'Tour guide',
      },
    );
    context.push(uri.toString());
  }

  void _showMessage(BuildContext context, String message) {
    ScaffoldMessenger.of(context)
      ..hideCurrentSnackBar()
      ..showSnackBar(SnackBar(content: Text(message)));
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
            padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 14),
            child: Column(
              mainAxisAlignment: MainAxisAlignment.center,
              children: [
                Container(
                  padding: const EdgeInsets.all(10),
                  decoration: BoxDecoration(
                    color: Colors.white.withValues(alpha: 0.25),
                    shape: BoxShape.circle,
                  ),
                  child: Icon(icon, size: 28, color: Colors.white),
                ),
                const SizedBox(height: 10),
                Flexible(
                  child: Text(
                    title,
                    textAlign: TextAlign.center,
                    maxLines: 2,
                    overflow: TextOverflow.ellipsis,
                    style: const TextStyle(
                      fontWeight: FontWeight.w700,
                      fontSize: 13,
                      height: 1.2,
                      color: Colors.white,
                      letterSpacing: 0,
                    ),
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
    await ref.read(pushNotificationServiceProvider).clearTokenOnLogout();
    await ref.read(notificationRealtimeProvider.notifier).stop();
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
