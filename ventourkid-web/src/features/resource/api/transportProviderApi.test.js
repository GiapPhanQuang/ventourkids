import { afterEach, describe, expect, test, vi } from 'vitest'

import { axiosClient } from '../../../core/network/axiosClient'
import {
  activateTransportProvider,
  createTransportProvider,
  deactivateTransportProvider,
  listTransportProviders,
  updateTransportProvider,
} from './transportProviderApi'

vi.mock('../../../core/network/axiosClient', () => ({
  axiosClient: { get: vi.fn(), post: vi.fn(), patch: vi.fn() },
}))

afterEach(() => {
  vi.clearAllMocks()
})

describe('transportProviderApi', () => {
  test('listTransportProviders passes filters as query params', async () => {
    axiosClient.get.mockResolvedValue({ data: { success: true, data: [] } })

    await listTransportProviders({ status: 'ACTIVE', keyword: 'trang' })

    expect(axiosClient.get).toHaveBeenCalledWith('/v1/transport-providers', {
      params: { status: 'ACTIVE', keyword: 'trang' },
    })
  })

  test('createTransportProvider posts the payload', async () => {
    axiosClient.post.mockResolvedValue({ data: { success: true, data: { id: 'p-1', name: 'Nhà xe A' } } })

    await expect(createTransportProvider({ name: 'Nhà xe A' })).resolves.toEqual({ id: 'p-1', name: 'Nhà xe A' })
    expect(axiosClient.post).toHaveBeenCalledWith('/v1/transport-providers', { name: 'Nhà xe A' })
  })

  test('updateTransportProvider patches the detail endpoint', async () => {
    axiosClient.patch.mockResolvedValue({ data: { success: true, data: { id: 'p-1', name: 'Nhà xe B' } } })

    await updateTransportProvider('p-1', { name: 'Nhà xe B' })

    expect(axiosClient.patch).toHaveBeenCalledWith('/v1/transport-providers/p-1', { name: 'Nhà xe B' })
  })

  test('activateTransportProvider and deactivateTransportProvider hit status endpoints', async () => {
    axiosClient.patch.mockResolvedValue({ data: { success: true, data: { id: 'p-1', status: 'ACTIVE' } } })
    await activateTransportProvider('p-1')
    expect(axiosClient.patch).toHaveBeenCalledWith('/v1/transport-providers/p-1/activate')

    axiosClient.patch.mockResolvedValue({ data: { success: true, data: { id: 'p-1', status: 'INACTIVE' } } })
    await deactivateTransportProvider('p-1')
    expect(axiosClient.patch).toHaveBeenCalledWith('/v1/transport-providers/p-1/deactivate')
  })
})
