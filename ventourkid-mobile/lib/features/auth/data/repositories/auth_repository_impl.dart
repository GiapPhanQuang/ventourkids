import '../../../../core/error/app_failure.dart';
import '../../../../core/network/api_exception.dart';
import '../../../../core/storage/token_storage.dart';
import '../../domain/entities/register_draft.dart';
import '../../domain/repositories/auth_repository.dart';
import '../datasources/auth_remote_data_source.dart';

class AuthRepositoryImpl implements AuthRepository {
  const AuthRepositoryImpl({
    required AuthRemoteDataSource remoteDataSource,
    required TokenStorage tokenStorage,
  }) : _remoteDataSource = remoteDataSource,
       _tokenStorage = tokenStorage;

  final AuthRemoteDataSource _remoteDataSource;
  final TokenStorage _tokenStorage;

  @override
  Future<void> sendRegisterOtp({required String phoneNumber}) {
    return _guard(
      () => _remoteDataSource.sendRegisterOtp(phoneNumber: phoneNumber),
      fallbackMessage: 'Không thể gửi mã OTP. Vui lòng thử lại.',
    );
  }

  @override
  Future<void> register(RegisterDraft draft, String otpCode) {
    return _guard(
      () => _remoteDataSource.register(draft, otpCode),
      fallbackMessage: 'Không thể xác minh OTP. Vui lòng thử lại.',
    );
  }

  @override
  Future<void> login({
    required String identifier,
    required String password,
    String? deviceId,
  }) {
    return _guard(() async {
      final tokens = await _remoteDataSource.login(
        identifier: identifier,
        password: password,
        deviceId: deviceId,
      );
      await _tokenStorage.saveAccessToken(tokens.accessToken);
      await _tokenStorage.saveRefreshToken(tokens.refreshToken);
    }, fallbackMessage: 'Không thể đăng nhập. Vui lòng thử lại.');
  }

  @override
  Future<void> logout() {
    return _guard(
      _tokenStorage.clearTokens,
      fallbackMessage: 'Không thể đăng xuất. Vui lòng thử lại.',
    );
  }

  @override
  Future<bool> isAuthenticated() async {
    try {
      final token = await _tokenStorage.getAccessToken();
      return token != null && token.isNotEmpty;
    } on Object {
      return false;
    }
  }

  Future<T> _guard<T>(
    Future<T> Function() action, {
    required String fallbackMessage,
  }) async {
    try {
      return await action();
    } on Object catch (error) {
      if (error is AppFailure) {
        rethrow;
      }
      throw AppFailure(
        ApiException.maybeFrom(error)?.message ?? fallbackMessage,
        cause: error,
      );
    }
  }
}
