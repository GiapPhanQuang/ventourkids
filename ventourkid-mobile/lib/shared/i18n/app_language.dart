import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:shared_preferences/shared_preferences.dart';

class AppLanguage {
  const AppLanguage({
    required this.code,
    required this.shortLabel,
    required this.label,
  });

  final String code;
  final String shortLabel;
  final String label;
}

const appLanguages = [
  AppLanguage(code: 'vi', shortLabel: 'VI', label: 'Tiếng Việt'),
  AppLanguage(code: 'en', shortLabel: 'EN', label: 'English'),
  AppLanguage(code: 'ko', shortLabel: 'KO', label: '한국어'),
];

const defaultAppLanguage = AppLanguage(
  code: 'vi',
  shortLabel: 'VI',
  label: 'Tiếng Việt',
);

class AppLanguageController extends StateNotifier<AppLanguage> {
  AppLanguageController() : super(defaultAppLanguage) {
    _load();
  }

  static const _storageKey = 'ventourkids.language';

  Future<void> _load() async {
    final prefs = await SharedPreferences.getInstance();
    final savedCode = prefs.getString(_storageKey);
    final saved = _find(savedCode);
    if (saved != null) state = saved;
  }

  Future<void> setLanguage(String code) async {
    final next = _find(code) ?? defaultAppLanguage;
    if (next.code == state.code) return;
    state = next;
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString(_storageKey, next.code);
  }

  static AppLanguage? _find(String? code) {
    for (final language in appLanguages) {
      if (language.code == code) return language;
    }
    return null;
  }
}

final appLanguageControllerProvider =
    StateNotifierProvider<AppLanguageController, AppLanguage>(
      (ref) => AppLanguageController(),
    );
