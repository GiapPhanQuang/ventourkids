/**
 * Tracker state colour map — mirrors backend TrackerState enum.
 * Used in map markers and status badges.
 */
export const TRACKER_STATE_META = {
  ACTIVE: { label: 'Đang hoạt động', color: '#16a34a', bg: '#dcfce7' },
  STALE: { label: 'Tín hiệu yếu', color: '#d97706', bg: '#fef3c7' },
  OFFLINE: { label: 'Mất kết nối', color: '#dc2626', bg: '#fee2e2' },
  LOW_BATTERY: { label: 'Pin thấp', color: '#ea580c', bg: '#ffedd5' },
  REPLACED: { label: 'Đã thay thế', color: '#6b7280', bg: '#f3f4f6' },
  UNASSIGNED: { label: 'Chưa phân công', color: '#9ca3af', bg: '#f3f4f6' },
  LAST_KNOWN: { label: 'Vị trí cuối', color: '#7c3aed', bg: '#ede9fe' },
}

export function getStateMeta(state) {
  return TRACKER_STATE_META[state] ?? TRACKER_STATE_META.UNASSIGNED
}
