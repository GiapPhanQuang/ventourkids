import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../theme/app_theme.dart';
import 'app_language.dart';

class LanguageSwitcher extends ConsumerWidget {
  const LanguageSwitcher({super.key, this.compact = true, this.onChanged});

  final bool compact;
  final VoidCallback? onChanged;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final language = ref.watch(appLanguageControllerProvider);

    return PopupMenuButton<String>(
      tooltip: 'Chọn ngôn ngữ',
      initialValue: language.code,
      onSelected: (code) async {
        await ref
            .read(appLanguageControllerProvider.notifier)
            .setLanguage(code);
        onChanged?.call();
      },
      itemBuilder: (context) => [
        for (final item in appLanguages)
          PopupMenuItem<String>(
            value: item.code,
            child: Row(
              children: [
                SizedBox(
                  width: 34,
                  child: Text(
                    item.shortLabel,
                    style: const TextStyle(fontWeight: FontWeight.w800),
                  ),
                ),
                Expanded(child: Text(item.label)),
                if (item.code == language.code)
                  const Icon(Icons.check_rounded, size: 18),
              ],
            ),
          ),
      ],
      child: Container(
        height: compact ? 34 : 38,
        padding: const EdgeInsets.symmetric(horizontal: 10),
        decoration: BoxDecoration(
          border: Border.all(color: AppTheme.neutral200),
          borderRadius: BorderRadius.circular(999),
          color: AppTheme.surface,
        ),
        child: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            const Icon(Icons.language_rounded, size: 18),
            const SizedBox(width: 4),
            Text(
              language.shortLabel,
              style: Theme.of(
                context,
              ).textTheme.labelMedium?.copyWith(fontWeight: FontWeight.w800),
            ),
          ],
        ),
      ),
    );
  }
}
