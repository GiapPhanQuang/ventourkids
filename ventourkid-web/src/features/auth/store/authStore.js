import { create } from 'zustand'

import { clearUser, getUser, isUserRemembered, setUser as persistUser } from '../../../core/storage/userStorage'
import { getSession, logout as revokeSession } from '../api/authApi'

const initialUser = getUser()

// Listen to multi-tab storage logout events
if (typeof window !== 'undefined') {
  window.addEventListener('storage', (event) => {
    if (event.key === 'vtk_auth_logout_event') {
      clearUser()
      useAuthStore.setState({ user: null, isAuthenticated: false, isInitialized: true })
      if (window.location.pathname !== '/login') {
        window.location.assign('/login')
      }
    }
  })
}

export const useAuthStore = create((set) => ({
  user: initialUser,
  isAuthenticated: Boolean(initialUser),
  isInitialized: false,
  setUser: (user) => {
    persistUser(user, true)
    set({ user, isAuthenticated: Boolean(user) })
  },
  setSession: ({ user, rememberMe }) => {
    persistUser(user, rememberMe)
    set({ user, isAuthenticated: Boolean(user), isInitialized: true })
  },
  initialize: async () => {
    const cachedUser = getUser()
    if (!cachedUser) {
      set({ user: null, isAuthenticated: false, isInitialized: true })
      return
    }

    try {
      const user = await getSession({ skipAuthRefresh: true })
      persistUser(user, isUserRemembered())
      set({ user, isAuthenticated: true, isInitialized: true })
    } catch {
      clearUser()
      set({ user: null, isAuthenticated: false, isInitialized: true })
    }
  },
  /** Re-read effective permissions from DB-backed /auth/session (menu/RBAC UI). */
  refreshSession: async () => {
    const cachedUser = getUser()
    if (!cachedUser) return null
    try {
      const user = await getSession({ skipAuthRefresh: true })
      persistUser(user, isUserRemembered())
      set({ user, isAuthenticated: true, isInitialized: true })
      return user
    } catch {
      return null
    }
  },
  logout: async () => {
    try {
      await revokeSession()
    } finally {
      clearUser()
      localStorage.setItem('vtk_auth_logout_event', String(Date.now()))
      set({ user: null, isAuthenticated: false, isInitialized: true })
    }
  },
}))
