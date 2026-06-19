import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../app/providers.dart';
import '../../../shared/theme/app_theme.dart';
import '../../../shared/widgets/app_button.dart';
import '../../../shared/widgets/app_text_field.dart';
import 'widgets/auth_scaffold.dart';

class LoginPage extends ConsumerStatefulWidget {
  const LoginPage({super.key});

  @override
  ConsumerState<LoginPage> createState() => _LoginPageState();
}

class _LoginPageState extends ConsumerState<LoginPage> {
  final _accountController = TextEditingController(text: 'phuhuynh@email.com');
  final _passwordController = TextEditingController(text: '123456');
  bool _rememberMe = true;
  bool _obscurePassword = true;
  bool _isLoading = false;

  @override
  void dispose() {
    _accountController.dispose();
    _passwordController.dispose();
    super.dispose();
  }

  Future<void> _signIn() async {
    setState(() => _isLoading = true);

    await ref
        .read(secureStorageServiceProvider)
        .saveAccessToken('development-access-token');

    if (mounted) {
      context.go('/home');
    }
  }

  @override
  Widget build(BuildContext context) {
    return AuthScaffold(
      title: 'Đăng nhập',
      subtitle: 'Đăng nhập để theo dõi hành trình của con.',
      children: [
        AuthCard(
          children: [
            const AuthSectionTitle(
              title: 'Chào mừng trở lại',
              subtitle: 'Nhập thông tin phụ huynh đã đăng ký với VentourKids.',
            ),
            const SizedBox(height: 24),
            AppTextField(
              label: 'Email hoặc số điện thoại',
              hintText: 'phuhuynh@email.com',
              controller: _accountController,
              keyboardType: TextInputType.emailAddress,
              prefixIcon: const Icon(Icons.alternate_email),
            ),
            const SizedBox(height: 16),
            AppTextField(
              label: 'Mật khẩu',
              controller: _passwordController,
              obscureText: _obscurePassword,
              prefixIcon: const Icon(Icons.lock_outline),
              suffixIcon: IconButton(
                tooltip: _obscurePassword ? 'Hiện mật khẩu' : 'Ẩn mật khẩu',
                onPressed: () {
                  setState(() => _obscurePassword = !_obscurePassword);
                },
                icon: Icon(
                  _obscurePassword
                      ? Icons.visibility_outlined
                      : Icons.visibility_off_outlined,
                ),
              ),
              errorText: 'Mật khẩu không chính xác. Vui lòng thử lại.',
            ),
            const SizedBox(height: 4),
            Row(
              children: [
                Checkbox(
                  value: _rememberMe,
                  activeColor: AppTheme.accentGreen,
                  onChanged: (value) {
                    setState(() => _rememberMe = value ?? false);
                  },
                ),
                const Expanded(child: Text('Ghi nhớ đăng nhập')),
                TextButton(
                  onPressed: () => context.go('/forgot-password'),
                  child: const Text('Quên mật khẩu?'),
                ),
              ],
            ),
            const SizedBox(height: 16),
            AppButton(
              label: 'Đăng nhập',
              onPressed: _signIn,
              isLoading: _isLoading,
            ),
            const SizedBox(height: 16),
            Center(
              child: TextButton(
                onPressed: () => context.go('/register-parent'),
                child: const Text('Chưa có tài khoản? Đăng ký phụ huynh'),
              ),
            ),
          ],
        ),
        const SizedBox(height: 16),
        const TrustNote(
          text:
              'Dữ liệu vị trí của trẻ được bảo vệ theo quyền riêng tư gia đình.',
        ),
      ],
    );
  }
}
