/**
 * Location freshness — mirrors backend LIVE / STALE / UNKNOWN window.
 * Used in map markers and status badges.
 */
export const FRESHNESS_META = {
  LIVE: { label: 'Trực tiếp', color: '#16a34a', bg: '#dcfce7' },
  STALE: { label: 'Tín hiệu cũ', color: '#d97706', bg: '#fef3c7' },
  UNKNOWN: { label: 'Chưa có tín hiệu', color: '#9ca3af', bg: '#f3f4f6' },
}

/** @deprecated Prefer FRESHNESS_META */
export const TRACKER_STATE_META = FRESHNESS_META

export function normalizeFreshness(value) {
  const raw = String(value || '').trim().toUpperCase()
  if (raw === 'LIVE' || raw === 'ONLINE') return 'LIVE'
  if (raw === 'STALE') return 'STALE'
  return 'UNKNOWN'
}

export function getStateMeta(state) {
  return FRESHNESS_META[normalizeFreshness(state)] ?? FRESHNESS_META.UNKNOWN
}

export function locationKey(location) {
  return location?.operationVehicleId || location?.tourGuideId || ''
}
