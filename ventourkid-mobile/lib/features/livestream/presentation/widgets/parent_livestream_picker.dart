import 'package:flutter/material.dart';

import '../../data/models/livestream_setup_models.dart';

Future<ParentActiveLivestream?> showParentLivestreamPicker(
  BuildContext context,
  List<ParentActiveLivestream> sessions, {
  String? tourIdFilter,
}) {
  final filtered = tourIdFilter == null
      ? sessions
      : sessions.where((s) => s.tourId == tourIdFilter).toList();

  if (filtered.isEmpty) {
    return showDialog<ParentActiveLivestream>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Chưa có livestream'),
        content: const Text(
          'Hiện không có phiên phát sóng nào bạn được phép xem.',
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Đóng')),
        ],
      ),
    );
  }

  if (filtered.length == 1) {
    return Future.value(filtered.first);
  }

  return showModalBottomSheet<ParentActiveLivestream>(
    context: context,
    showDragHandle: true,
    isScrollControlled: true,
    builder: (ctx) {
      return SafeArea(
        child: Padding(
          padding: const EdgeInsets.fromLTRB(16, 0, 16, 16),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Text(
                'Chọn luồng phát sóng',
                style: Theme.of(ctx).textTheme.titleLarge,
              ),
              const SizedBox(height: 8),
              Text(
                'Có ${filtered.length} livestream đang diễn ra',
                style: Theme.of(ctx).textTheme.bodyMedium?.copyWith(
                  color: Theme.of(ctx).colorScheme.onSurfaceVariant,
                ),
              ),
              const SizedBox(height: 12),
              ...filtered.map(
                (session) => Card(
                  margin: const EdgeInsets.only(bottom: 8),
                  child: ListTile(
                    leading: const Icon(Icons.live_tv, color: Colors.red),
                    title: Text(session.title ?? session.tourName),
                    subtitle: Text(session.subtitle),
                    trailing: const Icon(Icons.chevron_right),
                    onTap: () => Navigator.pop(ctx, session),
                  ),
                ),
              ),
            ],
          ),
        ),
      );
    },
  );
}
