import 'package:flutter/material.dart';

import '../../domain/entities/parent_dashboard.dart';

IconData parentQuickActionIcon(ParentQuickActionKind kind) {
  return switch (kind) {
    ParentQuickActionKind.linkChild => Icons.add_link_outlined,
    ParentQuickActionKind.childProfile => Icons.child_care_outlined,
    ParentQuickActionKind.documents => Icons.assignment_outlined,
    ParentQuickActionKind.authorizations => Icons.verified_user_outlined,
    ParentQuickActionKind.tripInfo => Icons.route_outlined,
    ParentQuickActionKind.incidents => Icons.health_and_safety_outlined,
    ParentQuickActionKind.mediaUpload => Icons.upload_file_outlined,
    ParentQuickActionKind.livestream => Icons.videocam_outlined,
    ParentQuickActionKind.postTourHistory => Icons.history_outlined,
    ParentQuickActionKind.media => Icons.photo_library_outlined,
    ParentQuickActionKind.newsfeed => Icons.dynamic_feed_outlined,
    ParentQuickActionKind.trackingMap => Icons.map_outlined,
    ParentQuickActionKind.aiAssistant => Icons.smart_toy_outlined,
    ParentQuickActionKind.faceEnroll => Icons.face_retouching_natural_rounded,
  };
}

String parentQuickActionSubtitle(ParentQuickActionKind kind) {
  return switch (kind) {
    ParentQuickActionKind.linkChild => 'Liên kết học sinh với tài khoản',
    ParentQuickActionKind.childProfile => 'Xem thông tin học sinh đã liên kết',
    ParentQuickActionKind.documents => 'Giấy tờ tham gia chuyến đi',
    ParentQuickActionKind.authorizations => 'Quản lý đồng thuận dữ liệu',
    ParentQuickActionKind.tripInfo => 'Lịch trình và checkpoint hiện tại',
    ParentQuickActionKind.incidents => 'Xem hoặc gửi báo cáo sự cố',
    ParentQuickActionKind.mediaUpload => 'Gửi ảnh/video từ phụ huynh',
    ParentQuickActionKind.livestream => 'Xem livestream tour',
    ParentQuickActionKind.postTourHistory => 'Lịch sử sau khi tour đóng',
    ParentQuickActionKind.media => 'Timeline ảnh và video của con',
    ParentQuickActionKind.newsfeed => 'Bảng tin hoạt động chuyến đi',
    ParentQuickActionKind.trackingMap => 'Bản đồ theo dõi an toàn',
    ParentQuickActionKind.aiAssistant => 'Hỏi đáp với trợ lý VentourKid',
    ParentQuickActionKind.faceEnroll => 'Đăng ký khuôn mặt điểm danh',
  };
}

String parentQuickActionDefaultLabel(ParentQuickActionKind kind) {
  return switch (kind) {
    ParentQuickActionKind.linkChild => 'Liên kết con',
    ParentQuickActionKind.childProfile => 'Hồ sơ con',
    ParentQuickActionKind.documents => 'Giấy tờ',
    ParentQuickActionKind.authorizations => 'Ủy quyền',
    ParentQuickActionKind.tripInfo => 'Chuyến đi',
    ParentQuickActionKind.incidents => 'Sự cố',
    ParentQuickActionKind.mediaUpload => 'Gửi media',
    ParentQuickActionKind.livestream => 'Livestream',
    ParentQuickActionKind.postTourHistory => 'Lịch sử',
    ParentQuickActionKind.media => 'Ảnh & video',
    ParentQuickActionKind.newsfeed => 'Newsfeed',
    ParentQuickActionKind.trackingMap => 'Theo dõi',
    ParentQuickActionKind.aiAssistant => 'Trợ lý AI',
    ParentQuickActionKind.faceEnroll => 'Khuôn mặt',
  };
}

/// Primary tiles shown on the dashboard (progressive disclosure).
const kParentPinnedQuickActionKinds = <ParentQuickActionKind>[
  ParentQuickActionKind.trackingMap,
  ParentQuickActionKind.media,
  ParentQuickActionKind.newsfeed,
  ParentQuickActionKind.incidents,
  ParentQuickActionKind.linkChild,
];

List<ParentQuickAction> parentAllQuickActions(
  List<ParentQuickAction> source,
) {
  final byKind = <ParentQuickActionKind, ParentQuickAction>{
    for (final action in source) action.kind: action,
  };

  ParentQuickAction resolve(ParentQuickActionKind kind) {
    return byKind[kind] ??
        ParentQuickAction(
          kind: kind,
          label: parentQuickActionDefaultLabel(kind),
        );
  }

  final ordered = <ParentQuickAction>[];
  final seen = <ParentQuickActionKind>{};

  void add(ParentQuickActionKind kind) {
    if (kind == ParentQuickActionKind.livestream) return;
    if (!seen.add(kind)) return;
    ordered.add(resolve(kind));
  }

  for (final kind in kParentPinnedQuickActionKinds) {
    add(kind);
  }
  for (final action in source) {
    add(action.kind);
  }
  for (final kind in ParentQuickActionKind.values) {
    add(kind);
  }
  return ordered;
}

List<ParentQuickAction> parentPinnedQuickActions(
  List<ParentQuickAction> source,
) {
  final all = parentAllQuickActions(source);
  return all
      .where((action) => kParentPinnedQuickActionKinds.contains(action.kind))
      .toList(growable: false);
}

List<ParentQuickAction> parentMoreQuickActions(
  List<ParentQuickAction> source,
) {
  final pinned = kParentPinnedQuickActionKinds.toSet();
  return parentAllQuickActions(source)
      .where((action) => !pinned.contains(action.kind))
      .toList(growable: false);
}
