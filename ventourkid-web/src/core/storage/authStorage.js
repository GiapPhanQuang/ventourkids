const USER_KEY = 'ventourkid.user'

const getStorage = () => {
  if (typeof window === 'undefined') {
    return null
  }

  return window.localStorage
}

export const getStoredUser = () => {
  const value = getStorage()?.getItem(USER_KEY)
  if (!value) {
    return null
  }

  try {
    return JSON.parse(value)
  } catch {
    getStorage()?.removeItem(USER_KEY)
    return null
  }
}

export const setStoredUser = (user) => {
  if (user) {
    getStorage()?.setItem(USER_KEY, JSON.stringify(user))
  } else {
    getStorage()?.removeItem(USER_KEY)
  }
}

export const clearAuthState = () => {
  getStorage()?.removeItem(USER_KEY)
}
