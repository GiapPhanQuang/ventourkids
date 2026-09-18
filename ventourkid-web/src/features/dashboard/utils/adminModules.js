// Danh sách "Core Modules" của Admin Dashboard — thuần dữ liệu, không import icon
// để giữ file này unit-test được và không kéo MUI vào bundle test.
// Nguồn: 02-Requirement/screen-requirements/06-admin-web.md (§3.3.1 Core Modules).
import { PERMISSIONS, hasAnyPermission } from '../../auth/accessControl'

export const ADMIN_CORE_MODULES = Object.freeze([
  {
    key: 'schools',
    label: 'Trường học',
    description: 'Đăng ký, xác minh và trạng thái nhà trường',
    path: '/management/schools',
    permissions: [PERMISSIONS.SCHOOL_MANAGE],
  },
  {
    key: 'users',
    label: 'Người dùng',
    description: 'Tài khoản, khóa/mở và đổi vai trò',
    path: '/management/users',
    permissions: [PERMISSIONS.ACCOUNT_MANAGE],
  },
  {
    key: 'roles',
    label: 'Vai trò & quyền',
    description: 'Cấu hình RBAC theo vai trò',
    path: '/management/roles',
    permissions: [PERMISSIONS.ROLE_MANAGE],
  },
  {
    key: 'audit',
    label: 'Nhật ký kiểm toán',
    description: 'Truy vết hành động trên hệ thống',
    path: '/management/audit-logs',
    permissions: [PERMISSIONS.AUDIT_LOG_VIEW],
  },
  {
    key: 'sessions',
    label: 'Phiên đăng nhập',
    description: 'Thiết bị và phiên đang hoạt động',
    path: '/management/sessions',
    permissions: [PERMISSIONS.SESSION_MANAGE],
  },
  {
    key: 'policies',
    label: 'Cấu hình hệ thống',
    description: 'Chính sách và tham số toàn cục',
    path: '/management/system-policies',
    permissions: [PERMISSIONS.SYSTEM_POLICY_MANAGE],
  },
  {
    key: 'retention',
    label: 'Chính sách lưu trữ',
    description: 'Vòng đời dữ liệu và ẩn danh',
    path: '/management/retention-policies',
    permissions: [PERMISSIONS.DATA_RETENTION_MANAGE],
  },
  {
    key: 'media',
    label: 'Kiểm duyệt media',
    description: 'Duyệt ảnh/video trước khi công khai',
    path: '/management/media',
    permissions: [PERMISSIONS.MEDIA_MANAGE],
  },
])

/** Chỉ giữ các module mà user hiện tại có quyền — không render ô rỗng vô nghĩa. */
export function visibleAdminModules(user) {
  return ADMIN_CORE_MODULES.filter((module) => hasAnyPermission(user, module.permissions))
}

/** Số trường đang chờ xác minh (nguồn: GET /v1/admin/schools?status=PENDING_VERIFICATION). */
export const PENDING_SCHOOL_STATUS = 'PENDING_VERIFICATION'

export const SCHOOL_STATUS_LABELS = Object.freeze({
  PENDING_VERIFICATION: 'Chờ xác minh',
  ACTIVE: 'Đang hoạt động',
  SUSPENDED: 'Tạm khóa',
  INACTIVE: 'Ngừng hoạt động',
  MERGED_DUPLICATE: 'Đã gộp trùng',
})

export function schoolStatusLabel(status) {
  return SCHOOL_STATUS_LABELS[status] || status || '—'
}
