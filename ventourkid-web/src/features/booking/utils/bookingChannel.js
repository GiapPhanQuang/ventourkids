/**
 * Helpers khớp BE `requiresPhoneProxy` / `requiresPhoneProxyConfirmation` (ADR-ALT-01).
 * Phone proxy khi: kênh OFFLINE, hoặc người liên hệ chưa có tài khoản hệ thống.
 */

export function isOfflineBooking(booking) {
  return booking?.channel === 'OFFLINE'
}

/** BE: OFFLINE ∨ account_id IS NULL trên school rep profile. */
export function bookingRequiresPhoneProxy(booking) {
  if (!booking) return false
  if (booking.channel === 'OFFLINE') return true
  return booking.representativeHasAccount === false
}

/** Label seat: OFFLINE = người liên hệ; ONLINE = người đại diện. */
export function contactPersonLabel(booking) {
  return isOfflineBooking(booking) ? 'Người liên hệ' : 'Người đại diện'
}

/** Copy ngắn cho banner / dialog khi cần xác nhận qua ĐT. */
export function phoneProxyAttestationCopy(booking) {
  if (isOfflineBooking(booking) && booking?.representativeHasAccount) {
    return 'Booking do Sales quản lý (OFFLINE) — trường đã có tài khoản nhưng quyết định/xác nhận sĩ số trên luồng này vẫn qua điện thoại hoặc tin nhắn.'
  }
  if (isOfflineBooking(booking)) {
    return 'Booking OFFLINE do Sales quản lý — xác nhận đã đối chiếu với trường qua điện thoại hoặc tin nhắn.'
  }
  return 'Người liên hệ chưa có tài khoản hệ thống — xác nhận đã đối chiếu với trường qua điện thoại hoặc tin nhắn.'
}
