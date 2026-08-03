const STORAGE_KEY = 'ventourkids.language'

export const APP_LANGUAGES = [
  { code: 'vi', shortLabel: 'VI', label: 'Tiếng Việt', htmlLang: 'vi' },
  { code: 'en', shortLabel: 'EN', label: 'English', htmlLang: 'en' },
  { code: 'ko', shortLabel: 'KO', label: '한국어', htmlLang: 'ko' },
]

const FALLBACK_LANGUAGE = APP_LANGUAGES[0]
const listeners = new Set()

function normalizeLanguage(value) {
  return APP_LANGUAGES.find((language) => language.code === value)?.code ?? FALLBACK_LANGUAGE.code
}

function readInitialLanguage() {
  if (typeof window === 'undefined') return FALLBACK_LANGUAGE.code
  return normalizeLanguage(window.localStorage.getItem(STORAGE_KEY))
}

let currentLanguage = readInitialLanguage()

function applyDocumentLanguage(languageCode) {
  if (typeof document === 'undefined') return
  const language = APP_LANGUAGES.find((item) => item.code === languageCode) ?? FALLBACK_LANGUAGE
  document.documentElement.lang = language.htmlLang
}

applyDocumentLanguage(currentLanguage)

export function getAppLanguage() {
  return currentLanguage
}

export function setAppLanguage(nextLanguage) {
  const normalized = normalizeLanguage(nextLanguage)
  if (normalized === currentLanguage) return
  currentLanguage = normalized
  if (typeof window !== 'undefined') {
    window.localStorage.setItem(STORAGE_KEY, normalized)
    window.dispatchEvent(new CustomEvent('app-language-changed', { detail: { language: normalized } }))
  }
  applyDocumentLanguage(normalized)
  listeners.forEach((listener) => listener())
}

export function subscribeToLanguage(listener) {
  listeners.add(listener)
  return () => listeners.delete(listener)
}
