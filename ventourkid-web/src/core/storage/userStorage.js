const USER_KEY = 'ventourkid.user'

const getLocalStorage = () => (typeof window === 'undefined' ? null : window.localStorage)
const getSessionStorage = () => (typeof window === 'undefined' ? null : window.sessionStorage)

export const getUser = () => {
  try {
    const data = getLocalStorage()?.getItem(USER_KEY) || getSessionStorage()?.getItem(USER_KEY)
    return data ? JSON.parse(data) : null
  } catch {
    return null
  }
}

export const setUser = (user, rememberMe = false) => {
  const target = rememberMe ? getLocalStorage() : getSessionStorage()
  const other = rememberMe ? getSessionStorage() : getLocalStorage()

  other?.removeItem(USER_KEY)

  if (user) {
    target?.setItem(USER_KEY, JSON.stringify(user))
  } else {
    target?.removeItem(USER_KEY)
  }
}

export const clearUser = () => {
  for (const storage of [getLocalStorage(), getSessionStorage()]) {
    storage?.removeItem(USER_KEY)
  }
}

export const isUserRemembered = () => Boolean(getLocalStorage()?.getItem(USER_KEY))
