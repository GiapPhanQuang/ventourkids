import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../../../../shared/theme/app_theme.dart';

class AuthViewport extends StatelessWidget {
  const AuthViewport({required this.child, super.key});

  final Widget child;

  @override
  Widget build(BuildContext context) {
    return Center(
      child: ConstrainedBox(
        constraints: const BoxConstraints(maxWidth: 390),
        child: child,
      ),
    );
  }
}

class AuthBrandHero extends StatelessWidget {
  const AuthBrandHero({required this.subtitle, super.key});

  final String subtitle;

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;

    return Column(
      children: [
        const Icon(Icons.shield_outlined, color: Colors.white, size: 56),
        const SizedBox(height: 8),
        Text(
          'VENTOURKIDS',
          style: textTheme.headlineSmall?.copyWith(
            color: Colors.white,
            fontWeight: FontWeight.w700,
            letterSpacing: 3,
          ),
        ),
        const SizedBox(height: 4),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 24),
          child: Text(
            subtitle,
            textAlign: TextAlign.center,
            style: textTheme.bodyMedium?.copyWith(
              color: Colors.white.withValues(alpha: 0.90),
            ),
          ),
        ),
      ],
    );
  }
}

class AuthHeader extends StatelessWidget {
  const AuthHeader({required this.subtitle, super.key});

  final String subtitle;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: double.infinity,
      color: AppTheme.navy,
      padding: const EdgeInsets.fromLTRB(16, 40, 16, 24),
      child: SafeArea(bottom: false, child: AuthBrandHero(subtitle: subtitle)),
    );
  }
}

class AuthTopBar extends StatelessWidget {
  const AuthTopBar({required this.title, this.onBack, super.key});

  final String title;
  final VoidCallback? onBack;

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;

    return Container(
      color: AppTheme.navy,
      padding: const EdgeInsets.symmetric(horizontal: 16),
      child: SafeArea(
        bottom: false,
        child: SizedBox(
          height: 64,
          child: Row(
            children: [
              if (onBack != null)
                IconButton(
                  onPressed: onBack,
                  icon: const Icon(Icons.arrow_back, color: Colors.white),
                )
              else
                const SizedBox(width: 48),
              const SizedBox(width: 4),
              Expanded(
                child: Column(
                  mainAxisAlignment: MainAxisAlignment.center,
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      'VENTOURKIDS',
                      style: textTheme.headlineSmall?.copyWith(
                        color: Colors.white,
                        fontWeight: FontWeight.w900,
                        letterSpacing: 0,
                      ),
                    ),
                    Text(
                      title.toUpperCase(),
                      style: textTheme.labelSmall?.copyWith(
                        color: const Color(0xFFD6E4F9).withValues(alpha: 0.80),
                        fontWeight: FontWeight.w500,
                        letterSpacing: 1.2,
                      ),
                    ),
                  ],
                ),
              ),
              const SizedBox(width: 48),
            ],
          ),
        ),
      ),
    );
  }
}

class AuthFormCard extends StatelessWidget {
  const AuthFormCard({required this.child, super.key});

  final Widget child;

  @override
  Widget build(BuildContext context) {
    return Container(
      decoration: BoxDecoration(
        color: AppTheme.surfaceLowest,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(
          color: AppTheme.outlineVariant.withValues(alpha: 0.30),
        ),
        boxShadow: [
          BoxShadow(
            color: AppTheme.navy.withValues(alpha: 0.08),
            blurRadius: 12,
            offset: const Offset(0, 4),
          ),
        ],
      ),
      child: Padding(padding: const EdgeInsets.all(24), child: child),
    );
  }
}

class AuthVerificationCard extends StatelessWidget {
  const AuthVerificationCard({required this.child, super.key});

  final Widget child;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.all(24),
      decoration: BoxDecoration(
        color: Colors.white,
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: AppTheme.surfaceVariant),
        boxShadow: [
          BoxShadow(
            color: AppTheme.navy.withValues(alpha: 0.10),
            blurRadius: 16,
            offset: const Offset(0, 8),
          ),
        ],
      ),
      child: child,
    );
  }
}

class AuthField extends StatelessWidget {
  const AuthField({
    required this.label,
    required this.controller,
    required this.placeholder,
    required this.icon,
    super.key,
    this.keyboardType,
    this.obscureText = false,
    this.suffix,
    this.helperText,
    this.helperColor,
    this.errorText,
    this.onChanged,
    this.textInputAction,
    this.inputFormatters,
    this.isRequired = false,
  });

  final String label;
  final TextEditingController controller;
  final String placeholder;
  final IconData icon;
  final TextInputType? keyboardType;
  final bool obscureText;
  final Widget? suffix;
  final String? helperText;
  final Color? helperColor;
  final String? errorText;
  final ValueChanged<String>? onChanged;
  final TextInputAction? textInputAction;
  final List<TextInputFormatter>? inputFormatters;
  final bool isRequired;

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    final hasError = errorText != null;

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        RichText(
          text: TextSpan(
            style: textTheme.labelSmall?.copyWith(
              color: AppTheme.onSurfaceVariant,
              fontWeight: FontWeight.w500,
              letterSpacing: 0.5,
            ),
            children: [
              TextSpan(text: label),
              if (isRequired)
                const TextSpan(
                  text: ' *',
                  style: TextStyle(color: AppTheme.accentRed),
                ),
            ],
          ),
        ),
        const SizedBox(height: 4),
        SizedBox(
          height: 48,
          child: TextField(
            controller: controller,
            keyboardType: keyboardType,
            obscureText: obscureText,
            onChanged: onChanged,
            textInputAction: textInputAction,
            inputFormatters: inputFormatters,
            style: textTheme.bodyMedium?.copyWith(color: AppTheme.onSurface),
            decoration: InputDecoration(
              hintText: placeholder,
              hintStyle: textTheme.bodyMedium?.copyWith(
                color: AppTheme.onSurfaceVariant.withValues(alpha: 0.55),
              ),
              prefixIcon: Icon(icon, size: 20, color: AppTheme.outline),
              suffixIcon: suffix,
              filled: true,
              fillColor: AppTheme.surfaceLowest,
              contentPadding: const EdgeInsets.symmetric(
                horizontal: 16,
                vertical: 12,
              ),
              enabledBorder: OutlineInputBorder(
                borderRadius: BorderRadius.circular(8),
                borderSide: BorderSide(
                  color: hasError
                      ? AppTheme.accentRed
                      : AppTheme.outlineVariant,
                ),
              ),
              focusedBorder: OutlineInputBorder(
                borderRadius: BorderRadius.circular(8),
                borderSide: BorderSide(
                  color: hasError ? AppTheme.accentRed : AppTheme.secondary,
                  width: 2,
                ),
              ),
            ),
          ),
        ),
        if (errorText != null) ...[
          const SizedBox(height: 4),
          Row(
            children: [
              const Icon(Icons.error, size: 16, color: AppTheme.accentRed),
              const SizedBox(width: 4),
              Expanded(
                child: Text(
                  errorText!,
                  style: textTheme.bodySmall?.copyWith(
                    color: AppTheme.accentRed,
                  ),
                ),
              ),
            ],
          ),
        ] else if (helperText != null) ...[
          const SizedBox(height: 4),
          Row(
            children: [
              Icon(
                Icons.check_circle,
                size: 16,
                color: helperColor ?? AppTheme.accentGreen,
              ),
              const SizedBox(width: 4),
              Expanded(
                child: Text(
                  helperText!,
                  style: textTheme.bodySmall?.copyWith(
                    color: helperColor ?? AppTheme.accentGreen,
                  ),
                ),
              ),
            ],
          ),
        ],
      ],
    );
  }
}

class AuthActionButton extends StatelessWidget {
  const AuthActionButton({
    required this.label,
    required this.onPressed,
    super.key,
    this.filled = true,
    this.pill = false,
    this.isLoading = false,
    this.trailing,
  });

  final String label;
  final VoidCallback? onPressed;
  final bool filled;
  final bool pill;
  final bool isLoading;
  final Widget? trailing;

  @override
  Widget build(BuildContext context) {
    final textStyle = Theme.of(context).textTheme.labelSmall?.copyWith(
      fontWeight: FontWeight.w700,
      letterSpacing: 0.5,
    );
    final child = isLoading
        ? const SizedBox.square(
            dimension: 20,
            child: CircularProgressIndicator(strokeWidth: 2),
          )
        : Row(
            mainAxisAlignment: MainAxisAlignment.center,
            mainAxisSize: MainAxisSize.min,
            children: [
              Text(label),
              if (trailing != null) ...[const SizedBox(width: 8), trailing!],
            ],
          );

    if (filled) {
      return FilledButton(
        onPressed: isLoading ? null : onPressed,
        style: FilledButton.styleFrom(
          backgroundColor: AppTheme.secondary,
          foregroundColor: Colors.white,
          minimumSize: const Size.fromHeight(48),
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(pill ? 999 : 8),
          ),
          textStyle: textStyle,
        ),
        child: child,
      );
    }

    return OutlinedButton(
      onPressed: onPressed,
      style: OutlinedButton.styleFrom(
        foregroundColor: AppTheme.secondary,
        minimumSize: const Size.fromHeight(48),
        side: const BorderSide(color: AppTheme.outlineVariant),
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(pill ? 999 : 8),
        ),
        textStyle: textStyle,
      ),
      child: child,
    );
  }
}

class AuthSocialButton extends StatelessWidget {
  const AuthSocialButton({
    required this.label,
    required this.leading,
    this.onPressed,
    super.key,
  });

  final String label;
  final Widget leading;
  final VoidCallback? onPressed;

  @override
  Widget build(BuildContext context) {
    return OutlinedButton(
      onPressed: onPressed ?? () {},
      style: OutlinedButton.styleFrom(
        foregroundColor: AppTheme.onSurface,
        backgroundColor: AppTheme.surfaceLowest,
        minimumSize: const Size.fromHeight(48),
        side: const BorderSide(color: AppTheme.outlineVariant),
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(999)),
        textStyle: Theme.of(context).textTheme.labelSmall?.copyWith(
          fontWeight: FontWeight.w700,
          letterSpacing: 0.5,
        ),
      ),
      child: Row(
        mainAxisAlignment: MainAxisAlignment.center,
        children: [leading, const SizedBox(width: 8), Text(label)],
      ),
    );
  }
}

class AuthDivider extends StatelessWidget {
  const AuthDivider({required this.label, super.key});

  final String label;

  @override
  Widget build(BuildContext context) {
    return Row(
      children: [
        const Expanded(child: Divider(color: AppTheme.outlineVariant)),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 16),
          child: Text(
            label,
            style: Theme.of(
              context,
            ).textTheme.labelSmall?.copyWith(color: AppTheme.onSurfaceVariant),
          ),
        ),
        const Expanded(child: Divider(color: AppTheme.outlineVariant)),
      ],
    );
  }
}

class TrustNote extends StatelessWidget {
  const TrustNote({required this.text, super.key});

  final String text;

  @override
  Widget build(BuildContext context) {
    return Row(
      mainAxisAlignment: MainAxisAlignment.center,
      children: [
        const Icon(Icons.security, size: 16, color: AppTheme.accentGreen),
        const SizedBox(width: 4),
        Flexible(
          child: Text(
            text,
            textAlign: TextAlign.center,
            style: Theme.of(context).textTheme.bodySmall?.copyWith(
              color: AppTheme.onSurfaceVariant,
              height: 1.4,
            ),
          ),
        ),
      ],
    );
  }
}

class RequirementChip extends StatelessWidget {
  const RequirementChip({required this.label, required this.isMet, super.key});

  final String label;
  final bool isMet;

  @override
  Widget build(BuildContext context) {
    final color = isMet ? AppTheme.accentGreen : AppTheme.outline;

    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        Icon(
          isMet ? Icons.check_circle : Icons.radio_button_unchecked,
          color: color,
          size: 18,
        ),
        const SizedBox(width: 6),
        Text(
          label,
          style: Theme.of(context).textTheme.bodySmall?.copyWith(color: color),
        ),
      ],
    );
  }
}

class AuthStepper extends StatelessWidget {
  const AuthStepper({
    required this.currentStep,
    super.key,
    this.completedStepCount = 0,
  });

  final int currentStep;
  final int completedStepCount;

  @override
  Widget build(BuildContext context) {
    return Container(
      color: AppTheme.surfaceLowest,
      padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 16),
      child: SafeArea(
        top: false,
        bottom: false,
        child: AuthViewport(
          child: Row(
            children: [
              _StepItem(
                index: 1,
                label: 'Tài khoản',
                isActive: currentStep == 1,
                isCompleted: completedStepCount >= 1,
              ),
              _StepLine(isCompleted: completedStepCount >= 1),
              _StepItem(
                index: 2,
                label: 'Xác minh',
                isActive: currentStep == 2,
                isCompleted: completedStepCount >= 2,
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class AuthOtpProgress extends StatelessWidget {
  const AuthOtpProgress({super.key});

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 20, 16, 40),
      child: AuthViewport(
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            const Expanded(
              child: _LargeStepItem(
                icon: Icons.check,
                label: 'Tài khoản',
                color: AppTheme.accentGreen,
                isIcon: true,
              ),
            ),
            Expanded(
              child: Container(
                height: 2,
                margin: const EdgeInsets.only(top: 20),
                color: AppTheme.accentGreen,
              ),
            ),
            const Expanded(
              child: _LargeStepItem(
                label: 'Xác minh',
                color: AppTheme.secondary,
                index: 2,
                isActive: true,
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class VerificationIcon extends StatelessWidget {
  const VerificationIcon({super.key});

  @override
  Widget build(BuildContext context) {
    return Container(
      width: 64,
      height: 64,
      alignment: Alignment.center,
      decoration: BoxDecoration(
        color: AppTheme.secondary.withValues(alpha: 0.10),
        shape: BoxShape.circle,
      ),
      child: const Icon(
        Icons.sms_outlined,
        color: AppTheme.secondary,
        size: 32,
      ),
    );
  }
}

class _StepItem extends StatelessWidget {
  const _StepItem({
    required this.index,
    required this.label,
    required this.isActive,
    required this.isCompleted,
  });

  final int index;
  final String label;
  final bool isActive;
  final bool isCompleted;

  @override
  Widget build(BuildContext context) {
    final color = isCompleted
        ? AppTheme.accentGreen
        : isActive
        ? AppTheme.secondary
        : AppTheme.onSurfaceVariant;

    return Expanded(
      child: Column(
        children: [
          Container(
            width: 32,
            height: 32,
            alignment: Alignment.center,
            decoration: BoxDecoration(
              color: isCompleted
                  ? AppTheme.accentGreen
                  : isActive
                  ? AppTheme.secondary
                  : AppTheme.surfaceVariant,
              shape: BoxShape.circle,
            ),
            child: isCompleted
                ? const Icon(Icons.check, color: Colors.white, size: 18)
                : Text(
                    '$index',
                    style: Theme.of(context).textTheme.labelSmall?.copyWith(
                      color: isActive
                          ? Colors.white
                          : AppTheme.onSurfaceVariant,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
          ),
          const SizedBox(height: 4),
          Text(
            label,
            textAlign: TextAlign.center,
            style: Theme.of(context).textTheme.labelSmall?.copyWith(
              color: color,
              fontWeight: isActive ? FontWeight.w700 : FontWeight.w500,
            ),
          ),
        ],
      ),
    );
  }
}

class _LargeStepItem extends StatelessWidget {
  const _LargeStepItem({
    required this.label,
    required this.color,
    this.icon,
    this.index,
    this.isIcon = false,
    this.isActive = false,
  });

  final String label;
  final Color color;
  final IconData? icon;
  final int? index;
  final bool isIcon;
  final bool isActive;

  @override
  Widget build(BuildContext context) {
    return Column(
      children: [
        Container(
          width: 40,
          height: 40,
          alignment: Alignment.center,
          decoration: BoxDecoration(
            color: color,
            shape: BoxShape.circle,
            boxShadow: isActive
                ? [
                    BoxShadow(
                      color: color.withValues(alpha: 0.20),
                      blurRadius: 0,
                      spreadRadius: 4,
                    ),
                  ]
                : null,
          ),
          child: isIcon
              ? Icon(icon, color: Colors.white, size: 22)
              : Text(
                  '${index ?? ''}',
                  style: Theme.of(context).textTheme.titleMedium?.copyWith(
                    color: Colors.white,
                    fontWeight: FontWeight.w700,
                  ),
                ),
        ),
        const SizedBox(height: 8),
        Text(
          label,
          style: Theme.of(context).textTheme.labelSmall?.copyWith(
            color: color,
            fontWeight: isActive ? FontWeight.w700 : FontWeight.w500,
          ),
        ),
      ],
    );
  }
}

class _StepLine extends StatelessWidget {
  const _StepLine({required this.isCompleted});

  final bool isCompleted;

  @override
  Widget build(BuildContext context) {
    return Expanded(
      child: Container(
        height: 2,
        margin: const EdgeInsets.only(bottom: 20),
        color: isCompleted ? AppTheme.accentGreen : AppTheme.outlineVariant,
      ),
    );
  }
}
