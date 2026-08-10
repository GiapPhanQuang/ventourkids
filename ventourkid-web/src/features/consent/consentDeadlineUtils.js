/** Keep in sync with app.face-enrollment.reminder-days (max value) in ventourkid-api. */
export const FACE_ENROLLMENT_MAX_REMINDER_DAY = 7

function parsePlannedDate(plannedDate) {
  if (!plannedDate) return null
  const [y, m, d] = plannedDate.split('-').map(Number)
  if (!y || !m || !d) return null
  return new Date(y, m - 1, d)
}

function pad2(n) {
  return String(n).padStart(2, '0')
}

/** Value for `<input type="datetime-local" />` — default 23:59 on D-(max+1). */
export function defaultConsentDeadlineLocal(plannedDate, maxReminderDay = FACE_ENROLLMENT_MAX_REMINDER_DAY) {
  const tour = parsePlannedDate(plannedDate)
  if (!tour) return ''
  const deadline = new Date(tour)
  deadline.setDate(deadline.getDate() - maxReminderDay - 1)
  deadline.setHours(23, 59, 0, 0)
  return `${deadline.getFullYear()}-${pad2(deadline.getMonth() + 1)}-${pad2(deadline.getDate())}T${pad2(deadline.getHours())}:${pad2(deadline.getMinutes())}`
}

/** Latest allowed — 07:59 on D-max (before 08:00 face-enrollment reminder). */
export function latestConsentDeadlineLocal(plannedDate, maxReminderDay = FACE_ENROLLMENT_MAX_REMINDER_DAY) {
  const tour = parsePlannedDate(plannedDate)
  if (!tour) return ''
  const latest = new Date(tour)
  latest.setDate(latest.getDate() - maxReminderDay)
  latest.setHours(7, 59, 0, 0)
  return `${latest.getFullYear()}-${pad2(latest.getMonth() + 1)}-${pad2(latest.getDate())}T${pad2(latest.getHours())}:${pad2(latest.getMinutes())}`
}

export function isConsentDeadlineTooLate(plannedDate, deadlineLocal, maxReminderDay = FACE_ENROLLMENT_MAX_REMINDER_DAY) {
  if (!plannedDate || !deadlineLocal) return false
  const latest = latestConsentDeadlineLocal(plannedDate, maxReminderDay)
  return deadlineLocal > latest
}

export function consentDeadlineHint(plannedDate, maxReminderDay = FACE_ENROLLMENT_MAX_REMINDER_DAY) {
  if (!plannedDate) {
    return 'Gợi ý: Chọn bất kỳ hạn phản hồi nào trong tương lai trước ngày khởi hành tour.'
  }
  return `Mặc định trước mốc nhắc đăng ký khuôn mặt sớm nhất D-${maxReminderDay} — tối đa 07:59 ngày D-${maxReminderDay} (trước khi hệ thống gửi nhắc lúc 08:00).`
}
