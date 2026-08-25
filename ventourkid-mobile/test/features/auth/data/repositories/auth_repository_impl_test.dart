import 'package:flutter_test/flutter_test.dart';
import 'package:ventourkid_mobile/core/error/app_failure.dart';
import 'package:ventourkid_mobile/core/network/api_exception.dart';
import 'package:ventourkid_mobile/core/device/device_id_provider.dart';
import 'package:ventourkid_mobile/core/storage/token_storage.dart';
import 'package:ventourkid_mobile/features/auth/data/datasources/auth_remote_data_source.dart';
import 'package:ventourkid_mobile/features/auth/data/models/accept_invitation_model.dart';
import 'package:ventourkid_mobile/features/auth/data/models/auth_tokens_model.dart';
import 'package:ventourkid_mobile/features/auth/data/repositories/auth_repository_impl.dart';
import 'package:ventourkid_mobile/features/auth/domain/entities/register_draft.dart';

void main() {
  group('AuthRepositoryImpl', () {
    test('lưu access token và refresh token sau khi đăng nhập', () async {
      final storage = _FakeTokenStorage();
      final remoteDataSource = _FakeAuthRemoteDataSource();
      final repository = AuthRepositoryImpl(
        remoteDataSource: remoteDataSource,
        tokenStorage: storage,
        deviceIdProvider: _FakeDeviceIdProvider(),
      );

      await repository.login(
        identifier: 'parent@example.com',
        password: 'password1!',
      );

      expect(storage.accessToken, 'access-token');
      expect(storage.refreshToken, 'refresh-token');
      expect(remoteDataSource.loginDeviceId, 'test-device');
      expect(await repository.isAuthenticated(), isTrue);
      // isAuthenticated is local-only (token presence/exp) — it must never
      // touch the network, so a fresh login shouldn't trigger validateSession.
      expect(remoteDataSource.sessionValidated, isFalse);
    });

    test('xóa phiên đăng nhập thông qua token storage', () async {
      final storage = _FakeTokenStorage()
        ..accessToken = 'access-token'
        ..refreshToken = 'refresh-token';
      final remoteDataSource = _FakeAuthRemoteDataSource();
      final repository = AuthRepositoryImpl(
        remoteDataSource: remoteDataSource,
        tokenStorage: storage,
        deviceIdProvider: _FakeDeviceIdProvider(),
      );

      await repository.logout();

      expect(storage.accessToken, isNull);
      expect(storage.refreshToken, isNull);
      expect(remoteDataSource.logoutRefreshToken, 'refresh-token');
      expect(await repository.isAuthenticated(), isFalse);
    });

    test('không để lỗi data source vượt qua repository boundary', () async {
      final repository = AuthRepositoryImpl(
        remoteDataSource: _FailingAuthRemoteDataSource(),
        tokenStorage: _FakeTokenStorage(),
        deviceIdProvider: _FakeDeviceIdProvider(),
      );

      await expectLater(
        repository.login(identifier: 'parent@example.com', password: 'wrong'),
        throwsA(isA<AppFailure>()),
      );
    });

    test(
      'isAuthenticated không gọi mạng — vẫn true dù validateSession lỗi mạng',
      () async {
        final storage = _FakeTokenStorage()
          ..accessToken = 'access-token'
          ..refreshToken = 'refresh-token';
        final repository = AuthRepositoryImpl(
          remoteDataSource: _FailingSessionDataSource(),
          tokenStorage: storage,
          deviceIdProvider: _FakeDeviceIdProvider(),
        );

        // Local-only check — a token is present, so this must stay true
        // regardless of network state. Route guards rely on this never
        // making a network call.
        expect(await repository.isAuthenticated(), isTrue);
      },
    );

    test(
      'confirmSessionWithServer giữ token khi kiểm tra session gặp lỗi mạng',
      () async {
        final storage = _FakeTokenStorage()
          ..accessToken = 'access-token'
          ..refreshToken = 'refresh-token';
        final repository = AuthRepositoryImpl(
          remoteDataSource: _FailingSessionDataSource(),
          tokenStorage: storage,
          deviceIdProvider: _FakeDeviceIdProvider(),
        );

        // A network failure while confirming session health is not evidence
        // the session is invalid — it's a no-op, tokens must survive.
        await repository.confirmSessionWithServer();

        expect(storage.accessToken, 'access-token');
        expect(storage.refreshToken, 'refresh-token');
      },
    );

    test(
      'confirmSessionWithServer xoá token khi server từ chối thật (401/403)',
      () async {
        final storage = _FakeTokenStorage()
          ..accessToken = 'access-token'
          ..refreshToken = 'refresh-token';
        final repository = AuthRepositoryImpl(
          remoteDataSource: _RejectingSessionDataSource(),
          tokenStorage: storage,
          deviceIdProvider: _FakeDeviceIdProvider(),
        );

        await repository.confirmSessionWithServer();

        expect(storage.accessToken, isNull);
        expect(storage.refreshToken, isNull);
      },
    );
  });
}

class _FakeAuthRemoteDataSource implements AuthRemoteDataSource {
  String? loginDeviceId;
  String? logoutRefreshToken;
  bool sessionValidated = false;

  @override
  Future<AuthTokensModel> login({
    required String identifier,
    required String password,
    String? deviceId,
  }) async {
    loginDeviceId = deviceId;
    return const AuthTokensModel(
      accessToken: 'access-token',
      refreshToken: 'refresh-token',
      tokenType: 'Bearer',
      expiresIn: 900,
    );
  }

  @override
  Future<AuthTokensModel> googleLogin({
    required String googleToken,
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
  Future<void> sendRegisterOtp({required String identifier}) async {}

  @override
  Future<void> sendPasswordResetOtp({required String email}) async {}

  @override
  Future<void> resetPassword({
    required String email,
    required String otpCode,
    required String newPassword,
    required String confirmPassword,
  }) async {}

  @override
  Future<void> validateSession() async {
    sessionValidated = true;
  }

  @override
  Future<void> logout({required String? refreshToken}) async {
    logoutRefreshToken = refreshToken;
  }

  @override
  Future<AcceptInvitationModel> acceptInvitation({required String token}) async {
    return const AcceptInvitationModel(
      challengeToken: 'challenge-token',
      expiresInSeconds: 900,
      phoneNumberMasked: '+84***000',
      fullName: 'Test User',
    );
  }

  @override
  Future<AuthTokensModel> setInvitationPassword({
    required String challengeToken,
    required String newPassword,
    required String confirmPassword,
    String? deviceId,
  }) async {
    return const AuthTokensModel(
      accessToken: 'access-token',
      refreshToken: 'refresh-token',
      tokenType: 'Bearer',
      expiresIn: 900,
    );
  }
}

class _FakeDeviceIdProvider implements DeviceIdProvider {
  @override
  Future<String> getDeviceId() async => 'test-device';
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

class _FailingSessionDataSource extends _FakeAuthRemoteDataSource {
  @override
  Future<void> validateSession() {
    throw const ApiException(message: 'Network error');
  }
}

class _RejectingSessionDataSource extends _FakeAuthRemoteDataSource {
  @override
  Future<void> validateSession() {
    throw const ApiException(message: 'Unauthorized', statusCode: 401);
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
  Future<String?> getUserRole() async {
    return 'PARENT'; // Default mock role
  }

  @override
  Future<String?> getAccountId() async => null;

  @override
  Future<String?> getPhoneNumber() async => null;

  @override
  Future<bool> hasUsableSession() async =>
      (accessToken != null && accessToken!.isNotEmpty) ||
      (refreshToken != null && refreshToken!.isNotEmpty);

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
