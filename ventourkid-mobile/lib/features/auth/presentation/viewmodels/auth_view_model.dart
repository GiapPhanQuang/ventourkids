import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../core/error/app_failure.dart';
import '../../domain/entities/register_draft.dart';
import '../../domain/mobile_roles.dart';
import '../../domain/repositories/auth_repository.dart';
import 'auth_view_state.dart';

class AuthViewModel extends StateNotifier<AuthViewState> {
  AuthViewModel(
    this._repository, {
    Future<void> Function(String? previousAccountId)? onSessionChanged,
  }) : _onSessionChanged = onSessionChanged,
       super(const AuthViewState());

  final AuthRepository _repository;
  final Future<void> Function(String? previousAccountId)? _onSessionChanged;

  Future<bool> sendRegisterOtp({required String identifier}) {
    return _execute(
      AuthOperation.sendRegisterOtp,
      () => _repository.sendRegisterOtp(identifier: identifier),
      fallbackMessage: 'Không thể gửi mã OTP. Vui lòng thử lại.',
    );
  }

  Future<bool> sendPasswordResetOtp({required String email}) {
    return _execute(
      AuthOperation.sendPasswordResetOtp,
      () => _repository.sendPasswordResetOtp(email: email),
      fallbackMessage: 'KhĂ´ng thá»ƒ gá»­i mĂ£ khĂ´i phá»¥c. Vui lĂ²ng thá»­ láº¡i.',
    );
  }

  Future<bool> resetPassword({
    required String email,
    required String otpCode,
    required String newPassword,
    required String confirmPassword,
  }) {
    return _execute(
      AuthOperation.resetPassword,
      () => _repository.resetPassword(
        email: email,
        otpCode: otpCode,
        newPassword: newPassword,
        confirmPassword: confirmPassword,
      ),
      fallbackMessage: 'KhĂ´ng thá»ƒ Ä‘áº·t láº¡i máº­t kháº©u. Vui lĂ²ng thá»­ láº¡i.',
    );
  }

  Future<bool> register(RegisterDraft draft, String otpCode) {
    return _execute(
      AuthOperation.register,
      () => _repository.register(draft, otpCode),
      fallbackMessage: 'Không thể xác minh OTP. Vui lòng thử lại.',
      // Register API does not issue tokens — role gate belongs to login only.
    );
  }

  Future<bool> login({required String identifier, required String password}) {
    return _execute(
      AuthOperation.login,
      () => _repository.login(identifier: identifier, password: password),
      fallbackMessage: 'Không thể đăng nhập. Vui lòng thử lại.',
      enforceMobileRole: true,
    );
  }

  Future<bool> googleLogin({required String googleToken}) {
    return _execute(
      AuthOperation.googleLogin,
      () => _repository.googleLogin(googleToken: googleToken),
      fallbackMessage: 'Không thể đăng nhập bằng Google. Vui lòng thử lại.',
      enforceMobileRole: true,
    );
  }

  Future<bool> logout() {
    return _execute(
      AuthOperation.logout,
      _repository.logout,
      fallbackMessage: 'Không thể đăng xuất. Vui lòng thử lại.',
    );
  }

  void clearError() {
    if (state.errorMessage != null) {
      state = const AuthViewState();
    }
  }

  /// Clears tokens when the JWT role is not allowed on mobile.
  /// Returns the blocked-role message, or null if the role is allowed.
  Future<String?> rejectIfMobileRoleBlocked() async {
    final role = await _repository.getUserRole();
    if (isMobileAllowedRole(role)) {
      return null;
    }
    try {
      await _repository.logout();
    } on Object {
      // Local session must still be cleared for blocked roles.
    }
    return mobileRoleBlockedMessage(role);
  }

  Future<bool> _enforceMobileRoleAllowed() async {
    final message = await rejectIfMobileRoleBlocked();
    if (message == null) {
      return true;
    }
    state = AuthViewState(errorMessage: message);
    return false;
  }

  static bool _isSessionOperation(AuthOperation operation) =>
      operation == AuthOperation.login ||
      operation == AuthOperation.googleLogin ||
      operation == AuthOperation.logout;

  Future<bool> _execute(
    AuthOperation operation,
    Future<void> Function() action, {
    required String fallbackMessage,
    bool enforceMobileRole = false,
  }) async {
    if (state.isLoading) {
      return false;
    }

    // Must stay the first statement (before any `await`) so callers observe
    // the loading state synchronously on call, e.g. a login button showing
    // its spinner immediately rather than one microtask later.
    state = AuthViewState(operation: operation);

    // Captured before `action()` runs — login/googleLogin overwrite the
    // stored token immediately on success, so the *previous* account id must
    // be read up front to later tell "re-authenticating as the same account"
    // apart from "a different account is now using this device".
    final previousAccountId = _isSessionOperation(operation)
        ? await _repository.getAccountId()
        : null;

    try {
      await action();
      if (enforceMobileRole && !await _enforceMobileRoleAllowed()) {
        await _notifySessionChanged(operation, previousAccountId);
        return false;
      }
      await _notifySessionChanged(operation, previousAccountId);
      state = const AuthViewState();
      return true;
    } on Object catch (error) {
      state = AuthViewState(
        errorMessage: error is AppFailure ? error.message : fallbackMessage,
      );
      return false;
    }
  }

  Future<void> _notifySessionChanged(
    AuthOperation operation,
    String? previousAccountId,
  ) async {
    if (!_isSessionOperation(operation)) return;
    await _onSessionChanged?.call(previousAccountId);
  }
}
