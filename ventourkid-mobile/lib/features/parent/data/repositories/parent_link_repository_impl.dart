import 'package:dio/dio.dart';

import '../../../../core/error/app_failure.dart';
import '../../../../core/network/api_exception.dart';
import '../../data/models/parent_link_api_models.dart';
import '../../domain/repositories/parent_link_repository.dart';
import '../datasources/parent_link_remote_data_source.dart';

class ParentLinkRepositoryImpl implements ParentLinkRepository {
  ParentLinkRepositoryImpl(this._remoteDataSource);

  final ParentLinkRemoteDataSource _remoteDataSource;

  @override
  Future<ParentLinkPrerequisitesModel> getPrerequisites() {
    return _guard(_remoteDataSource.getPrerequisites);
  }

  @override
  Future<List<TripLinkActivityModel>> getTripLinkCandidates() {
    return _guard(_remoteDataSource.getTripLinkCandidates);
  }

  @override
  Future<TripLinkOtpResultModel> sendTripLinkOtp({
    required String operationPlanId,
    required TripLinkStudentMatchRequest request,
  }) {
    return _guard(
      () => _remoteDataSource.sendTripLinkOtp(
        operationPlanId: operationPlanId,
        request: request,
      ),
    );
  }

  @override
  Future<TripLinkVerifyResultModel> verifyTripLinkOtp({
    required String rosterStudentId,
    required String otpCode,
  }) {
    return _guard(
      () => _remoteDataSource.verifyTripLinkOtp(
        rosterStudentId: rosterStudentId,
        otpCode: otpCode,
      ),
    );
  }

  Future<T> _guard<T>(Future<T> Function() action) async {
    try {
      return await action();
    } on DioException catch (error) {
      final apiException = ApiException.maybeFrom(error) ??
          ApiException.fromDioException(error);
      throw AppFailure(
        _messageForCode(apiException.code, apiException.message),
        code: apiException.code,
        cause: error,
      );
    } on AppFailure {
      rethrow;
    } catch (error) {
      throw AppFailure('Không thể xử lý yêu cầu.', cause: error);
    }
  }

  static String _messageForCode(String? code, String fallback) {
    switch (code) {
      case 'PAR_TRIP_OTP_LOCKED':
        return 'Bạn đã nhập sai OTP quá nhiều lần. Vui lòng chờ rồi gửi lại mã mới.';
      case 'PAR_TRIP_OTP_INVALID':
        return 'Mã OTP không đúng. Vui lòng kiểm tra lại.';
      case 'PAR_TRIP_OTP_EXPIRED':
        return 'Mã OTP đã hết hạn. Vui lòng gửi lại mã mới.';
      case 'PAR_TRIP_ALREADY_LINKED':
        return 'Bạn đã liên kết học sinh này. Vui lòng làm mới danh sách con.';
      case 'PAR_TRIP_OTP_RESEND_TOO_SOON':
        return 'Vui lòng chờ thêm giây lát trước khi gửi lại OTP.';
      case 'PAR_TRIP_CANDIDATE_NOT_FOUND':
      case 'PAR_TRIP_STUDENT_NOT_FOUND':
      case 'PAR_TRIP_ACTIVITY_NOT_FOUND':
        return 'Không tìm thấy học sinh phù hợp với số điện thoại / thông tin đã nhập.';
      case 'PAR_TRIP_LINK_OTP_REQUIRED':
        return 'Liên kết chuyến phải xác thực bằng OTP. Vui lòng dùng luồng gửi và xác nhận OTP.';
      case 'PAR_CHILD_LINK_DEPRECATED':
        return 'Liên kết dài hạn đã ngừng hỗ trợ. Vui lòng liên kết theo từng chuyến bằng OTP.';
      default:
        final trimmed = fallback.trim();
        return trimmed.isEmpty ? 'Không thể xử lý yêu cầu.' : trimmed;
    }
  }
}
