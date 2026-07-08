import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../app/providers.dart';
import '../../../../shared/theme/app_theme.dart';
import '../../domain/entities/parent_dashboard.dart';

const _trackingTestOperationPlanId = 'aaaaaaaa-0000-4000-8000-000000000001';

class ParentDashboardPage extends ConsumerWidget {
  const ParentDashboardPage({super.key});

  Future<void> _logout(BuildContext context, WidgetRef ref) async {
    final success = await ref.read(authViewModelProvider.notifier).logout();
    if (context.mounted && success) {
      context.go('/login');
      return;
    }
    if (context.mounted) {
      final message = ref.read(authViewModelProvider).errorMessage;
      _showMessage(context, message ?? 'Không thể đăng xuất.');
    }
  }

  void _showMessage(BuildContext context, String message) {
    ScaffoldMessenger.of(context)
      ..hideCurrentSnackBar()
      ..showSnackBar(SnackBar(content: Text(message)));
  }

  void _showComingSoon(BuildContext context, String feature) {
    _showMessage(context, '$feature đang được phát triển.');
  }

  void _openQuickAction(BuildContext context, ParentQuickAction action) {
    if (action.kind == ParentQuickActionKind.trackingMap) {
      context.go('/tracking/$_trackingTestOperationPlanId');
      return;
    }
    _showComingSoon(context, action.label);
  }

  void _selectNavigation(BuildContext context, int index) {
    switch (index) {
      case 1:
        _showComingSoon(context, 'Mục Hoạt động');
      case 2:
        context.go('/tours');
      case 3:
        context.go('/profile');
    }
  }

  Future<void> _showAlerts(BuildContext context, ParentDashboardData data) {
    return showModalBottomSheet<void>(
      context: context,
      showDragHandle: true,
      isScrollControlled: true,
      backgroundColor: AppTheme.surfaceLowest,
      builder: (context) => SafeArea(
        child: Padding(
          padding: const EdgeInsets.fromLTRB(16, 0, 16, 24),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Text(
                'Tất cả cảnh báo',
                style: Theme.of(
                  context,
                ).textTheme.titleLarge?.copyWith(fontWeight: FontWeight.w700),
              ),
              const SizedBox(height: 16),
              ...data.recentAlerts.map(
                (alert) => Padding(
                  padding: const EdgeInsets.only(bottom: 8),
                  child: _AlertCard(alert: alert),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final viewState = ref.watch(parentDashboardViewModelProvider);
    final data = viewState.data;
    if (data != null) {
      return _buildDashboard(context, ref, data);
    }
    if (viewState.isLoading) {
      return const Scaffold(
        backgroundColor: AppTheme.surfaceLight,
        body: Center(child: CircularProgressIndicator()),
      );
    }
    return Scaffold(
      backgroundColor: AppTheme.surfaceLight,
      body: Center(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              const Icon(
                Icons.cloud_off_outlined,
                size: 48,
                color: AppTheme.onSurfaceVariant,
              ),
              const SizedBox(height: 12),
              Text(
                viewState.errorMessage ?? 'Không thể tải bảng điều khiển.',
                textAlign: TextAlign.center,
              ),
              const SizedBox(height: 12),
              OutlinedButton(
                onPressed: () =>
                    ref.read(parentDashboardViewModelProvider.notifier).load(),
                child: const Text('Thử lại'),
              ),
            ],
          ),
        ),
      ),
    );
  }

  Widget _buildDashboard(
    BuildContext context,
    WidgetRef ref,
    ParentDashboardData data,
  ) {
    return Scaffold(
      backgroundColor: AppTheme.surfaceLight,
      drawer: _ParentDrawer(
        onHome: () => Navigator.of(context).pop(),
        onChildProfile: () {
          Navigator.of(context).pop();
          _showComingSoon(context, 'Hồ sơ của con');
        },
        onTrips: () {
          Navigator.of(context).pop();
          context.go('/tours');
        },
        onLogout: () => _logout(context, ref),
      ),
      appBar: AppBar(
        toolbarHeight: 64,
        centerTitle: true,
        elevation: 1,
        shadowColor: Colors.black.withValues(alpha: 0.12),
        backgroundColor: AppTheme.surface,
        leading: Builder(
          builder: (context) => IconButton(
            tooltip: 'Mở trình đơn',
            onPressed: () => Scaffold.of(context).openDrawer(),
            icon: const Icon(Icons.menu_rounded),
            color: AppTheme.secondary,
          ),
        ),
        title: const Text(
          'VENTOURKIDS',
          style: TextStyle(
            color: AppTheme.secondary,
            fontSize: 20,
            fontWeight: FontWeight.w800,
            letterSpacing: -0.3,
          ),
        ),
        actions: [
          Padding(
            padding: const EdgeInsets.only(right: 4),
            child: IconButton(
              tooltip: 'Xem thông báo',
              onPressed: () => _showAlerts(context, data),
              icon: _NotificationIcon(count: data.notificationCount),
              color: AppTheme.secondary,
            ),
          ),
        ],
      ),
      body: Align(
        alignment: Alignment.topCenter,
        child: ConstrainedBox(
          constraints: const BoxConstraints(maxWidth: 896),
          child: ListView(
            key: const Key('parent-dashboard-scroll'),
            padding: const EdgeInsets.fromLTRB(16, 24, 16, 32),
            children: [
              _DashboardHeader(updatedLabel: data.updatedLabel),
              const SizedBox(height: 24),
              _JourneyCard(journey: data.currentJourney),
              const SizedBox(height: 24),
              _QuickAccessSection(
                actions: data.quickActions,
                onPressed: (action) => _openQuickAction(context, action),
              ),
              const SizedBox(height: 24),
              _ChildProfileSection(
                child: data.child,
                onLinkPressed: () =>
                    _showComingSoon(context, 'Liên kết hồ sơ của con'),
              ),
              const SizedBox(height: 24),
              _RecentAlertsSection(
                alerts: data.recentAlerts,
                onViewAll: () => _showAlerts(context, data),
              ),
            ],
          ),
        ),
      ),
      bottomNavigationBar: NavigationBar(
        height: 72,
        selectedIndex: 0,
        backgroundColor: AppTheme.surfaceContainer,
        indicatorColor: AppTheme.secondaryContainer,
        labelBehavior: NavigationDestinationLabelBehavior.alwaysShow,
        onDestinationSelected: (index) => _selectNavigation(context, index),
        destinations: const [
          NavigationDestination(
            selectedIcon: Icon(Icons.home_rounded),
            icon: Icon(Icons.home_outlined),
            label: 'Trang chủ',
          ),
          NavigationDestination(
            selectedIcon: Icon(Icons.list_alt_rounded),
            icon: Icon(Icons.list_alt_outlined),
            label: 'Hoạt động',
          ),
          NavigationDestination(
            selectedIcon: Icon(Icons.explore_rounded),
            icon: Icon(Icons.explore_outlined),
            label: 'Khám phá',
          ),
          NavigationDestination(
            selectedIcon: Icon(Icons.person_rounded),
            icon: Icon(Icons.person_outline_rounded),
            label: 'Cá nhân',
          ),
        ],
      ),
    );
  }
}

class _DashboardHeader extends StatelessWidget {
  const _DashboardHeader({required this.updatedLabel});

  final String updatedLabel;

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          'Bảng điều khiển phụ huynh',
          style: Theme.of(context).textTheme.headlineMedium?.copyWith(
            color: AppTheme.onSurface,
            fontWeight: FontWeight.w700,
            letterSpacing: -0.4,
          ),
        ),
        const SizedBox(height: 4),
        Row(
          children: [
            const Icon(
              Icons.sync_rounded,
              size: 16,
              color: AppTheme.onSurfaceVariant,
            ),
            const SizedBox(width: 4),
            Text(
              updatedLabel,
              style: Theme.of(
                context,
              ).textTheme.bodySmall?.copyWith(color: AppTheme.onSurfaceVariant),
            ),
          ],
        ),
      ],
    );
  }
}

class _JourneyCard extends StatelessWidget {
  const _JourneyCard({required this.journey});

  final ParentJourneySummary journey;

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    return _DashboardCard(
      emphasized: true,
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        'HÀNH TRÌNH ĐANG DIỄN RA',
                        style: textTheme.labelSmall?.copyWith(
                          color: AppTheme.onSurfaceVariant,
                          fontWeight: FontWeight.w700,
                          letterSpacing: 1,
                        ),
                      ),
                      const SizedBox(height: 4),
                      Text(
                        journey.name,
                        style: textTheme.titleLarge?.copyWith(
                          color: AppTheme.onSurface,
                          fontWeight: FontWeight.w600,
                        ),
                      ),
                    ],
                  ),
                ),
                const SizedBox(width: 8),
                _JourneyStatusChip(label: journey.statusLabel),
              ],
            ),
            const SizedBox(height: 16),
            Container(
              padding: const EdgeInsets.all(16),
              decoration: BoxDecoration(
                color: AppTheme.surfaceLow,
                borderRadius: BorderRadius.circular(8),
              ),
              child: Column(
                children: [
                  Row(
                    children: [
                      Expanded(
                        child: _JourneyMetric(
                          label: 'Quãng đường còn lại',
                          value: journey.remainingDistance,
                        ),
                      ),
                      const SizedBox(width: 16),
                      Expanded(
                        child: _JourneyMetric(
                          label: 'Thời gian dự kiến đến',
                          value: journey.estimatedArrival,
                          alignment: CrossAxisAlignment.end,
                          textAlign: TextAlign.end,
                        ),
                      ),
                    ],
                  ),
                  const Padding(
                    padding: EdgeInsets.symmetric(vertical: 12),
                    child: Divider(height: 1, color: AppTheme.surfaceVariant),
                  ),
                  Row(
                    children: [
                      const Icon(
                        Icons.check_circle_rounded,
                        size: 22,
                        color: AppTheme.accentGreen,
                      ),
                      const SizedBox(width: 8),
                      Expanded(
                        child: Text(
                          journey.punctualityLabel,
                          style: textTheme.bodyMedium?.copyWith(
                            color: AppTheme.onSurface,
                            fontWeight: FontWeight.w600,
                          ),
                        ),
                      ),
                    ],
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

class _JourneyStatusChip extends StatelessWidget {
  const _JourneyStatusChip({required this.label});

  final String label;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
      decoration: BoxDecoration(
        color: AppTheme.accentGreen.withValues(alpha: 0.1),
        borderRadius: BorderRadius.circular(999),
        border: Border.all(color: AppTheme.accentGreen.withValues(alpha: 0.25)),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          const _PulsingDot(),
          const SizedBox(width: 6),
          Text(
            label,
            style: Theme.of(context).textTheme.labelSmall?.copyWith(
              color: AppTheme.accentGreen,
              fontWeight: FontWeight.w700,
            ),
          ),
        ],
      ),
    );
  }
}

class _PulsingDot extends StatefulWidget {
  const _PulsingDot();

  @override
  State<_PulsingDot> createState() => _PulsingDotState();
}

class _PulsingDotState extends State<_PulsingDot>
    with SingleTickerProviderStateMixin {
  late final AnimationController _controller;

  @override
  void initState() {
    super.initState();
    _controller = AnimationController(
      vsync: this,
      duration: const Duration(seconds: 2),
      lowerBound: 0.45,
      upperBound: 1,
    )..repeat(reverse: true);
  }

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return FadeTransition(
      opacity: _controller,
      child: const DecoratedBox(
        decoration: BoxDecoration(
          color: AppTheme.accentGreen,
          shape: BoxShape.circle,
        ),
        child: SizedBox.square(dimension: 8),
      ),
    );
  }
}

class _JourneyMetric extends StatelessWidget {
  const _JourneyMetric({
    required this.label,
    required this.value,
    this.alignment = CrossAxisAlignment.start,
    this.textAlign = TextAlign.start,
  });

  final String label;
  final String value;
  final CrossAxisAlignment alignment;
  final TextAlign textAlign;

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    return Column(
      crossAxisAlignment: alignment,
      children: [
        Text(
          label,
          textAlign: textAlign,
          style: textTheme.bodySmall?.copyWith(
            color: AppTheme.onSurfaceVariant,
          ),
        ),
        const SizedBox(height: 2),
        Text(
          value,
          textAlign: textAlign,
          style: textTheme.titleMedium?.copyWith(
            color: AppTheme.secondary,
            fontWeight: FontWeight.w700,
          ),
        ),
      ],
    );
  }
}

class _QuickAccessSection extends StatelessWidget {
  const _QuickAccessSection({required this.actions, required this.onPressed});

  final List<ParentQuickAction> actions;
  final ValueChanged<ParentQuickAction> onPressed;

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        const _SectionTitle(title: 'Truy cập nhanh'),
        const SizedBox(height: 16),
        Row(
          children: [
            for (var index = 0; index < actions.length; index++) ...[
              if (index > 0) const SizedBox(width: 8),
              Expanded(
                child: _QuickAccessButton(
                  action: actions[index],
                  onPressed: () => onPressed(actions[index]),
                ),
              ),
            ],
          ],
        ),
      ],
    );
  }
}

class _QuickAccessButton extends StatelessWidget {
  const _QuickAccessButton({required this.action, required this.onPressed});

  final ParentQuickAction action;
  final VoidCallback onPressed;

  IconData get _icon => switch (action.kind) {
    ParentQuickActionKind.trackingMap => Icons.map_outlined,
    ParentQuickActionKind.livestream => Icons.videocam_outlined,
    ParentQuickActionKind.aiAssistant => Icons.smart_toy_outlined,
  };

  @override
  Widget build(BuildContext context) {
    return Material(
      color: AppTheme.surfaceLowest,
      borderRadius: BorderRadius.circular(12),
      child: InkWell(
        onTap: onPressed,
        borderRadius: BorderRadius.circular(12),
        child: Container(
          constraints: const BoxConstraints(minHeight: 112),
          padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 14),
          decoration: BoxDecoration(
            borderRadius: BorderRadius.circular(12),
            border: Border.all(color: AppTheme.outlineVariant),
            boxShadow: [
              BoxShadow(
                color: Colors.black.withValues(alpha: 0.04),
                blurRadius: 6,
                offset: const Offset(0, 2),
              ),
            ],
          ),
          child: Column(
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              Container(
                width: 40,
                height: 40,
                decoration: const BoxDecoration(
                  color: AppTheme.secondaryContainer,
                  shape: BoxShape.circle,
                ),
                child: Icon(_icon, color: AppTheme.secondary),
              ),
              const SizedBox(height: 8),
              Text(
                action.label,
                maxLines: 2,
                overflow: TextOverflow.ellipsis,
                textAlign: TextAlign.center,
                style: Theme.of(context).textTheme.labelMedium?.copyWith(
                  color: AppTheme.onSurface,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _ChildProfileSection extends StatelessWidget {
  const _ChildProfileSection({
    required this.child,
    required this.onLinkPressed,
  });

  final ParentChildSummary? child;
  final VoidCallback onLinkPressed;

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        const _SectionTitle(title: 'Hồ sơ của con'),
        const SizedBox(height: 16),
        _DashboardCard(
          primaryBorder: true,
          child: Padding(
            padding: const EdgeInsets.all(24),
            child: child == null
                ? Column(
                    children: [
                      const _ChildAvatar(),
                      const SizedBox(height: 16),
                      Text(
                        'Bạn chưa liên kết với hồ sơ của con.',
                        textAlign: TextAlign.center,
                        style: textTheme.bodyLarge?.copyWith(
                          color: AppTheme.onSurface,
                          fontWeight: FontWeight.w600,
                        ),
                      ),
                      const SizedBox(height: 4),
                      Text(
                        'Liên kết ngay để theo dõi hành trình và nhận thông báo an toàn theo thời gian thực.',
                        textAlign: TextAlign.center,
                        style: textTheme.bodySmall?.copyWith(
                          color: AppTheme.onSurfaceVariant,
                          height: 1.45,
                        ),
                      ),
                      const SizedBox(height: 16),
                      SizedBox(
                        width: double.infinity,
                        child: FilledButton.icon(
                          onPressed: onLinkPressed,
                          icon: const Icon(Icons.add_circle_outline, size: 19),
                          label: const Text('Liên kết ngay'),
                        ),
                      ),
                    ],
                  )
                : Row(
                    children: [
                      const _ChildAvatar(),
                      const SizedBox(width: 16),
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              child!.name,
                              style: textTheme.titleMedium?.copyWith(
                                fontWeight: FontWeight.w700,
                              ),
                            ),
                            Text(
                              child!.statusLabel,
                              style: textTheme.bodySmall?.copyWith(
                                color: AppTheme.onSurfaceVariant,
                              ),
                            ),
                          ],
                        ),
                      ),
                    ],
                  ),
          ),
        ),
      ],
    );
  }
}

class _ChildAvatar extends StatelessWidget {
  const _ChildAvatar();

  @override
  Widget build(BuildContext context) {
    return Container(
      width: 64,
      height: 64,
      decoration: const BoxDecoration(
        color: AppTheme.secondaryContainer,
        shape: BoxShape.circle,
      ),
      child: const Icon(
        Icons.child_care_rounded,
        size: 32,
        color: AppTheme.secondary,
      ),
    );
  }
}

class _RecentAlertsSection extends StatelessWidget {
  const _RecentAlertsSection({required this.alerts, required this.onViewAll});

  final List<ParentAlert> alerts;
  final VoidCallback onViewAll;

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Row(
          children: [
            const Expanded(child: _SectionTitle(title: 'Cảnh báo gần đây')),
            TextButton(onPressed: onViewAll, child: const Text('Xem tất cả')),
          ],
        ),
        const SizedBox(height: 8),
        for (var index = 0; index < alerts.length; index++) ...[
          if (index > 0) const SizedBox(height: 8),
          _AlertCard(alert: alerts[index]),
        ],
      ],
    );
  }
}

class _AlertCard extends StatelessWidget {
  const _AlertCard({required this.alert});

  final ParentAlert alert;

  bool get _isWarning => alert.kind == ParentAlertKind.warning;

  IconData get _icon => switch (alert.kind) {
    ParentAlertKind.confirmed => Icons.check_rounded,
    ParentAlertKind.warning => Icons.warning_amber_rounded,
    ParentAlertKind.location => Icons.location_on_outlined,
  };

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: _isWarning
            ? AppTheme.errorContainer.withValues(alpha: 0.22)
            : AppTheme.surfaceLowest,
        borderRadius: BorderRadius.circular(8),
        border: Border.all(
          color: _isWarning ? AppTheme.errorContainer : AppTheme.outlineVariant,
        ),
        boxShadow: [
          BoxShadow(
            color: Colors.black.withValues(alpha: 0.035),
            blurRadius: 5,
            offset: const Offset(0, 2),
          ),
        ],
      ),
      child: Row(
        children: [
          Container(
            width: 40,
            height: 40,
            decoration: BoxDecoration(
              color: _isWarning
                  ? AppTheme.accentOrange.withValues(alpha: 0.18)
                  : AppTheme.surfaceContainerHigh,
              shape: BoxShape.circle,
            ),
            child: Icon(
              _icon,
              size: 21,
              color: _isWarning ? AppTheme.accentOrange : AppTheme.onSurface,
            ),
          ),
          const SizedBox(width: 16),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  alert.title,
                  style: textTheme.bodyMedium?.copyWith(
                    color: AppTheme.onSurface,
                    fontWeight: FontWeight.w600,
                  ),
                ),
                Text(
                  alert.timeLabel,
                  style: textTheme.bodySmall?.copyWith(
                    color: AppTheme.onSurfaceVariant,
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _SectionTitle extends StatelessWidget {
  const _SectionTitle({required this.title});

  final String title;

  @override
  Widget build(BuildContext context) {
    return Text(
      title,
      style: Theme.of(context).textTheme.titleMedium?.copyWith(
        color: AppTheme.onSurface,
        fontWeight: FontWeight.w700,
      ),
    );
  }
}

class _DashboardCard extends StatelessWidget {
  const _DashboardCard({
    required this.child,
    this.emphasized = false,
    this.primaryBorder = false,
  });

  final Widget child;
  final bool emphasized;
  final bool primaryBorder;

  @override
  Widget build(BuildContext context) {
    return Container(
      decoration: BoxDecoration(
        color: AppTheme.surfaceLowest,
        borderRadius: BorderRadius.circular(12),
        border: Border.all(
          color: primaryBorder
              ? AppTheme.secondary.withValues(alpha: 0.22)
              : AppTheme.surfaceVariant,
          width: emphasized || primaryBorder ? 2 : 1,
        ),
        boxShadow: [
          BoxShadow(
            color: Colors.black.withValues(alpha: emphasized ? 0.09 : 0.06),
            blurRadius: emphasized ? 12 : 8,
            offset: const Offset(0, 4),
          ),
        ],
      ),
      child: child,
    );
  }
}

class _NotificationIcon extends StatelessWidget {
  const _NotificationIcon({required this.count});

  final int count;

  @override
  Widget build(BuildContext context) {
    return Stack(
      clipBehavior: Clip.none,
      children: [
        const Icon(Icons.notifications_none_rounded),
        if (count > 0)
          Positioned(
            top: -5,
            right: -7,
            child: Container(
              constraints: const BoxConstraints(minWidth: 17, minHeight: 17),
              padding: const EdgeInsets.symmetric(horizontal: 4),
              alignment: Alignment.center,
              decoration: BoxDecoration(
                color: AppTheme.accentRed,
                borderRadius: BorderRadius.circular(999),
                border: Border.all(color: AppTheme.surface, width: 2),
              ),
              child: Text(
                count > 99 ? '99+' : '$count',
                style: const TextStyle(
                  color: Colors.white,
                  fontSize: 9,
                  height: 1,
                  fontWeight: FontWeight.w700,
                ),
              ),
            ),
          ),
      ],
    );
  }
}

class _ParentDrawer extends StatelessWidget {
  const _ParentDrawer({
    required this.onHome,
    required this.onChildProfile,
    required this.onTrips,
    required this.onLogout,
  });

  final VoidCallback onHome;
  final VoidCallback onChildProfile;
  final VoidCallback onTrips;
  final VoidCallback onLogout;

  @override
  Widget build(BuildContext context) {
    return Drawer(
      backgroundColor: AppTheme.surfaceLowest,
      child: SafeArea(
        child: Column(
          children: [
            const Padding(
              padding: EdgeInsets.fromLTRB(20, 20, 20, 16),
              child: Align(
                alignment: Alignment.centerLeft,
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      'VENTOURKIDS',
                      style: TextStyle(
                        color: AppTheme.secondary,
                        fontSize: 21,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                    SizedBox(height: 4),
                    Text(
                      'Khu vực phụ huynh',
                      style: TextStyle(color: AppTheme.onSurfaceVariant),
                    ),
                  ],
                ),
              ),
            ),
            const Divider(height: 1),
            ListTile(
              leading: const Icon(Icons.home_outlined),
              title: const Text('Trang chủ'),
              selected: true,
              onTap: onHome,
            ),
            ListTile(
              leading: const Icon(Icons.child_care_outlined),
              title: const Text('Hồ sơ của con'),
              onTap: onChildProfile,
            ),
            ListTile(
              leading: const Icon(Icons.route_outlined),
              title: const Text('Chuyến đi'),
              onTap: onTrips,
            ),
            ListTile(
              leading: const Icon(Icons.bug_report_outlined),
              title: const Text('Theo dõi hành trình'),
              onTap: () {
                Navigator.of(context).pop();
                // TODO: Thay thế bằng ID thật từ chuyến đi (Operation Plan ID)
                context.go('/tracking/$_trackingTestOperationPlanId');
              },
            ),
            const Spacer(),
            const Divider(height: 1),
            ListTile(
              leading: const Icon(Icons.logout_rounded),
              title: const Text('Đăng xuất'),
              onTap: onLogout,
            ),
            const SizedBox(height: 8),
          ],
        ),
      ),
    );
  }
}
