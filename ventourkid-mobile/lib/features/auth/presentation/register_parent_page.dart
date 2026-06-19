import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../../../shared/theme/app_theme.dart';
import '../../../shared/widgets/app_button.dart';
import '../../../shared/widgets/app_text_field.dart';
import 'widgets/auth_scaffold.dart';

class RegisterParentPage extends StatefulWidget {
  const RegisterParentPage({super.key});

  @override
  State<RegisterParentPage> createState() => _RegisterParentPageState();
}

class _RegisterParentPageState extends State<RegisterParentPage> {
  final _nameController = TextEditingController(text: 'Nguyễn Minh Anh');
  final _phoneController = TextEditingController(text: '090 123 4567');
  final _emailController = TextEditingController(text: 'phuhuynh@email.com');
  final _passwordController = TextEditingController(text: 'Ventour123');
  final _confirmPasswordController = TextEditingController(text: 'Ventour123');
  bool _acceptTerms = true;
  bool _obscurePassword = true;
  bool _obscureConfirmPassword = true;

  @override
  void dispose() {
    _nameController.dispose();
    _phoneController.dispose();
    _emailController.dispose();
    _passwordController.dispose();
    _confirmPasswordController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return AuthScaffold(
      title: 'Đăng ký tài khoản Phụ huynh',
      subtitle: 'Tạo tài khoản phụ huynh để theo dõi hành trình của con.',
      children: [
        const _RegisterProgress(),
        const SizedBox(height: 16),
        AuthCard(
          children: [
            const AuthSectionTitle(
              title: 'Thông tin tài khoản',
              subtitle: 'Thông tin này dùng để xác minh và bảo vệ tài khoản.',
            ),
            const SizedBox(height: 24),
            AppTextField(
              label: 'Họ và tên phụ huynh',
              hintText: 'Nguyễn Minh Anh',
              controller: _nameController,
              prefixIcon: const Icon(Icons.person_outline),
            ),
            const SizedBox(height: 16),
            AppTextField(
              label: 'Số điện thoại',
              hintText: '090 123 4567',
              controller: _phoneController,
              keyboardType: TextInputType.phone,
              prefixIcon: const Icon(Icons.phone_outlined),
              helperText: 'Số điện thoại hợp lệ',
              helperStyle: const TextStyle(
                color: AppTheme.accentGreen,
                fontWeight: FontWeight.w600,
              ),
            ),
            const SizedBox(height: 16),
            AppTextField(
              label: 'Email',
              hintText: 'phuhuynh@email.com',
              controller: _emailController,
              keyboardType: TextInputType.emailAddress,
              prefixIcon: const Icon(Icons.mail_outline),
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
            ),
            const SizedBox(height: 12),
            const Wrap(
              spacing: 12,
              runSpacing: 8,
              children: [
                RequirementChip(label: 'Tối thiểu 8 ký tự', isMet: true),
                RequirementChip(label: 'Có chữ và số', isMet: true),
                RequirementChip(label: 'Có ký tự đặc biệt', isMet: false),
              ],
            ),
            const SizedBox(height: 16),
            AppTextField(
              label: 'Xác nhận mật khẩu',
              controller: _confirmPasswordController,
              obscureText: _obscureConfirmPassword,
              prefixIcon: const Icon(Icons.lock_outline),
              suffixIcon: IconButton(
                tooltip: _obscureConfirmPassword
                    ? 'Hiện mật khẩu'
                    : 'Ẩn mật khẩu',
                onPressed: () {
                  setState(() {
                    _obscureConfirmPassword = !_obscureConfirmPassword;
                  });
                },
                icon: Icon(
                  _obscureConfirmPassword
                      ? Icons.visibility_outlined
                      : Icons.visibility_off_outlined,
                ),
              ),
            ),
            const SizedBox(height: 8),
            Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Checkbox(
                  value: _acceptTerms,
                  activeColor: AppTheme.accentGreen,
                  onChanged: (value) {
                    setState(() => _acceptTerms = value ?? false);
                  },
                ),
                Expanded(
                  child: Padding(
                    padding: const EdgeInsets.only(top: 12),
                    child: RichText(
                      text: TextSpan(
                        style: Theme.of(context).textTheme.bodyMedium,
                        children: const [
                          TextSpan(text: 'Tôi đồng ý với '),
                          TextSpan(
                            text: 'Điều khoản sử dụng',
                            style: TextStyle(
                              color: Color(0xFF2B6CB0),
                              fontWeight: FontWeight.w600,
                            ),
                          ),
                          TextSpan(text: ' và '),
                          TextSpan(
                            text: 'Chính sách quyền riêng tư',
                            style: TextStyle(
                              color: Color(0xFF2B6CB0),
                              fontWeight: FontWeight.w600,
                            ),
                          ),
                        ],
                      ),
                    ),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 16),
            AppButton(
              label: 'Tạo tài khoản',
              onPressed: _acceptTerms ? () {} : null,
            ),
            const SizedBox(height: 16),
            Center(
              child: TextButton(
                onPressed: () => context.go('/login'),
                child: const Text('Đã có tài khoản? Đăng nhập'),
              ),
            ),
          ],
        ),
      ],
    );
  }
}

class _RegisterProgress extends StatelessWidget {
  const _RegisterProgress();

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: Colors.white,
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: const Color(0xFFE4E2E3)),
      ),
      child: Row(
        children: const [
          Expanded(
            child: _ProgressStep(
              icon: Icons.person_add_alt_1_outlined,
              label: 'Tài khoản',
              isActive: true,
            ),
          ),
          _ProgressLine(),
          Expanded(
            child: _ProgressStep(
              icon: Icons.verified_outlined,
              label: 'Xác minh',
              isActive: false,
            ),
          ),
          _ProgressLine(),
          Expanded(
            child: _ProgressStep(
              icon: Icons.child_care_outlined,
              label: 'Liên kết trẻ',
              isActive: false,
            ),
          ),
        ],
      ),
    );
  }
}

class _ProgressStep extends StatelessWidget {
  const _ProgressStep({
    required this.icon,
    required this.label,
    required this.isActive,
  });

  final IconData icon;
  final String label;
  final bool isActive;

  @override
  Widget build(BuildContext context) {
    final color = isActive ? const Color(0xFF2B6CB0) : const Color(0xFF74777D);

    return Column(
      children: [
        Container(
          width: 40,
          height: 40,
          decoration: BoxDecoration(
            color: isActive ? const Color(0xFFEAF2FC) : const Color(0xFFF0EDEE),
            shape: BoxShape.circle,
          ),
          child: Icon(icon, color: color, size: 20),
        ),
        const SizedBox(height: 8),
        Text(
          label,
          textAlign: TextAlign.center,
          style: Theme.of(context).textTheme.bodySmall?.copyWith(
            color: color,
            fontWeight: isActive ? FontWeight.w700 : FontWeight.w500,
          ),
        ),
      ],
    );
  }
}

class _ProgressLine extends StatelessWidget {
  const _ProgressLine();

  @override
  Widget build(BuildContext context) {
    return Container(
      width: 20,
      height: 1,
      margin: const EdgeInsets.only(bottom: 28),
      color: const Color(0xFFC4C6CC),
    );
  }
}
