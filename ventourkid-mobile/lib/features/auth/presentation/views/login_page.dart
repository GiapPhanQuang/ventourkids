import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:google_sign_in/google_sign_in.dart';

import '../../../../core/config/app_config.dart';

import '../../../../app/providers.dart';
import '../../../../shared/theme/app_theme.dart';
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

    final phone = value.replaceAll(RegExp(r'[\s.-]'), '');
    final isPhone = RegExp(r'^(0|\+84)[0-9]{9,10}$').hasMatch(phone);
    final isEmail = RegExp(
      r'^[^\s@]+@[^\s@]+\.[^\s@]+$',
      caseSensitive: false,
    ).hasMatch(value);

    if (!isPhone && !isEmail) {
      return 'Email hoặc số điện thoại chưa đúng định dạng.';
    }

    return null;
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
    }
  }

  Future<void> _signInWithGoogle() async {
    ref.read(authViewModelProvider.notifier).clearError();
    try {
      await GoogleSignIn.instance.initialize(
        serverClientId: AppConfig.googleClientId,
      );

      final googleUser = await GoogleSignIn.instance.authenticate();

      final List<String> scopes = [
        'https://www.googleapis.com/auth/userinfo.email',
        'https://www.googleapis.com/auth/userinfo.profile',
        'openid',
      ];

      GoogleSignInClientAuthorization? googleAuthorization = 
          await googleUser.authorizationClient.authorizationForScopes(scopes);

      googleAuthorization ??= await googleUser.authorizationClient.authorizeScopes(scopes);

      final accessToken = googleAuthorization.accessToken;

      final success = await ref
          .read(authViewModelProvider.notifier)
          .googleLogin(googleToken: accessToken);

      if (mounted && success) {
        context.go('/home');
      }
    } catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text('Đăng nhập Google thất bại: $e')),
        );
      }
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

    return Scaffold(
      backgroundColor: AppTheme.surfaceLight,
      body: SafeArea(
        child: AuthViewport(
          child: Stack(
            children: [
              Positioned(
                top: 0,
                left: 0,
                right: 0,
                child: Container(
                  height: 200,
                  decoration: const BoxDecoration(
                    color: AppTheme.navy,
                    borderRadius: BorderRadius.only(
                      bottomLeft: Radius.circular(40),
                      bottomRight: Radius.circular(40),
                    ),
                  ),
                ),
              ),
              SingleChildScrollView(
                padding: const EdgeInsets.fromLTRB(16, 40, 16, 24),
                child: Column(
                  children: [
                    const AuthBrandHero(
                      subtitle: 'Đăng nhập để theo dõi hành trình của con',
                    ),
                    const SizedBox(height: 24),
                    AuthFormCard(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          AuthField(
                            label: 'Email hoặc số điện thoại',
                            controller: _accountController,
                            placeholder: 'Nhập email hoặc số điện thoại',
                            icon: Icons.person,
                            keyboardType: TextInputType.emailAddress,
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
                            errorText: _visibleError(
                              'password',
                              _passwordError,
                            ),
                            onChanged: (_) => _touch('password'),
                            suffix: IconButton(
                              tooltip: _obscurePassword
                                  ? 'Hiện mật khẩu'
                                  : 'Ẩn mật khẩu',
                              onPressed: () {
                                setState(
                                  () => _obscurePassword = !_obscurePassword,
                                );
                              },
                              icon: Icon(
                                _obscurePassword
                                    ? Icons.visibility_off
                                    : Icons.visibility,
                                color: AppTheme.onSurfaceVariant,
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
                                      color: AppTheme.outlineVariant,
                                    ),
                                    activeColor: AppTheme.secondary,
                                    onChanged: (value) {
                                      setState(
                                        () => _rememberMe = value ?? false,
                                      );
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
                              child: const Text(
                                'Chưa có tài khoản? Đăng ký phụ huynh',
                              ),
                            ),
                          ),
                          const SizedBox(height: 12),
                          const AuthDivider(label: 'HOẶC'),
                          const SizedBox(height: 16),
                          AuthSocialButton(
                            label: 'Tiếp tục với Google',
                            onPressed: _signInWithGoogle,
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
                                  fontWeight: FontWeight.w700,
                                ),
                              ),
                            ),
                          ),
                          const SizedBox(height: 8),
                          const AuthSocialButton(
                            label: 'Tiếp tục với Apple',
                            leading: Icon(Icons.apple, color: Colors.black),
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(height: 24),
                    const TrustNote(
                      text:
                          'Dữ liệu vị trí của trẻ được bảo vệ theo quyền riêng tư gia đình.',
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
