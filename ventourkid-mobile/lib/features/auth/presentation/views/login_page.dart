import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../app/providers.dart';
import '../../../../shared/theme/app_theme.dart';
import '../../data/datasources/google_sign_in_service.dart';
import '../widgets/auth_scaffold.dart';

class LoginPage extends ConsumerStatefulWidget {
  const LoginPage({super.key});

  @override
  ConsumerState<LoginPage> createState() => _LoginPageState();
}

class _LoginPageState extends ConsumerState<LoginPage> {
  final _accountController = TextEditingController();
  final _passwordController = TextEditingController();
  bool _rememberMe = false;
  bool _obscurePassword = true;
  bool _submitted = false;
  final Set<String> _touchedFields = {};

  @override
  void dispose() {
    _accountController.dispose();
    _passwordController.dispose();
    super.dispose();
  }

  String? _accountError() {
    final value = _accountController.text.trim();
    if (value.isEmpty) {
      return 'Vui lòng nhập email hoặc số điện thoại.';
    }

    if (_isEmail(value) || _isVietnamPhoneNumber(value)) {
      return null;
    }

    return 'Email hoặc số điện thoại chưa đúng định dạng.';
  }

  bool _isEmail(String value) {
    return RegExp(
      r'^[^\s@]+@[^\s@]+\.[^\s@]+$',
      caseSensitive: false,
    ).hasMatch(value);
  }

  bool _isVietnamPhoneNumber(String value) {
    final normalized = value.replaceAll(RegExp(r'[\s().-]'), '');
    return RegExp(
      r'^(0[35789]\d{8}|\+84[35789]\d{8}|84[35789]\d{8}|0084[35789]\d{8})$',
    ).hasMatch(normalized);
  }

  String? _passwordError() {
    final value = _passwordController.text;
    if (value.isEmpty) {
      return 'Vui lòng nhập mật khẩu.';
    }
    if (value.length < 6) {
      return 'Mật khẩu cần có ít nhất 6 ký tự.';
    }
    return null;
  }

  String? _visibleError(String field, String? Function() validator) {
    if (!_submitted && !_touchedFields.contains(field)) {
      return null;
    }
    return validator();
  }

  bool get _isFormValid => _accountError() == null && _passwordError() == null;

  Future<void> _signIn() async {
    setState(() => _submitted = true);
    ref.read(authViewModelProvider.notifier).clearError();
    if (!_isFormValid) {
      return;
    }

    final success = await ref
        .read(authViewModelProvider.notifier)
        .login(
          identifier: _accountController.text.trim(),
          password: _passwordController.text,
        );

    if (mounted && success) {
      context.go('/home');
      _startPostLoginServices();
    }
  }

  Future<void> _signInWithGoogle() async {
    ref.read(authViewModelProvider.notifier).clearError();
    try {
      final googleResult = await ref.read(googleSignInServiceProvider).signIn();

      final success = await ref
          .read(authViewModelProvider.notifier)
          .googleLogin(googleToken: googleResult.accessToken);

      if (mounted && success) {
        context.go('/home');
        _startPostLoginServices();
      }
    } on GoogleSignInCancelledException {
      // User pressed back / dismissed the picker — no error toast.
      return;
    } catch (e) {
      if (!mounted) return;
      final message = e is GoogleSignInServiceException
          ? e.message
          : 'Không thể đăng nhập Google. Vui lòng thử lại.';
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(message)),
      );
    }
  }

  /// FCM registration is retried later and must not block the first screen
  /// after a successful login.
  void _startPostLoginServices() {
    unawaited(_ignorePostLoginFailure(
      ref.read(pushNotificationServiceProvider).syncTokenWithBackend(),
    ));
  }

  Future<void> _ignorePostLoginFailure(Future<void> task) async {
    try {
      await task;
    } on Object {
      // FCM setup must not turn an otherwise successful login into a failed
      // navigation.
    }
  }

  void _touch(String field) {
    ref.read(authViewModelProvider.notifier).clearError();
    setState(() => _touchedFields.add(field));
  }

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    final authState = ref.watch(authViewModelProvider);

    return AuthMediaScaffold(
      child: Stack(
        fit: StackFit.expand,
        children: [
          AuthViewport(
            child: SingleChildScrollView(
          padding: const EdgeInsets.fromLTRB(18, 36, 18, 24),
          child: Column(
            children: [
              const AuthBrandHero(
                subtitle: 'Theo dõi hành trình của con trong từng chuyến đi.',
              ),
              const SizedBox(height: 28),
              AuthFormCard(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    Text(
                      'Đăng nhập',
                      style: textTheme.headlineSmall?.copyWith(
                        color: AppTheme.ink,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                    const SizedBox(height: 6),
                    Text(
                      'Truy cập thông tin tour, điểm danh và thông báo an toàn.',
                      style: textTheme.bodyMedium?.copyWith(
                        color: AppTheme.onSurfaceVariant,
                        height: 1.45,
                      ),
                    ),
                    const SizedBox(height: 20),
                    AuthField(
                      label: 'Email hoặc số điện thoại',
                      controller: _accountController,
                      placeholder: 'Nhập email hoặc số điện thoại',
                      icon: Icons.person,
                      keyboardType: TextInputType.text,
                      textInputAction: TextInputAction.next,
                      errorText: _visibleError('account', _accountError),
                      onChanged: (_) => _touch('account'),
                    ),
                    const SizedBox(height: 16),
                    AuthField(
                      label: 'Mật khẩu',
                      controller: _passwordController,
                      placeholder: '••••••••',
                      icon: Icons.lock,
                      obscureText: _obscurePassword,
                      textInputAction: TextInputAction.done,
                      errorText: _visibleError('password', _passwordError),
                      onChanged: (_) => _touch('password'),
                      suffix: IconButton(
                        tooltip: _obscurePassword
                            ? 'Hiện mật khẩu'
                            : 'Ẩn mật khẩu',
                        onPressed: () {
                          setState(() => _obscurePassword = !_obscurePassword);
                        },
                        icon: Icon(
                          _obscurePassword
                              ? Icons.visibility_off
                              : Icons.visibility,
                          color: AppTheme.neutral700,
                        ),
                      ),
                    ),
                    const SizedBox(height: 8),
                    Wrap(
                      alignment: WrapAlignment.spaceBetween,
                      crossAxisAlignment: WrapCrossAlignment.center,
                      children: [
                        Row(
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            Checkbox(
                              value: _rememberMe,
                              side: const BorderSide(
                                color: AppTheme.neutral300,
                              ),
                              activeColor: AppTheme.cta,
                              checkColor: Colors.white,
                              onChanged: (value) {
                                setState(() => _rememberMe = value ?? false);
                              },
                            ),
                            Text(
                              'Ghi nhớ đăng nhập',
                              style: textTheme.bodySmall?.copyWith(
                                color: AppTheme.onSurfaceVariant,
                              ),
                            ),
                          ],
                        ),
                        TextButton(
                          onPressed: () => context.go('/forgot-password'),
                          child: const Text('Quên mật khẩu?'),
                        ),
                      ],
                    ),
                    const SizedBox(height: 8),
                    if (authState.errorMessage != null) ...[
                      Text(
                        authState.errorMessage!,
                        style: textTheme.bodySmall?.copyWith(
                          color: AppTheme.accentRed,
                        ),
                      ),
                      const SizedBox(height: 8),
                    ],
                    AuthActionButton(
                      label: 'Đăng nhập',
                      onPressed: _signIn,
                      pill: true,
                      isLoading: authState.isLoggingIn,
                    ),
                    const SizedBox(height: 16),
                    Center(
                      child: TextButton(
                        onPressed: () => context.go('/register-parent'),
                        child: const Text('Chưa có tài khoản? Đăng ký'),
                      ),
                    ),
                    const SizedBox(height: 12),
                    const AuthDivider(label: 'HOẶC'),
                    const SizedBox(height: 16),
                    AuthSocialButton(
                      label: 'Tiếp tục với Google',
                      onPressed: authState.isLoading ? null : _signInWithGoogle,
                      isLoading: authState.isGoogleLoggingIn,
                      leading: Container(
                        width: 20,
                        height: 20,
                        alignment: Alignment.center,
                        decoration: const BoxDecoration(
                          color: Colors.white,
                          shape: BoxShape.circle,
                        ),
                        child: Text(
                          'G',
                          style: textTheme.labelLarge?.copyWith(
                            color: const Color(0xFFDB4437),
                            fontWeight: FontWeight.w800,
                          ),
                        ),
                      ),
                    ),
                  ],
                ),
              ),
              const SizedBox(height: 22),
              const TrustNote(
                text:
                    'Hệ thống không định vị từng học sinh. GPS chỉ lấy từ điện thoại HDV khi tour chạy.',
              ),
              const SizedBox(height: 16),
              Wrap(
                alignment: WrapAlignment.center,
                crossAxisAlignment: WrapCrossAlignment.center,
                children: [
                  TextButton(
                    onPressed: () =>
                        context.push('/legal/privacy?from=/login'),
                    child: Text(
                      'Chính sách bảo vệ dữ liệu',
                      style: textTheme.bodySmall?.copyWith(
                        color: AppTheme.onSurfaceVariant,
                        decoration: TextDecoration.underline,
                      ),
                    ),
                  ),
                  Text(
                    '·',
                    style: textTheme.bodySmall?.copyWith(
                      color: AppTheme.onSurfaceVariant,
                    ),
                  ),
                  TextButton(
                    onPressed: () => context.push('/legal/terms?from=/login'),
                    child: Text(
                      'Điều khoản sử dụng',
                      style: textTheme.bodySmall?.copyWith(
                        color: AppTheme.onSurfaceVariant,
                        decoration: TextDecoration.underline,
                      ),
                    ),
                  ),
                ],
              ),
            ],
          ),
            ),
          ),
          if (authState.isLoading)
            const _LoginLoadingOverlay(),
        ],
      ),
    );
  }
}

class _LoginLoadingOverlay extends StatelessWidget {
  const _LoginLoadingOverlay();

  @override
  Widget build(BuildContext context) {
    return Semantics(
      label: 'Đang đăng nhập, vui lòng chờ',
      liveRegion: true,
      child: AbsorbPointer(
        absorbing: true,
        child: ColoredBox(
          color: Color(0x990B1F3A),
          child: Center(
            child: Container(
              margin: const EdgeInsets.symmetric(horizontal: 32),
              padding: const EdgeInsets.symmetric(horizontal: 24, vertical: 22),
              decoration: BoxDecoration(
                color: Colors.white,
                borderRadius: BorderRadius.circular(20),
                boxShadow: const [
                  BoxShadow(
                    color: Color(0x33000000),
                    blurRadius: 24,
                    offset: Offset(0, 10),
                  ),
                ],
              ),
              child: const Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  SizedBox(
                    width: 30,
                    height: 30,
                    child: CircularProgressIndicator(strokeWidth: 3),
                  ),
                  SizedBox(height: 16),
                  Text(
                    'Đang đăng nhập',
                    style: TextStyle(
                      color: AppTheme.ink,
                      fontSize: 17,
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                  SizedBox(height: 6),
                  Text(
                    'Đang thiết lập phiên làm việc an toàn…',
                    textAlign: TextAlign.center,
                    style: TextStyle(
                      color: AppTheme.onSurfaceVariant,
                      height: 1.35,
                    ),
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}
