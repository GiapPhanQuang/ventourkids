import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../app/providers.dart';
import '../../../../shared/theme/app_theme.dart';
import '../../../../shared/widgets/app_back_leading.dart';
import '../../../../shared/widgets/parent_ui.dart';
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
    return 'Phụ huynh VentourKid';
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
    final textTheme = Theme.of(context).textTheme;

    return ParentPageScaffold(
      title: 'Hồ sơ',
      leading: buildAppBackLeading(context, fallbackRoute: fallback),
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : ListView(
              padding: const EdgeInsets.fromLTRB(16, 20, 16, 32),
              children: [
                ParentCard(
                  emphasized: true,
                  child: Row(
                    children: [
                      CircleAvatar(
                        radius: 32,
                        backgroundColor: AppTheme.primary,
                        child: Text(
                          _initials,
                          style: textTheme.titleMedium?.copyWith(
                            color: Colors.white,
                            fontWeight: FontWeight.w800,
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
                              style: textTheme.titleMedium?.copyWith(
                                fontWeight: FontWeight.w800,
                                color: AppTheme.onSurface,
                              ),
                            ),
                            const SizedBox(height: 6),
                            ParentStatusChip(
                              label: _roleLabel,
                              color: AppTheme.primary,
                              icon: Icons.badge_outlined,
                            ),
                          ],
                        ),
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 16),
                const ParentSectionHeader(
                  title: 'Thông tin tài khoản',
                  subtitle: 'Dữ liệu dùng để xác thực và liên hệ an toàn.',
                ),
                const SizedBox(height: 12),
                ParentCard(
                  padding: EdgeInsets.zero,
                  child: Column(
                    children: [
                      _ProfileRow(
                        icon: Icons.badge_outlined,
                        label: 'Vai trò',
                        value: _roleLabel,
                      ),
                      const Divider(height: 1),
                      _ProfileRow(
                        icon: Icons.phone_outlined,
                        label: 'Số điện thoại',
                        value: (_phone == null || _phone!.isEmpty)
                            ? 'Chưa cập nhật'
                            : _phone!,
                      ),
                      if (_accountId != null && _accountId!.isNotEmpty) ...[
                        const Divider(height: 1),
                        _ProfileRow(
                          icon: Icons.fingerprint_outlined,
                          label: 'Mã tài khoản',
                          value: _accountId!,
                        ),
                      ],
                    ],
                  ),
                ),
                const SizedBox(height: 24),
                FilledButton.icon(
                  onPressed: authState.isLoggingOut ? null : _logout,
                  icon: const Icon(Icons.logout_rounded),
                  label: Text(
                    authState.isLoggingOut ? 'Đang đăng xuất...' : 'Đăng xuất',
                  ),
                ),
                if (authState.errorMessage != null) ...[
                  const SizedBox(height: 12),
                  ParentBanner(
                    text: authState.errorMessage!,
                    tone: ParentBannerTone.danger,
                    icon: Icons.error_outline_rounded,
                  ),
                ],
              ],
            ),
    );
  }
}

class _ProfileRow extends StatelessWidget {
  const _ProfileRow({
    required this.icon,
    required this.label,
    required this.value,
  });

  final IconData icon;
  final String label;
  final String value;

  @override
  Widget build(BuildContext context) {
    return ListTile(
      contentPadding: const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
      leading: ParentIconWell(icon: icon, size: 40, iconSize: 20),
      title: Text(
        label,
        style: Theme.of(context).textTheme.labelMedium?.copyWith(
              color: AppTheme.onSurfaceVariant,
            ),
      ),
      subtitle: Text(
        value,
        maxLines: 2,
        overflow: TextOverflow.ellipsis,
        style: Theme.of(context).textTheme.titleSmall?.copyWith(
              color: AppTheme.onSurface,
              fontWeight: FontWeight.w700,
            ),
      ),
    );
  }
}
