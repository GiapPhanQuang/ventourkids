const ACCESS_TOKEN_KEY = 'ventourkid.accessToken'
const REFRESH_TOKEN_KEY = 'ventourkid.refreshToken'

const getStorage = () => {
  if (typeof window === 'undefined') {
    return null
  }

  return window.localStorage
}

export const getAccessToken = () => getStorage()?.getItem(ACCESS_TOKEN_KEY) || null

export const setAccessToken = (token) => {
  if (token) {
    getStorage()?.setItem(ACCESS_TOKEN_KEY, token)
  }
}

export const getRefreshToken = () => getStorage()?.getItem(REFRESH_TOKEN_KEY) || null

export const setRefreshToken = (token) => {
  if (token) {
    getStorage()?.setItem(REFRESH_TOKEN_KEY, token)
  }
}

export const clearTokens = () => {
  getStorage()?.removeItem(ACCESS_TOKEN_KEY)
  getStorage()?.removeItem(REFRESH_TOKEN_KEY)
}
