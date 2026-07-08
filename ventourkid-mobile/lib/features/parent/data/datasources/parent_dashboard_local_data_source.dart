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
      name: 'Xe đưa đón học sinh #402',
      statusLabel: 'Đang di chuyển',
      remainingDistance: '6,8 km',
      estimatedArrival: '15:45',
      punctualityLabel: 'Hiện đang đúng giờ',
    ),
    quickActions: [
      ParentQuickAction(
        kind: ParentQuickActionKind.trackingMap,
        label: 'Bản đồ theo dõi',
      ),
      ParentQuickAction(
        kind: ParentQuickActionKind.livestream,
        label: 'Xem trực tiếp',
      ),
      ParentQuickAction(
        kind: ParentQuickActionKind.media,
        label: 'Ảnh chuyến đi',
      ),
      ParentQuickAction(
        kind: ParentQuickActionKind.aiAssistant,
        label: 'Trợ lý Ventour',
      ),
    ],
    recentAlerts: [
      ParentAlert(
        kind: ParentAlertKind.confirmed,
        title: 'Đã xác nhận đón trẻ',
        timeLabel: '08:02',
      ),
      ParentAlert(
        kind: ParentAlertKind.warning,
        title: 'Lệch khỏi lộ trình',
        timeLabel: '08:15',
      ),
      ParentAlert(
        kind: ParentAlertKind.location,
        title: 'Đã qua điểm kiểm tra',
        timeLabel: '09:30',
      ),
    ],
  );

  @override
  Future<ParentDashboardData> getDashboard() async => _preview;
}
