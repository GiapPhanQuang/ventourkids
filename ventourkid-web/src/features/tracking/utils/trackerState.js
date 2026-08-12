/**
 * Tracker state colour map — mirrors backend TrackerState enum.
 * Used in map markers and status badges.
 */
export const TRACKER_STATE_META = {
  ONLINE: { label: 'Trực tuyến', color: '#16a34a', bg: '#dcfce7' },
  STALE: { label: 'Tín hiệu yếu', color: '#d97706', bg: '#fef3c7' },
  OFFLINE: { label: 'Mất kết nối', color: '#dc2626', bg: '#fee2e2' },
  UNKNOWN: { label: 'Chưa có tín hiệu', color: '#9ca3af', bg: '#f3f4f6' },
}

export function getStateMeta(state) {
  return TRACKER_STATE_META[state] ?? TRACKER_STATE_META.UNKNOWN
}
