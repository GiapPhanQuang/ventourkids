import 'dart:convert';
import 'dart:typed_data';

import '../../core/config/app_config.dart';

String resolveMediaUrl(String value) {
  final trimmed = value.trim();
  if (trimmed.isEmpty) return '';
  final uri = Uri.tryParse(trimmed);
  if (uri == null) return trimmed;
  if (uri.hasScheme) {
    return uri.isScheme('http') || uri.isScheme('https') ? trimmed : '';
  }
  final base = Uri.parse(AppConfig.apiBaseUrl);
  final origin = base.replace(path: '', query: '', fragment: '');
  return origin.resolve(trimmed).toString();
}

bool isViewableMediaUrl(String value) {
  final resolved = resolveMediaUrl(value);
  if (resolved.isEmpty) return false;
  final uri = Uri.tryParse(resolved);
  return uri != null && (uri.isScheme('http') || uri.isScheme('https'));
}

bool hasMediaPoster(String? value) {
  final source = value?.trim() ?? '';
  if (source.isEmpty) return false;
  return decodeInlineImageBytes(source) != null || isViewableMediaUrl(source);
}

Uint8List? decodeInlineImageBytes(String value) {
  var payload = value.trim();
  if (payload.isEmpty) return null;
  final marker = payload.indexOf('base64,');
  if (marker >= 0) {
    payload = payload.substring(marker + 7);
  } else if (payload.startsWith('http://') || payload.startsWith('https://')) {
    return null;
  } else if (!RegExp(r'^[A-Za-z0-9+/=\s]+$').hasMatch(payload) ||
      payload.length < 32) {
    return null;
  }
  try {
    return base64Decode(payload.replaceAll(RegExp(r'\s'), ''));
  } catch (_) {
    return null;
  }
}
