import { afterEach, describe, expect, test, vi } from 'vitest'

import { axiosClient } from '../../../core/network/axiosClient'
import {
  addTourPackageImages,
  createTourPackageWithImages,
  reorderTourPackageImages,
  setTourPackageCoverImage,
} from './tourPackageApi'

vi.mock('../../../core/network/axiosClient', () => ({
  axiosClient: {
    get: vi.fn(),
    post: vi.fn(),
    patch: vi.fn(),
    delete: vi.fn(),
  },
}))

afterEach(() => {
  vi.clearAllMocks()
})

describe('tourPackageApi image uploads', () => {
  test('createTourPackageWithImages posts multipart package payload and ordered images', async () => {
    const payload = { name: 'Gói STEM', targetGrade: 'Khối 4 - 5' }
    const imageA = new File(['a'], 'cover.jpg', { type: 'image/jpeg' })
    const imageB = new File(['b'], 'gallery.webp', { type: 'image/webp' })
    axiosClient.post.mockResolvedValue({ data: { success: true, data: { id: 'pkg-001' } } })

    await expect(createTourPackageWithImages({
      payload,
      images: [imageA, imageB],
      coverIndex: 1,
      captions: ['Sảnh chính', 'Hoạt động'],
    })).resolves.toEqual({ id: 'pkg-001' })

    const [url, formData, config] = axiosClient.post.mock.calls[0]
    expect(url).toBe('/v1/tour-packages/with-images')
    expect(formData).toBeInstanceOf(FormData)
    expect(formData.get('package')).toBeInstanceOf(Blob)
    expect(formData.getAll('images')).toEqual([imageA, imageB])
    expect(formData.get('coverIndex')).toBe('1')
    expect(formData.get('captions')).toBe(JSON.stringify(['Sảnh chính', 'Hoạt động']))
    expect(config).toEqual({ headers: { 'Content-Type': 'multipart/form-data' } })
  })

  test('addTourPackageImages posts batch image management payload', async () => {
    const image = new File(['a'], 'cover.png', { type: 'image/png' })
    axiosClient.post.mockResolvedValue({ data: { success: true, data: [{ id: 'image-001' }] } })

    await expect(addTourPackageImages('pkg-001', {
      images: [image],
      coverIndex: 0,
      captions: ['Ảnh bìa'],
    })).resolves.toEqual([{ id: 'image-001' }])

    const [url, formData] = axiosClient.post.mock.calls[0]
    expect(url).toBe('/v1/tour-packages/pkg-001/images')
    expect(formData.getAll('images')).toEqual([image])
    expect(formData.get('coverIndex')).toBe('0')
    expect(formData.get('captions')).toBe(JSON.stringify(['Ảnh bìa']))
  })

  test('image reorder and cover actions call the management endpoints', async () => {
    axiosClient.patch.mockResolvedValue({ data: { success: true, data: [] } })

    await reorderTourPackageImages('pkg-001', [{ id: 'image-001', sortOrder: 0 }])
    await setTourPackageCoverImage('pkg-001', 'image-001')

    expect(axiosClient.patch).toHaveBeenNthCalledWith(1, '/v1/tour-packages/pkg-001/images/reorder', {
      images: [{ id: 'image-001', sortOrder: 0 }],
    })
    expect(axiosClient.patch).toHaveBeenNthCalledWith(2, '/v1/tour-packages/pkg-001/images/image-001/cover')
  })
})
