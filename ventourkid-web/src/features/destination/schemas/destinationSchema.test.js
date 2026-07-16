import { describe, expect, test } from 'vitest'

import { destinationSchema } from './destinationSchema'

const validDestination = {
  name: 'Bao Tang Dan Toc Hoc',
  contactFullName: '',
  phone: '',
  email: '',
  address: 'Ha Noi',
  lastUpdatedPrice: '',
  latitude: 21.04,
  longitude: 105.79,
}

describe('destinationSchema', () => {
  test.each([
    ['latitude above max', { latitude: 91 }],
    ['latitude below min', { latitude: -91 }],
    ['longitude above max', { longitude: 181 }],
    ['longitude below min', { longitude: -181 }],
  ])('rejects invalid coordinate: %s', (_, override) => {
    const result = destinationSchema.safeParse({ ...validDestination, ...override })
    expect(result.success).toBe(false)
  })

  test('accepts coordinates within valid ranges', () => {
    const result = destinationSchema.safeParse(validDestination)
    expect(result.success).toBe(true)
  })
})
