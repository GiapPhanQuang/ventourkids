import '../entities/register_draft.dart';

abstract interface class AuthRepository {
  Future<void> sendRegisterOtp({required String identifier});

  Future<void> register(RegisterDraft draft, String otpCode);

  Future<void> login({required String identifier, required String password});

  Future<void> googleLogin({required String googleToken});

  Future<void> logout();

  Future<bool> isAuthenticated();

  Future<String?> getUserRole();
}
