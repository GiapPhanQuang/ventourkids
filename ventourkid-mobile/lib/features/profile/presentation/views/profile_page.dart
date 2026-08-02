import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../app/providers.dart';
import '../../../../shared/theme/app_theme.dart';
import '../../../../shared/widgets/app_back_leading.dart';
import '../../../auth/domain/mobile_roles.dart';

class ProfilePage extends ConsumerStatefulWidget {
  const ProfilePage({super.key});

  @override
  ConsumerState<ProfilePage> createState() => _ProfilePageState();
}

class _ProfilePageState extends ConsumerState<ProfilePage> {
  String? _role;
  String? _phone;
  String? _accountId;
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    _loadProfile();
  }

  Future<void> _loadProfile() async {
    final storage = ref.read(tokenStorageProvider);
    final results = await Future.wait([
      storage.getUserRole(),
      storage.getPhoneNumber(),
      storage.getAccountId(),
    ]);
    if (!mounted) return;
    setState(() {
      _role = results[0];
      _phone = results[1];
      _accountId = results[2];
      _loading = false;
    });
  }

  Future<void> _logout() async {
    final success = await ref.read(authViewModelProvider.notifier).logout();
    if (mounted && success) {
      context.go('/login');
    }
  }

  String get _roleLabel {
    final role = _role;
    if (role == null || role.isEmpty) return 'Chưa xác định';
    return kRoleLabels[role] ?? role;
  }

  String get _displayName {
    final phone = _phone?.trim();
    if (phone != null && phone.isNotEmpty) return phone;
    return 'Người dùng VentourKids';
  }

  String get _initials {
    final phone = _phone?.trim();
    if (phone != null && phone.length >= 2) {
      return phone.substring(phone.length - 2);
    }
    final role = _role;
    if (role == 'PARENT') return 'PH';
    if (role == 'TEACHER') return 'GV';
    if (role == 'TOUR_GUIDE') return 'HD';
    return 'VK';
  }

  @override
  Widget build(BuildContext context) {
    final authState = ref.watch(authViewModelProvider);
    final fallback = homePathForMobileRole(_role);

    return Scaffold(
      backgroundColor: AppTheme.surfaceLight,
      appBar: AppBar(
        leading: buildAppBackLeading(context, fallbackRoute: fallback),
        title: const Text('Hồ sơ'),
      ),
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : ListView(
              padding: const EdgeInsets.all(16),
              children: [
                Container(
                  padding: const EdgeInsets.all(16),
                  decoration: BoxDecoration(
                    color: AppTheme.surface,
                    borderRadius: BorderRadius.circular(12),
                    border: Border.all(color: AppTheme.neutral200),
                  ),
                  child: Row(
                    children: [
                      CircleAvatar(
                        radius: 28,
                        backgroundColor: AppTheme.neutral950,
                        child: Text(
                          _initials,
                          style: const TextStyle(
                            color: Colors.white,
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                      ),
                      const SizedBox(width: 14),
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              _displayName,
                              style: Theme.of(context).textTheme.titleMedium
                                  ?.copyWith(fontWeight: FontWeight.w800),
                            ),
                            const SizedBox(height: 4),
                            Text(
                              _roleLabel,
                              style: Theme.of(context).textTheme.bodySmall
                                  ?.copyWith(color: AppTheme.neutral500),
                            ),
                          ],
                        ),
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 12),
                Container(
                  padding: const EdgeInsets.symmetric(horizontal: 4),
                  decoration: BoxDecoration(
                    color: AppTheme.surface,
                    borderRadius: BorderRadius.circular(12),
                    border: Border.all(color: AppTheme.neutral200),
                  ),
                  child: Column(
                    children: [
                      ListTile(
                        leading: const Icon(Icons.badge_outlined),
                        title: const Text('Vai trò'),
                        subtitle: Text(_roleLabel),
                      ),
                      const Divider(height: 1),
                      ListTile(
                        leading: const Icon(Icons.phone_outlined),
                        title: const Text('Số điện thoại'),
                        subtitle: Text(
                          (_phone == null || _phone!.isEmpty)
                              ? 'Không có'
                              : _phone!,
                        ),
                      ),
                      if (_accountId != null && _accountId!.isNotEmpty) ...[
                        const Divider(height: 1),
                        ListTile(
                          leading: const Icon(Icons.fingerprint_outlined),
                          title: const Text('Mã tài khoản'),
                          subtitle: Text(
                            _accountId!,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                          ),
                        ),
                      ],
                    ],
                  ),
                ),
                const SizedBox(height: 16),
                FilledButton.icon(
                  onPressed: authState.isLoggingOut ? null : _logout,
                  icon: const Icon(Icons.logout_rounded),
                  label: Text(
                    authState.isLoggingOut
                        ? 'Đang đăng xuất...'
                        : 'Đăng xuất',
                  ),
                ),
                if (authState.errorMessage != null) ...[
                  const SizedBox(height: 12),
                  Container(
                    padding: const EdgeInsets.all(12),
                    decoration: BoxDecoration(
                      color: AppTheme.errorContainer,
                      borderRadius: BorderRadius.circular(12),
                    ),
                    child: Text(
                      authState.errorMessage!,
                      style: const TextStyle(color: AppTheme.neutral950),
                    ),
                  ),
                ],
              ],
            ),
    );
  }
}
