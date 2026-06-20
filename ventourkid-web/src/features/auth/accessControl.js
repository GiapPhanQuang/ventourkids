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
  USER_MANAGE: 'USER_MANAGE',
  ROLE_MANAGE: 'ROLE_MANAGE',
  APPROVAL_VIEW: 'APPROVAL_VIEW',
  AUDIT_LOG_VIEW: 'AUDIT_LOG_VIEW',
  TOUR_VIEW: 'TOUR_VIEW',
  TRACKING_VIEW: 'TRACKING_VIEW',
  TOUR_REQUEST_VIEW: 'TOUR_REQUEST_VIEW',
  ROSTER_VIEW: 'ROSTER_VIEW',
  DOCUMENT_REVIEW: 'DOCUMENT_REVIEW',
  TEACHER_VIEW: 'TEACHER_VIEW',
  MESSAGE_VIEW: 'MESSAGE_VIEW',
})

const permissionsByRole = {
  [USER_ROLES.ADMIN]: ['*'],
  [USER_ROLES.SCHOOL_REPRESENTATIVE]: [
    PERMISSIONS.DASHBOARD_SCHOOL_VIEW, PERMISSIONS.TOUR_VIEW, PERMISSIONS.TRACKING_VIEW,
    PERMISSIONS.TOUR_REQUEST_VIEW, PERMISSIONS.ROSTER_VIEW, PERMISSIONS.DOCUMENT_REVIEW,
    PERMISSIONS.TEACHER_VIEW, PERMISSIONS.MESSAGE_VIEW,
  ],
  [USER_ROLES.SALES_STAFF]: [
    PERMISSIONS.DASHBOARD_STAFF_VIEW, PERMISSIONS.TOUR_VIEW, PERMISSIONS.TOUR_REQUEST_VIEW,
  ],
  [USER_ROLES.TOUR_MANAGER]: [
    PERMISSIONS.DASHBOARD_STAFF_VIEW, PERMISSIONS.TOUR_VIEW, PERMISSIONS.TRACKING_VIEW,
    PERMISSIONS.APPROVAL_VIEW,
  ],
  [USER_ROLES.TOUR_OPERATOR_STAFF]: [
    PERMISSIONS.DASHBOARD_STAFF_VIEW, PERMISSIONS.TOUR_VIEW, PERMISSIONS.TRACKING_VIEW,
    PERMISSIONS.ROSTER_VIEW,
  ],
  [USER_ROLES.TEACHER]: [
    PERMISSIONS.DASHBOARD_STAFF_VIEW, PERMISSIONS.TOUR_VIEW, PERMISSIONS.TRACKING_VIEW,
    PERMISSIONS.ROSTER_VIEW, PERMISSIONS.DOCUMENT_REVIEW,
  ],
}

export function getUserRole(user) {
  const role = user?.role ?? user?.roles?.[0]
  return typeof role === 'string' ? role : role?.code ?? null
}

export function getUserPermissions(user) {
  return (user?.permissions ?? []).map((permission) =>
    typeof permission === 'string' ? permission : permission.code,
  )
}

export function getDefaultPermissions(role) {
  return permissionsByRole[role] ?? []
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

export function decodeAccessToken(accessToken) {
  try {
    const encoded = accessToken.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')
    const padded = encoded.padEnd(Math.ceil(encoded.length / 4) * 4, '=')
    const bytes = Uint8Array.from(atob(padded), (character) => character.charCodeAt(0))
    return JSON.parse(new TextDecoder().decode(bytes))
  } catch {
    return null
  }
}

export function createUserFromAccessToken(accessToken, identifier) {
  const claims = decodeAccessToken(accessToken)
  const role = Array.isArray(claims?.roles) ? claims.roles[0] : claims?.roles
  if (!claims?.sub || !role) return null

  return {
    id: claims.sub,
    identifier,
    phoneNumber: claims.phoneNumber,
    role,
    name: ROLE_LABELS[role] ?? 'Người dùng VentourKids',
    permissions: getDefaultPermissions(role),
  }
}
