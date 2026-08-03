import 'package:flutter/material.dart';
import 'package:flutter_animate/flutter_animate.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:iconsax_flutter/iconsax_flutter.dart';

import '../../../../app/providers.dart';
import '../../../../shared/i18n/language_switcher.dart';
import '../../../../shared/theme/app_theme.dart';
import '../../../../shared/widgets/app_back_leading.dart';
import '../../../attendance/domain/entities/offline_attendance.dart';

enum GuideDashboardRole { guide, teacher }

class GuideDashboardPage extends ConsumerStatefulWidget {
  const GuideDashboardPage({super.key, this.role = GuideDashboardRole.guide});

  final GuideDashboardRole role;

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

  bool get _isTeacher => widget.role == GuideDashboardRole.teacher;

  String get _dashboardTitle => _isTeacher
      ? 'Bảng điều khiển Giáo viên'
      : 'Bảng điều khiển Hướng dẫn viên';

  String get _newsfeedTitle =>
      _isTeacher ? 'Newsfeed giáo viên' : 'Newsfeed tour guide';

  String get _newsfeedActor => _isTeacher ? 'Giáo viên' : 'Tour guide';

  String get _tourSectionTitle =>
      _isTeacher ? 'Tour được phân công' : 'Tour đang quản lý';

  String get _noTourMessage => _isTeacher
      ? 'Chưa có tour được phân công.'
      : 'Chưa có tour đang quản lý.';

  @override
  Widget build(BuildContext context) {
    final unreadNotifications = ref
        .watch(notificationRealtimeProvider)
        .unreadCount;

    return Scaffold(
      backgroundColor: AppTheme.surfaceLight,
      appBar: AppBar(
        leading: buildAppBackLeading(context),
        title: Text(_dashboardTitle),
        actions: [
          const Padding(
            padding: EdgeInsets.only(right: 4),
            child: LanguageSwitcher(),
          ),
          IconButton(
            tooltip: 'Thông báo',
            icon: Badge(
              isLabelVisible: unreadNotifications > 0,
              backgroundColor: AppTheme.accentOrange,
              label: Text(
                unreadNotifications > 99 ? '99+' : '$unreadNotifications',
                style: const TextStyle(fontSize: 10, fontWeight: FontWeight.w700),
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
            tooltip: 'Đăng xuất',
            icon: const Icon(Iconsax.logout),
            onPressed: () => _logout(context, ref),
          ),
        ],
      ),
      body: RefreshIndicator(
        color: AppTheme.primary,
        onRefresh: () async {
          await Future.wait([
            _loadTours(),
            ref.read(notificationRealtimeProvider.notifier).refreshUnread(),
          ]);
        },
        child: SingleChildScrollView(
          physics: const AlwaysScrollableScrollPhysics(),
          padding: const EdgeInsets.fromLTRB(16, 20, 16, 28),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                _tourSectionTitle,
                style: Theme.of(context).textTheme.titleLarge,
              ),
              const SizedBox(height: 12),
              _buildTourSection(),
              const SizedBox(height: 28),
              Text(
                'Công cụ nghiệp vụ',
                style: Theme.of(context).textTheme.titleLarge,
              ),
              const SizedBox(height: 6),
              Text(
                'Chạm để mở thao tác theo tour đang chọn.',
                style: Theme.of(context).textTheme.bodySmall?.copyWith(
                  color: AppTheme.onSurfaceVariant,
                ),
              ),
              const SizedBox(height: 14),
              GridView.count(
                shrinkWrap: true,
                physics: const NeverScrollableScrollPhysics(),
                crossAxisCount: 2,
                mainAxisSpacing: 12,
                crossAxisSpacing: 12,
                childAspectRatio: 1.08,
                children: [
                  _buildActionCard(
                    title: 'Đăng ký khuôn mặt',
                    icon: Icons.face_retouching_natural_rounded,
                    tone: _ActionTone.primary,
                    onTap: () => _openFaceEnroll(context, ref),
                  ),
                  _buildActionCard(
                    title: 'Ảnh chuyến đi',
                    icon: Iconsax.gallery,
                    tone: _ActionTone.secondary,
                    onTap: () =>
                        _openTourScopedRoute(context, '/media/timeline'),
                  ),
                  _buildActionCard(
                    title: 'Newsfeed',
                    icon: Icons.newspaper_outlined,
                    tone: _ActionTone.cta,
                    onTap: () => _openNewsfeed(context),
                  ),
                  _buildActionCard(
                    title: 'Trợ lý AI',
                    icon: Iconsax.message_question,
                    tone: _ActionTone.soft,
                    onTap: () => context.push('/ai-assistant'),
                  ),
                  _buildActionCard(
                    title: 'Quản lý lịch trình',
                    icon: Iconsax.map,
                    tone: _ActionTone.primary,
                    onTap: () =>
                        _openTourScopedRoute(context, '/guide/itinerary'),
                  ),
                  _buildActionCard(
                    title: 'Báo cáo sự cố',
                    icon: Iconsax.warning_2,
                    tone: _ActionTone.alert,
                    onTap: () =>
                        _openTourScopedRoute(context, '/incident/list'),
                  ),
                  _buildActionCard(
                    title: 'Đóng tour',
                    icon: Icons.flag_outlined,
                    tone: _ActionTone.cta,
                    onTap: () => _openTourScopedRoute(context, '/closing'),
                  ),
                ],
              ).animate().fadeIn(duration: 280.ms).slideY(begin: 0.06, end: 0),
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
        ..showSnackBar(SnackBar(content: Text(_noTourMessage)));
      return;
    }
    context.push('$route?tourId=$tourId');
  }

  Future<void> _openFaceEnroll(BuildContext context, WidgetRef ref) async {
    final tour = _activeTour;
    if (tour == null || tour.tourId.isEmpty) {
      _showMessage(context, _noTourMessage);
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
        ..showSnackBar(SnackBar(content: Text(_noTourMessage)));
      return;
    }
    final uri = Uri(
      path: '/newsfeed',
      queryParameters: {
        'tourId': tourId,
        'title': _newsfeedTitle,
        'actor': _newsfeedActor,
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
          borderRadius: BorderRadius.circular(AppTheme.radiusMd),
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
          borderRadius: BorderRadius.circular(AppTheme.radiusMd),
          border: Border.all(color: AppTheme.neutral200),
          boxShadow: AppTheme.shadowSm,
        ),
        child: Row(
          children: [
            Container(
              width: 44,
              height: 44,
              decoration: BoxDecoration(
                color: AppTheme.primarySoft,
                borderRadius: BorderRadius.circular(AppTheme.radiusSm),
              ),
              child: const Icon(
                Icons.route_outlined,
                color: AppTheme.primary,
              ),
            ),
            const SizedBox(width: 12),
            Expanded(child: Text(_tourError ?? _noTourMessage)),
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
      borderRadius: BorderRadius.circular(AppTheme.radiusMd),
      child: InkWell(
        onTap: () => setState(() => _selectedTourId = tour.tourId),
        borderRadius: BorderRadius.circular(AppTheme.radiusMd),
        child: AnimatedContainer(
          duration: AppTheme.motionNormal,
          padding: const EdgeInsets.all(16),
          decoration: BoxDecoration(
            borderRadius: BorderRadius.circular(AppTheme.radiusMd),
            border: Border.all(
              color: selected ? AppTheme.primary : AppTheme.neutral200,
              width: selected ? 2 : 1,
            ),
            boxShadow: selected ? AppTheme.shadowMd : AppTheme.shadowSm,
            color: selected ? AppTheme.primarySoft.withValues(alpha: 0.45) : null,
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 10,
                      vertical: 5,
                    ),
                    decoration: BoxDecoration(
                      color: selected ? AppTheme.primary : AppTheme.ink,
                      borderRadius: BorderRadius.circular(AppTheme.radiusPill),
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
                    const Icon(Icons.check_circle, color: AppTheme.primary),
                ],
              ),
              const SizedBox(height: 12),
              Text(
                tour.tourName,
                style: const TextStyle(
                  fontSize: 16,
                  fontWeight: FontWeight.bold,
                  color: AppTheme.ink,
                ),
              ),
              const SizedBox(height: 4),
              Text(
                [
                  if (tour.schoolName != null) tour.schoolName!,
                  if (tour.tourDate != null)
                    '${tour.tourDate!.day}/${tour.tourDate!.month}/${tour.tourDate!.year}',
                ].join(' · '),
                style: const TextStyle(color: AppTheme.onSurfaceVariant),
              ),
              const SizedBox(height: 8),
              Row(
                children: [
                  const Icon(
                    Icons.groups_outlined,
                    size: 16,
                    color: AppTheme.primary,
                  ),
                  const SizedBox(width: 6),
                  Text(
                    '${tour.rosterCount} học sinh',
                    style: const TextStyle(
                      color: AppTheme.onSurfaceVariant,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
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
    required _ActionTone tone,
    required VoidCallback onTap,
  }) {
    final colors = switch (tone) {
      _ActionTone.primary => const [AppTheme.primary, AppTheme.primaryLight],
      _ActionTone.secondary => const [Color(0xFF1D4ED8), AppTheme.primaryLight],
      _ActionTone.cta => const [AppTheme.cta, Color(0xFFFB923C)],
      _ActionTone.soft => const [Color(0xFF1E40AF), AppTheme.primary],
      _ActionTone.alert => const [Color(0xFFEA580C), AppTheme.cta],
    };

    return Material(
      color: Colors.transparent,
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(AppTheme.radiusXl),
        child: Ink(
          decoration: BoxDecoration(
            gradient: LinearGradient(
              colors: colors,
              begin: Alignment.topLeft,
              end: Alignment.bottomRight,
            ),
            borderRadius: BorderRadius.circular(AppTheme.radiusXl),
            boxShadow: [
              BoxShadow(
                color: colors.last.withValues(alpha: 0.28),
                blurRadius: 12,
                offset: const Offset(0, 6),
              ),
            ],
          ),
          child: Padding(
            padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 14),
            child: Column(
              mainAxisAlignment: MainAxisAlignment.center,
              children: [
                Container(
                  width: 48,
                  height: 48,
                  decoration: BoxDecoration(
                    color: Colors.white.withValues(alpha: 0.22),
                    borderRadius: BorderRadius.circular(AppTheme.radiusMd),
                  ),
                  child: Icon(icon, size: 26, color: Colors.white),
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

enum _ActionTone { primary, secondary, cta, soft, alert }
