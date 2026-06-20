const ACCESS_TOKEN_KEY = 'ventourkid.accessToken'
const REFRESH_TOKEN_KEY = 'ventourkid.refreshToken'

const getLocalStorage = () => (typeof window === 'undefined' ? null : window.localStorage)
const getSessionStorage = () => (typeof window === 'undefined' ? null : window.sessionStorage)

const readToken = (key) =>
  getLocalStorage()?.getItem(key) || getSessionStorage()?.getItem(key) || null

export const getAccessToken = () => readToken(ACCESS_TOKEN_KEY)
export const getRefreshToken = () => readToken(REFRESH_TOKEN_KEY)

export function setAuthTokens({ accessToken, refreshToken, rememberMe = false }) {
  const target = rememberMe ? getLocalStorage() : getSessionStorage()
  const other = rememberMe ? getSessionStorage() : getLocalStorage()

  other?.removeItem(ACCESS_TOKEN_KEY)
  other?.removeItem(REFRESH_TOKEN_KEY)

  if (accessToken) target?.setItem(ACCESS_TOKEN_KEY, accessToken)
  if (refreshToken) target?.setItem(REFRESH_TOKEN_KEY, refreshToken)
}

export const setAccessToken = (token) => {
  if (token) getLocalStorage()?.setItem(ACCESS_TOKEN_KEY, token)
}

export const setRefreshToken = (token) => {
  if (token) getLocalStorage()?.setItem(REFRESH_TOKEN_KEY, token)
}

export const clearTokens = () => {
  for (const storage of [getLocalStorage(), getSessionStorage()]) {
    storage?.removeItem(ACCESS_TOKEN_KEY)
    storage?.removeItem(REFRESH_TOKEN_KEY)
  }
}
