import 'package:flutter/material.dart';
import 'package:flutter_animate/flutter_animate.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:iconsax_flutter/iconsax_flutter.dart';

import '../../../../app/providers.dart';
import '../../../../shared/theme/app_theme.dart';

class GuideDashboardPage extends ConsumerWidget {
  const GuideDashboardPage({super.key});

  static const _devTourId = 'aaaaaaaa-0000-4000-8000-000000000001';

  @override
  Widget build(BuildContext context, WidgetRef ref) {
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
      body: SingleChildScrollView(
        padding: const EdgeInsets.all(16.0),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            const Text(
              'Tour hiện tại',
              style: TextStyle(fontSize: 18, fontWeight: FontWeight.bold),
            ),
            const SizedBox(height: 16),
            _buildTourCard(),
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
                  onTap: () {
                    context.push('/livestream/setup?tourId=$_devTourId');
                  },
                ),
                _buildActionCard(
                  title: 'Ảnh chuyến đi',
                  icon: Iconsax.gallery,
                  gradient: LinearGradient(
                    colors: [Colors.indigo.shade400, Colors.cyan.shade600],
                    begin: Alignment.topLeft,
                    end: Alignment.bottomRight,
                  ),
                  onTap: () {
                    context.push('/media/timeline?tourId=$_devTourId');
                  },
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
                  onTap: () {
                    // TODO: Replace with actual active tour ID from state/provider
                    // when tour session management is implemented.
                    // For now, use a dev placeholder that makes the tourId visible.
                    context.push('/incident/list?tourId=$_devTourId');
                  },
                ),
              ],
            ).animate().fadeIn(duration: 400.ms).slideY(begin: 0.1, end: 0),
          ],
        ),
      ),
    );
  }

  Future<void> _showAttendanceOptions(BuildContext context) {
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
                'Chọn luồng điểm danh',
                style: Theme.of(
                  context,
                ).textTheme.titleLarge?.copyWith(fontWeight: FontWeight.w800),
              ),
              const SizedBox(height: 12),
              ListTile(
                leading: const Icon(Icons.face_retouching_natural_outlined),
                title: const Text('Điểm danh khuôn mặt'),
                subtitle: const Text(
                  'Chụp hoặc chọn ảnh để nhận diện học sinh',
                ),
                onTap: () {
                  Navigator.of(sheetContext).pop();
                  context.push('/face-attendance');
                },
              ),
              ListTile(
                leading: const Icon(Icons.fact_check_outlined),
                title: const Text('Điểm danh offline'),
                subtitle: const Text('Tải roster, đánh dấu và đồng bộ sau'),
                onTap: () {
                  Navigator.of(sheetContext).pop();
                  context.push('/attendance/offline');
                },
              ),
            ],
          ),
        ),
      ),
    );
  }

  Widget _buildTourCard() {
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: AppTheme.surface,
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: AppTheme.neutral200),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Container(
                padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
                decoration: BoxDecoration(
                  color: AppTheme.neutral950,
                  borderRadius: BorderRadius.circular(999),
                ),
                child: const Text(
                  'ĐANG CHẠY',
                  style: TextStyle(
                    color: Colors.white,
                    fontSize: 10,
                    fontWeight: FontWeight.bold,
                  ),
                ),
              ),
            ],
          ),
          const SizedBox(height: 12),
          const Text(
            'Tham quan Bảo tàng Thiên nhiên',
            style: TextStyle(fontSize: 16, fontWeight: FontWeight.bold),
          ),
          const SizedBox(height: 4),
          const Text('Trường Tiểu học Nguyễn Du • Nhóm 1'),
          const SizedBox(height: 12),
          const LinearProgressIndicator(value: 0.3),
          const SizedBox(height: 8),
          const Text(
            'Đang ở: Khu trưng bày khủng long',
            style: TextStyle(fontSize: 12, color: Colors.grey),
          ),
        ],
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
                    letterSpacing: 0.5,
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
