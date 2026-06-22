import { create } from 'zustand'

import { clearAuthState, getStoredUser, setStoredUser } from '../../../core/storage/authStorage'
import { logout as logoutRequest } from '../api/authApi'
import { signOutSupabase } from '../api/supabaseAuth'

const initialUser = getStoredUser()

export const useAuthStore = create((set) => ({
  user: initialUser,
  isAuthenticated: Boolean(initialUser),
  setSession: ({ user }) => {
    setStoredUser(user)
    set({ user, isAuthenticated: Boolean(user) })
  },
  setUser: (user) => {
    setStoredUser(user)
    set({ user, isAuthenticated: Boolean(user) })
  },
  logout: async () => {
    try {
      await Promise.allSettled([logoutRequest(), signOutSupabase()])
    } finally {
      clearAuthState()
      set({ user: null, isAuthenticated: false })
    }
  },
}))
