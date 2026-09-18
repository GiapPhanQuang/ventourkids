import 'package:flutter/material.dart';

import '../theme/app_theme.dart';
import '../utils/media_url.dart';

class MediaPosterImage extends StatelessWidget {
  const MediaPosterImage({
    super.key,
    required this.source,
    this.fit = BoxFit.cover,
    this.fallback,
  });

  final String? source;
  final BoxFit fit;
  final Widget? fallback;

  @override
  Widget build(BuildContext context) {
    final value = source?.trim() ?? '';
    if (value.isEmpty) {
      return fallback ?? const _PosterFallback();
    }
    final bytes = decodeInlineImageBytes(value);
    if (bytes != null) {
      return Image.memory(
        bytes,
        fit: fit,
        errorBuilder: (context, error, stackTrace) =>
            fallback ?? const _PosterFallback(),
      );
    }
    final url = resolveMediaUrl(value);
    if (!isViewableMediaUrl(url)) {
      return fallback ?? const _PosterFallback();
    }
    return Image.network(
      url,
      fit: fit,
      loadingBuilder: (context, child, progress) {
        if (progress == null) return child;
        return const ColoredBox(
          color: Colors.black12,
          child: Center(
            child: SizedBox.square(
              dimension: 22,
              child: CircularProgressIndicator(strokeWidth: 2),
            ),
          ),
        );
      },
      errorBuilder: (context, error, stackTrace) =>
          fallback ?? const _PosterFallback(),
    );
  }
}

class _PosterFallback extends StatelessWidget {
  const _PosterFallback();

  @override
  Widget build(BuildContext context) {
    return ColoredBox(
      color: AppTheme.outlineVariant.withValues(alpha: 0.35),
      child: const Center(
        child: Icon(Icons.perm_media_outlined),
      ),
    );
  }
}
