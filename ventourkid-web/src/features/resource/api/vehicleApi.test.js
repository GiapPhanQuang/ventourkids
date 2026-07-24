import { afterEach, describe, expect, test, vi } from 'vitest'

import { axiosClient } from '../../../core/network/axiosClient'
import { activateVehicle, createVehicle, deactivateVehicle, listVehicles, updateVehicle } from './vehicleApi'

vi.mock('../../../core/network/axiosClient', () => ({
  axiosClient: { get: vi.fn(), post: vi.fn(), patch: vi.fn() },
}))

afterEach(() => {
  vi.clearAllMocks()
})

describe('vehicleApi', () => {
  test('listVehicles passes all filters as query params', async () => {
    axiosClient.get.mockResolvedValue({ data: { success: true, data: [] } })

    await listVehicles({ status: 'ACTIVE', providerId: 'p-1', keyword: '51b' })

    expect(axiosClient.get).toHaveBeenCalledWith('/v1/vehicles', {
      params: { status: 'ACTIVE', providerId: 'p-1', keyword: '51b' },
    })
  })

  test('createVehicle posts plateNumber/typeName/seatCapacity/providerId', async () => {
    axiosClient.post.mockResolvedValue({
      data: { success: true, data: { id: 'v-1', plateNumber: '51B-123.45' } },
    })

    const payload = { plateNumber: '51B-123.45', typeName: 'Xe 45 chỗ', seatCapacity: 45, providerId: 'p-1' }
    await expect(createVehicle(payload)).resolves.toEqual({ id: 'v-1', plateNumber: '51B-123.45' })
    expect(axiosClient.post).toHaveBeenCalledWith('/v1/vehicles', payload)
  })

  test('createVehicle throws normalized error on provider not active', async () => {
    axiosClient.post.mockResolvedValue({
      data: { success: false, status: 422, message: 'Cannot register a vehicle under an inactive transport provider' },
    })

    await expect(createVehicle({ plateNumber: '51B-123.45', typeName: 'Xe 45 chỗ', seatCapacity: 45, providerId: 'p-1' }))
      .rejects.toMatchObject({ status: 422 })
  })

  test('updateVehicle patches the detail endpoint', async () => {
    axiosClient.patch.mockResolvedValue({ data: { success: true, data: { id: 'v-1' } } })

    await updateVehicle('v-1', { plateNumber: '51B-999.99', typeName: 'Xe 45 chỗ', seatCapacity: 45, providerId: 'p-1' })

    expect(axiosClient.patch).toHaveBeenCalledWith('/v1/vehicles/v-1', {
      plateNumber: '51B-999.99',
      typeName: 'Xe 45 chỗ',
      seatCapacity: 45,
      providerId: 'p-1',
    })
  })

  test('activateVehicle and deactivateVehicle hit status endpoints', async () => {
    axiosClient.patch.mockResolvedValue({ data: { success: true, data: { id: 'v-1', status: 'ACTIVE' } } })
    await activateVehicle('v-1')
    expect(axiosClient.patch).toHaveBeenCalledWith('/v1/vehicles/v-1/activate')

    axiosClient.patch.mockResolvedValue({ data: { success: true, data: { id: 'v-1', status: 'INACTIVE' } } })
    await deactivateVehicle('v-1')
    expect(axiosClient.patch).toHaveBeenCalledWith('/v1/vehicles/v-1/deactivate')
  })
})
