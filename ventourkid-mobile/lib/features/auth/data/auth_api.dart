import 'package:dio/dio.dart';

import '../../../core/network/dio_client.dart';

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
      expiresIn: int.tryParse(json['expiresIn']?.toString() ?? '') ?? 0,
    );
  }
}

class AuthApi {
  const AuthApi(this._dioClient);

  final DioClient _dioClient;

  Future<AuthTokens> login({
    required String identifier,
    required String password,
    String? deviceId,
  }) async {
    final response = await _dioClient.dio.post<Map<String, dynamic>>(
      '/v1/auth/login',
      data: {
        'identifier': identifier.trim(),
        'password': password,
        if (deviceId != null && deviceId.isNotEmpty) 'deviceId': deviceId,
      },
    );

    return _tokensFromResponse(response);
  }

  Future<void> sendRegisterOtp({required String email}) async {
    await _dioClient.dio.post<void>(
      '/v1/auth/register/otp/send',
      data: {'email': email.trim()},
    );
  }

  Future<void> registerParent({
    required String phoneNumber,
    required String fullName,
    required String email,
    required String password,
    required String otpCode,
    required bool termsAccepted,
  }) async {
    await _dioClient.dio.post<void>(
      '/v1/auth/register',
      data: {
        'phoneNumber': phoneNumber.trim(),
        'fullName': fullName.trim(),
        'email': email.trim(),
        'password': password,
        'otpCode': otpCode.trim(),
        'termsAccepted': termsAccepted,
      },
    );
  }

  Future<AuthTokens> refresh({required String refreshToken}) async {
    final response = await _dioClient.dio.post<Map<String, dynamic>>(
      '/v1/auth/refresh',
      data: {'refreshToken': refreshToken},
    );

    return _tokensFromResponse(response);
  }

  Future<void> logout({String? refreshToken}) async {
    await _dioClient.dio.post<void>(
      '/v1/auth/logout',
      data: {
        if (refreshToken != null && refreshToken.isNotEmpty)
          'refreshToken': refreshToken,
      },
    );
  }

  Future<Map<String, dynamic>> getOwnProfile() async {
    final response = await _dioClient.dio.get<Map<String, dynamic>>(
      '/v1/me/profile',
    );
    final data = response.data?['data'];
    if (data is! Map<String, dynamic>) {
      throw DioException(
        requestOptions: response.requestOptions,
        response: response,
        message: 'Invalid profile response',
      );
    }
    return data;
  }

  AuthTokens _tokensFromResponse(Response<Map<String, dynamic>> response) {
    final data = response.data?['data'];
    if (data is! Map<String, dynamic>) {
      throw DioException(
        requestOptions: response.requestOptions,
        response: response,
        message: 'Invalid auth response',
      );
    }

    final tokens = AuthTokens.fromJson(data);
    if (tokens.accessToken.isEmpty || tokens.refreshToken.isEmpty) {
      throw DioException(
        requestOptions: response.requestOptions,
        response: response,
        message: 'Missing auth tokens',
      );
    }
    return tokens;
  }
}
