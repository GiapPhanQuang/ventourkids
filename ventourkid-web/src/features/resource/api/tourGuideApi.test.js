import { afterEach, describe, expect, test, vi } from 'vitest'

import { axiosClient } from '../../../core/network/axiosClient'
import {
  activateTourGuide,
  deactivateTourGuide,
  getTourGuide,
  listTourGuides,
  listUnregisteredTourGuideAccounts,
  registerTourGuide,
  updateTourGuide,
} from './tourGuideApi'

vi.mock('../../../core/network/axiosClient', () => ({
  axiosClient: { get: vi.fn(), post: vi.fn(), patch: vi.fn() },
}))

afterEach(() => {
  vi.clearAllMocks()
})

describe('tourGuideApi', () => {
  test('listTourGuides passes status and keyword as query params', async () => {
    axiosClient.get.mockResolvedValue({ data: { success: true, data: [{ id: 'g-1' }] } })

    await expect(listTourGuides({ status: 'ACTIVE', keyword: 'an' })).resolves.toEqual([{ id: 'g-1' }])

    expect(axiosClient.get).toHaveBeenCalledWith('/v1/tour-guides', {
      params: { status: 'ACTIVE', keyword: 'an' },
    })
  })

  test('listTourGuides falls back to empty array when data is absent', async () => {
    axiosClient.get.mockResolvedValue({ data: { success: true, data: null } })

    await expect(listTourGuides()).resolves.toEqual([])
  })

  test('getTourGuide requests the detail endpoint by id', async () => {
    axiosClient.get.mockResolvedValue({ data: { success: true, data: { id: 'g-1', guideCode: 'TG-0001' } } })

    await expect(getTourGuide('g-1')).resolves.toEqual({ id: 'g-1', guideCode: 'TG-0001' })
    expect(axiosClient.get).toHaveBeenCalledWith('/v1/tour-guides/g-1')
  })

  test('listUnregisteredTourGuideAccounts calls the dedicated endpoint', async () => {
    axiosClient.get.mockResolvedValue({ data: { success: true, data: [{ accountId: 'a-1' }] } })

    await expect(listUnregisteredTourGuideAccounts()).resolves.toEqual([{ accountId: 'a-1' }])
    expect(axiosClient.get).toHaveBeenCalledWith('/v1/tour-guides/unregistered-accounts')
  })

  test('registerTourGuide posts the payload and unwraps the created profile', async () => {
    axiosClient.post.mockResolvedValue({
      data: { success: true, data: { id: 'g-1', guideCode: 'TG-0001' } },
    })

    await expect(registerTourGuide({ accountId: 'a-1', licenseUrl: null })).resolves.toEqual({
      id: 'g-1',
      guideCode: 'TG-0001',
    })
    expect(axiosClient.post).toHaveBeenCalledWith('/v1/tour-guides', { accountId: 'a-1', licenseUrl: null })
  })

  test('registerTourGuide throws a normalized error when the backend rejects the request', async () => {
    axiosClient.post.mockResolvedValue({
      data: { success: false, status: 422, message: 'Account does not have the TOUR_GUIDE role' },
    })

    await expect(registerTourGuide({ accountId: 'a-1' })).rejects.toMatchObject({
      status: 422,
      message: 'Account does not have the TOUR_GUIDE role',
    })
  })

  test('updateTourGuide patches only the detail endpoint', async () => {
    axiosClient.patch.mockResolvedValue({ data: { success: true, data: { id: 'g-1', licenseUrl: 'https://x' } } })

    await expect(updateTourGuide('g-1', { licenseUrl: 'https://x' })).resolves.toEqual({
      id: 'g-1',
      licenseUrl: 'https://x',
    })
    expect(axiosClient.patch).toHaveBeenCalledWith('/v1/tour-guides/g-1', { licenseUrl: 'https://x' })
  })

  test('activateTourGuide and deactivateTourGuide hit the dedicated status endpoints', async () => {
    axiosClient.patch.mockResolvedValue({ data: { success: true, data: { id: 'g-1', status: 'ACTIVE' } } })
    await activateTourGuide('g-1')
    expect(axiosClient.patch).toHaveBeenCalledWith('/v1/tour-guides/g-1/activate')

    axiosClient.patch.mockResolvedValue({ data: { success: true, data: { id: 'g-1', status: 'INACTIVE' } } })
    await deactivateTourGuide('g-1')
    expect(axiosClient.patch).toHaveBeenCalledWith('/v1/tour-guides/g-1/deactivate')
  })
})
