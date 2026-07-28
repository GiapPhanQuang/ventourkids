import { useEffect } from 'react'
import { Box, CircularProgress } from '@mui/material'
import { RouterProvider } from 'react-router-dom'

import { router } from './router'
import { useAuthStore } from '../features/auth/store/authStore'

function App() {
  const initialize = useAuthStore((state) => state.initialize)
  const refreshSession = useAuthStore((state) => state.refreshSession)
  const isInitialized = useAuthStore((state) => state.isInitialized)

  useEffect(() => {
    initialize()

    const onSessionRefresh = () => {
      void refreshSession()
    }
    const onVisible = () => {
      if (document.visibilityState === 'visible') {
        void refreshSession()
      }
    }

    window.addEventListener('auth:session-refreshed', onSessionRefresh)
    document.addEventListener('visibilitychange', onVisible)
    window.addEventListener('focus', onSessionRefresh)
    return () => {
      window.removeEventListener('auth:session-refreshed', onSessionRefresh)
      document.removeEventListener('visibilitychange', onVisible)
      window.removeEventListener('focus', onSessionRefresh)
    }
  }, [initialize, refreshSession])

  if (!isInitialized) {
    return (
      <Box sx={{ display: 'grid', minHeight: '100vh', placeItems: 'center' }}>
        <CircularProgress aria-label="Đang kiểm tra phiên đăng nhập" />
      </Box>
    )
  }

  return <RouterProvider router={router} />
}

export default App
