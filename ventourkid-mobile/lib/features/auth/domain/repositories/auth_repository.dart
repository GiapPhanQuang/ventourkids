import '../entities/register_draft.dart';
import '../../data/models/accept_invitation_model.dart';

abstract interface class AuthRepository {
  Future<void> sendRegisterOtp({required String identifier});

  Future<void> sendPasswordResetOtp({required String email});

  Future<void> resetPassword({
    required String email,
    required String otpCode,
    required String newPassword,
    required String confirmPassword,
  });

  Future<void> register(RegisterDraft draft, String otpCode);

  Future<void> login({required String identifier, required String password});

  Future<void> googleLogin({required String googleToken});

  Future<AcceptInvitationModel> acceptInvitation({required String token});

  Future<void> setInvitationPassword({
    required String challengeToken,
    required String newPassword,
    required String confirmPassword,
  });

  Future<void> logout();

  /// Local-only, no network: whether the stored session can plausibly still
  /// be used right now. Safe to call from route guards / navigation.
  Future<bool> isAuthenticated();

  /// Best-effort, network-based confirmation that the session is still valid
  /// on the server (e.g. not revoked/banned elsewhere). Meant to run
  /// periodically in the background — never call this synchronously from
  /// navigation. A failure here that isn't an explicit 401/403 means
  /// "couldn't check right now", not "logged out": it is a no-op.
  Future<void> confirmSessionWithServer();

  Future<String?> getUserRole();

  Future<String?> getAccountId();
}
