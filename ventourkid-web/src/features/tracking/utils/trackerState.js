/**
 * Phone GPS is binary: LIVE (receiving) or LOST (not receiving).
 */
export const FRESHNESS_META = {
  LIVE: { label: 'Có tín hiệu', color: '#16a34a', bg: '#dcfce7' },
  LOST: { label: 'Mất tín hiệu', color: '#dc2626', bg: '#fee2e2' },
}

/** @deprecated Prefer FRESHNESS_META */
export const TRACKER_STATE_META = FRESHNESS_META

export function normalizeFreshness(value) {
  const raw = String(value || '').trim().toUpperCase()
  if (raw === 'LIVE' || raw === 'ONLINE') return 'LIVE'
  return 'LOST'
}

export function getStateMeta(state) {
  return FRESHNESS_META[normalizeFreshness(state)] ?? FRESHNESS_META.LOST
}

export function locationKey(location) {
  return location?.operationVehicleId || location?.tourGuideId || ''
}

/** Time since last GPS ping — not network RTT. */
export function formatSinceLastFix(seconds) {
  if (seconds == null || Number.isNaN(Number(seconds))) return null
  const total = Math.max(0, Math.floor(Number(seconds)))
  const days = Math.floor(total / 86400)
  const hours = Math.floor((total % 86400) / 3600)
  const minutes = Math.floor((total % 3600) / 60)
  const secs = total % 60
  if (days > 0) return `${days} ngày ${hours} giờ`
  if (hours > 0) return `${hours} giờ ${minutes} phút`
  if (minutes > 0) return `${minutes} phút ${secs} giây`
  return `${secs} giây`
}
