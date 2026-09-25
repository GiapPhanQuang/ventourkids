import 'package:intl/intl.dart';

import '../../domain/entities/parent_dashboard.dart';
import '../models/parent_dashboard_api_models.dart';

class ParentDashboardMapper {
  static ParentDashboardData mergeRemote({
    required ParentDashboardData base,
    LinkedChildModel? child,
    List<ParentChildSummary> children = const [],
    ParentCurrentTourModel? currentTour,
    List<ParentPostTourHistory> postTourHistory = const [],
  }) {
    if (child == null) {
      return base.copyWith(
        clearTrip: true,
        clearChild: true,
        children: children,
        postTourHistory: postTourHistory,
      );
    }

    return base.copyWith(
      updatedLabel: 'Vừa cập nhật',
      child: mapChild(child),
      children: children,
      currentJourney: mapJourney(currentTour, child, base.currentJourney),
      clearTrip: currentTour == null,
      trip: currentTour == null
          ? null
          : mapTrip(
              currentTour: currentTour,
              rosterStudentId: child.rosterStudentId,
              fallback: base.trip,
            ),
      postTourHistory: postTourHistory,
    );
  }

  static ParentPostTourHistory mapTourHistoryRow(Map<String, dynamic> row) {
    final tourId = (row['tour_id'] ?? row['tourId'] ?? '').toString();
    final tourName = (row['tour_name'] ?? row['tourName'] ?? 'Chuyến tham quan')
        .toString();
    final dateRaw = row['date'] ?? row['desired_tour_date'];
    final attendance =
        (row['attendance_status'] ?? row['attendanceStatus'] ?? 'PENDING')
            .toString();
    final mediaCount = row['media_count'] ?? row['mediaCount'] ?? 0;
    final incidentCount = row['incident_count'] ?? row['incidentCount'] ?? 0;
    final daysRemaining =
        row['media_retention_days_remaining'] ??
        row['mediaRetentionDaysRemaining'];
    final showBanner =
        row['show_media_retention_banner'] == true ||
        row['showMediaRetentionBanner'] == true;
    final retentionLabel = showBanner && daysRemaining is num
        ? 'Ảnh tour còn ${daysRemaining.toInt()} ngày trước khi xóa'
        : 'Trong thời hạn xem lại sau tour';

    return ParentPostTourHistory(
      tourId: tourId,
      tourName: tourName,
      dateLabel: _formatDate(dateRaw?.toString()),
      retentionLabel: retentionLabel,
      attendanceSummary: _attendanceLabel(attendance),
      incidentSummary: '$incidentCount sự cố',
      mediaSummary: '$mediaCount ảnh/video đã duyệt',
      canSubmitFeedback: tourId.isNotEmpty,
      mediaRetentionDaysRemaining: daysRemaining is num
          ? daysRemaining.toInt()
          : null,
      showMediaRetentionBanner: showBanner,
    );
  }

  static String _attendanceLabel(String status) {
    switch (status.toUpperCase()) {
      case 'PRESENT':
        return 'Có mặt';
      case 'ABSENT':
      case 'LATE':
        return 'Vắng';
      default:
        return status;
    }
  }

  static ParentChildSummary mapChild(LinkedChildModel child) {
    final faceKind = _faceEnrollmentKind(child.faceEnrollment?.status);
    return ParentChildSummary(
      rosterStudentId: child.rosterStudentId,
      operationPlanId: child.operationPlanId,
      name: child.displayLabel,
      statusLabel: _tripLinkStatusLabel(child.tripLinkStatus),
      schoolName: child.schoolName ?? '—',
      className: child.className ?? child.grade ?? '—',
      studentCode: child.rosterStudentId.length > 8
          ? child.rosterStudentId.substring(0, 8)
          : child.rosterStudentId,
      tripLabel:
          '${child.tourName?.trim().isNotEmpty == true ? child.tourName!.trim() : 'Hoạt động trải nghiệm'} · ${_formatDate(child.plannedDate)}',
      dateOfBirth: _formatDate(child.dateOfBirth),
      medicalNote: child.medicalNotes?.trim() ?? '',
      medicalSeverity: (child.medicalSeverity ?? 'NONE').toUpperCase(),
      linkedAtLabel:
          'Liên kết tour: ${_tripLinkStatusLabel(child.tripLinkStatus)}',
      linkExpiresAtLabel: _formatDateTime(child.expiresAt),
      faceEnrollmentKind: faceKind,
      faceEnrollmentStatusLabel: _faceEnrollmentStatusLabel(faceKind),
      faceEnrolledAtLabel: _nullableFormatDateTime(child.faceEnrollment?.enrolledAt),
    );
  }

  static ParentFaceEnrollmentKind _faceEnrollmentKind(String? status) {
    switch (status?.toUpperCase()) {
      case 'ENROLLED':
      case 'ACTIVE':
        return ParentFaceEnrollmentKind.enrolled;
      case 'ENROLLING':
        return ParentFaceEnrollmentKind.pending;
      case 'NEEDS_RECAPTURE':
      case 'FAILED':
        return ParentFaceEnrollmentKind.needsRecapture;
      case 'NOT_ENROLLED':
      default:
        return ParentFaceEnrollmentKind.notEnrolled;
    }
  }

  static String _faceEnrollmentStatusLabel(ParentFaceEnrollmentKind kind) {
    return switch (kind) {
      ParentFaceEnrollmentKind.enrolled => 'Face ID sẵn sàng',
      ParentFaceEnrollmentKind.pending => 'Đang xử lý Face ID',
      ParentFaceEnrollmentKind.needsRecapture => 'Cần chụp lại Face ID',
      ParentFaceEnrollmentKind.notEnrolled => 'Chưa đăng ký Face ID',
    };
  }

  static String? _nullableFormatDateTime(String? raw) {
    if (raw == null || raw.isEmpty) return null;
    final formatted = _formatDateTime(raw);
    return formatted == '—' ? null : formatted;
  }

  static ParentJourneySummary mapJourney(
    ParentCurrentTourModel? currentTour,
    LinkedChildModel? child,
    ParentJourneySummary fallback,
  ) {
    if (currentTour == null) {
      return ParentJourneySummary(
        name: child?.tourName ?? 'Chưa có chuyến đi active',
        statusLabel: 'Chưa diễn ra',
        punctualityLabel: 'Theo dõi khi tour bắt đầu',
      );
    }

    final rawStatus = currentTour.planStatus ?? currentTour.bookingStatus ?? 'ACTIVE';
    String translatedStatus = rawStatus;
    switch (rawStatus.toUpperCase()) {
      case 'COMPLETED':
        translatedStatus = 'Đã hoàn tất';
      case 'READY_TO_COMPLETE':
        translatedStatus = 'Sẵn sàng đóng';
      case 'IN_PROGRESS':
      case 'ONGOING':
        translatedStatus = 'Đang vận hành';
      case 'READY':
        translatedStatus = 'Sẵn sàng';
      case 'APPROVED':
        translatedStatus = 'Đã duyệt';
      case 'PLANNING':
      case 'DRAFT':
        translatedStatus = 'Đang lập kế hoạch';
      case 'CONFIRMED':
        translatedStatus = 'Đã xác nhận';
    }

    return ParentJourneySummary(
      name: currentTour.tourName,
      statusLabel: translatedStatus,
      punctualityLabel: fallback.punctualityLabel,
    );
  }

  static ParentTripInfo mapTrip({
    required ParentCurrentTourModel currentTour,
    required String rosterStudentId,
    ParentTripInfo? fallback,
  }) {
    return ParentTripInfo(
      tourId: currentTour.tourId,
      rosterStudentId: rosterStudentId,
      tourName: currentTour.tourName,
      tourDate: _formatDate(currentTour.plannedDate),
      vehicleLabel: fallback?.vehicleLabel ?? '—',
      locationSummary:
          fallback?.locationSummary ??
          'Vị trí chi tiết sẽ hiển thị khi tour đang diễn ra.',
      currentCheckpoint:
          currentTour.currentCheckpointName?.trim().isNotEmpty == true
          ? currentTour.currentCheckpointName!.trim()
          : (fallback?.currentCheckpoint ?? 'Chưa có dữ liệu'),
      nextCheckpoint: currentTour.nextCheckpointName?.trim().isNotEmpty == true
          ? currentTour.nextCheckpointName!.trim()
          : (fallback?.nextCheckpoint ?? 'Chưa có dữ liệu'),
      attendanceLabel: fallback?.attendanceLabel ?? '—',
      attendanceTime: fallback?.attendanceTime ?? '—',
      approvedMediaCount: fallback?.approvedMediaCount ?? 0,
      contacts: fallback?.contacts ?? const [],
      schedule: fallback?.schedule ?? const [],
      rosterCount: currentTour.rosterCount,
    );
  }

  static String _tripLinkStatusLabel(String? status) {
    switch (status?.toUpperCase()) {
      case 'ACTIVE':
      case 'VERIFIED':
        return 'Đã liên kết với phụ huynh';
      case 'PENDING':
        return 'Chờ xác thực';
      case 'EXPIRED':
        return 'Đã hết hạn';
      default:
        return status ?? 'Đã liên kết';
    }
  }

  static String _formatDate(String? raw) {
    if (raw == null || raw.isEmpty) return '—';
    final parsed = DateTime.tryParse(raw);
    if (parsed == null) return raw;
    return DateFormat('dd/MM/yyyy').format(parsed.toLocal());
  }

  static String _formatDateTime(String? raw) {
    if (raw == null || raw.isEmpty) return '—';
    final parsed = DateTime.tryParse(raw);
    if (parsed == null) return raw;
    return DateFormat('dd/MM/yyyy HH:mm').format(parsed.toLocal());
  }
}
