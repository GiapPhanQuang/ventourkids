export const TOUR_PACKAGE_STATUS_OPTIONS = ['DRAFT', 'PUBLISHED', 'DEACTIVATED', 'ARCHIVED']

export const TOUR_PACKAGE_STATUS_LABELS = {
  DRAFT: 'Bản nháp',
  PUBLISHED: 'Đang mở bán',
  DEACTIVATED: 'Ngừng cung cấp',
  ARCHIVED: 'Đã lưu trữ',
}

export function formatVnd(value) {
  if (value === null || value === undefined || value === '') return '—'
  return new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND', maximumFractionDigits: 0 }).format(value)
}
