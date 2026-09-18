/**
 * Vietnamese mobile: bắt buộc 10 số dạng 0[35789]xxxxxxx.
 * Chấp nhận nhập +84… / 84… và chuẩn hoá về 0xxxxxxxxx khi kiểm tra.
 */

export function normalizeVnMobile(value) {
  let normalized = String(value || '').trim().replace(/[\s().-]/g, '')
  if (normalized.startsWith('00')) normalized = `+${normalized.slice(2)}`
  if (normalized.startsWith('+84')) normalized = `0${normalized.slice(3)}`
  else if (/^84\d{9}$/.test(normalized)) normalized = `0${normalized.slice(2)}`
  return normalized
}

/** @returns {boolean} true nếu là SĐT di động VN đúng 10 số */
export function isValidVnMobile(value) {
  return /^0[35789]\d{8}$/.test(normalizeVnMobile(value))
}

/** Chuẩn hoá để gửi API (E.164 +84…). Throw/return null không — caller validate trước. */
export function toE164VnMobile(value) {
  const local = normalizeVnMobile(value)
  if (!/^0[35789]\d{8}$/.test(local)) {
    return null
  }
  return `+84${local.slice(1)}`
}
