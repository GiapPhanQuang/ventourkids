import { useSyncExternalStore } from 'react'

import {
  APP_LANGUAGES,
  getAppLanguage,
  setAppLanguage,
  subscribeToLanguage,
} from './languageStore'

const variantClasses = {
  dashboard: {
    root: 'inline-flex items-center rounded-full border border-neutral-200 bg-white p-0.5 shadow-sm',
    button: 'min-w-9 rounded-full px-2.5 py-1 text-xs font-bold transition',
    active: 'bg-neutral-900 !text-white',
    inactive: 'text-neutral-600 hover:bg-neutral-100 hover:text-neutral-950',
  },
  hero: {
    root: 'inline-flex items-center rounded-full border border-white/35 bg-white/18 p-1 shadow-[inset_0_1px_0_rgba(255,255,255,0.25)] backdrop-blur-md',
    button: 'min-w-9 rounded-full px-2.5 py-1.5 text-xs font-bold transition sm:text-sm',
    active: 'bg-white !text-neutral-950',
    inactive: '!text-white hover:bg-white/15',
  },
  light: {
    root: 'inline-flex items-center rounded-full border border-neutral-200 bg-white p-0.5',
    button: 'min-w-9 rounded-full px-2.5 py-1 text-xs font-bold transition',
    active: 'bg-neutral-900 !text-white',
    inactive: 'text-neutral-600 hover:bg-neutral-100 hover:text-neutral-950',
  },
}

function LanguageSwitcher({ variant = 'light', className = '' }) {
  const language = useSyncExternalStore(subscribeToLanguage, getAppLanguage, getAppLanguage)
  const classes = variantClasses[variant] ?? variantClasses.light

  return (
    <div aria-label="Chọn ngôn ngữ" className={`${classes.root} ${className}`.trim()}>
      {APP_LANGUAGES.map((item) => {
        const active = item.code === language
        return (
          <button
            aria-pressed={active}
            className={`${classes.button} ${active ? classes.active : classes.inactive}`}
            key={item.code}
            onClick={() => setAppLanguage(item.code)}
            title={item.label}
            type="button"
          >
            {item.shortLabel}
          </button>
        )
      })}
    </div>
  )
}

export default LanguageSwitcher
