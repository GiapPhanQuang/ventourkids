import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../core/error/app_failure.dart';
import '../../domain/entities/register_draft.dart';
import '../../domain/repositories/auth_repository.dart';
import 'auth_view_state.dart';

class AuthViewModel extends StateNotifier<AuthViewState> {
  AuthViewModel(this._repository) : super(const AuthViewState());

  final AuthRepository _repository;

  Future<bool> sendRegisterOtp({required String identifier}) {
    return _execute(
      AuthOperation.sendRegisterOtp,
      () => _repository.sendRegisterOtp(identifier: identifier),
      fallbackMessage: 'Không thể gửi mã OTP. Vui lòng thử lại.',
    );
  }

  Future<bool> register(RegisterDraft draft, String otpCode) {
    return _execute(
      AuthOperation.register,
      () => _repository.register(draft, otpCode),
      fallbackMessage: 'Không thể xác minh OTP. Vui lòng thử lại.',
    );
  }

  Future<bool> login({required String identifier, required String password}) {
    return _execute(
      AuthOperation.login,
      () => _repository.login(identifier: identifier, password: password),
      fallbackMessage: 'Không thể đăng nhập. Vui lòng thử lại.',
    );
  }

  Future<bool> googleLogin({required String googleToken}) {
    return _execute(
      AuthOperation.googleLogin,
      () => _repository.googleLogin(googleToken: googleToken),
      fallbackMessage: 'Không thể đăng nhập bằng Google. Vui lòng thử lại.',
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

  Future<bool> _execute(
    AuthOperation operation,
    Future<void> Function() action, {
    required String fallbackMessage,
  }) async {
    if (state.isLoading) {
      return false;
    }

    state = AuthViewState(operation: operation);
    try {
      await action();
      state = const AuthViewState();
      return true;
    } on Object catch (error) {
      state = AuthViewState(
        errorMessage: error is AppFailure ? error.message : fallbackMessage,
      );
      return false;
    }
  }
}
