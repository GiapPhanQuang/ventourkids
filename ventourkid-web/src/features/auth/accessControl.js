export const USER_ROLES = Object.freeze({
  ADMIN: 'ADMIN',
  SALES_STAFF: 'SALES_STAFF',
  SCHOOL_REPRESENTATIVE: 'SCHOOL_REPRESENTATIVE',
  TEACHER: 'TEACHER',
  TOUR_MANAGER: 'TOUR_MANAGER',
  TOUR_OPERATOR_STAFF: 'TOUR_OPERATOR_STAFF',
  PARENT: 'PARENT',
  TOUR_GUIDE: 'TOUR_GUIDE',
})

export const WEB_PORTAL_ROLES = Object.freeze([
  USER_ROLES.ADMIN,
  USER_ROLES.SALES_STAFF,
  USER_ROLES.SCHOOL_REPRESENTATIVE,
  USER_ROLES.TEACHER,
  USER_ROLES.TOUR_MANAGER,
  USER_ROLES.TOUR_OPERATOR_STAFF,
  USER_ROLES.PARENT,
  USER_ROLES.TOUR_GUIDE,
])

export const ROLE_LABELS = Object.freeze({
  [USER_ROLES.ADMIN]: 'Quản trị viên',
  [USER_ROLES.SALES_STAFF]: 'Nhân viên kinh doanh',
  [USER_ROLES.SCHOOL_REPRESENTATIVE]: 'Đại diện nhà trường',
  [USER_ROLES.TEACHER]: 'Giáo viên',
  [USER_ROLES.TOUR_MANAGER]: 'Quản lý tour',
  [USER_ROLES.TOUR_OPERATOR_STAFF]: 'Nhân viên điều hành tour',
  [USER_ROLES.PARENT]: 'Phụ huynh',
  [USER_ROLES.TOUR_GUIDE]: 'Hướng dẫn viên',
})

export const PERMISSIONS = Object.freeze({
  DASHBOARD_ADMIN_VIEW: 'DASHBOARD_ADMIN_VIEW',
  DASHBOARD_SCHOOL_VIEW: 'DASHBOARD_SCHOOL_VIEW',
  DASHBOARD_STAFF_VIEW: 'DASHBOARD_STAFF_VIEW',
  SCHOOL_MANAGE: 'SCHOOL_MANAGE',
  ACCOUNT_MANAGE: 'ACCOUNT_MANAGE',
  USER_MANAGE: 'USER_MANAGE',
  ROLE_MANAGE: 'ROLE_MANAGE',
  APPROVAL_VIEW: 'APPROVAL_VIEW',
  AUDIT_LOG_VIEW: 'AUDIT_LOG_VIEW',
  TOUR_VIEW: 'TOUR_VIEW',
  TRACKING_VIEW: 'TRACKING_VIEW',
  GPS_DEVICE_MANAGE: 'GPS_DEVICE_MANAGE',
  TRACKING_ASSIGN: 'TRACKING_ASSIGN',
  TOUR_REQUEST_VIEW: 'TOUR_REQUEST_VIEW',
  ROSTER_VIEW: 'ROSTER_VIEW',
  DOCUMENT_REVIEW: 'DOCUMENT_REVIEW',
  TEACHER_VIEW: 'TEACHER_VIEW',
  MESSAGE_VIEW: 'MESSAGE_VIEW',
  LIVESTREAM_VIEW: 'LIVESTREAM_VIEW',
  LIVESTREAM_MANAGE: 'LIVESTREAM_MANAGE',
  MEDIA_MANAGE: 'MEDIA_MANAGE',
  MEDIA_MODERATE: 'MEDIA_MODERATE',
  SESSION_MANAGE: 'SESSION_MANAGE',
  SYSTEM_POLICY_MANAGE: 'SYSTEM_POLICY_MANAGE',
  AI_CHATBOT_MANAGE: 'AI_CHATBOT_MANAGE',
  DATA_RETENTION_MANAGE: 'DATA_RETENTION_MANAGE',
  // Catalog modules (ADR-05 permission codes — seed backend tại EDS-000 §16 của từng module)
  DESTINATION_VIEW: 'DESTINATION_VIEW',
  DESTINATION_MANAGE: 'DESTINATION_MANAGE',
  ACTIVITY_VIEW: 'ACTIVITY_VIEW',
  ACTIVITY_MANAGE: 'ACTIVITY_MANAGE',
  TOURPACKAGE_VIEW: 'TOURPACKAGE_VIEW',
  TOURPACKAGE_MANAGE: 'TOURPACKAGE_MANAGE',
  ATTENDANCE_MANAGE: 'ATTENDANCE_MANAGE',
  PARENT_CHILD_MANAGE: 'PARENT_CHILD_MANAGE',
  SEARCH_VIEW: 'SEARCH_VIEW',
  INCIDENT_REPORT: 'INCIDENT_REPORT',
  INCIDENT_VIEW: 'INCIDENT_VIEW',
  INCIDENT_VIEW_CHILD: 'INCIDENT_VIEW_CHILD',
  INCIDENT_MANAGE: 'INCIDENT_MANAGE',
  BLOG_MANAGE: 'BLOG_MANAGE',
  // Resource management registries (ADR-RESOURCE-00 — seed backend tại V43, admin-first)
  TOURGUIDE_VIEW: 'TOURGUIDE_VIEW',
  TOURGUIDE_MANAGE: 'TOURGUIDE_MANAGE',
  TRANSPORT_PROVIDER_VIEW: 'TRANSPORT_PROVIDER_VIEW',
  TRANSPORT_PROVIDER_MANAGE: 'TRANSPORT_PROVIDER_MANAGE',
  VEHICLE_VIEW: 'VEHICLE_VIEW',
  VEHICLE_MANAGE: 'VEHICLE_MANAGE',
  TRACKER_VIEW: 'TRACKER_VIEW',
  TRACKER_MANAGE: 'TRACKER_MANAGE',
  // Operation Plan (ADR-OPPLAN-state-machine-and-seed — seed backend tại V44)
  OPERATIONPLAN_VIEW: 'OPERATIONPLAN_VIEW',
  OPERATIONPLAN_MANAGE: 'OPERATIONPLAN_MANAGE',
  OPERATIONPLAN_APPROVE: 'OPERATIONPLAN_APPROVE',
})

export function getUserRole(user) {
  const role = user?.role ?? user?.roles?.[0]
  return typeof role === 'string' ? role : role?.code ?? null
}

export function getUserPermissions(user) {
  return (user?.permissions ?? []).map((permission) =>
    typeof permission === 'string' ? permission : permission.code,
  )
}

export function hasAnyPermission(user, requiredPermissions = []) {
  if (!requiredPermissions.length) return true
  if (getUserRole(user) === USER_ROLES.ADMIN) return true
  const permissions = getUserPermissions(user)
  return permissions.includes('*') || requiredPermissions.some((item) => permissions.includes(item))
}

export function canAccess(user, { roles = [], permissions = [] } = {}) {
  const roleAllowed = !roles.length || roles.includes(getUserRole(user))
  return roleAllowed && hasAnyPermission(user, permissions)
}

export const PARENT_INVITE_ROLES = Object.freeze([
  USER_ROLES.ADMIN,
  USER_ROLES.SCHOOL_REPRESENTATIVE,
  USER_ROLES.SALES_STAFF,
  USER_ROLES.TOUR_OPERATOR_STAFF,
  USER_ROLES.TOUR_MANAGER,
])

export function canInviteParents(user) {
  return PARENT_INVITE_ROLES.includes(getUserRole(user))
}

/** Ops / TM / Sales record authorizations (incl. OFFLINE phone proxy). */
export const STAFF_AUTHORIZATION_ROLES = Object.freeze([
  USER_ROLES.ADMIN,
  USER_ROLES.SALES_STAFF,
  USER_ROLES.TOUR_OPERATOR_STAFF,
  USER_ROLES.TOUR_MANAGER,
])

export function canRecordAuthorizationsAsStaff(user) {
  return STAFF_AUTHORIZATION_ROLES.includes(getUserRole(user))
}

export function canRecordAuthorizationsAsSchool(user) {
  return getUserRole(user) === USER_ROLES.SCHOOL_REPRESENTATIVE
}
