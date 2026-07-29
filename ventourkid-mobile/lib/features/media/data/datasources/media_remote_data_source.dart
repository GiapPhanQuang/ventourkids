import 'package:dio/dio.dart';

import '../../../../core/network/dio_client.dart';
import '../../domain/entities/tour_media_item.dart';

abstract interface class MediaRemoteDataSource {
  Future<List<TourMediaItem>> getTimeline({
    required String tourId,
    required String filter,
    String? studentId,
    String? studentName,
  });

  Future<void> upload({
    required String tourId,
    required String path,
    String? filename,
    String? caption,
    String? activityId,
    String? checkpointId,
    String? groupId,
  });
}

class MediaRemoteDataSourceImpl implements MediaRemoteDataSource {
  MediaRemoteDataSourceImpl(this._dio);

  final DioClient _dio;

  @override
  Future<List<TourMediaItem>> getTimeline({
    required String tourId,
    required String filter,
    String? studentId,
    String? studentName,
  }) async {
    final response = await _dio.dio.get<Map<String, dynamic>>(
      '/v1/media/tours/$tourId',
      queryParameters: {
        'filter': filter,
        if (studentId != null && studentId.isNotEmpty) 'studentId': studentId,
        if (studentName != null && studentName.isNotEmpty)
          'studentName': studentName,
      },
    );
    final data = response.data?['data'];
    final content = data is Map<String, dynamic> ? data['content'] : null;
    if (content is! List) return const [];
    return content
        .whereType<Map<String, dynamic>>()
        .map(TourMediaItem.fromJson)
        .toList();
  }

  @override
  Future<void> upload({
    required String tourId,
    required String path,
    String? filename,
    String? caption,
    String? activityId,
    String? checkpointId,
    String? groupId,
  }) async {
    final uploadName = filename?.trim().isNotEmpty == true
        ? filename!.trim()
        : null;
    final form = FormData.fromMap({
      'file': await MultipartFile.fromFile(
        path,
        filename: uploadName,
        contentType: MultipartFile.lookupMediaType(uploadName ?? path),
      ),
    });
    await _dio.dio.post(
      '/v1/media/uploads',
      data: form,
      queryParameters: {
        'tourId': tourId,
        if (activityId != null && activityId.isNotEmpty)
          'activityId': activityId,
        if (checkpointId != null && checkpointId.isNotEmpty)
          'checkpointId': checkpointId,
        if (groupId != null && groupId.isNotEmpty) 'groupId': groupId,
        if (caption != null && caption.isNotEmpty) 'caption': caption,
      },
      options: Options(contentType: 'multipart/form-data'),
    );
  }
}
