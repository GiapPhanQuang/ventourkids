import '../../core/config/app_config.dart';

String resolveMediaUrl(String value) {
  final uri = Uri.tryParse(value);
  if (uri == null) return value;
  if (uri.hasScheme) return value;
  final base = Uri.parse(AppConfig.apiBaseUrl);
  final origin = base.replace(path: '', query: '', fragment: '');
  return origin.resolve(value).toString();
}
