import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../app/providers.dart';

class ProfilePage extends ConsumerWidget {
  const ProfilePage({super.key});

  Future<void> _logout(BuildContext context, WidgetRef ref) async {
    final storage = ref.read(secureStorageServiceProvider);
    final refreshToken = await storage.getRefreshToken();
    try {
      await ref.read(authApiProvider).logout(refreshToken: refreshToken);
    } finally {
      await storage.clearTokens();
    }

    if (context.mounted) {
      context.go('/login');
    }
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final profileFuture = ref.watch(authApiProvider).getOwnProfile();

    return Scaffold(
      appBar: AppBar(title: const Text('Profile')),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          FutureBuilder<Map<String, dynamic>>(
            future: profileFuture,
            builder: (context, snapshot) {
              final profile = snapshot.data;
              return Card(
                child: ListTile(
                  leading: CircleAvatar(
                    backgroundColor: Theme.of(context).colorScheme.primary,
                    child: const Text('VK'),
                  ),
                  title: Text(
                    profile?['fullName']?.toString() ?? 'VentourKid User',
                  ),
                  subtitle: Text(
                    [
                      profile?['email']?.toString(),
                      profile?['phoneNumber']?.toString(),
                      profile?['role']?.toString(),
                    ].whereType<String>().join(' · '),
                  ),
                ),
              );
            },
          ),
          const SizedBox(height: 16),
          FilledButton.tonal(
            onPressed: () => _logout(context, ref),
            child: const Text('Logout'),
          ),
        ],
      ),
    );
  }
}
