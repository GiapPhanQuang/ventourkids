import { afterEach, describe, expect, test, vi } from 'vitest'

import { axiosClient } from '../../../core/network/axiosClient'
import { createVehicleType, listVehicleTypes, updateVehicleType } from './vehicleTypeApi'

vi.mock('../../../core/network/axiosClient', () => ({
  axiosClient: { get: vi.fn(), post: vi.fn(), patch: vi.fn() },
}))

afterEach(() => {
  vi.clearAllMocks()
})

describe('vehicleTypeApi', () => {
  test('listVehicleTypes passes keyword as query param', async () => {
    axiosClient.get.mockResolvedValue({ data: { success: true, data: [] } })

    await listVehicleTypes({ keyword: '45' })

    expect(axiosClient.get).toHaveBeenCalledWith('/v1/vehicle-types', { params: { keyword: '45' } })
  })

  test('createVehicleType posts name/capacity/lastUpdatedPrice', async () => {
    axiosClient.post.mockResolvedValue({
      data: { success: true, data: { id: 't-1', name: 'Xe 45 chỗ', capacity: 45 } },
    })

    const payload = { name: 'Xe 45 chỗ', capacity: 45, lastUpdatedPrice: 3500000 }
    await expect(createVehicleType(payload)).resolves.toEqual({ id: 't-1', name: 'Xe 45 chỗ', capacity: 45 })
    expect(axiosClient.post).toHaveBeenCalledWith('/v1/vehicle-types', payload)
  })

  test('createVehicleType throws normalized error on duplicate name', async () => {
    axiosClient.post.mockResolvedValue({
      data: { success: false, status: 409, message: 'A vehicle type with this name already exists' },
    })

    await expect(createVehicleType({ name: 'Xe 45 chỗ', capacity: 45 })).rejects.toMatchObject({ status: 409 })
  })

  test('updateVehicleType patches the detail endpoint', async () => {
    axiosClient.patch.mockResolvedValue({ data: { success: true, data: { id: 't-1', capacity: 47 } } })

    await updateVehicleType('t-1', { name: 'Xe 45 chỗ', capacity: 47 })

    expect(axiosClient.patch).toHaveBeenCalledWith('/v1/vehicle-types/t-1', { name: 'Xe 45 chỗ', capacity: 47 })
  })
})
