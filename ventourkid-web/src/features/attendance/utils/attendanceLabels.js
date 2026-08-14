export function attendanceStatusLabel(status) {
  const normalized = String(status || 'PENDING').toUpperCase()
  if (normalized === 'PRESENT') return 'Có mặt'
  if (normalized === 'ABSENT' || normalized === 'LATE') return 'Vắng'
  return 'Chưa điểm danh'
}

export function attendanceStatusTone(status) {
  const normalized = String(status || 'PENDING').toUpperCase()
  if (normalized === 'PRESENT') return 'success'
  if (normalized === 'ABSENT' || normalized === 'LATE') return 'danger'
  return 'warning'
}

export function attendanceMethodLabel(method) {
  const normalized = String(method || '').toUpperCase()
  if (normalized === 'FACE' || normalized === 'FACE_RECOGNITION') return 'Khuôn mặt'
  if (normalized === 'LOW_CONFIDENCE') return 'Khuôn mặt (độ tin cậy thấp)'
  if (normalized === 'MANUAL' || normalized === 'MANUAL_OVERRIDE') return 'Thủ công'
  if (normalized === 'OFFLINE' || normalized === 'OFFLINE_SYNC') return 'Offline'
  if (normalized === 'NOT_MATCHED') return 'Không khớp'
  if (normalized === 'MANUAL_REQUIRED') return 'Chưa điểm danh'
  return method || '—'
}

export function attendanceSessionStatusLabel(status) {
  const normalized = String(status || '').toUpperCase()
  if (normalized === 'OPEN') return 'Đang mở'
  if (normalized === 'CLOSED') return 'Đã đóng'
  if (normalized === 'CANCELLED') return 'Đã hủy'
  return status || '—'
}

export function tourStatusLabel(status) {
  const normalized = String(status || '').toUpperCase()
  return {
    IN_PROGRESS: 'Đang chạy',
    READY: 'Sẵn sàng',
    COMPLETED: 'Đã xong',
    READY_TO_COMPLETE: 'Chờ đóng tour',
    CONFIRMED: 'Đã xác nhận',
    ONGOING: 'Đang chạy',
    APPROVED: 'Đã duyệt',
    PLANNING: 'Đang lập kế hoạch',
    DRAFT: 'Nháp',
  }[normalized] || status || '—'
}

export function genderLabel(gender) {
  const normalized = String(gender || '').toUpperCase()
  if (normalized === 'MALE' || normalized === 'NAM') return 'Nam'
  if (normalized === 'FEMALE' || normalized === 'NỮ' || normalized === 'NU') return 'Nữ'
  if (!normalized) return '—'
  return gender
}

export function legTypeLabel(legType) {
  const normalized = String(legType || '').toUpperCase()
  if (normalized === 'BOARDING') return 'Lên xe'
  if (normalized === 'ALIGHTING') return 'Xuống xe'
  return null
}

export function formatDateTime(value) {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return '—'
  return date.toLocaleString('vi-VN', {
    hour: '2-digit',
    minute: '2-digit',
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
  })
}

export function formatDate(value) {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return '—'
  return date.toLocaleDateString('vi-VN', {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
  })
}

export function formatConfidence(value) {
  if (value == null || value === '') return '—'
  const number = Number(value)
  if (Number.isNaN(number)) return '—'
  return `${Math.round(number * 100)}%`
}

export function displayStudentCode(code) {
  if (!code) return '—'
  if (/^[a-f0-9]{32,}$/i.test(String(code))) return '—'
  return code
}

export function activityTitle(activity) {
  return activity?.title || activity?.activityName || activity?.checkpointName || 'Hoạt động điểm danh'
}

export function summaryCount(summary, key) {
  const value = summary?.[key] ?? summary?.[String(key).toUpperCase()] ?? 0
  return Number(value) || 0
}
