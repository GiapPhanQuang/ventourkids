import { afterEach, describe, expect, test, vi } from 'vitest'

import { axiosClient } from '../../../core/network/axiosClient'
import { createActivity } from './activityApi'

vi.mock('../../../core/network/axiosClient', () => ({
  axiosClient: {
    post: vi.fn(),
  },
}))

afterEach(() => {
  vi.clearAllMocks()
})

describe('activityApi', () => {
  test('createActivity posts manual activity created from package itinerary form', async () => {
    axiosClient.post.mockResolvedValue({
      data: { success: true, data: { id: 'act-001', name: 'Workshop STEM' } },
    })

    await expect(createActivity({
      name: 'Workshop STEM',
      detail: 'Làm mô hình xe năng lượng mặt trời',
      destinationId: 'dest-001',
    })).resolves.toEqual({ id: 'act-001', name: 'Workshop STEM' })

    expect(axiosClient.post).toHaveBeenCalledWith('/v1/activities', {
      name: 'Workshop STEM',
      detail: 'Làm mô hình xe năng lượng mặt trời',
      destinationId: 'dest-001',
    })
  })
})
