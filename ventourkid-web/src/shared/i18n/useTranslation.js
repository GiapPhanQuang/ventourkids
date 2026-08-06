import { useCallback, useSyncExternalStore } from 'react'

import { getAppLanguage, subscribeToLanguage } from './languageStore'
import { translatePhrase } from './translations'

export function useAppLanguage() {
  return useSyncExternalStore(subscribeToLanguage, getAppLanguage, getAppLanguage)
}

export function useTranslation() {
  const language = useAppLanguage()
  const t = useCallback((source) => translatePhrase(source, language), [language])
  return { language, t }
}
