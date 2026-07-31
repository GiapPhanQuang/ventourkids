export const BLOG_CATEGORIES = Object.freeze({
  NEWS: 'Tin tức',
  ANNOUNCEMENT: 'Thông báo',
  POLICY_UPDATE: 'Cập nhật chính sách',
  TOUR_STORY: 'Câu chuyện hành trình',
})

export const BLOG_STATUSES = Object.freeze({
  DRAFT: 'Bản nháp',
  PUBLISHED: 'Đã xuất bản',
  ARCHIVED: 'Đã lưu trữ',
})

export function formatBlogDate(value) {
  if (!value) return 'Chưa xuất bản'
  return new Intl.DateTimeFormat('vi-VN', {
    day: '2-digit',
    month: 'long',
    year: 'numeric',
  }).format(new Date(value))
}

export function resolveBlogMediaUrl(url = '') {
  if (!url) return ''
  if (/^https?:\/\//i.test(url)) return url
  if (url.startsWith('/')) {
    return typeof window === 'undefined' ? url : `${window.location.origin}${url}`
  }
  return url
}

export function readingMinutes(content = '') {
  const plainText = content.replace(/<[^>]+>/g, ' ').replace(/\s+/g, ' ').trim()
  const words = plainText.split(/\s+/).filter(Boolean).length
  return Math.max(1, Math.ceil(words / 220))
}
