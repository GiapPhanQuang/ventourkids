import { beforeEach, describe, expect, it, vi } from 'vitest'

import { axiosClient } from '../../../core/network/axiosClient'
import { login, registerParent } from './authApi'

vi.mock('../../../core/network/axiosClient', () => ({
  axiosClient: {
    get: vi.fn(),
    post: vi.fn(),
    patch: vi.fn(),
  },
}))

describe('authApi', () => {
  beforeEach(() => {
    window.localStorage.clear()
    vi.clearAllMocks()
  })

  it('AUTH-TC-WEB-001 hydrates the session from the freshly issued access token without persisting raw tokens', async () => {
    axiosClient.post.mockResolvedValueOnce({
      data: {
        data: {
          accessToken: 'sensitive-access-token',
          refreshToken: 'sensitive-refresh-token',
          tokenType: 'Bearer',
          expiresIn: 3600,
        },
      },
    })
    axiosClient.get.mockResolvedValueOnce({
      data: {
        data: {
          accountId: 'account-001',
          email: 'parent@example.test',
          fullName: 'Synthetic Parent',
          roles: ['PARENT'],
          permissions: ['PROFILE_READ'],
        },
      },
    })

    const result = await login({
      identifier: ' parent@example.test ',
      password: 'Test@12345',
    })

    expect(axiosClient.post).toHaveBeenCalledWith(
      '/v1/auth/login',
      expect.objectContaining({
        identifier: 'parent@example.test',
        password: 'Test@12345',
      }),
      { skipAuthRefresh: true },
    )
    expect(axiosClient.get).toHaveBeenCalledWith('/v1/auth/session', {
      skipAuthRefresh: true,
      headers: { Authorization: 'Bearer sensitive-access-token' },
    })
    expect(result.user).toMatchObject({ id: 'account-001', role: 'PARENT' })

    expect(window.localStorage).toHaveLength(1)
    expect(window.localStorage.key(0)).toBe('ventourkid.deviceId')
    expect(window.localStorage.getItem('ventourkid.deviceId')).not.toBe('sensitive-access-token')
    expect(window.localStorage.getItem('ventourkid.deviceId')).not.toBe('sensitive-refresh-token')
  })

  it('does not send a role in public parent registration', async () => {
    axiosClient.post.mockResolvedValueOnce({ data: { data: { accountId: 'account-001' } } })

    await registerParent({
      identifier: ' parent@example.test ',
      fullName: ' Synthetic Parent ',
      password: 'Test@12345',
      confirmPassword: 'Test@12345',
      otpCode: ' 123456 ',
      termsAccepted: true,
      role: 'ADMIN',
    })

    expect(axiosClient.post).toHaveBeenCalledWith(
      '/v1/auth/register',
      {
        identifier: 'parent@example.test',
        fullName: 'Synthetic Parent',
        password: 'Test@12345',
        confirmPassword: 'Test@12345',
        otpCode: '123456',
        termsAccepted: true,
      },
      { skipAuthRefresh: true },
    )
  })
})
