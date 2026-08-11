import 'package:flutter/foundation.dart';

class AppConfig {
  static String get apiBaseUrl {
    const configured = String.fromEnvironment('API_BASE_URL', defaultValue: '');
    if (configured.isNotEmpty) return configured;
    if (kIsWeb) {
      return 'http://localhost:18080/api';
    }
    return 'https://john-truly-slide-setup.trycloudflare.com/api';
  }

  static const String appEnv = String.fromEnvironment(
    'APP_ENV',
    defaultValue: 'local',
  );

  static const String googleClientId = String.fromEnvironment(
    'GOOGLE_CLIENT_ID',
    defaultValue:
        '356287825696-rjcnj6dam3n0r4sk5sor670hufg7n1cl.apps.googleusercontent.com',
  );

  static const String map4dAccessKey = String.fromEnvironment(
    'MAP4D_ACCESS_KEY',
    defaultValue: '28a1b483b5489fa57f38459d36a358db',
  );
}
