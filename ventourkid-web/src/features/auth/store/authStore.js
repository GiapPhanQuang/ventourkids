import { create } from 'zustand'

import { clearUser, getUser, setUser as persistUser } from '../../../core/storage/userStorage'
import { createUserFromAccessToken } from '../accessControl'

const initialUser = getUser()

export const useAuthStore = create((set) => ({
  user: initialUser,
  isAuthenticated: Boolean(initialUser),
  setUser: (user) => {
    persistUser(user, true)
    set({ user, isAuthenticated: Boolean(user) })
  },
  setSession: ({ accessToken, user, rememberMe }) => {
    // Nếu có token nhưng chưa có user (phòng hờ login.jsx chưa update)
    const finalUser = user || (accessToken ? createUserFromAccessToken(accessToken) : null)
    
    if (finalUser) {
      persistUser(finalUser, rememberMe)
      set({ user: finalUser, isAuthenticated: true })
    }
  },
  logout: () => {
    clearUser()
    set({ user: null, isAuthenticated: false })
  },
}))
