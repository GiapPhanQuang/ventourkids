import { CssBaseline, ThemeProvider } from '@mui/material'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { AdapterDayjs } from '@mui/x-date-pickers/AdapterDayjs'
import { LocalizationProvider } from '@mui/x-date-pickers/LocalizationProvider'
import { Toaster } from 'sonner'

import { GoogleOAuthProvider } from '@react-oauth/google'
import { env } from '../core/config/env'
import { theme } from './theme/theme'

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      retry: 1,
      refetchOnWindowFocus: false,
    },
  },
})

export function AppProviders({ children }) {
  return (
    <QueryClientProvider client={queryClient}>
      <LocalizationProvider dateAdapter={AdapterDayjs}>
        <ThemeProvider theme={theme}>
          <GoogleOAuthProvider clientId={env.googleClientId}>
            <CssBaseline />
            {children}
            <Toaster richColors position="top-right" />
          </GoogleOAuthProvider>
        </ThemeProvider>
      </LocalizationProvider>
    </QueryClientProvider>
  )
}
