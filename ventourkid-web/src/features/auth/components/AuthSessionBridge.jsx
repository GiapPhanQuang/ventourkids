import { useEffect } from 'react'

import { getCurrentSupabaseUser, subscribeToSupabaseAuth } from '../api/supabaseAuth'
import { useAuthStore } from '../store/authStore'

function AuthSessionBridge() {
  const setUser = useAuthStore((state) => state.setUser)

  useEffect(() => {
    let isMounted = true
    let unsubscribe = () => {}

    async function syncSession() {
      try {
        const user = await getCurrentSupabaseUser()
        if (isMounted && user) {
          setUser(user)
        }

        unsubscribe = subscribeToSupabaseAuth((nextUser) => {
          if (nextUser) {
            setUser(nextUser)
          }
        })
      } catch {
        // Supabase is optional until env config is present.
      }
    }

    syncSession()

    return () => {
      isMounted = false
      unsubscribe()
    }
  }, [setUser])

  return null
}

export default AuthSessionBridge
