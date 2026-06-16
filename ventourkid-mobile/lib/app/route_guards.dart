import '../core/storage/secure_storage_service.dart';

class RouteGuards {
  const RouteGuards(this._secureStorageService);

  final SecureStorageService _secureStorageService;

  Future<bool> get isAuthenticated async {
    final token = await _secureStorageService.getAccessToken();
    return token != null && token.isNotEmpty;
  }
}
