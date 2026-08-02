import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:iconsax_flutter/iconsax_flutter.dart';
import 'package:intl/intl.dart';

import '../../../../app/providers.dart';
import '../../../../shared/theme/app_theme.dart';
import '../../../../shared/widgets/app_back_leading.dart';
import '../../data/models/notification_models.dart';
import '../controllers/notification_realtime_controller.dart';

class NotificationsPage extends ConsumerStatefulWidget {
  const NotificationsPage({super.key});

  @override
  ConsumerState<NotificationsPage> createState() => _NotificationsPageState();
}

class _NotificationsPageState extends ConsumerState<NotificationsPage> {
  List<AppNotification> _items = const [];
  int _unreadCount = 0;
  bool _loading = true;
  String? _error;
  String _filter = 'ALL';

  @override
  void initState() {
    super.initState();
    Future.microtask(() async {
      await ref.read(notificationRealtimeProvider.notifier).start();
      await _load();
    });
  }

  Future<void> _load() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final page = await ref
          .read(notificationRemoteDataSourceProvider)
          .listInbox(filter: _filter);
      if (!mounted) return;
      setState(() {
        _items = page.items;
        _unreadCount = page.unreadCount;
      });
      ref
          .read(notificationRealtimeProvider.notifier)
          .setUnreadCount(page.unreadCount);
    } on Object catch (error) {
      if (!mounted) return;
      setState(() {
        _error = error.toString().replaceFirst('Exception: ', '');
      });
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _markAllRead() async {
    try {
      await ref.read(notificationRemoteDataSourceProvider).markAllRead();
      ref.read(notificationRealtimeProvider.notifier).setUnreadCount(0);
      await _load();
    } on Object catch (error) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(error.toString().replaceFirst('Exception: ', ''))),
      );
    }
  }

  Future<void> _openItem(AppNotification item) async {
    if (!item.read) {
      try {
        await ref
            .read(notificationRemoteDataSourceProvider)
            .markRead(item.recipientId);
        final next = (_unreadCount - 1).clamp(0, 9999);
        ref.read(notificationRealtimeProvider.notifier).setUnreadCount(next);
      } on Object {
        // Still allow navigation even if mark-read fails.
      }
    }

    if (!mounted) return;
    final path = item.mobileActionPath;
    if (path != null && path.startsWith('/') && !path.startsWith('http')) {
      if (path.startsWith('/guide/') ||
          path.startsWith('/livestream/') ||
          path.startsWith('/attendance/') ||
          path.startsWith('/incident') ||
          path.startsWith('/tracking')) {
        context.push(path);
        await _load();
        return;
      }
    }
    if (item.tourId != null && item.tourId!.isNotEmpty) {
      context.push('/guide/itinerary?tourId=${item.tourId}');
      await _load();
      return;
    }
    await _load();
  }

  @override
  Widget build(BuildContext context) {
    ref.listen<NotificationRealtimeState>(notificationRealtimeProvider, (
      previous,
      next,
    ) {
      if (previous?.revision == next.revision) return;
      if (next.unreadCount != _unreadCount) {
        setState(() => _unreadCount = next.unreadCount);
      }
      if (previous != null && next.revision > previous.revision) {
        _load();
      }
    });

    return Scaffold(
      backgroundColor: AppTheme.surfaceLight,
      appBar: AppBar(
        leading: buildAppBackLeading(context),
        title: const Text(
          'Thông báo',
          style: TextStyle(fontWeight: FontWeight.w700),
        ),
        backgroundColor: AppTheme.surface,
        elevation: 0,
        actions: [
          if (_unreadCount > 0)
            TextButton(
              onPressed: _markAllRead,
              child: const Text('Đọc tất cả'),
            ),
        ],
      ),
      body: Column(
        children: [
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 12, 16, 8),
            child: Wrap(
              spacing: 8,
              children: [
                for (final entry in const [
                  ('ALL', 'Tất cả'),
                  ('UNREAD', 'Chưa đọc'),
                  ('ACTIVITY', 'Hoạt động'),
                  ('SAFETY', 'An toàn'),
                ])
                  ChoiceChip(
                    label: Text(entry.$2),
                    selected: _filter == entry.$1,
                    onSelected: (_) {
                      setState(() => _filter = entry.$1);
                      _load();
                    },
                  ),
              ],
            ),
          ),
          Expanded(
            child: RefreshIndicator(
              onRefresh: _load,
              child: _buildBody(),
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildBody() {
    if (_loading) {
      return const Center(child: CircularProgressIndicator());
    }
    if (_error != null && _items.isEmpty) {
      return ListView(
        physics: const AlwaysScrollableScrollPhysics(),
        children: [
          const SizedBox(height: 120),
          Icon(Iconsax.warning_2, size: 40, color: Colors.orange.shade700),
          const SizedBox(height: 12),
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 24),
            child: Text(_error!, textAlign: TextAlign.center),
          ),
        ],
      );
    }
    if (_items.isEmpty) {
      return ListView(
        physics: const AlwaysScrollableScrollPhysics(),
        children: const [
          SizedBox(height: 120),
          Icon(Iconsax.notification, size: 40, color: AppTheme.neutral400),
          SizedBox(height: 12),
          Text('Chưa có thông báo', textAlign: TextAlign.center),
        ],
      );
    }

    return ListView.separated(
      physics: const AlwaysScrollableScrollPhysics(),
      padding: const EdgeInsets.fromLTRB(16, 8, 16, 24),
      itemCount: _items.length,
      separatorBuilder: (_, _) => const SizedBox(height: 10),
      itemBuilder: (context, index) {
        final item = _items[index];
        return _NotificationTile(item: item, onTap: () => _openItem(item));
      },
    );
  }
}

class _NotificationTile extends StatelessWidget {
  const _NotificationTile({required this.item, required this.onTap});

  final AppNotification item;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final when = item.createdAt == null
        ? ''
        : DateFormat('dd/MM/yyyy HH:mm').format(item.createdAt!.toLocal());

    return Material(
      color: item.read ? AppTheme.surface : Colors.white,
      borderRadius: BorderRadius.circular(14),
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(14),
        child: Container(
          padding: const EdgeInsets.all(14),
          decoration: BoxDecoration(
            borderRadius: BorderRadius.circular(14),
            border: Border.all(
              color: item.read ? AppTheme.neutral200 : AppTheme.navy.withValues(alpha: 0.25),
            ),
          ),
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Container(
                width: 10,
                height: 10,
                margin: const EdgeInsets.only(top: 6, right: 10),
                decoration: BoxDecoration(
                  shape: BoxShape.circle,
                  color: item.read ? Colors.transparent : AppTheme.accentOrange,
                ),
              ),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      item.title,
                      style: TextStyle(
                        fontWeight: item.read ? FontWeight.w600 : FontWeight.w800,
                        fontSize: 15,
                      ),
                    ),
                    const SizedBox(height: 4),
                    Text(
                      item.body,
                      style: const TextStyle(
                        color: AppTheme.neutral700,
                        height: 1.35,
                      ),
                    ),
                    if (when.isNotEmpty) ...[
                      const SizedBox(height: 8),
                      Text(
                        when,
                        style: const TextStyle(
                          fontSize: 12,
                          color: AppTheme.neutral500,
                        ),
                      ),
                    ],
                  ],
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
