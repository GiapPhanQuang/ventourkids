import { beforeEach, describe, expect, it, vi } from 'vitest'

import { clearUser, getUser, isUserRemembered } from '../../../core/storage/userStorage'
import { getSession } from '../api/authApi'
import { useAuthStore } from './authStore'

vi.mock('../api/authApi', () => ({
  getSession: vi.fn(),
  logout: vi.fn(),
}))

const sampleUser = {
  id: 'account-001',
  email: 'staff@example.test',
  name: 'Staff User',
  role: 'TOUR_MANAGER',
  roles: ['TOUR_MANAGER'],
  permissions: ['DASHBOARD_STAFF_VIEW'],
}

function resetStore() {
  clearUser()
  useAuthStore.setState({
    user: null,
    isAuthenticated: false,
    isInitialized: false,
  })
}

describe('authStore cookie hydrate', () => {
  beforeEach(() => {
    window.localStorage.clear()
    window.sessionStorage.clear()
    vi.clearAllMocks()
    resetStore()
  })

  it('initialize authenticates from cookie session when there is no cached user', async () => {
    getSession.mockResolvedValueOnce(sampleUser)

    await useAuthStore.getState().initialize()

    const state = useAuthStore.getState()
    expect(getSession).toHaveBeenCalledWith({ skipAuthRefresh: true })
    expect(state.isAuthenticated).toBe(true)
    expect(state.isInitialized).toBe(true)
    expect(state.user).toMatchObject({ id: 'account-001', role: 'TOUR_MANAGER' })
    expect(getUser()).toMatchObject({ id: 'account-001' })
    expect(isUserRemembered()).toBe(false)
    expect(window.sessionStorage.getItem('ventourkid.user')).toBeTruthy()
  })

  it('initialize clears session when cookie session probe fails', async () => {
    window.sessionStorage.setItem('ventourkid.user', JSON.stringify(sampleUser))
    useAuthStore.setState({ user: sampleUser, isAuthenticated: true, isInitialized: false })
    getSession.mockRejectedValueOnce({ status: 401, message: 'Unauthorized' })

    await useAuthStore.getState().initialize()

    const state = useAuthStore.getState()
    expect(state.isAuthenticated).toBe(false)
    expect(state.isInitialized).toBe(true)
    expect(state.user).toBeNull()
    expect(getUser()).toBeNull()
  })

  it('initialize keeps rememberMe localStorage when previously remembered', async () => {
    window.localStorage.setItem('ventourkid.user', JSON.stringify(sampleUser))
    getSession.mockResolvedValueOnce({ ...sampleUser, name: 'Updated Name' })

    await useAuthStore.getState().initialize()

    expect(isUserRemembered()).toBe(true)
    expect(window.localStorage.getItem('ventourkid.user')).toContain('Updated Name')
    expect(window.sessionStorage.getItem('ventourkid.user')).toBeNull()
  })

  it('refreshSession hydrates from cookie even without cached user', async () => {
    getSession.mockResolvedValueOnce(sampleUser)

    const user = await useAuthStore.getState().refreshSession()

    expect(user).toMatchObject({ id: 'account-001' })
    expect(useAuthStore.getState().isAuthenticated).toBe(true)
    expect(getUser()).toMatchObject({ id: 'account-001' })
  })

  it('refreshSession returns null when cookie session is unavailable', async () => {
    getSession.mockRejectedValueOnce(new Error('no session'))

    const user = await useAuthStore.getState().refreshSession()

    expect(user).toBeNull()
    expect(useAuthStore.getState().isAuthenticated).toBe(false)
  })
})
