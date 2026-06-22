import { useEffect } from 'react'
import { useNavigate } from 'react-router-dom'
import { toast } from 'sonner'

import AppLoading from '../../../shared/components/AppLoading'
import { completeSupabaseAuthCallback } from '../api/supabaseAuth'
import { useAuthStore } from '../store/authStore'

function AuthCallbackPage() {
  const navigate = useNavigate()
  const setSession = useAuthStore((state) => state.setSession)

  useEffect(() => {
    let isMounted = true

    async function completeAuth() {
      try {
        const { user, returnTo } = await completeSupabaseAuthCallback()
        if (!isMounted) {
          return
        }

        setSession({ user })
        toast.success('Signed in successfully.')
        navigate(returnTo, { replace: true })
      } catch (error) {
        if (!isMounted) {
          return
        }

        toast.error(error.message || 'Unable to complete social sign-in.')
        navigate('/login', { replace: true })
      }
    }

    completeAuth()

    return () => {
      isMounted = false
    }
  }, [navigate, setSession])

  return <AppLoading label="Completing sign-in..." />
}

export default AuthCallbackPage
