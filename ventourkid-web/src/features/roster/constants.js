/** Display labels for accompanying participant roles. */
export const ACCOMPANYING_ROLE_LABELS = {
  TEACHER: 'Giáo viên đi kèm',
  HOMEROOM_TEACHER: 'Giáo viên chủ nhiệm',
  ACCOMPANYING_PARENT: 'Phụ huynh đi kèm',
  TOUR_GUIDE: 'Hướng dẫn viên',
  MEDICAL_STAFF: 'Nhân viên y tế',
}

export const ACCOMPANYING_STATUS_OPTIONS = [
  { value: 'ACTIVE', label: 'ACTIVE (Đang hoạt động)' },
  { value: 'WITHDRAWN', label: 'WITHDRAWN (Đã rút)' },
  { value: 'ANONYMIZED', label: 'Ẩn danh' },
  { value: 'DELETED', label: 'DELETED (Đã xóa)' },
]

export function isAnonymizedToken(value) {
  const text = String(value ?? '').trim().toLowerCase()
  return text === 'anonymized' || text === 'anonymized account'
}

export function rosterStatusLabel(status) {
  if (isAnonymizedToken(status)) return 'Ẩn danh'
  return status || '—'
}

export function displayPersonName(fullName, masked, fallback = '—') {
  if (fullName && !isAnonymizedToken(fullName)) return fullName
  if (masked && !isAnonymizedToken(masked)) return masked
  if (isAnonymizedToken(fullName) || isAnonymizedToken(masked)) return 'Ẩn danh'
  return fallback
}

export function accompanyingRoleLabel(role) {
  if (!role) return '—'
  return ACCOMPANYING_ROLE_LABELS[role] || role
}
