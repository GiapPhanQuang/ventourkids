import { CssBaseline, ThemeProvider } from '@mui/material'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { AdapterDayjs } from '@mui/x-date-pickers/AdapterDayjs'
import { LocalizationProvider } from '@mui/x-date-pickers/LocalizationProvider'
import { Toaster } from 'sonner'

import { GoogleOAuthProvider } from '@react-oauth/google'
import { env } from '../core/config/env'
import { theme } from './theme/theme'
import I18nRuntime from '../shared/i18n/I18nRuntime'

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      retry: 1,
      refetchOnWindowFocus: false,
    },
  },
})

function GoogleProvider({ children }) {
  return (
    <GoogleOAuthProvider clientId={env.googleClientId || 'ventourkids-google-oauth-disabled'}>
      {children}
    </GoogleOAuthProvider>
  )
}

export function AppProviders({ children }) {
  return (
    <QueryClientProvider client={queryClient}>
      <LocalizationProvider dateAdapter={AdapterDayjs}>
        <ThemeProvider theme={theme}>
          <GoogleProvider>
            <CssBaseline />
            {children}
            <I18nRuntime />
            <Toaster richColors position="top-right" />
          </GoogleProvider>
        </ThemeProvider>
      </LocalizationProvider>
    </QueryClientProvider>
  )
}
