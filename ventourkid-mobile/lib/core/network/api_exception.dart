import 'package:dio/dio.dart';

class ApiException implements Exception {
  const ApiException({required this.message, this.statusCode, this.details});

  final String message;
  final int? statusCode;
  final Object? details;

  factory ApiException.fromDioException(DioException error) {
    final statusCode = error.response?.statusCode;
    final responseData = error.response?.data;
    final responseMessage = responseData is Map<String, dynamic>
        ? responseData['message']?.toString()
        : null;

    return ApiException(
      statusCode: statusCode,
      details: responseData,
      message: responseMessage ?? _messageFor(error, statusCode),
    );
  }

  static ApiException? maybeFrom(Object error) {
    if (error is ApiException) {
      return error;
    }
    if (error is DioException && error.error is ApiException) {
      return error.error! as ApiException;
    }
    return null;
  }

  static String _messageFor(DioException error, int? statusCode) {
    if (statusCode == 401) {
      return 'Your session has expired. Please sign in again.';
    }

    if (statusCode == 403) {
      return 'You do not have permission to perform this action.';
    }

    if (statusCode == 500) {
      return 'The server is unavailable. Please try again later.';
    }

    if (error.type == DioExceptionType.connectionTimeout ||
        error.type == DioExceptionType.receiveTimeout ||
        error.type == DioExceptionType.sendTimeout) {
      return 'The request timed out. Please try again.';
    }

    return 'Network error. Please check your connection.';
  }

  @override
  String toString() => message;
}
