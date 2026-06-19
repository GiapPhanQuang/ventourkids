import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../../../shared/theme/app_theme.dart';
import '../../../shared/widgets/app_button.dart';
import '../../../shared/widgets/app_text_field.dart';
import 'widgets/auth_scaffold.dart';

class ForgotPasswordPage extends StatefulWidget {
  const ForgotPasswordPage({super.key});

  @override
  State<ForgotPasswordPage> createState() => _ForgotPasswordPageState();
}

class _ForgotPasswordPageState extends State<ForgotPasswordPage> {
  final _accountController = TextEditingController(text: '090 123 4567');
  final _otpControllers = List.generate(
    6,
    (index) => TextEditingController(text: index < 3 ? '${index + 1}' : ''),
  );

  @override
  void dispose() {
    _accountController.dispose();
    for (final controller in _otpControllers) {
      controller.dispose();
    }
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return AuthScaffold(
      title: 'Khôi phục mật khẩu',
      subtitle: 'Nhận mã xác minh để đặt lại mật khẩu tài khoản phụ huynh.',
      children: [
        AuthCard(
          children: [
            const AuthSectionTitle(
              title: 'Gửi mã xác minh',
              subtitle: 'Nhập email hoặc số điện thoại đã đăng ký.',
            ),
            const SizedBox(height: 24),
            AppTextField(
              label: 'Email hoặc số điện thoại',
              hintText: '090 123 4567',
              controller: _accountController,
              keyboardType: TextInputType.emailAddress,
              prefixIcon: const Icon(Icons.alternate_email),
            ),
            const SizedBox(height: 16),
            AppButton(label: 'Gửi mã xác minh', onPressed: () {}),
            const SizedBox(height: 12),
            Center(
              child: TextButton(
                onPressed: () => context.go('/login'),
                child: const Text('Quay lại đăng nhập'),
              ),
            ),
          ],
        ),
        const SizedBox(height: 16),
        AuthCard(
          children: [
            Row(
              children: [
                Container(
                  width: 40,
                  height: 40,
                  decoration: BoxDecoration(
                    color: const Color(0xFFEAF2FC),
                    borderRadius: BorderRadius.circular(12),
                  ),
                  child: const Icon(
                    Icons.password_outlined,
                    color: Color(0xFF2B6CB0),
                  ),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Text(
                    'Nhập mã xác minh 6 chữ số',
                    style: Theme.of(context).textTheme.titleMedium?.copyWith(
                      color: AppTheme.navy,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 16),
            Row(
              children: [
                for (
                  var index = 0;
                  index < _otpControllers.length;
                  index++
                ) ...[
                  Expanded(child: _OtpBox(controller: _otpControllers[index])),
                  if (index < _otpControllers.length - 1)
                    const SizedBox(width: 8),
                ],
              ],
            ),
            const SizedBox(height: 12),
            Row(
              children: [
                const Icon(
                  Icons.schedule_outlined,
                  color: AppTheme.accentOrange,
                  size: 18,
                ),
                const SizedBox(width: 6),
                Text(
                  'Gửi lại mã sau 00:59',
                  style: Theme.of(context).textTheme.bodySmall?.copyWith(
                    color: AppTheme.accentOrange,
                    fontWeight: FontWeight.w600,
                  ),
                ),
              ],
            ),
            const SizedBox(height: 16),
            OutlinedButton(
              onPressed: () {},
              style: OutlinedButton.styleFrom(
                minimumSize: const Size.fromHeight(48),
                side: const BorderSide(color: Color(0xFF2B6CB0)),
                shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(8),
                ),
              ),
              child: const Text('Xác minh mã'),
            ),
            const SizedBox(height: 16),
            const TrustNote(
              text:
                  'Mã xác minh đã được gửi đến thiết bị của bạn. Sau khi xác minh, hệ thống sẽ chuyển sang bước tạo mật khẩu mới.',
            ),
          ],
        ),
      ],
    );
  }
}

class _OtpBox extends StatelessWidget {
  const _OtpBox({required this.controller});

  final TextEditingController controller;

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      height: 52,
      child: TextField(
        controller: controller,
        textAlign: TextAlign.center,
        maxLength: 1,
        keyboardType: TextInputType.number,
        style: Theme.of(context).textTheme.titleLarge?.copyWith(
          color: AppTheme.navy,
          fontWeight: FontWeight.w700,
        ),
        decoration: const InputDecoration(counterText: ''),
      ),
    );
  }
}
