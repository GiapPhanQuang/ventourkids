import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../app/providers.dart';
import '../../../shared/widgets/app_back_leading.dart';

class PublicConsentPage extends ConsumerStatefulWidget {
  const PublicConsentPage({super.key, required this.token});
  final String token;
  @override
  ConsumerState<PublicConsentPage> createState() => _PublicConsentPageState();
}

class _PublicConsentPageState extends ConsumerState<PublicConsentPage> {
  static const labels = {
    'FACE_ATTENDANCE': 'Điểm danh khuôn mặt',
    'GPS_TRACKING': 'Vị trí GPS (xe và cá nhân)',
    'MEDIA_VISIBILITY': 'Chụp, lưu và chia sẻ ảnh/video',
    'LIVESTREAM_ACCESS': 'Livestream',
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
        body: Center(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              CircularProgressIndicator(),
              SizedBox(height: 12),
              Text('Đang tải gói đồng thuận…'),
            ],
          ),
        ),
      );
    }
    if (done) {
      return const Scaffold(
        body: Center(
          child: Padding(
            padding: EdgeInsets.all(24),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                Icon(Icons.check_circle, color: Colors.green, size: 64),
                SizedBox(height: 12),
                Text(
                  'Đã ghi nhận lựa chọn',
                  style: TextStyle(fontSize: 22, fontWeight: FontWeight.bold),
                ),
              ],
            ),
          ),
        ),
      );
    }
    if (data == null) {
      return Scaffold(
        body: Center(child: Text(error ?? 'Không tải được nội dung.')),
      );
    }
    final descriptions = Map<String, dynamic>.from(
      data!['scopeDescriptions'] as Map? ?? {},
    );
    return Scaffold(
      appBar: AppBar(
        leading: buildAppBackLeading(context),
        title: const Text('Đồng thuận dữ liệu'),
      ),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          Card(
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    data!['title']?.toString() ??
                        'Đồng thuận dữ liệu chuyến đi',
                    style: Theme.of(context).textTheme.titleLarge?.copyWith(
                      fontWeight: FontWeight.bold,
                    ),
                  ),
                  const SizedBox(height: 8),
                  Text(
                    '${data!['studentName']} · ${data!['tourName']}',
                    style: const TextStyle(fontWeight: FontWeight.w600),
                  ),
                  const SizedBox(height: 8),
                  Text(data!['noticeText']?.toString() ?? ''),
                ],
              ),
            ),
          ),
          const SizedBox(height: 8),
          ...labels.entries.map(
            (entry) => Card(
              child: SwitchListTile(
                value: scopes[entry.key]!,
                onChanged: (value) => setState(() => scopes[entry.key] = value),
                title: Text(entry.value),
                subtitle: Text(descriptions[entry.key]?.toString() ?? ''),
                secondary: Icon(
                  scopes[entry.key]!
                      ? Icons.check_circle_outline
                      : Icons.cancel_outlined,
                ),
              ),
            ),
          ),
          const SizedBox(height: 12),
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
          if (otpSent)
            Padding(
              padding: const EdgeInsets.only(top: 8),
              child: Text(
                'OTP đã gửi tới ${data!['phoneMasked'] ?? 'số điện thoại roster'}',
              ),
            ),
          const SizedBox(height: 12),
          TextField(
            controller: otp,
            keyboardType: TextInputType.number,
            maxLength: 6,
            decoration: const InputDecoration(
              border: OutlineInputBorder(),
              labelText: 'Mã OTP xác nhận',
            ),
          ),
          if (error != null)
            Text(
              error!,
              style: TextStyle(color: Theme.of(context).colorScheme.error),
            ),
          const SizedBox(height: 8),
          FilledButton(
            onPressed: !otpSent || submitting ? null : _submit,
            child: Text(submitting ? 'Đang xác nhận…' : 'Xác nhận lựa chọn'),
          ),
        ],
      ),
    );
  }
}
