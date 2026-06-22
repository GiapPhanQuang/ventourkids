import 'package:dio/dio.dart';

import '../config/app_config.dart';
import '../storage/secure_storage_service.dart';
import 'api_exception.dart';

class DioClient {
  DioClient({required SecureStorageService secureStorageService})
    : _secureStorageService = secureStorageService {
    dio = Dio(
      BaseOptions(
        baseUrl: AppConfig.apiBaseUrl,
        connectTimeout: const Duration(seconds: 15),
        receiveTimeout: const Duration(seconds: 15),
        sendTimeout: const Duration(seconds: 15),
        headers: const {'Content-Type': 'application/json'},
      ),
    );

    dio.interceptors.add(
      InterceptorsWrapper(
        onRequest: (options, handler) async {
          final accessToken = await _secureStorageService.getAccessToken();

          if (accessToken != null && accessToken.isNotEmpty) {
            options.headers['Authorization'] = 'Bearer $accessToken';
          }

          handler.next(options);
        },
        onError: (error, handler) async {
          if (_shouldRefresh(error)) {
            final refreshed = await _tryRefresh(error, handler);
            if (refreshed) {
              return;
            }
          }

          final apiException = ApiException.fromDioException(error);
          handler.reject(
            DioException(
              requestOptions: error.requestOptions,
              response: error.response,
              type: error.type,
              error: apiException,
              message: apiException.message,
            ),
          );
        },
      ),
    );
  }

  final SecureStorageService _secureStorageService;

  late final Dio dio;

  bool _shouldRefresh(DioException error) {
    if (error.response?.statusCode != 401) {
      return false;
    }
    final path = error.requestOptions.path;
    return !path.contains('/v1/auth/login') &&
        !path.contains('/v1/auth/refresh') &&
        !path.contains('/v1/auth/logout');
  }

  Future<bool> _tryRefresh(
    DioException error,
    ErrorInterceptorHandler handler,
  ) async {
    final refreshToken = await _secureStorageService.getRefreshToken();
    if (refreshToken == null || refreshToken.isEmpty) {
      await _secureStorageService.clearTokens();
      return false;
    }

    try {
      final refreshResponse = await dio.post<Map<String, dynamic>>(
        '/v1/auth/refresh',
        data: {'refreshToken': refreshToken},
      );
      final data = refreshResponse.data?['data'];
      if (data is! Map<String, dynamic>) {
        await _secureStorageService.clearTokens();
        return false;
      }

      final accessToken = data['accessToken']?.toString() ?? '';
      final newRefreshToken = data['refreshToken']?.toString() ?? '';
      if (accessToken.isEmpty || newRefreshToken.isEmpty) {
        await _secureStorageService.clearTokens();
        return false;
      }

      await _secureStorageService.saveTokens(
        accessToken: accessToken,
        refreshToken: newRefreshToken,
      );

      final retryOptions = error.requestOptions;
      retryOptions.headers['Authorization'] = 'Bearer $accessToken';
      handler.resolve(await dio.fetch<dynamic>(retryOptions));
      return true;
    } on Object {
      await _secureStorageService.clearTokens();
      return false;
    }
  }
}
