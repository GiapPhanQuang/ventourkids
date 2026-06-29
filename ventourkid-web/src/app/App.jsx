import { useEffect } from 'react'
import { Box, CircularProgress } from '@mui/material'
import { RouterProvider } from 'react-router-dom'

import { router } from './router'
import { useAuthStore } from '../features/auth/store/authStore'

function App() {
  const initialize = useAuthStore((state) => state.initialize)
  const isInitialized = useAuthStore((state) => state.isInitialized)

  useEffect(() => {
    initialize()
    window.addEventListener('auth:session-refreshed', initialize)
    return () => window.removeEventListener('auth:session-refreshed', initialize)
  }, [initialize])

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
