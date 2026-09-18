import '../models/parent_link_api_models.dart';

abstract interface class ParentLinkRemoteDataSource {
  Future<ParentLinkPrerequisitesModel> getPrerequisites();

  Future<List<TripLinkActivityModel>> getTripLinkCandidates();

  Future<TripLinkOtpResultModel> sendTripLinkOtp({
    required String operationPlanId,
    required TripLinkStudentMatchRequest request,
  });

  Future<TripLinkVerifyResultModel> verifyTripLinkOtp({
    required String rosterStudentId,
    required String otpCode,
  });
}
