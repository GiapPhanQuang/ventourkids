import { beforeEach, describe, expect, it, vi } from 'vitest'

const axiosState = vi.hoisted(() => ({}))

vi.mock('axios', () => {
  const mainClient = vi.fn(async (request) => ({ data: { retried: true }, request }))
  mainClient.interceptors = {
    request: { use: vi.fn() },
    response: {
      use: vi.fn((_successHandler, errorHandler) => {
        axiosState.errorHandler = errorHandler
      }),
    },
  }

  const refreshClient = {
    post: vi.fn(),
    interceptors: {
      request: { use: vi.fn() },
      response: { use: vi.fn() },
    },
  }
  const create = vi.fn()
    .mockReturnValueOnce(mainClient)
    .mockReturnValueOnce(refreshClient)

  axiosState.mainClient = mainClient
  axiosState.refreshClient = refreshClient

  return { default: { create } }
})

vi.mock('../storage/userStorage', () => ({ clearUser: vi.fn() }))

await import('./axiosClient')

describe('axiosClient refresh coordination', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    axiosState.refreshClient.post.mockResolvedValue({ data: { success: true } })
  })

  it('AUTH-TC-WEB-002 shares one refresh request across concurrent 401 responses', async () => {
    const errors = [1, 2, 3].map((id) => ({
      response: { status: 401 },
      config: { url: `/protected/${id}`, headers: {} },
    }))

    const results = await Promise.all(errors.map((error) => axiosState.errorHandler(error)))

    expect(axiosState.refreshClient.post).toHaveBeenCalledTimes(1)
    expect(axiosState.refreshClient.post).toHaveBeenCalledWith('/v1/auth/refresh')
    expect(axiosState.mainClient).toHaveBeenCalledTimes(3)
    expect(results).toHaveLength(3)
    for (const error of errors) {
      expect(error.config._authRetry).toBe(true)
    }
  })

  it('does not try to refresh requests explicitly marked skipAuthRefresh', async () => {
    const originalError = {
      response: { status: 401, data: { message: 'Unauthorized' } },
      config: { url: '/v1/auth/login', skipAuthRefresh: true },
    }

    await expect(axiosState.errorHandler(originalError)).rejects.toMatchObject({
      status: 401,
      message: 'Unauthorized',
    })
    expect(axiosState.refreshClient.post).not.toHaveBeenCalled()
    expect(axiosState.mainClient).not.toHaveBeenCalled()
  })
})
