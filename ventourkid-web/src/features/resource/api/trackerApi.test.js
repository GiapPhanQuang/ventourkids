import { afterEach, describe, expect, test, vi } from 'vitest'

import { axiosClient } from '../../../core/network/axiosClient'
import { changeTrackerStatus, getTrackerByCode, listTrackers, registerTracker } from './trackerApi'

vi.mock('../../../core/network/axiosClient', () => ({
  axiosClient: { get: vi.fn(), post: vi.fn(), patch: vi.fn() },
}))

afterEach(() => {
  vi.clearAllMocks()
})

describe('trackerApi', () => {
  test('listTrackers passes status and keyword as query params', async () => {
    axiosClient.get.mockResolvedValue({ data: { success: true, data: [] } })

    await listTrackers({ status: 'AVAILABLE', keyword: 'vtk' })

    expect(axiosClient.get).toHaveBeenCalledWith('/v1/trackers', { params: { status: 'AVAILABLE', keyword: 'vtk' } })
  })

  test('getTrackerByCode URL-encodes the device code', async () => {
    axiosClient.get.mockResolvedValue({ data: { success: true, data: { id: 't-1', deviceCode: 'VTK 0042' } } })

    await getTrackerByCode('VTK 0042')

    expect(axiosClient.get).toHaveBeenCalledWith('/v1/trackers/by-code/VTK%200042')
  })

  test('registerTracker posts deviceCode and unwraps the created tracker', async () => {
    axiosClient.post.mockResolvedValue({
      data: { success: true, data: { id: 't-1', deviceCode: 'VTK-0042', status: 'AVAILABLE' } },
    })

    await expect(registerTracker({ deviceCode: 'VTK-0042' })).resolves.toEqual({
      id: 't-1',
      deviceCode: 'VTK-0042',
      status: 'AVAILABLE',
    })
    expect(axiosClient.post).toHaveBeenCalledWith('/v1/trackers', { deviceCode: 'VTK-0042' })
  })

  test('registerTracker throws normalized error on duplicate device code', async () => {
    axiosClient.post.mockResolvedValue({
      data: { success: false, status: 409, message: 'A tracker with this device code already exists' },
    })

    await expect(registerTracker({ deviceCode: 'VTK-0042' })).rejects.toMatchObject({ status: 409 })
  })

  test('changeTrackerStatus patches the status endpoint with status and reason', async () => {
    axiosClient.patch.mockResolvedValue({
      data: { success: true, data: { id: 't-1', status: 'LOST' } },
    })

    await changeTrackerStatus('t-1', { status: 'LOST', reason: 'rơi trên đường' })

    expect(axiosClient.patch).toHaveBeenCalledWith('/v1/trackers/t-1/status', {
      status: 'LOST',
      reason: 'rơi trên đường',
    })
  })

  test('changeTrackerStatus throws normalized error when reason missing', async () => {
    axiosClient.patch.mockResolvedValue({
      data: { success: false, status: 400, message: 'A reason is required when marking a tracker as LOST or RETIRED' },
    })

    await expect(changeTrackerStatus('t-1', { status: 'LOST', reason: null })).rejects.toMatchObject({ status: 400 })
  })
})
