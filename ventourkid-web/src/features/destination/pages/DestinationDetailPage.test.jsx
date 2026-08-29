import { fireEvent, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, test, vi } from 'vitest'

import { PERMISSIONS } from '../../auth/accessControl'
import { makeAuthUser, renderWithAuth } from '../../../test/renderWithAuth'
import DestinationDetailPage from './DestinationDetailPage'
import * as destinationApi from '../api/destinationApi'
import * as map4dApi from '../api/map4dApi'
import { toast } from 'sonner'

vi.mock('../../../shared/components/ConfirmDialog', () => ({
  default: () => null,
}))

vi.mock('../api/destinationApi', () => ({
  activateDestination: vi.fn(),
  checkDestinationDuplicates: vi.fn(),
  createDestination: vi.fn(),
  deactivateDestination: vi.fn(),
  getDestination: vi.fn(),
  updateDestination: vi.fn(),
}))

vi.mock('../api/map4dApi', () => ({
  autocompletePlaces: vi.fn(),
  getPlaceDetail: vi.fn(),
}))

vi.mock('../components/DestinationLocationMap', () => ({
  default: function DestinationLocationMapMock({ latitude, longitude }) {
    return (
      <div data-testid="destination-location-map">
        Map {latitude ?? ''},{longitude ?? ''}
      </div>
    )
  },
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
  vi.clearAllMocks()
  destinationApi.checkDestinationDuplicates.mockResolvedValue([])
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

describe('DestinationDetailPage Map4D autocomplete', () => {
  test('disables Map4D search for a user without DESTINATION_MANAGE', async () => {
    const user = userEvent.setup()
    renderCreatePage([PERMISSIONS.DESTINATION_VIEW])

    const searchInput = screen.getByLabelText(/tìm địa điểm/i)
    expect(searchInput).toBeDisabled()

    await user.type(searchInput, 'Bao tang')

    expect(map4dApi.autocompletePlaces).not.toHaveBeenCalled()
    expect(screen.queryByRole('button', { name: /lưu đối tác/i })).not.toBeInTheDocument()
  })

  test('debounces autocomplete and skips keyword shorter than two characters', async () => {
    map4dApi.autocompletePlaces.mockResolvedValue([])
    renderCreatePage([PERMISSIONS.DESTINATION_VIEW, PERMISSIONS.DESTINATION_MANAGE])

    const searchInput = screen.getByLabelText(/tìm địa điểm/i)
    fireEvent.change(searchInput, { target: { value: 'B' } })
    await new Promise((resolve) => window.setTimeout(resolve, 400))
    expect(map4dApi.autocompletePlaces).not.toHaveBeenCalled()

    fireEvent.change(searchInput, { target: { value: 'Ba' } })
    await new Promise((resolve) => window.setTimeout(resolve, 300))
    expect(map4dApi.autocompletePlaces).not.toHaveBeenCalled()

    await new Promise((resolve) => window.setTimeout(resolve, 100))
    await waitFor(() => expect(map4dApi.autocompletePlaces).toHaveBeenCalledTimes(1))
    expect(map4dApi.autocompletePlaces).toHaveBeenCalledWith(
      'Ba',
      expect.objectContaining({ signal: expect.any(AbortSignal) }),
    )
  })

  test('fills name, address and coordinates from selected Map4D details', async () => {
    const user = userEvent.setup()
    map4dApi.autocompletePlaces.mockResolvedValue([
      {
        place_id: 'pid-001',
        description: 'Bao Tang Dan Toc Hoc Viet Nam',
        structured_formatting: {
          main_text: 'Bao Tang Dan Toc Hoc Viet Nam',
          secondary_text: 'Ha Noi',
        },
      },
    ])
    map4dApi.getPlaceDetail.mockResolvedValue({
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

    // Committed selection must not re-open autocomplete for the filled address.
    const callsAfterSelect = map4dApi.autocompletePlaces.mock.calls.length
    await new Promise((resolve) => window.setTimeout(resolve, 400))
    expect(screen.queryByRole('button', { name: /bao tang dan toc hoc viet nam/i })).not.toBeInTheDocument()
    expect(map4dApi.autocompletePlaces.mock.calls.length).toBe(callsAfterSelect)
    expect(map4dApi.autocompletePlaces).not.toHaveBeenCalledWith(
      'Duong Nguyen Van Huyen, Cau Giay, Ha Noi',
      expect.anything(),
    )
  })

  test('allows manual destination creation when Map4D autocomplete fails', async () => {
    const user = userEvent.setup()
    map4dApi.autocompletePlaces.mockRejectedValue(new Error('Không thể kết nối Map4D.'))
    renderCreatePage([PERMISSIONS.DESTINATION_VIEW, PERMISSIONS.DESTINATION_MANAGE])

    await user.type(screen.getByLabelText(/tìm địa điểm/i), 'Bao tang')
    expect(await screen.findByText('Không thể kết nối Map4D.')).toBeInTheDocument()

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

describe('DestinationDetailPage duplicate detection', () => {
  test('shows duplicate check error when preflight API fails', async () => {
    destinationApi.checkDestinationDuplicates.mockRejectedValue(
      new Error('function unaccent(text) does not exist'),
    )
    renderCreatePage([PERMISSIONS.DESTINATION_VIEW, PERMISSIONS.DESTINATION_MANAGE])

    fireEvent.change(screen.getByLabelText(/tên đối tác/i), {
      target: { value: 'Côn Sơn Kiếp Bạc' },
    })

    expect(await screen.findByText(/không kiểm tra được đối tác trùng/i)).toBeInTheDocument()
    expect(screen.getByText(/function unaccent\(text\) does not exist/i)).toBeInTheDocument()
  })

  test('disables save and shows hard duplicate banner', async () => {
    const user = userEvent.setup()
    destinationApi.checkDestinationDuplicates.mockResolvedValue([
      {
        destinationId: '72d926d4-1ec2-4e20-9e74-810744878496',
        name: 'Côn Sơn-Kiếp Bạc',
        address: 'Phường Trần Hưng Đạo, Thành phố Hải Phòng',
        matchStrength: 'HARD',
        reason: 'Trùng tên đối tác',
      },
    ])
    renderCreatePage([PERMISSIONS.DESTINATION_VIEW, PERMISSIONS.DESTINATION_MANAGE])

    await user.type(screen.getByLabelText(/tên đối tác/i), 'Côn Sơn Kiếp Bạc')

    expect(await screen.findByText(/đối tác trùng — không thể lưu bản ghi mới/i)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /lưu đối tác/i })).toBeDisabled()
  })

  test('does not create when hard duplicate is already shown', async () => {
    const user = userEvent.setup()
    destinationApi.checkDestinationDuplicates.mockResolvedValue([
      {
        destinationId: '72d926d4-1ec2-4e20-9e74-810744878496',
        name: 'Côn Sơn-Kiếp Bạc',
        address: 'Phường Trần Hưng Đạo, Thành phố Hải Phòng',
        matchStrength: 'HARD',
        reason: 'Trùng tên đối tác',
      },
    ])
    renderCreatePage([PERMISSIONS.DESTINATION_VIEW, PERMISSIONS.DESTINATION_MANAGE])

    await user.type(screen.getByLabelText(/tên đối tác/i), 'Côn Sơn Kiếp Bạc')
    await user.type(screen.getByLabelText(/địa chỉ/i), 'Phường Trần Hưng Đạo, Thành phố Hải Phòng, Việt Nam')

    const saveButton = screen.getByRole('button', { name: /lưu đối tác/i })
    await waitFor(() => expect(saveButton).toBeDisabled())

    await user.click(saveButton)

    expect(destinationApi.createDestination).not.toHaveBeenCalled()
    expect(toast.error).not.toHaveBeenCalled()
  })
})
