import { afterEach, describe, expect, test, vi } from 'vitest'

import { axiosClient } from '../../../core/network/axiosClient'
import { autocompletePlaces, getPlaceDetail } from './trackAsiaApi'

vi.mock('../../../core/network/axiosClient', () => ({
  axiosClient: {
    get: vi.fn(),
  },
}))

afterEach(() => {
  vi.clearAllMocks()
})

describe('trackAsiaApi', () => {
  test('calls backend autocomplete proxy with required params', async () => {
    const predictions = [{ place_id: 'pid-001', description: 'Bao tang' }]
    axiosClient.get.mockResolvedValue({
      data: { data: { status: 'OK', predictions } },
    })

    const result = await autocompletePlaces('Bao tang', { size: 5 })

    expect(result).toEqual(predictions)
    expect(axiosClient.get).toHaveBeenCalledWith('/v1/trackasia/place/autocomplete', {
      params: { input: 'Bao tang', size: 5 },
      signal: undefined,
    })
  })

  test('calls backend details proxy with place id', async () => {
    const result = {
      place_id: 'pid-001',
      name: 'Bao tang',
      geometry: { location: { lat: 21.0405, lng: 105.7983 } },
    }
    axiosClient.get.mockResolvedValue({
      data: { data: { status: 'OK', result } },
    })

    await expect(getPlaceDetail('pid-001')).resolves.toEqual(result)
    expect(axiosClient.get).toHaveBeenCalledWith('/v1/trackasia/place/details', {
      params: { place_id: 'pid-001' },
      signal: undefined,
    })
  })

  test('returns empty suggestions for ZERO_RESULTS', async () => {
    axiosClient.get.mockResolvedValue({
      data: { data: { status: 'ZERO_RESULTS' } },
    })

    await expect(autocompletePlaces('zzzzzz')).resolves.toEqual([])
  })

  test('throws provider error when proxy returns TrackAsia status error', async () => {
    axiosClient.get.mockResolvedValue({
      data: { data: { status: 'REQUEST_DENIED', error_message: 'Denied' } },
    })

    await expect(autocompletePlaces('Bao tang')).rejects.toThrow('Denied')
  })

  test('throws proxy connection message when backend request fails', async () => {
    axiosClient.get.mockRejectedValue({ message: 'Không thể kết nối TrackAsia.' })

    await expect(autocompletePlaces('Bao tang')).rejects.toThrow('Không thể kết nối TrackAsia.')
  })
})
