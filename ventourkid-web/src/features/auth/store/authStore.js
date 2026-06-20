import { create } from 'zustand'

import { clearTokens, getAccessToken, setAuthTokens } from '../../../core/storage/tokenStorage'
import { createUserFromAccessToken } from '../accessControl'

const initialAccessToken = getAccessToken()
const initialUser = initialAccessToken ? createUserFromAccessToken(initialAccessToken) : null

export const useAuthStore = create((set) => ({
  user: initialUser,
  isAuthenticated: Boolean(initialUser),
  setUser: (user) => set({ user, isAuthenticated: Boolean(user) }),
  setSession: ({ accessToken, refreshToken, user, rememberMe }) => {
    setAuthTokens({ accessToken, refreshToken, rememberMe })
    set({ user, isAuthenticated: true })
  },
  logout: () => {
    clearTokens()
    set({ user: null, isAuthenticated: false })
  },
}))
