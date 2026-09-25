import { displayPersonName } from '../roster/constants'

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

export const MOBILE_ONLY_ROLES = Object.freeze([
  USER_ROLES.PARENT,
  USER_ROLES.TEACHER,
  USER_ROLES.TOUR_GUIDE,
])

export const WEB_PORTAL_ROLES = Object.freeze([
  USER_ROLES.ADMIN,
  USER_ROLES.SALES_STAFF,
  USER_ROLES.SCHOOL_REPRESENTATIVE,
  USER_ROLES.TOUR_MANAGER,
  USER_ROLES.TOUR_OPERATOR_STAFF,
])

export const ROLE_LABELS = Object.freeze({
  [USER_ROLES.ADMIN]: 'Quản trị viên',
  [USER_ROLES.SALES_STAFF]: 'Nhân viên kinh doanh',
  [USER_ROLES.SCHOOL_REPRESENTATIVE]: 'Đại diện nhà trường',
  [USER_ROLES.TEACHER]: 'Giáo viên',
  [USER_ROLES.TOUR_MANAGER]: 'Quản lý tour',
  [USER_ROLES.TOUR_OPERATOR_STAFF]: 'Nhân viên vận hành tour',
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
  TRACKING_ALERT_MANAGE: 'TRACKING_ALERT_MANAGE',
  TRACKING_POLICY_MANAGE: 'TRACKING_POLICY_MANAGE',
  TRACKING_INCIDENT_MANAGE: 'TRACKING_INCIDENT_MANAGE',
  TRACKING_STAFF_MANAGE: 'TRACKING_STAFF_MANAGE',
  TOUR_REQUEST_CREATE: 'TOUR_REQUEST_CREATE',
  TOUR_REQUEST_VIEW: 'TOUR_REQUEST_VIEW',
  BOOKING_VIEW: 'BOOKING_VIEW',
  BOOKING_MANAGE: 'BOOKING_MANAGE',
  BOOKING_CONFIRM: 'BOOKING_CONFIRM',
  CONTRACT_VIEW: 'CONTRACT_VIEW',
  CONTRACT_MANAGE: 'CONTRACT_MANAGE',
  CONTRACT_APPROVE: 'CONTRACT_APPROVE',
  ROSTER_VIEW: 'ROSTER_VIEW',
  DOCUMENT_REVIEW: 'DOCUMENT_REVIEW',
  TEACHER_VIEW: 'TEACHER_VIEW',
  MESSAGE_VIEW: 'MESSAGE_VIEW',
  MEDIA_VIEW: 'MEDIA_VIEW',
  MEDIA_SEARCH_ALL_STUDENTS: 'MEDIA_SEARCH_ALL_STUDENTS',
  MEDIA_MANAGE: 'MEDIA_MANAGE',
  MEDIA_MODERATE: 'MEDIA_MODERATE',
  SESSION_MANAGE: 'SESSION_MANAGE',
  SYSTEM_POLICY_MANAGE: 'SYSTEM_POLICY_MANAGE',
  AI_CHATBOT_MANAGE: 'AI_CHATBOT_MANAGE',
  DATA_RETENTION_MANAGE: 'DATA_RETENTION_MANAGE',
  DESTINATION_VIEW: 'DESTINATION_VIEW',
  DESTINATION_MANAGE: 'DESTINATION_MANAGE',
  ACTIVITY_VIEW: 'ACTIVITY_VIEW',
  ACTIVITY_MANAGE: 'ACTIVITY_MANAGE',
  TOURPACKAGE_VIEW: 'TOURPACKAGE_VIEW',
  TOURPACKAGE_MANAGE: 'TOURPACKAGE_MANAGE',
  ATTENDANCE_OPERATE: 'ATTENDANCE_OPERATE',
  PARENT_CHILD_MANAGE: 'PARENT_CHILD_MANAGE',
  SEARCH_VIEW: 'SEARCH_VIEW',
  INCIDENT_REPORT: 'INCIDENT_REPORT',
  INCIDENT_VIEW: 'INCIDENT_VIEW',
  INCIDENT_VIEW_CHILD: 'INCIDENT_VIEW_CHILD',
  INCIDENT_MANAGE: 'INCIDENT_MANAGE',
  BLOG_MANAGE: 'BLOG_MANAGE',
  TOURGUIDE_VIEW: 'TOURGUIDE_VIEW',
  TOURGUIDE_MANAGE: 'TOURGUIDE_MANAGE',
  OPERATIONPLAN_VIEW: 'OPERATIONPLAN_VIEW',
  OPERATIONPLAN_MANAGE: 'OPERATIONPLAN_MANAGE',
  OPERATIONPLAN_APPROVE: 'OPERATIONPLAN_APPROVE',
})

const CROSS_SCHOOL_PERMISSIONS = Object.freeze([
  PERMISSIONS.SCHOOL_MANAGE,
  PERMISSIONS.BOOKING_VIEW,
  PERMISSIONS.BOOKING_MANAGE,
  PERMISSIONS.OPERATIONPLAN_VIEW,
  PERMISSIONS.OPERATIONPLAN_MANAGE,
  PERMISSIONS.OPERATIONPLAN_APPROVE,
])

export function getUserRole(user) {
  const role = user?.role ?? user?.roles?.[0]
  return typeof role === 'string' ? role : role?.code ?? null
}

export function isMobileOnlyRole(role) {
  return MOBILE_ONLY_ROLES.includes(role)
}

export function getDisplayName(user) {
  return displayPersonName(user?.fullName || user?.name || user?.displayName, null, '')
}

export function getUserPermissions(user) {
  return (user?.permissions ?? []).map((permission) =>
    typeof permission === 'string' ? permission : permission.code,
  )
}

export function hasAnyPermission(user, requiredPermissions = []) {
  if (!requiredPermissions.length) return true
  const permissions = getUserPermissions(user)
  return permissions.includes('*') || requiredPermissions.some((item) => permissions.includes(item))
}

export function canAccess(user, { roles = [], permissions = [] } = {}) {
  const roleAllowed = !roles.length || roles.includes(getUserRole(user))
  return roleAllowed && hasAnyPermission(user, permissions)
}

/** Invite parents when roster view + (cross-school staff perms or school-rep). */
export function canInviteParents(user) {
  if (!hasAnyPermission(user, [PERMISSIONS.ROSTER_VIEW])) return false
  if (hasAnyPermission(user, CROSS_SCHOOL_PERMISSIONS)) return true
  return getUserRole(user) === USER_ROLES.SCHOOL_REPRESENTATIVE
}
