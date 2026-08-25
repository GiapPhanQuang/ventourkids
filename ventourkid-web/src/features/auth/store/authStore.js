import { create } from 'zustand'

import { clearUser, getUser, isUserRemembered, setUser as persistUser } from '../../../core/storage/userStorage'
import { getSession, logout as revokeSession } from '../api/authApi'

const initialUser = getUser()

async function hydrateFromCookieSession(set) {
  const user = await getSession({ skipAuthRefresh: true })
  persistUser(user, isUserRemembered())
  set({ user, isAuthenticated: true, isInitialized: true })
  return user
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
    try {
      // Always probe cookie session so a new tab without sessionStorage user
      // still hydrates when HttpOnly auth cookies are present.
      await hydrateFromCookieSession(set)
    } catch {
      clearUser()
      set({ user: null, isAuthenticated: false, isInitialized: true })
    }
  },
  /** Re-read effective permissions from DB-backed /auth/session (menu/RBAC UI). */
  refreshSession: async () => {
    try {
      return await hydrateFromCookieSession(set)
    } catch {
      return null
    }
  },
  logout: async () => {
    try {
      await revokeSession()
    } finally {
      clearUser()
      set({ user: null, isAuthenticated: false, isInitialized: true })
    }
  },
}))
