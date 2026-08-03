import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../app/providers.dart';
import '../../../shared/theme/app_theme.dart';
import '../../../shared/widgets/app_back_leading.dart';
import '../../../shared/widgets/parent_ui.dart';

class PublicConsentPage extends ConsumerStatefulWidget {
  const PublicConsentPage({super.key, required this.token});
  final String token;
  @override
  ConsumerState<PublicConsentPage> createState() => _PublicConsentPageState();
}

class _PublicConsentPageState extends ConsumerState<PublicConsentPage> {
  static const labels = {
    'FACE_ATTENDANCE': ( 'Điểm danh khuôn mặt', Icons.face_retouching_natural_rounded),
    'GPS_TRACKING': ('Vị trí GPS (xe và cá nhân)', Icons.location_on_outlined),
    'MEDIA_VISIBILITY': ('Chụp, lưu và chia sẻ ảnh/video', Icons.photo_library_outlined),
    'LIVESTREAM_ACCESS': ('Livestream', Icons.videocam_outlined),
  };
  final scopes = {for (final key in labels.keys) key: false};
  final otp = TextEditingController();
  Map<String, dynamic>? data;
  bool loading = true;
  bool sending = false;
  bool submitting = false;
  bool otpSent = false;
  bool done = false;
  String? error;

  @override
  void initState() {
    super.initState();
    _load();
  }

  @override
  void dispose() {
    otp.dispose();
    super.dispose();
  }

  Future<void> _load() async {
    try {
      final response = await ref
          .read(dioClientProvider)
          .dio
          .get('/v1/public/consents/${widget.token}');
      if (mounted) {
        setState(
          () => data = Map<String, dynamic>.from(response.data['data'] as Map),
        );
      }
    } catch (_) {
      if (mounted) setState(() => error = 'Link không hợp lệ hoặc đã hết hạn.');
    } finally {
      if (mounted) setState(() => loading = false);
    }
  }

  Future<void> _sendOtp() async {
    setState(() {
      sending = true;
      error = null;
    });
    try {
      await ref
          .read(dioClientProvider)
          .dio
          .post('/v1/public/consents/${widget.token}/otp');
      if (mounted) setState(() => otpSent = true);
    } catch (_) {
      if (mounted) setState(() => error = 'Không gửi được OTP.');
    } finally {
      if (mounted) setState(() => sending = false);
    }
  }

  Future<void> _submit() async {
    if (otp.text.length != 6) {
      setState(() => error = 'OTP phải gồm 6 chữ số.');
      return;
    }
    setState(() {
      submitting = true;
      error = null;
    });
    try {
      await ref
          .read(dioClientProvider)
          .dio
          .post(
            '/v1/public/consents/${widget.token}/submit',
            data: {'otpCode': otp.text, 'scopes': scopes},
          );
      if (mounted) setState(() => done = true);
    } catch (_) {
      if (mounted) setState(() => error = 'OTP không đúng hoặc đã hết hạn.');
    } finally {
      if (mounted) setState(() => submitting = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    if (loading) {
      return const Scaffold(
        backgroundColor: AppTheme.surfaceLight,
        body: Center(child: CircularProgressIndicator()),
      );
    }
    if (done) {
      return Scaffold(
        backgroundColor: AppTheme.surfaceLight,
        body: Center(
          child: Padding(
            padding: const EdgeInsets.all(24),
            child: ParentCard(
              emphasized: true,
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  ParentIconWell(
                    icon: Icons.check_circle_rounded,
                    size: 72,
                    iconSize: 40,
                    backgroundColor: const Color(0xFFD1FAE5),
                    iconColor: AppTheme.accentGreen,
                  ),
                  const SizedBox(height: 16),
                  Text(
                    'Đã ghi nhận lựa chọn',
                    style: Theme.of(context).textTheme.headlineSmall?.copyWith(
                          fontWeight: FontWeight.w800,
                          color: AppTheme.onSurface,
                        ),
                  ),
                  const SizedBox(height: 8),
                  Text(
                    'Cảm ơn bạn đã xác nhận đồng thuận dữ liệu cho chuyến đi.',
                    textAlign: TextAlign.center,
                    style: Theme.of(context).textTheme.bodyMedium?.copyWith(
                          color: AppTheme.onSurfaceVariant,
                        ),
                  ),
                ],
              ),
            ),
          ),
        ),
      );
    }
    if (data == null) {
      return Scaffold(
        backgroundColor: AppTheme.surfaceLight,
        body: Center(
          child: Padding(
            padding: const EdgeInsets.all(24),
            child: ParentEmptyState(
              icon: Icons.link_off_rounded,
              title: 'Không mở được liên kết',
              description: error ?? 'Không tải được nội dung.',
            ),
          ),
        ),
      );
    }
    final descriptions = Map<String, dynamic>.from(
      data!['scopeDescriptions'] as Map? ?? {},
    );
    return ParentPageScaffold(
      title: 'Đồng thuận dữ liệu',
      leading: buildAppBackLeading(context),
      body: ListView(
        padding: const EdgeInsets.fromLTRB(16, 20, 16, 32),
        children: [
          ParentCard(
            emphasized: true,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  data!['title']?.toString() ??
                      'Đồng thuận dữ liệu chuyến đi',
                  style: Theme.of(context).textTheme.titleLarge?.copyWith(
                        fontWeight: FontWeight.w800,
                      ),
                ),
                const SizedBox(height: 8),
                ParentStatusChip(
                  label: '${data!['studentName']} · ${data!['tourName']}',
                  color: AppTheme.primary,
                  icon: Icons.child_care_outlined,
                ),
                const SizedBox(height: 12),
                Text(
                  data!['noticeText']?.toString() ?? '',
                  style: Theme.of(context).textTheme.bodyMedium?.copyWith(
                        color: AppTheme.onSurfaceVariant,
                        height: 1.45,
                      ),
                ),
              ],
            ),
          ),
          const SizedBox(height: 16),
          ...labels.entries.map((entry) {
            final enabled = scopes[entry.key]!;
            return Padding(
              padding: const EdgeInsets.only(bottom: 10),
              child: ParentCard(
                padding: EdgeInsets.zero,
                emphasized: enabled,
                child: SwitchListTile(
                  value: enabled,
                  onChanged: (value) => setState(() => scopes[entry.key] = value),
                  activeThumbColor: Colors.white,
                  activeTrackColor: AppTheme.primary,
                  secondary: ParentIconWell(
                    icon: entry.value.$2,
                    backgroundColor:
                        enabled ? AppTheme.primarySoft : AppTheme.neutral100,
                    iconColor:
                        enabled ? AppTheme.primary : AppTheme.onSurfaceVariant,
                  ),
                  title: Text(
                    entry.value.$1,
                    style: const TextStyle(fontWeight: FontWeight.w700),
                  ),
                  subtitle: Text(descriptions[entry.key]?.toString() ?? ''),
                ),
              ),
            );
          }),
          const SizedBox(height: 8),
          OutlinedButton.icon(
            onPressed: sending ? null : _sendOtp,
            icon: const Icon(Icons.sms_outlined),
            label: Text(
              sending
                  ? 'Đang gửi…'
                  : otpSent
                      ? 'Gửi lại OTP'
                      : 'Gửi OTP',
            ),
          ),
          if (otpSent) ...[
            const SizedBox(height: 10),
            ParentBanner(
              text:
                  'OTP đã gửi tới ${data!['phoneMasked'] ?? 'số điện thoại roster'}',
              tone: ParentBannerTone.success,
              icon: Icons.check_circle_outline,
            ),
          ],
          const SizedBox(height: 12),
          TextField(
            controller: otp,
            keyboardType: TextInputType.number,
            maxLength: 6,
            decoration: const InputDecoration(
              labelText: 'Mã OTP xác nhận',
              counterText: '',
            ),
          ),
          if (error != null) ...[
            const SizedBox(height: 8),
            ParentBanner(
              text: error!,
              tone: ParentBannerTone.danger,
              icon: Icons.error_outline,
            ),
          ],
          const SizedBox(height: 16),
          FilledButton(
            onPressed: !otpSent || submitting ? null : _submit,
            child: Text(submitting ? 'Đang xác nhận…' : 'Xác nhận lựa chọn'),
          ),
        ],
      ),
    );
  }
}
