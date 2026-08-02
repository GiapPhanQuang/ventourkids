import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../app/providers.dart';
import '../../../shared/widgets/app_back_leading.dart';

class TripConsentPage extends ConsumerStatefulWidget {
  const TripConsentPage({
    super.key,
    required this.rosterStudentId,
    required this.operationPlanId,
    required this.studentName,
  });

  final String rosterStudentId;
  final String operationPlanId;
  final String studentName;

  @override
  ConsumerState<TripConsentPage> createState() => _TripConsentPageState();
}

class _TripConsentPageState extends ConsumerState<TripConsentPage> {
  static const _labels = <String, (String, String)>{
    'FACE_ATTENDANCE': (
      'Điểm danh khuôn mặt',
      'Nếu từ chối, giáo viên sẽ điểm danh thủ công.',
    ),
    'GPS_TRACKING': (
      'Vị trí GPS (xe và cá nhân)',
      'Theo dõi vị trí xe và thiết bị GPS cá nhân trong thời gian tour.',
    ),
    'MEDIA_VISIBILITY': (
      'Ảnh và video',
      'Theo phạm vi đã thông báo cho chuyến đi.',
    ),
    'LIVESTREAM_ACCESS': (
      'Livestream',
      'Cho phép con xuất hiện trong buổi phát trực tiếp.',
    ),
  };
  final _otpController = TextEditingController();
  final _scopes = <String, bool>{for (final key in _labels.keys) key: false};
  bool _sendingOtp = false;
  bool _submitting = false;
  String? _otpDestination;
  String? _error;

  @override
  void initState() {
    super.initState();
    _loadCurrentChoices();
  }

  Future<void> _loadCurrentChoices() async {
    try {
      final choices = await ref
          .read(parentDashboardRemoteDataSourceProvider)
          .getTripConsents(
            rosterStudentId: widget.rosterStudentId,
            operationPlanId: widget.operationPlanId,
          );
      if (mounted) {
        setState(() => _scopes.addAll(choices));
      }
    } catch (_) {
      // A history read failure must not prevent a parent from making a new choice.
    }
  }

  @override
  void dispose() {
    _otpController.dispose();
    super.dispose();
  }

  Future<void> _sendOtp() async {
    setState(() {
      _sendingOtp = true;
      _error = null;
    });
    try {
      final result = await ref
          .read(parentDashboardRemoteDataSourceProvider)
          .sendTripConsentOtp(
            rosterStudentId: widget.rosterStudentId,
            operationPlanId: widget.operationPlanId,
          );
      if (mounted) {
        setState(() => _otpDestination = result.maskedPhone);
      }
    } catch (_) {
      if (mounted) {
        setState(() => _error = 'Không thể gửi OTP. Vui lòng thử lại sau.');
      }
    } finally {
      if (mounted) {
        setState(() => _sendingOtp = false);
      }
    }
  }

  Future<void> _submit() async {
    if (_otpController.text.length != 6) {
      setState(() => _error = 'Vui lòng nhập mã OTP gồm 6 chữ số.');
      return;
    }
    setState(() {
      _submitting = true;
      _error = null;
    });
    try {
      await ref
          .read(parentDashboardRemoteDataSourceProvider)
          .submitTripConsents(
            rosterStudentId: widget.rosterStudentId,
            operationPlanId: widget.operationPlanId,
            otpCode: _otpController.text,
            scopes: _scopes,
          );
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text('Đã lưu lựa chọn đồng thuận.')),
        );
        Navigator.of(context).pop(true);
      }
    } catch (_) {
      if (mounted) {
        setState(
          () =>
              _error = 'OTP không đúng, hết hạn hoặc chưa thể lưu đồng thuận.',
        );
      }
    } finally {
      if (mounted) {
        setState(() => _submitting = false);
      }
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(
      leading: buildAppBackLeading(context),
      title: const Text('Đồng thuận dữ liệu'),
    ),
    body: ListView(
      padding: const EdgeInsets.all(20),
      children: [
        Text(
          'Lựa chọn cho ${widget.studentName}',
          style: Theme.of(
            context,
          ).textTheme.titleLarge?.copyWith(fontWeight: FontWeight.w700),
        ),
        const SizedBox(height: 8),
        const Text(
          'Bạn có thể đồng ý hoặc từ chối từng mục đích và thay đổi lựa chọn sau này.',
        ),
        const SizedBox(height: 16),
        ..._labels.entries.map(
          (entry) => Card(
            child: CheckboxListTile(
              value: _scopes[entry.key],
              onChanged: (value) =>
                  setState(() => _scopes[entry.key] = value ?? false),
              title: Text(entry.value.$1),
              subtitle: Text(entry.value.$2),
              controlAffinity: ListTileControlAffinity.leading,
            ),
          ),
        ),
        const SizedBox(height: 16),
        Row(
          children: [
            Expanded(
              child: OutlinedButton.icon(
                onPressed: _sendingOtp ? null : _sendOtp,
                icon: const Icon(Icons.sms_outlined),
                label: Text(
                  _sendingOtp
                      ? 'Đang gửi…'
                      : _otpDestination == null
                      ? 'Gửi OTP'
                      : 'Gửi lại OTP',
                ),
              ),
            ),
          ],
        ),
        if (_otpDestination != null)
          Padding(
            padding: const EdgeInsets.only(top: 8),
            child: Text('Mã OTP đã gửi tới $_otpDestination.'),
          ),
        const SizedBox(height: 12),
        TextField(
          controller: _otpController,
          keyboardType: TextInputType.number,
          maxLength: 6,
          decoration: const InputDecoration(
            labelText: 'Mã OTP xác nhận',
            border: OutlineInputBorder(),
          ),
        ),
        if (_error != null)
          Padding(
            padding: const EdgeInsets.only(bottom: 12),
            child: Text(
              _error!,
              style: TextStyle(color: Theme.of(context).colorScheme.error),
            ),
          ),
        FilledButton(
          onPressed: _submitting ? null : _submit,
          child: Text(_submitting ? 'Đang lưu…' : 'Xác nhận đồng thuận'),
        ),
      ],
    ),
  );
}
