import { describe, expect, it } from 'vitest'
import viCatalog from './vi.json'
import enCatalog from './en.json'
import koCatalog from './ko.json'
import { normalizeI18nKey, translatePhrase } from './translations'

describe('i18n Translation Coverage & Integrity Suite', () => {
  it('should have 100% key parity across vi.json, en.json, and ko.json', () => {
    const viKeys = Object.keys(viCatalog)
    const enKeys = Object.keys(enCatalog)
    const koKeys = Object.keys(koCatalog)

    expect(viKeys.length).toBeGreaterThan(0)
    expect(enKeys.length).toBe(viKeys.length)
    expect(koKeys.length).toBe(viKeys.length)

    viKeys.forEach((key) => {
      expect(enCatalog).toHaveProperty(key)
      expect(koCatalog).toHaveProperty(key)
      expect(typeof enCatalog[key]).toBe('string')
      expect(typeof koCatalog[key]).toBe('string')
      expect(enCatalog[key].trim()).not.toBe('')
      expect(koCatalog[key].trim()).not.toBe('')
    })
  })

  it('should properly normalize keys with HTML entities and special accents', () => {
    expect(normalizeI18nKey('Điều khoản &amp; Điều kiện')).toBe('dieu khoan dieu kien')
    expect(normalizeI18nKey('Thông báo, có 5 chưa đọc')).toBe('thong bao co 5 chua doc')
    expect(normalizeI18nKey('Tài khoản (Admin)')).toBe('tai khoan admin')
  })

  it('should correctly translate static phrases for vi, en, ko', () => {
    expect(translatePhrase('Trang chủ', 'vi')).toBe('Trang chủ')
    expect(translatePhrase('Trang chủ', 'en')).toBe('Home')
    expect(translatePhrase('Trang chủ', 'ko')).toBe('홈')
  })

  it('should correctly evaluate dynamic regex translation patterns', () => {
    expect(translatePhrase('Thông báo, có 3 chưa đọc', 'en')).toBe('Notifications, 3 unread')
    expect(translatePhrase('Thông báo, có 3 chưa đọc', 'ko')).toBe('알림, 읽지 않은 항목 3개')

    expect(translatePhrase('Hiển thị 10 kết quả', 'en')).toBe('Showing 10 results')
    expect(translatePhrase('Hiển thị 10 kết quả', 'ko')).toBe('10개 결과 표시')

    expect(translatePhrase('Trang 2 / 10', 'en')).toBe('Page 2 / 10')
    expect(translatePhrase('Trang 2 / 10', 'ko')).toBe('페이지 2 / 10')
  })

  it('should fall back gracefully to original phrase if key is un-translated', () => {
    const unknownPhrase = 'Phrase That Does Not Exist 99999'
    expect(translatePhrase(unknownPhrase, 'en')).toBe(unknownPhrase)
    expect(translatePhrase(unknownPhrase, 'ko')).toBe(unknownPhrase)
  })
})
