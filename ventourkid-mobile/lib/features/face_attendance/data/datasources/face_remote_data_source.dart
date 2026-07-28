import '../../../../core/network/dio_client.dart';
import '../../domain/entities/mobile_face_embedding.dart';

abstract interface class FaceRemoteDataSource {
  Future<FaceEnrollmentResult> enroll({
    required String studentId,
    required String schoolId,
    required MobileFaceEmbedding face,
    String? consentRecordId,
  });

  Future<FaceAttendanceCaptureResult> captureAttendance({
    required String tourId,
    required MobileFaceEmbedding face,
    String? schoolId,
    String? groupId,
    String? checkpointId,
    String? attendanceSessionId,
    int topK,
    double matchThreshold,
  });
}

class FaceRemoteDataSourceImpl implements FaceRemoteDataSource {
  FaceRemoteDataSourceImpl(this._dio);

  final DioClient _dio;

  @override
  Future<FaceEnrollmentResult> enroll({
    required String studentId,
    required String schoolId,
    required MobileFaceEmbedding face,
    String? consentRecordId,
  }) async {
    final response = await _dio.dio.post<Map<String, dynamic>>(
      '/v1/face/enrollments',
      data: {
        'studentId': studentId,
        if (schoolId.isNotEmpty) 'schoolId': schoolId,
        if (consentRecordId != null && consentRecordId.isNotEmpty)
          'consentRecordId': consentRecordId,
        'imageUrl': face.imageUrl,
        'storageProvider': 'MOBILE_ON_DEVICE',
        'pose': 'FRONTAL',
        'qualityScore': face.qualityScore,
        'accepted': true,
        'capturedAt': DateTime.now().toUtc().toIso8601String(),
        'modelName': face.modelName,
        'modelVersion': face.modelVersion,
        'embedding': face.embedding,
        'primaryEmbedding': true,
      },
    );
    final data = response.data?['data'];
    if (data is! Map<String, dynamic>) {
      throw const FormatException('Invalid face enrollment response');
    }
    return FaceEnrollmentResult.fromJson(data);
  }

  @override
  Future<FaceAttendanceCaptureResult> captureAttendance({
    required String tourId,
    required MobileFaceEmbedding face,
    String? schoolId,
    String? groupId,
    String? checkpointId,
    String? attendanceSessionId,
    int topK = 3,
    double matchThreshold = 0.72,
  }) async {
    final response = await _dio.dio.post<Map<String, dynamic>>(
      '/v1/face/attendance/captures',
      data: {
        'tourId': tourId,
        if (schoolId != null && schoolId.isNotEmpty) 'schoolId': schoolId,
        if (groupId != null && groupId.isNotEmpty) 'groupId': groupId,
        if (checkpointId != null && checkpointId.isNotEmpty)
          'checkpointId': checkpointId,
        if (attendanceSessionId != null && attendanceSessionId.isNotEmpty)
          'attendanceSessionId': attendanceSessionId,
        'inputImageUrl': face.imageUrl,
        'modelName': face.modelName,
        'modelVersion': face.modelVersion,
        'embedding': face.embedding,
        'topK': topK,
        'matchThreshold': matchThreshold,
      },
    );
    final data = response.data?['data'];
    if (data is! Map<String, dynamic>) {
      throw const FormatException('Invalid face attendance response');
    }
    return FaceAttendanceCaptureResult.fromJson(data);
  }
}
