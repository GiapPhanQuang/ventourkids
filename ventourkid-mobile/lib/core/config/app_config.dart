class AppConfig {
  static const String apiBaseUrl = String.fromEnvironment(
    'API_BASE_URL',
    defaultValue: 'http://192.168.1.16:8080',
  );

  static const String appEnv = String.fromEnvironment(
    'APP_ENV',
    defaultValue: 'local',
  );

  static const String googleClientId = String.fromEnvironment(
    'GOOGLE_CLIENT_ID',
    defaultValue:
        '356287825696-rjcnj6dam3n0r4sk5sor670hufg7n1cl.apps.googleusercontent.com',
  );

  static const String trackasiaStyleUrl = String.fromEnvironment(
    'TRACKASIA_STYLE_URL',
    defaultValue:
        'https://maps.track-asia.com/styles/v1/streets.json?key=6fa8264e1782337112b6aaddf16a6ce567',
  );
}
