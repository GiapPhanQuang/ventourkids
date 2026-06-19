import 'package:dio/dio.dart';

import '../../../../core/network/dio_client.dart';
import '../../domain/entities/register_draft.dart';
import '../models/auth_tokens_model.dart';

abstract interface class AuthRemoteDataSource {
  Future<void> sendRegisterOtp({required String phoneNumber});

  Future<void> register(RegisterDraft draft, String otpCode);

  Future<AuthTokensModel> login({
    required String identifier,
    required String password,
    String? deviceId,
  });
}

class AuthRemoteDataSourceImpl implements AuthRemoteDataSource {
  const AuthRemoteDataSourceImpl(this._dioClient);

  final DioClient _dioClient;

  @override
  Future<void> sendRegisterOtp({required String phoneNumber}) async {
    await _dioClient.dio.post<void>(
      '/v1/auth/register/otp/send',
      data: {'phoneNumber': phoneNumber},
    );
  }

  @override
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

  @override
  Future<AuthTokensModel> login({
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

    return AuthTokensModel.fromJson(data);
  }
}
