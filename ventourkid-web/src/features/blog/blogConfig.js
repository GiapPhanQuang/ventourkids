import { env } from '../../core/config/env'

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
    if (typeof window === 'undefined') return url
    // BlogMediaService stores a stable API-relative redirect URL. In production
    // the web app and API use separate hostnames, so resolving it against the
    // current web hostname sends <img> to a non-existent /api route.
    const apiBase = new URL(env.apiBaseUrl, window.location.origin)
    return new URL(url, apiBase.origin).toString()
  }
  return url
}

export function resolveBlogContentMediaUrls(html = '') {
  if (!html) return ''
  return html.replace(/\b(src|poster)=(['"])([^'"]+)\2/gi, (_match, attribute, quote, url) =>
    `${attribute}=${quote}${resolveBlogMediaUrl(url)}${quote}`,
  )
}

export function readingMinutes(content = '') {
  const plainText = content.replace(/<[^>]+>/g, ' ').replace(/\s+/g, ' ').trim()
  const words = plainText.split(/\s+/).filter(Boolean).length
  return Math.max(1, Math.ceil(words / 220))
}
