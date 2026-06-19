import 'package:flutter_test/flutter_test.dart';
import 'package:ventourkid_mobile/core/error/app_failure.dart';
import 'package:ventourkid_mobile/core/storage/token_storage.dart';
import 'package:ventourkid_mobile/features/auth/data/datasources/auth_remote_data_source.dart';
import 'package:ventourkid_mobile/features/auth/data/models/auth_tokens_model.dart';
import 'package:ventourkid_mobile/features/auth/data/repositories/auth_repository_impl.dart';
import 'package:ventourkid_mobile/features/auth/domain/entities/register_draft.dart';

void main() {
  group('AuthRepositoryImpl', () {
    test('lưu access token và refresh token sau khi đăng nhập', () async {
      final storage = _FakeTokenStorage();
      final repository = AuthRepositoryImpl(
        remoteDataSource: _FakeAuthRemoteDataSource(),
        tokenStorage: storage,
      );

      await repository.login(
        identifier: 'parent@example.com',
        password: 'password1!',
        deviceId: 'test-device',
      );

      expect(storage.accessToken, 'access-token');
      expect(storage.refreshToken, 'refresh-token');
      expect(await repository.isAuthenticated(), isTrue);
    });

    test('xóa phiên đăng nhập thông qua token storage', () async {
      final storage = _FakeTokenStorage()
        ..accessToken = 'access-token'
        ..refreshToken = 'refresh-token';
      final repository = AuthRepositoryImpl(
        remoteDataSource: _FakeAuthRemoteDataSource(),
        tokenStorage: storage,
      );

      await repository.logout();

      expect(storage.accessToken, isNull);
      expect(storage.refreshToken, isNull);
      expect(await repository.isAuthenticated(), isFalse);
    });

    test('không để lỗi data source vượt qua repository boundary', () async {
      final repository = AuthRepositoryImpl(
        remoteDataSource: _FailingAuthRemoteDataSource(),
        tokenStorage: _FakeTokenStorage(),
      );

      await expectLater(
        repository.login(identifier: 'parent@example.com', password: 'wrong'),
        throwsA(isA<AppFailure>()),
      );
    });
  });
}

class _FakeAuthRemoteDataSource implements AuthRemoteDataSource {
  @override
  Future<AuthTokensModel> login({
    required String identifier,
    required String password,
    String? deviceId,
  }) async {
    return const AuthTokensModel(
      accessToken: 'access-token',
      refreshToken: 'refresh-token',
      tokenType: 'Bearer',
      expiresIn: 900,
    );
  }

  @override
  Future<void> register(RegisterDraft draft, String otpCode) async {}

  @override
  Future<void> sendRegisterOtp({required String phoneNumber}) async {}
}

class _FailingAuthRemoteDataSource extends _FakeAuthRemoteDataSource {
  @override
  Future<AuthTokensModel> login({
    required String identifier,
    required String password,
    String? deviceId,
  }) {
    throw StateError('remote failure');
  }
}

class _FakeTokenStorage implements TokenStorage {
  String? accessToken;
  String? refreshToken;

  @override
  Future<void> clearTokens() async {
    accessToken = null;
    refreshToken = null;
  }

  @override
  Future<String?> getAccessToken() async => accessToken;

  @override
  Future<String?> getRefreshToken() async => refreshToken;

  @override
  Future<void> saveAccessToken(String token) async {
    accessToken = token;
  }

  @override
  Future<void> saveRefreshToken(String token) async {
    refreshToken = token;
  }
}
