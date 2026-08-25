import 'dart:convert';

import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ventourkid_mobile/core/storage/secure_token_storage.dart';

/// Builds a syntactically valid (unsigned) JWT carrying only the claims
/// tests need — `hasUsableSession()` only ever reads the payload locally.
String _fakeJwt(Map<String, dynamic> payload) {
  String encode(Object value) =>
      base64Url.encode(utf8.encode(jsonEncode(value))).replaceAll('=', '');
  final header = encode({'alg': 'none', 'typ': 'JWT'});
  final body = encode(payload);
  return '$header.$body.signature';
}

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  setUp(() {
    FlutterSecureStorage.setMockInitialValues(<String, String>{});
  });

  test(
    'AUTH-TC-MOB-001 stores and clears both tokens in secure storage',
    () async {
      final storage = SecureTokenStorage();

      await storage.saveAccessToken('sensitive-access-token');
      await storage.saveRefreshToken('sensitive-refresh-token');

      expect(await storage.getAccessToken(), 'sensitive-access-token');
      expect(await storage.getRefreshToken(), 'sensitive-refresh-token');

      await storage.clearTokens();

      expect(await storage.getAccessToken(), isNull);
      expect(await storage.getRefreshToken(), isNull);
    },
  );

  group('hasUsableSession', () {
    test('false when no token is stored at all', () async {
      final storage = SecureTokenStorage();
      expect(await storage.hasUsableSession(), isFalse);
    });

    test('true when the access token exp is still in the future', () async {
      final storage = SecureTokenStorage();
      final future = DateTime.now()
              .toUtc()
              .add(const Duration(minutes: 30))
              .millisecondsSinceEpoch ~/
          1000;
      await storage.saveAccessToken(_fakeJwt({'exp': future}));

      expect(await storage.hasUsableSession(), isTrue);
    });

    test(
      'true when the access token exp has passed but a refresh token exists '
      '(offline-tolerant fallback — the Dio interceptor can still mint a '
      'fresh access token)',
      () async {
        final storage = SecureTokenStorage();
        final past = DateTime.now()
                .toUtc()
                .subtract(const Duration(minutes: 30))
                .millisecondsSinceEpoch ~/
            1000;
        await storage.saveAccessToken(_fakeJwt({'exp': past}));
        await storage.saveRefreshToken('still-good-refresh-token');

        expect(await storage.hasUsableSession(), isTrue);
      },
    );

    test(
      'false when the access token exp has passed and there is no refresh token',
      () async {
        final storage = SecureTokenStorage();
        final past = DateTime.now()
                .toUtc()
                .subtract(const Duration(minutes: 30))
                .millisecondsSinceEpoch ~/
            1000;
        await storage.saveAccessToken(_fakeJwt({'exp': past}));

        expect(await storage.hasUsableSession(), isFalse);
      },
    );

    test(
      'true for a well-formed token with no exp claim (ambiguous legacy shape)',
      () async {
        final storage = SecureTokenStorage();
        await storage.saveAccessToken(_fakeJwt({'sub': 'account-1'}));

        expect(await storage.hasUsableSession(), isTrue);
      },
    );
  });
}
