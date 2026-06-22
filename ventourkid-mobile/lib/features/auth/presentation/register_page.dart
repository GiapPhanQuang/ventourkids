import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../app/providers.dart';
import '../../../shared/widgets/app_button.dart';
import '../../../shared/widgets/app_text_field.dart';

const _specialCharacters = r'-!@#$%^&*()+?';
const _termsVersion = '2026-06-22-v1';
const _vietnamPhoneMessage =
    'Enter a valid Vietnamese phone number, e.g. 0912345678 or +84912345678.';

final _passwordRules = <_PasswordRule>[
  _PasswordRule(
    label: 'Contain 8 to 30 characters',
    test: (value) => value.length >= 8 && value.length <= 30,
  ),
  _PasswordRule(
    label: 'Contain both lower and uppercase letters',
    test: (value) => RegExp(r'[a-z]').hasMatch(value) && RegExp(r'[A-Z]').hasMatch(value),
  ),
  _PasswordRule(
    label: 'Contain 1 number',
    test: (value) => RegExp(r'\d').hasMatch(value),
  ),
  _PasswordRule(
    label: 'Contain 1 special character $_specialCharacters',
    test: (value) => RegExp(r'[-!@#$%^&*()+?]').hasMatch(value),
  ),
];

const _termsSections = <_TermsSection>[
  _TermsSection(
    title: '1. Phạm vi dịch vụ',
    body:
        'VentourKids hỗ trợ phụ huynh, nhà trường và đội ngũ vận hành quản lý tour trẻ em, '
        'bao gồm đăng ký tour, hồ sơ, đồng ý, điểm danh, theo dõi GPS/LBS, sự cố, hình ảnh, '
        'livestream, thông báo và báo cáo sau tour.',
  ),
  _TermsSection(
    title: '2. Tài khoản người dùng',
    body:
        'Bạn cam kết cung cấp thông tin đăng ký chính xác, bảo mật mật khẩu/OTP và không chia sẻ '
        'tài khoản cho người không được ủy quyền. Mọi hành động phát sinh từ tài khoản của bạn có '
        'thể được ghi nhận để đảm bảo an toàn và truy vết.',
  ),
  _TermsSection(
    title: '3. Dữ liệu cá nhân và dữ liệu trẻ em',
    body:
        'Ứng dụng có thể xử lý họ tên, số điện thoại, email, liên kết phụ huynh-học sinh, hồ sơ, '
        'trạng thái đồng ý, điểm danh, vị trí thiết bị, hình ảnh/video, thông tin sự cố, thông báo '
        'và nhật ký hệ thống cho mục đích tổ chức tour, bảo vệ an toàn, hỗ trợ người dùng và lập báo cáo.',
  ),
  _TermsSection(
    title: '4. Quản lý đồng ý riêng biệt',
    body:
        'Các phạm vi như điểm danh bằng khuôn mặt, tracker cá nhân cho trẻ được chọn, hình ảnh/livestream '
        'và tham gia chuyến đi được quản lý riêng. Phụ huynh/người giám hộ có thể cấp hoặc rút đồng ý theo '
        'quyền được cấp; khi pháp luật yêu cầu, hệ thống có thể cần xác nhận bổ sung từ trẻ hoặc người đại '
        'diện hợp pháp. Việc rút đồng ý có thể làm hạn chế một số tính năng liên quan.',
  ),
  _TermsSection(
    title: '5. Hình ảnh, livestream và nội dung tải lên',
    body:
        'Người dùng chỉ được tải lên nội dung phù hợp, không xâm phạm quyền riêng tư, danh dự hoặc an toàn '
        'của trẻ em và bên thứ ba. VentourKids có thể ẩn, gỡ bỏ hoặc hạn chế nội dung vi phạm điều khoản, '
        'yêu cầu hợp lệ của nhà trường hoặc quy định pháp luật.',
  ),
  _TermsSection(
    title: '6. Thông báo và liên lạc',
    body:
        'Bạn đồng ý nhận OTP, thông báo tài khoản, tài liệu, đồng ý, lịch trình, điểm danh, sự cố, cảnh báo '
        'và các thông tin vận hành cần thiết qua kênh ứng dụng, email, SMS hoặc kênh thông báo được cấu hình.',
  ),
  _TermsSection(
    title: '7. An toàn và giới hạn dịch vụ',
    body:
        'VentourKids là công cụ hỗ trợ giám sát và vận hành, không thay thế trách nhiệm chăm sóc trực tiếp '
        'của nhà trường, đơn vị tổ chức tour, giáo viên hoặc hướng dẫn viên. Dữ liệu vị trí/thiết bị có thể '
        'chậm trễ, thiếu chính xác hoặc gián đoạn do mạng, pin, thiết bị hoặc điều kiện môi trường.',
  ),
  _TermsSection(
    title: '8. Quyền của người dùng',
    body:
        'Bạn có thể cập nhật hồ sơ, yêu cầu hỗ trợ, rút đồng ý hoặc yêu cầu ẩn danh/xóa dữ liệu theo quy trình '
        'của hệ thống và quy định áp dụng. Một số dữ liệu có thể được lưu lại trong thời gian cần thiết cho '
        'bảo mật, kiểm toán, giải quyết tranh chấp hoặc nghĩa vụ vận hành.',
  ),
  _TermsSection(
    title: '9. Tạm ngừng hoặc chấm dứt tài khoản',
    body:
        'Tài khoản có thể bị khóa, tạm ngừng hoặc hạn chế khi có dấu hiệu gian lận, truy cập trái phép, lạm dụng '
        'hệ thống, gây hại cho trẻ em, xâm phạm quyền riêng tư hoặc vi phạm điều khoản này.',
  ),
  _TermsSection(
    title: '10. Cập nhật điều khoản',
    body:
        'VentourKids có thể cập nhật điều khoản để phù hợp với thay đổi sản phẩm, yêu cầu vận hành hoặc quy định '
        'pháp lý. Phiên bản điều khoản đang áp dụng cho đăng ký này là $_termsVersion.',
  ),
];

class _PasswordRule {
  const _PasswordRule({required this.label, required this.test});

  final String label;
  final bool Function(String value) test;
}

class _TermsSection {
  const _TermsSection({required this.title, required this.body});

  final String title;
  final String body;
}

String _normalizePhoneNumber(String value) {
  return value.trim().replaceAll(RegExp(r'[\s().-]'), '');
}

bool _isVietnamPhoneNumber(String value) {
  final normalized = _normalizePhoneNumber(value);
  return RegExp(r'^(0[35789]\d{8}|\+84[35789]\d{8}|84[35789]\d{8}|0084[35789]\d{8})$')
      .hasMatch(normalized);
}

class RegisterPage extends ConsumerStatefulWidget {
  const RegisterPage({super.key});

  @override
  ConsumerState<RegisterPage> createState() => _RegisterPageState();
}

class _RegisterPageState extends ConsumerState<RegisterPage> {
  final _phoneController = TextEditingController();
  final _fullNameController = TextEditingController();
  final _emailController = TextEditingController();
  final _passwordController = TextEditingController();
  final _otpController = TextEditingController();
  bool _isOtpStep = false;
  bool _isLoading = false;
  bool _showPassword = false;
  bool _termsAccepted = false;
  String? _errorMessage;

  @override
  void initState() {
    super.initState();
    _phoneController.addListener(_refreshPhoneValidation);
    _passwordController.addListener(_refreshPasswordChecklist);
  }

  @override
  void dispose() {
    _phoneController.removeListener(_refreshPhoneValidation);
    _passwordController.removeListener(_refreshPasswordChecklist);
    _phoneController.dispose();
    _fullNameController.dispose();
    _emailController.dispose();
    _passwordController.dispose();
    _otpController.dispose();
    super.dispose();
  }

  void _refreshPasswordChecklist() {
    if (mounted) {
      setState(() {});
    }
  }

  void _refreshPhoneValidation() {
    if (mounted) {
      setState(() {});
    }
  }

  bool get _isPhoneValid {
    return _isVietnamPhoneNumber(_phoneController.text);
  }

  bool get _shouldShowPhoneError {
    return _phoneController.text.trim().isNotEmpty && !_isPhoneValid;
  }

  bool get _isPasswordValid {
    return _passwordRules.every((rule) => rule.test(_passwordController.text));
  }

  bool get _canSubmitRegistrationDetails {
    return _isPhoneValid && _isPasswordValid && _termsAccepted;
  }

  Future<void> _sendOtp() async {
    if (!_isPhoneValid) {
      setState(() {
        _errorMessage = _vietnamPhoneMessage;
      });
      return;
    }
    if (!_isPasswordValid) {
      setState(() {
        _errorMessage = 'Password does not meet all requirements.';
      });
      return;
    }
    if (!_termsAccepted) {
      setState(() {
        _errorMessage = 'Please accept the Terms & Conditions.';
      });
      return;
    }
    setState(() {
      _isLoading = true;
      _errorMessage = null;
    });
    try {
      await ref.read(authApiProvider).sendRegisterOtp(
            email: _emailController.text,
          );
      if (mounted) {
        setState(() => _isOtpStep = true);
      }
    } on Object catch (error) {
      if (mounted) {
        setState(() => _errorMessage = error.toString());
      }
    } finally {
      if (mounted) {
        setState(() => _isLoading = false);
      }
    }
  }

  Future<void> _register() async {
    if (!_canSubmitRegistrationDetails) {
      setState(() {
        _errorMessage =
            'Please complete password requirements and accept the Terms & Conditions.';
      });
      return;
    }
    setState(() {
      _isLoading = true;
      _errorMessage = null;
    });
    try {
      await ref.read(authApiProvider).registerParent(
            phoneNumber: _phoneController.text,
            fullName: _fullNameController.text,
            email: _emailController.text,
            password: _passwordController.text,
            otpCode: _otpController.text,
            termsAccepted: _termsAccepted,
          );
      if (mounted) {
        context.go('/login');
      }
    } on Object catch (error) {
      if (mounted) {
        setState(() => _errorMessage = error.toString());
      }
    } finally {
      if (mounted) {
        setState(() => _isLoading = false);
      }
    }
  }

  Future<void> _showTermsDialog() async {
    await showDialog<void>(
      context: context,
      builder: (dialogContext) {
        return AlertDialog(
          title: const Text('Điều khoản & Điều kiện sử dụng VentourKids'),
          content: const SizedBox(
            width: double.maxFinite,
            child: SingleChildScrollView(child: _TermsContent()),
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.of(dialogContext).pop(),
              child: const Text('Đóng'),
            ),
            FilledButton(
              onPressed: () {
                setState(() => _termsAccepted = true);
                Navigator.of(dialogContext).pop();
              },
              child: const Text('Đồng ý'),
            ),
          ],
        );
      },
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Create account')),
      body: SafeArea(
        child: ListView(
          padding: const EdgeInsets.all(24),
          children: [
            Text(
              _isOtpStep ? 'Verify your email' : 'Parent registration',
              style: Theme.of(context).textTheme.headlineSmall,
            ),
            const SizedBox(height: 8),
            Text(
              _isOtpStep
                  ? 'Enter the 6-digit code sent to your email.'
                  : 'Enter account details to receive a 6-digit email code.',
            ),
            const SizedBox(height: 24),
            if (!_isOtpStep) ...[
              AppTextField(label: 'Full name', controller: _fullNameController),
              const SizedBox(height: 16),
              AppTextField(
                label: 'Phone number',
                controller: _phoneController,
                keyboardType: TextInputType.phone,
              ),
              if (_shouldShowPhoneError) ...[
                const SizedBox(height: 8),
                Text(
                  _vietnamPhoneMessage,
                  style: TextStyle(color: Theme.of(context).colorScheme.error),
                ),
              ],
              const SizedBox(height: 16),
              AppTextField(
                label: 'Email',
                controller: _emailController,
                keyboardType: TextInputType.emailAddress,
              ),
              const SizedBox(height: 16),
              AppTextField(
                label: 'Password',
                controller: _passwordController,
                obscureText: !_showPassword,
                suffixIcon: IconButton(
                  tooltip: _showPassword ? 'Hide password' : 'Show password',
                  icon: Icon(
                    _showPassword ? Icons.visibility_off : Icons.visibility,
                  ),
                  onPressed: () {
                    setState(() => _showPassword = !_showPassword);
                  },
                ),
              ),
              const SizedBox(height: 12),
              _PasswordChecklist(password: _passwordController.text),
              const SizedBox(height: 12),
              _TermsCheckbox(
                value: _termsAccepted,
                onChanged: (value) {
                  setState(() => _termsAccepted = value ?? false);
                },
                onViewTerms: _showTermsDialog,
              ),
            ] else ...[
              AppTextField(
                label: 'OTP',
                controller: _otpController,
                keyboardType: TextInputType.number,
              ),
            ],
            if (_errorMessage != null) ...[
              const SizedBox(height: 16),
              Text(
                _errorMessage!,
                style: TextStyle(color: Theme.of(context).colorScheme.error),
              ),
            ],
            const SizedBox(height: 24),
            AppButton(
              label: _isOtpStep ? 'Create account' : 'Sign Up',
              isLoading: _isLoading,
              onPressed: _isLoading
                  ? null
                  : (_isOtpStep ? _register : _sendOtp),
            ),
            TextButton(
              onPressed: _isLoading ? null : () => context.go('/login'),
              child: const Text('Back to login'),
            ),
          ],
        ),
      ),
    );
  }
}

class _PasswordChecklist extends StatelessWidget {
  const _PasswordChecklist({required this.password});

  final String password;

  @override
  Widget build(BuildContext context) {
    final colorScheme = Theme.of(context).colorScheme;

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        for (final rule in _passwordRules)
          Padding(
            padding: const EdgeInsets.only(bottom: 8),
            child: Row(
              children: [
                Icon(
                  rule.test(password)
                      ? Icons.check_circle
                      : Icons.radio_button_unchecked,
                  color: rule.test(password)
                      ? colorScheme.primary
                      : colorScheme.outline,
                  size: 18,
                ),
                const SizedBox(width: 8),
                Expanded(child: Text(rule.label)),
              ],
            ),
          ),
      ],
    );
  }
}

class _TermsCheckbox extends StatelessWidget {
  const _TermsCheckbox({
    required this.value,
    required this.onChanged,
    required this.onViewTerms,
  });

  final bool value;
  final ValueChanged<bool?> onChanged;
  final VoidCallback onViewTerms;

  @override
  Widget build(BuildContext context) {
    return DecoratedBox(
      decoration: BoxDecoration(
        border: Border.all(color: Theme.of(context).colorScheme.outlineVariant),
        borderRadius: BorderRadius.circular(8),
      ),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 10),
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Checkbox(value: value, onChanged: onChanged),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  const Text(
                    'Tôi đã đọc và đồng ý với Điều khoản & Điều kiện sử dụng VentourKids.',
                  ),
                  TextButton(
                    onPressed: onViewTerms,
                    style: TextButton.styleFrom(
                      padding: EdgeInsets.zero,
                      minimumSize: const Size(0, 36),
                      tapTargetSize: MaterialTapTargetSize.shrinkWrap,
                    ),
                    child: const Text('Xem điều khoản'),
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _TermsContent extends StatelessWidget {
  const _TermsContent();

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          'Version $_termsVersion',
          style: textTheme.labelMedium,
        ),
        const SizedBox(height: 12),
        for (final section in _termsSections) ...[
          Text(section.title, style: textTheme.titleSmall),
          const SizedBox(height: 4),
          Text(section.body),
          const SizedBox(height: 14),
        ],
      ],
    );
  }
}
