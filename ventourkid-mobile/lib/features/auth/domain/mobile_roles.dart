/// Roles được phép đăng nhập trên ứng dụng mobile VentourKids.
const Set<String> kMobileAllowedRoles = {'PARENT', 'TEACHER', 'TOUR_GUIDE'};

const Map<String, String> kRoleLabels = {
  'ADMIN': 'Quản trị viên',
  'SALES_STAFF': 'Nhân viên kinh doanh',
  'SCHOOL_REPRESENTATIVE': 'Đại diện nhà trường',
  'TEACHER': 'Giáo viên',
  'TOUR_MANAGER': 'Quản lý tour',
  'TOUR_OPERATOR_STAFF': 'Nhân viên điều hành tour',
  'PARENT': 'Phụ huynh',
  'TOUR_GUIDE': 'Hướng dẫn viên',
};

bool isMobileAllowedRole(String? role) {
  return role != null && kMobileAllowedRoles.contains(role);
}

/// Thông báo khi role không được dùng trên mobile (phải dùng cổng web).
String mobileRoleBlockedMessage(String? role) {
  final label = kRoleLabels[role];
  if (label == null || label.isEmpty) {
    return 'Tài khoản này không được phép đăng nhập trên ứng dụng di động. '
        'Vui lòng sử dụng cổng web VentourKids.';
  }
  return 'Tài khoản $label không được phép đăng nhập trên ứng dụng di động. '
      'Vui lòng sử dụng cổng web VentourKids.';
}

String homePathForMobileRole(String? role) {
  if (role == 'TEACHER') return '/teacher/dashboard';
  if (role == 'TOUR_GUIDE') return '/guide/dashboard';
  return '/parent/dashboard';
}
