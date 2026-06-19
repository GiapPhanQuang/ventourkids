import 'package:dio/dio.dart';

import '../../../core/network/dio_client.dart';

class AuthApiService {
  const AuthApiService(this._dioClient);

  final DioClient _dioClient;

  Future<void> sendRegisterOtp({required String phoneNumber}) async {
    await _dioClient.dio.post<void>(
      '/v1/auth/register/otp/send',
      data: {'phoneNumber': phoneNumber},
    );
  }

  Future<void> register(RegisterDraft draft, String otpCode) async {
    await _dioClient.dio.post<void>(
      '/v1/auth/register',
      data: {
        'phoneNumber': draft.phoneNumber,
        'fullName': draft.fullName,
        if (draft.email != null && draft.email!.isNotEmpty)
          'email': draft.email,
        'password': draft.password,
        'otpCode': otpCode,
      },
    );
  }

  Future<AuthTokens> login({
    required String identifier,
    required String password,
    String? deviceId,
  }) async {
    final response = await _dioClient.dio.post<Map<String, dynamic>>(
      '/v1/auth/login',
      data: {
        'identifier': identifier,
        'password': password,
        if (deviceId != null && deviceId.isNotEmpty) 'deviceId': deviceId,
      },
    );

    final body = response.data;
    final data = body == null ? null : body['data'];
    if (data is! Map<String, dynamic>) {
      throw DioException(
        requestOptions: response.requestOptions,
        response: response,
        message: 'Invalid login response',
      );
    }

    return AuthTokens.fromJson(data);
  }
}

class RegisterDraft {
  const RegisterDraft({
    required this.phoneNumber,
    required this.fullName,
    required this.password,
    this.email,
  });

  final String phoneNumber;
  final String fullName;
  final String password;
  final String? email;
}

class AuthTokens {
  const AuthTokens({
    required this.accessToken,
    required this.refreshToken,
    required this.tokenType,
    required this.expiresIn,
  });

  final String accessToken;
  final String refreshToken;
  final String tokenType;
  final int expiresIn;

  factory AuthTokens.fromJson(Map<String, dynamic> json) {
    return AuthTokens(
      accessToken: json['accessToken']?.toString() ?? '',
      refreshToken: json['refreshToken']?.toString() ?? '',
      tokenType: json['tokenType']?.toString() ?? 'Bearer',
      expiresIn: json['expiresIn'] is int
          ? json['expiresIn'] as int
          : int.tryParse(json['expiresIn']?.toString() ?? '') ?? 0,
    );
  }
}
