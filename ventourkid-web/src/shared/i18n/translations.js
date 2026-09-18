// Translations are loaded from JSON files: vi.json, en.json, ko.json
// The catalog is populated lazily on first request for each language.

import viCatalog from './vi.json'
import enCatalog from './en.json'
import koCatalog from './ko.json'

const jsonCatalogs = {
  vi: viCatalog,
  en: enCatalog,
  ko: koCatalog,
}

const dynamicPatterns = [
  {
    match: /^Thông báo, có (\d+) chưa đọc$/,
    en: (count) => `Notifications, ${count} unread`,
    ko: (count) => `알림, 읽지 않은 항목 ${count}개`,
  },
  {
    match: /^Hiển thị (\d+) kết quả$/,
    en: (count) => `Showing ${count} results`,
    ko: (count) => `${count}개 결과 표시`,
  },
  {
    match: /^Trang (\d+) \/ (\d+)$/,
    en: (page, total) => `Page ${page} / ${total}`,
    ko: (page, total) => `페이지 ${page} / ${total}`,
  },
  {
    match: /^Tổng số: (\d+)$/,
    en: (count) => `Total: ${count}`,
    ko: (count) => `총 ${count}개`,
  },
]

function decodeHtmlEntities(str) {
  return str
    .replace(/&amp;/g, '&')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&#39;/g, "'")
    .replace(/&nbsp;/g, ' ')
}

export function normalizeI18nKey(source) {
  return decodeHtmlEntities(String(source))
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/đ/g, 'd')
    .replace(/Đ/g, 'D')
    .replace(/[^\p{L}\p{N}]+/gu, ' ')
    .trim()
    .replace(/\s+/g, ' ')
    .toLowerCase()
}

function getCatalog(languageCode) {
  return jsonCatalogs[languageCode] ?? {}
}

export function translatePhrase(source, languageCode) {
  if (source == null || languageCode === 'vi') return source
  const value = String(source)
  for (const pattern of dynamicPatterns) {
    const match = value.match(pattern.match)
    if (match && typeof pattern[languageCode] === 'function') {
      return pattern[languageCode](...match.slice(1))
    }
  }
  const translated = getCatalog(languageCode)[normalizeI18nKey(value)]
  return translated ?? value
}

export function hasTranslation(source, languageCode) {
  if (source == null || languageCode === 'vi') return true
  return Object.prototype.hasOwnProperty.call(getCatalog(languageCode), normalizeI18nKey(source))
}

export function getPhraseTranslations(languageCode) {
  return getCatalog(languageCode)
}
