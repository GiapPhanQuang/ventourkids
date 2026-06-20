import '../entities/register_draft.dart';

abstract interface class AuthRepository {
  Future<void> sendRegisterOtp({required String phoneNumber});

  Future<void> register(RegisterDraft draft, String otpCode);

  Future<void> login({
    required String identifier,
    required String password,
    String? deviceId,
  });

  Future<void> logout();

  Future<bool> isAuthenticated();
}
