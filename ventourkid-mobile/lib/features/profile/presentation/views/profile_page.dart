import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../app/providers.dart';

class ProfilePage extends ConsumerWidget {
  const ProfilePage({super.key});

  Future<void> _logout(BuildContext context, WidgetRef ref) async {
    final success = await ref.read(authViewModelProvider.notifier).logout();

    if (context.mounted && success) {
      context.go('/login');
    }
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final authState = ref.watch(authViewModelProvider);
    return Scaffold(
      appBar: AppBar(title: const Text('Hồ sơ')),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          Card(
            child: ListTile(
              leading: CircleAvatar(
                backgroundColor: Theme.of(context).colorScheme.primary,
                child: const Text('VK'),
              ),
              title: const Text('Người dùng VentourKid'),
              subtitle: const Text('Phiên đăng nhập hiện tại'),
            ),
          ),
          const SizedBox(height: 16),
          FilledButton.tonal(
            onPressed: authState.isLoggingOut
                ? null
                : () => _logout(context, ref),
            child: Text(
              authState.isLoggingOut ? 'Đang đăng xuất...' : 'Đăng xuất',
            ),
          ),
          if (authState.errorMessage != null) ...[
            const SizedBox(height: 8),
            Text(
              authState.errorMessage!,
              style: TextStyle(color: Theme.of(context).colorScheme.error),
            ),
          ],
        ],
      ),
    );
  }
}
