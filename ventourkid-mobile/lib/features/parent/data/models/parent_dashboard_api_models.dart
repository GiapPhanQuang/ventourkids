class FaceEnrollmentModel {
  const FaceEnrollmentModel({this.status, this.enrolledAt});

  factory FaceEnrollmentModel.fromJson(Map<String, dynamic>? json) {
    if (json == null) return const FaceEnrollmentModel();
    return FaceEnrollmentModel(
      status: json['status']?.toString(),
      enrolledAt: json['enrolledAt']?.toString(),
    );
  }

  final String? status;
  final String? enrolledAt;
}

class LinkedChildModel {
  const LinkedChildModel({
    required this.rosterStudentId,
    required this.fullName,
    this.displayName,
    this.schoolName,
    this.className,
    this.grade,
    this.dateOfBirth,
    this.medicalNotes,
    this.medicalSeverity,
    this.tripLinkStatus,
    this.expiresAt,
    this.operationPlanId,
    this.tourName,
    this.plannedDate,
    this.faceEnrollment,
  });

  factory LinkedChildModel.fromJson(Map<String, dynamic> json) {
    final faceRaw = json['faceEnrollment'];
    return LinkedChildModel(
      rosterStudentId: json['rosterStudentId']?.toString() ?? '',
      fullName: json['fullName'] as String? ?? '',
      displayName: json['displayName'] as String?,
      schoolName: json['schoolName'] as String?,
      className: json['className'] as String?,
      grade: json['grade'] as String?,
      dateOfBirth: json['dateOfBirth']?.toString(),
      medicalNotes: json['medicalNotes'] as String?,
      medicalSeverity: json['medicalSeverity']?.toString(),
      tripLinkStatus: json['tripLinkStatus'] as String?,
      expiresAt: json['expiresAt']?.toString(),
      operationPlanId: json['operationPlanId']?.toString(),
      tourName: json['tourName'] as String?,
      plannedDate: json['plannedDate']?.toString(),
      faceEnrollment: FaceEnrollmentModel.fromJson(
        faceRaw is Map ? Map<String, dynamic>.from(faceRaw) : null,
      ),
    );
  }

  final String rosterStudentId;
  final String fullName;
  final String? displayName;
  final String? schoolName;
  final String? className;
  final String? grade;
  final String? dateOfBirth;
  final String? medicalNotes;
  final String? medicalSeverity;
  final String? tripLinkStatus;
  final String? expiresAt;
  final String? operationPlanId;
  final String? tourName;
  final String? plannedDate;
  final FaceEnrollmentModel? faceEnrollment;

  String get displayLabel =>
      displayName?.trim().isNotEmpty == true ? displayName!.trim() : fullName;
}

class ParentCurrentTourModel {
  const ParentCurrentTourModel({
    required this.tourId,
    required this.tourName,
    this.planStatus,
    this.bookingStatus,
    this.plannedDate,
    this.tripLinkStatus,
    this.currentCheckpointName,
    this.nextCheckpointName,
    this.rosterCount = 1,
  });

  factory ParentCurrentTourModel.fromJson(Map<String, dynamic> json) {
    return ParentCurrentTourModel(
      tourId: json['tour_id']?.toString() ?? json['tourId']?.toString() ?? '',
      tourName:
          json['tour_name'] as String? ??
          json['tourName'] as String? ??
          'Hoạt động trải nghiệm',
      planStatus:
          json['plan_status'] as String? ?? json['planStatus'] as String?,
      bookingStatus:
          json['booking_status'] as String? ?? json['bookingStatus'] as String?,
      plannedDate:
          json['planned_date']?.toString() ?? json['plannedDate']?.toString(),
      tripLinkStatus:
          json['trip_link_status'] as String? ??
          json['tripLinkStatus'] as String?,
      currentCheckpointName: json['current_checkpoint_name'] as String? ??
          json['currentCheckpointName'] as String?,
      nextCheckpointName: json['next_checkpoint_name'] as String? ??
          json['nextCheckpointName'] as String?,
      rosterCount: (json['roster_count'] as num?)?.toInt() ?? (json['rosterCount'] as num?)?.toInt() ?? 1,
    );
  }

  final String tourId;
  final String tourName;
  final String? planStatus;
  final String? bookingStatus;
  final String? plannedDate;
  final String? tripLinkStatus;
  final String? currentCheckpointName;
  final String? nextCheckpointName;
  final int rosterCount;

  bool get isEmpty => tourId.isEmpty;
}

class ParentConsentOtpModel {
  const ParentConsentOtpModel({
    required this.emailMasked,
    required this.expiresInSeconds,
  });

  factory ParentConsentOtpModel.fromJson(Map<String, dynamic> json) =>
      ParentConsentOtpModel(
        emailMasked: json['emailMasked']?.toString() ?? 'email đã đăng ký',
        expiresInSeconds: (json['expiresInSeconds'] as num?)?.toInt() ?? 0,
      );

  final String emailMasked;
  final int expiresInSeconds;
}
