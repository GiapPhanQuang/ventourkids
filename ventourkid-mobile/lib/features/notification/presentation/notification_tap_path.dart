/// Resolves where a notification tap should go, based on the signed-in role.
///
/// Field paths such as `/guide/itinerary` are valid for HDV/GV but parents must
/// land on the parent dashboard (or tracking), including older payloads that
/// still point at the guide itinerary.
String resolveNotificationTapPath({
  required String? role,
  String? mobileActionPath,
  String? tourId,
}) {
  final path = mobileActionPath?.trim();
  final id = _tourIdFrom(path, tourId);
  final isParent = (role ?? '').toUpperCase() == 'PARENT';

  if (isParent) {
    if (path != null &&
        _isSafeInternalPath(path) &&
        !_isFieldStaffPath(path)) {
      return _normalizeTrackingPath(path, id) ?? path;
    }
    if (id != null && id.isNotEmpty) {
      return '/parent/dashboard?tourId=$id';
    }
    return '/notifications';
  }

  if (path != null && _isSafeInternalPath(path)) {
    return _normalizeTrackingPath(path, id) ?? path;
  }
  if (id != null && id.isNotEmpty) {
    return '/guide/itinerary?tourId=$id';
  }
  return '/notifications';
}

bool _isSafeInternalPath(String path) {
  return path.startsWith('/') && !path.startsWith('//');
}

bool _isFieldStaffPath(String path) {
  return path.startsWith('/guide/') ||
      path.startsWith('/attendance/') ||
      path.startsWith('/closing') ||
      path.startsWith('/face-attendance') ||
      path.startsWith('/teacher/');
}

String? _tourIdFrom(String? path, String? tourId) {
  final explicit = tourId?.trim();
  if (explicit != null && explicit.isNotEmpty) return explicit;
  if (path == null || path.isEmpty) return null;
  final uri = Uri.tryParse(path);
  if (uri == null) return null;
  final fromQuery =
      uri.queryParameters['tourId'] ?? uri.queryParameters['operationPlanId'];
  if (fromQuery != null && fromQuery.isNotEmpty) return fromQuery;
  if (uri.pathSegments.length >= 2 && uri.pathSegments.first == 'tracking') {
    return uri.pathSegments[1];
  }
  return null;
}

String? _normalizeTrackingPath(String path, String? tourId) {
  final uri = Uri.tryParse(path);
  if (uri == null || uri.path != '/tracking') return null;
  final id =
      uri.queryParameters['operationPlanId'] ??
      uri.queryParameters['tourId'] ??
      tourId;
  if (id == null || id.isEmpty) return '/tracking';
  return '/tracking/$id';
}
