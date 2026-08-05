import { useSyncExternalStore } from 'react'
import { Box, ButtonBase } from '@mui/material'

import {
  APP_LANGUAGES,
  getAppLanguage,
  setAppLanguage,
  subscribeToLanguage,
} from './languageStore'
import { translatePhrase } from './translations'

// Variant style configs using MUI sx-compatible objects
const variantStyles = {
  dashboard: {
    root: {
      display: 'inline-flex',
      alignItems: 'center',
      borderRadius: '999px',
      border: '1px solid',
      borderColor: 'divider',
      bgcolor: 'background.paper',
      p: '2px',
      boxShadow: '0 1px 2px rgba(0,0,0,0.07)',
    },
    button: {
      borderRadius: '999px',
      minWidth: 36,
      px: 1.25,
      py: 0.5,
      fontSize: '0.72rem',
      fontWeight: 700,
      letterSpacing: '0.04em',
      transition: 'all 0.15s ease',
    },
    active: {
      bgcolor: 'text.primary',
      color: 'background.paper',
    },
    inactive: {
      color: 'text.secondary',
      '&:hover': {
        bgcolor: 'action.hover',
        color: 'text.primary',
      },
    },
  },
  hero: {
    root: {
      display: 'inline-flex',
      alignItems: 'center',
      borderRadius: '999px',
      border: '1px solid rgba(255,255,255,0.35)',
      bgcolor: 'rgba(255,255,255,0.18)',
      p: '4px',
      backdropFilter: 'blur(12px)',
      boxShadow: 'inset 0 1px 0 rgba(255,255,255,0.25)',
    },
    button: {
      borderRadius: '999px',
      minWidth: 36,
      px: 1.25,
      py: 0.75,
      fontSize: '0.72rem',
      fontWeight: 700,
      letterSpacing: '0.04em',
      transition: 'all 0.15s ease',
    },
    active: {
      bgcolor: '#FFFFFF',
      color: '#111827',
    },
    inactive: {
      color: '#FFFFFF',
      '&:hover': {
        bgcolor: 'rgba(255,255,255,0.15)',
      },
    },
  },
  light: {
    root: {
      display: 'inline-flex',
      alignItems: 'center',
      borderRadius: '999px',
      border: '1px solid',
      borderColor: 'divider',
      bgcolor: 'background.paper',
      p: '2px',
    },
    button: {
      borderRadius: '999px',
      minWidth: 36,
      px: 1.25,
      py: 0.5,
      fontSize: '0.72rem',
      fontWeight: 700,
      letterSpacing: '0.04em',
      transition: 'all 0.15s ease',
    },
    active: {
      bgcolor: 'text.primary',
      color: 'background.paper',
    },
    inactive: {
      color: 'text.secondary',
      '&:hover': {
        bgcolor: 'action.hover',
        color: 'text.primary',
      },
    },
  },
}

function LanguageSwitcher({ variant = 'light', sx = {} }) {
  const language = useSyncExternalStore(subscribeToLanguage, getAppLanguage, getAppLanguage)
  const styles = variantStyles[variant] ?? variantStyles.light

  return (
    <Box
      aria-label={translatePhrase('Chọn ngôn ngữ', language)}
      role="group"
      sx={{ ...styles.root, ...sx }}
    >
      {APP_LANGUAGES.map((item) => {
        const active = item.code === language
        return (
          <ButtonBase
            aria-pressed={active}
            key={item.code}
            onClick={() => setAppLanguage(item.code)}
            title={translatePhrase(item.label, language)}
            sx={{
              ...styles.button,
              ...(active ? styles.active : styles.inactive),
            }}
          >
            {item.shortLabel}
          </ButtonBase>
        )
      })}
    </Box>
  )
}

export default LanguageSwitcher
