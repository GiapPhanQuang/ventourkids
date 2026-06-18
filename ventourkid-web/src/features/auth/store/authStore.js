import { create } from 'zustand'

import {
  clearTokens,
  getAccessToken,
  setAccessToken,
  setRefreshToken,
} from '../../../core/storage/tokenStorage'

export const useAuthStore = create((set) => ({
  user: null,
  isAuthenticated: Boolean(getAccessToken()),
  setUser: (user) => set({ user, isAuthenticated: Boolean(user) || Boolean(getAccessToken()) }),
  setSession: ({ accessToken, refreshToken, user }) => {
    setAccessToken(accessToken)

    if (refreshToken) {
      setRefreshToken(refreshToken)
    }

    set({ user, isAuthenticated: true })
  },
  logout: () => {
    clearTokens()
    set({ user: null, isAuthenticated: false })
  },
}))
