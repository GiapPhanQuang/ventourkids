/**
 * Normalize unread count from REST/SSE/CustomEvent payloads.
 * Accepts number or numeric string; returns null when missing/invalid.
 */
export function parseUnreadCount(value) {
  if (value == null || value === '') return null
  const n = typeof value === 'number' ? value : Number(value)
  if (!Number.isFinite(n)) return null
  return Math.max(0, Math.trunc(n))
}
