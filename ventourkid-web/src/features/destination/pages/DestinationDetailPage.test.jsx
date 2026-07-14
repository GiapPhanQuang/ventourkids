import { fireEvent, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, test, vi } from 'vitest'

import { PERMISSIONS } from '../../auth/accessControl'
import { makeAuthUser, renderWithAuth } from '../../../test/renderWithAuth'
import DestinationDetailPage from './DestinationDetailPage'
import * as destinationApi from '../api/destinationApi'
import * as trackAsiaApi from '../api/trackAsiaApi'

vi.mock('../../../shared/components/ConfirmDialog', () => ({
  default: () => null,
}))

vi.mock('../api/destinationApi', () => ({
  activateDestination: vi.fn(),
  createDestination: vi.fn(),
  deactivateDestination: vi.fn(),
  getDestination: vi.fn(),
  updateDestination: vi.fn(),
}))

vi.mock('../api/trackAsiaApi', () => ({
  autocompletePlaces: vi.fn(),
  getPlaceDetail: vi.fn(),
}))

vi.mock('sonner', () => ({
  toast: {
    error: vi.fn(),
    success: vi.fn(),
  },
}))

function renderCreatePage(permissions) {
  return renderWithAuth(<DestinationDetailPage />, {
    route: '/management/destinations/new',
    path: '/management/destinations/:id',
    user: makeAuthUser({ permissions }),
  })
}

beforeEach(() => {
  destinationApi.createDestination.mockResolvedValue({
    id: '00000000-0000-4000-8000-000000000099',
  })
  destinationApi.getDestination.mockResolvedValue({
    id: '00000000-0000-4000-8000-000000000099',
    name: 'Dia diem nhap tay',
    address: 'Ha Noi',
    status: 'ACTIVE',
  })
})

describe('DestinationDetailPage TrackAsia autocomplete', () => {
  test('disables TrackAsia search for a user without DESTINATION_MANAGE', async () => {
    const user = userEvent.setup()
    renderCreatePage([PERMISSIONS.DESTINATION_VIEW])

    const searchInput = screen.getByLabelText(/tìm địa điểm/i)
    expect(searchInput).toBeDisabled()

    await user.type(searchInput, 'Bao tang')

    expect(trackAsiaApi.autocompletePlaces).not.toHaveBeenCalled()
    expect(screen.queryByRole('button', { name: /lưu đối tác/i })).not.toBeInTheDocument()
  })

  test('debounces autocomplete and skips keyword shorter than two characters', async () => {
    trackAsiaApi.autocompletePlaces.mockResolvedValue([])
    renderCreatePage([PERMISSIONS.DESTINATION_VIEW, PERMISSIONS.DESTINATION_MANAGE])

    const searchInput = screen.getByLabelText(/tìm địa điểm/i)
    fireEvent.change(searchInput, { target: { value: 'B' } })
    await new Promise((resolve) => window.setTimeout(resolve, 400))
    expect(trackAsiaApi.autocompletePlaces).not.toHaveBeenCalled()

    fireEvent.change(searchInput, { target: { value: 'Ba' } })
    await new Promise((resolve) => window.setTimeout(resolve, 300))
    expect(trackAsiaApi.autocompletePlaces).not.toHaveBeenCalled()

    await new Promise((resolve) => window.setTimeout(resolve, 100))
    await waitFor(() => expect(trackAsiaApi.autocompletePlaces).toHaveBeenCalledTimes(1))
    expect(trackAsiaApi.autocompletePlaces).toHaveBeenCalledWith(
      'Ba',
      expect.objectContaining({ signal: expect.any(AbortSignal) }),
    )
  })

  test('fills name, address and coordinates from selected TrackAsia details', async () => {
    const user = userEvent.setup()
    trackAsiaApi.autocompletePlaces.mockResolvedValue([
      {
        place_id: 'pid-001',
        description: 'Bao Tang Dan Toc Hoc Viet Nam',
        structured_formatting: {
          main_text: 'Bao Tang Dan Toc Hoc Viet Nam',
          secondary_text: 'Ha Noi',
        },
      },
    ])
    trackAsiaApi.getPlaceDetail.mockResolvedValue({
      name: 'Bao Tang Dan Toc Hoc Viet Nam',
      formatted_address: 'Duong Nguyen Van Huyen, Cau Giay, Ha Noi',
      geometry: {
        location: {
          lat: 21.0405,
          lng: 105.7983,
        },
      },
    })
    renderCreatePage([PERMISSIONS.DESTINATION_VIEW, PERMISSIONS.DESTINATION_MANAGE])

    await user.type(screen.getByLabelText(/tìm địa điểm/i), 'Bao tang')
    const suggestion = await screen.findByRole('button', { name: /bao tang dan toc hoc viet nam/i })
    await user.click(suggestion)

    await waitFor(() => {
      expect(screen.getByLabelText(/tên đối tác/i)).toHaveValue('Bao Tang Dan Toc Hoc Viet Nam')
      expect(screen.getByLabelText(/địa chỉ/i)).toHaveValue('Duong Nguyen Van Huyen, Cau Giay, Ha Noi')
      expect(screen.getByLabelText(/vĩ độ/i)).toHaveValue(21.0405)
      expect(screen.getByLabelText(/kinh độ/i)).toHaveValue(105.7983)
    })
  })

  test('allows manual destination creation when TrackAsia autocomplete fails', async () => {
    const user = userEvent.setup()
    trackAsiaApi.autocompletePlaces.mockRejectedValue(new Error('Không thể kết nối TrackAsia.'))
    renderCreatePage([PERMISSIONS.DESTINATION_VIEW, PERMISSIONS.DESTINATION_MANAGE])

    await user.type(screen.getByLabelText(/tìm địa điểm/i), 'Bao tang')
    expect(await screen.findByText('Không thể kết nối TrackAsia.')).toBeInTheDocument()

    await user.type(screen.getByLabelText(/tên đối tác/i), 'Dia diem nhap tay')
    await user.type(screen.getByLabelText(/địa chỉ/i), 'Ha Noi')
    await user.click(screen.getByRole('button', { name: /lưu đối tác/i }))

    await waitFor(() =>
      expect(destinationApi.createDestination).toHaveBeenCalledWith(
        expect.objectContaining({
          name: 'Dia diem nhap tay',
          address: 'Ha Noi',
        }),
      ),
    )
  })
})
