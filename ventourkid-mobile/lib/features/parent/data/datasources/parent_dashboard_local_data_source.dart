import '../../domain/entities/parent_dashboard.dart';

abstract interface class ParentDashboardLocalDataSource {
  Future<ParentDashboardData> getDashboard();
}

class ParentDashboardLocalDataSourceImpl
    implements ParentDashboardLocalDataSource {
  const ParentDashboardLocalDataSourceImpl();

  static const _preview = ParentDashboardData(
    updatedLabel: 'Đã cập nhật 2 phút trước',
    notificationCount: 3,
    currentJourney: ParentJourneySummary(
      name: 'Tour Hội An - Lớp 4A',
      statusLabel: 'Đang di chuyển',
      remainingDistance: '6,8 km',
      estimatedArrival: '15:45',
      punctualityLabel: 'Hiện đang đúng giờ',
    ),
    quickActions: [
      ParentQuickAction(
        kind: ParentQuickActionKind.linkChild,
        label: 'Liên kết con',
      ),
      ParentQuickAction(
        kind: ParentQuickActionKind.childProfile,
        label: 'Hồ sơ con',
      ),
      ParentQuickAction(
        kind: ParentQuickActionKind.documents,
        label: 'Giấy tờ',
      ),
      ParentQuickAction(
        kind: ParentQuickActionKind.authorizations,
        label: 'Ủy quyền',
      ),
      ParentQuickAction(
        kind: ParentQuickActionKind.tripInfo,
        label: 'Chuyến đi',
      ),
      ParentQuickAction(kind: ParentQuickActionKind.incidents, label: 'Sự cố'),
      ParentQuickAction(
        kind: ParentQuickActionKind.trackingMap,
        label: 'Theo dõi',
      ),
      ParentQuickAction(
        kind: ParentQuickActionKind.mediaUpload,
        label: 'Gửi media',
      ),
      ParentQuickAction(
        kind: ParentQuickActionKind.livestream,
        label: 'Livestream',
      ),
      ParentQuickAction(
        kind: ParentQuickActionKind.postTourHistory,
        label: 'Sau tour',
      ),
      ParentQuickAction(
        kind: ParentQuickActionKind.media,
        label: 'Ảnh chuyến đi',
      ),
      ParentQuickAction(
        kind: ParentQuickActionKind.aiAssistant,
        label: 'Trợ lý Ventour',
      ),
      ParentQuickAction(
        kind: ParentQuickActionKind.faceEnroll,
        label: 'Đăng ký khuôn mặt',
      ),
    ],
    recentAlerts: [
      ParentAlert(
        kind: ParentAlertKind.confirmed,
        title: 'Minh Khôi đã được điểm danh có mặt',
        timeLabel: '08:02',
      ),
      ParentAlert(
        kind: ParentAlertKind.warning,
        title: 'Xe đổi điểm dừng theo điều phối viên',
        timeLabel: '08:15',
      ),
      ParentAlert(
        kind: ParentAlertKind.location,
        title: 'Đoàn đã đến Làng gốm Thanh Hà',
        timeLabel: '09:30',
      ),
    ],
    child: ParentChildSummary(
      operationPlanId: '00000000-0000-0000-0000-000000000000',
      name: 'Nguyễn Minh Khôi',
      statusLabel: 'Đã liên kết với phụ huynh',
      schoolName: 'Trường Tiểu học Đống Đa',
      className: '4A',
      studentCode: 'DD-4A-028',
      dateOfBirth: '12/03/2016',
      medicalNote:
          'Dị ứng hải sản nhẹ. Không hiển thị ghi chú y tế chi tiết ngoài phạm vi cho phép.',
      linkedAtLabel: 'Liên kết ngày 01/07/2026',
    ),
    documents: [
      ParentDocumentStatus(
        title: 'Phiếu cam kết tham gia',
        status: ParentDocumentStatusKind.ready,
        statusLabel: 'Đã đủ',
        note: 'Nhà trường đã xác nhận bản giấy.',
        reviewerLabel: 'GV chủ nhiệm xác nhận',
      ),
      ParentDocumentStatus(
        title: 'Thông tin sức khỏe',
        status: ParentDocumentStatusKind.pending,
        statusLabel: 'Chờ rà soát',
        note:
            'Phụ huynh có thể bổ sung ghi chú phúc lợi nếu nhà trường mở quyền nhập.',
        reviewerLabel: 'Y tế trường rà soát',
      ),
      ParentDocumentStatus(
        title: 'Ảnh nhận diện khuôn mặt',
        status: ParentDocumentStatusKind.ready,
        statusLabel: 'Đã có dữ liệu',
        note: 'Dữ liệu được thu bởi nhân sự được ủy quyền.',
        reviewerLabel: 'Điều phối viên tour',
      ),
    ],
    authorizations: [
      ParentAuthorizationSummary(
        kind: ParentAuthorizationKind.face,
        title: 'Điểm danh khuôn mặt',
        status: ParentAuthorizationStatus.authorized,
        statusLabel: 'Được ủy quyền',
        detail:
            'Có giấy xác nhận của nhà trường. Dữ liệu khuôn mặt đã sẵn sàng cho điểm danh hỗ trợ.',
        updatedByLabel: 'Nhà trường xác nhận',
      ),
      ParentAuthorizationSummary(
        kind: ParentAuthorizationKind.media,
        title: 'Media và hình ảnh tour',
        status: ParentAuthorizationStatus.authorized,
        statusLabel: 'Được phép hiển thị',
        detail: 'Chỉ media đã duyệt mới hiển thị cho phụ huynh có quyền xem.',
        updatedByLabel: 'Nhà trường xác nhận',
      ),
      ParentAuthorizationSummary(
        kind: ParentAuthorizationKind.livestream,
        title: 'Livestream',
        status: ParentAuthorizationStatus.authorized,
        statusLabel: 'Được phép xem',
        detail:
            'Có thể xem livestream đang hoạt động theo lịch và chính sách tour.',
        updatedByLabel: 'Nhà trường xác nhận',
      ),
      ParentAuthorizationSummary(
        kind: ParentAuthorizationKind.tracker,
        title: 'Tracker cá nhân',
        status: ParentAuthorizationStatus.notApplicable,
        statusLabel: 'Không áp dụng',
        detail:
            'Không có lý do vận hành yêu cầu tracker cá nhân cho học sinh này.',
        updatedByLabel: 'Điều phối viên tour',
      ),
    ],
    trip: ParentTripInfo(
      tourId: 'aaaaaaaa-0000-4000-8000-000000000001',
      tourName: 'Tour Hội An - Làng gốm Thanh Hà',
      tourDate: '15/09/2026',
      vehicleLabel: 'Xe 45 chỗ BKS 43B-402.19',
      locationSummary:
          'Đoàn đang ở khu vực Làng gốm Thanh Hà. Hệ thống chỉ hiển thị vị trí tổng quan đã được phép.',
      currentCheckpoint: 'Làng gốm Thanh Hà',
      nextCheckpoint: 'Phố cổ Hội An',
      attendanceLabel: 'Có mặt',
      attendanceTime: 'Điểm danh lúc 09:05',
      approvedMediaCount: 5,
      livestreamActive: true,
      contacts: [
        'GV phụ trách: Cô Mai - 0901 222 111',
        'Điều phối tour: Anh Huy - 0901 222 333',
      ],
      schedule: [
        ParentScheduleItem(
          time: '06:00',
          title: 'Khởi hành tại trường',
          status: ParentScheduleStatus.completed,
        ),
        ParentScheduleItem(
          time: '09:00',
          title: 'Làng gốm Thanh Hà',
          status: ParentScheduleStatus.current,
        ),
        ParentScheduleItem(
          time: '14:00',
          title: 'Phố cổ Hội An',
          status: ParentScheduleStatus.upcoming,
        ),
        ParentScheduleItem(
          time: '17:00',
          title: 'Trả học sinh tại trường',
          status: ParentScheduleStatus.upcoming,
        ),
      ],
    ),
    incidents: [
      ParentIncidentReport(
        type: 'Sức khỏe nhẹ',
        severityLabel: 'Thấp',
        timeLabel: '10:20',
        locationLabel: 'Khu trải nghiệm làm gốm',
        statusLabel: 'Đã xử lý',
        summary: 'Học sinh hơi chóng mặt do nắng, đã nghỉ tại khu bóng râm.',
        staffNote:
            'Đã cho uống nước, theo dõi 15 phút và thông báo giáo viên phụ trách.',
      ),
    ],
    mediaSubmissions: [
      ParentMediaSubmission(
        activityLabel: 'Ảnh hoạt động làm gốm',
        statusLabel: 'Đang chờ duyệt',
        uploadedAtLabel: '09:45',
        moderationNote: 'Media sẽ hiển thị sau khi điều phối viên duyệt.',
      ),
    ],
    postTourHistory: [
      ParentPostTourHistory(
        tourName: 'Nông trại sinh thái Ba Vì',
        dateLabel: '20/06/2026',
        retentionLabel: 'Còn 44 ngày trong thời hạn lưu trữ',
        attendanceSummary: 'Có mặt tại 5/5 checkpoint.',
        incidentSummary: 'Không có sự cố liên quan đến học sinh.',
        mediaSummary: '12 ảnh đã duyệt, livestream đã đóng.',
      ),
    ],
    isAccompanyingParent: true,
    schoolAllowsWelfareNote: true,
  );

  @override
  Future<ParentDashboardData> getDashboard() async => _preview;
}
