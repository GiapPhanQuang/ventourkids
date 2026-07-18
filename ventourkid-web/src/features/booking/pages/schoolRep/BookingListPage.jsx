import { useEffect, useMemo, useState } from 'react'
import { Plus } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import DataTable from '../../../../shared/components/ui/DataTable'
import FilterBar, { FilterSelect } from '../../../../shared/components/ui/FilterBar'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import StatusPill from '../../../../shared/components/ui/StatusPill'
import { listBookings } from '../../api/bookingApi'
import { BOOKING_STATUS_OPTIONS } from '../../constants'

function BookingListPage() {
  const navigate = useNavigate()
  const [bookings, setBookings] = useState([])
  const [loading, setLoading] = useState(true)
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState('')

  useEffect(() => {
    listBookings()
      .then(setBookings)
      .catch((error) => toast.error(error?.message || 'Không tải được danh sách booking.'))
      .finally(() => setLoading(false))
  }, [])

  const rows = useMemo(() => {
    return bookings
      .filter((b) => {
        const matchesStatus = !statusFilter || b.status === statusFilter
        const matchesSearch =
          !search ||
          b.id.toLowerCase().includes(search.toLowerCase()) ||
          (b.displayName || '').toLowerCase().includes(search.toLowerCase())
        return matchesStatus && matchesSearch
      })
      // Sắp xếp nhất quán: mới tạo lên đầu (theo createdAt giảm dần).
      .sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt))
  }, [bookings, statusFilter, search])

  const columns = [
    {
      key: 'name',
      header: 'Booking',
      render: (b) => (
        <div>
          <span className="font-medium text-neutral-900">{b.displayName || 'Chưa có tên'}</span>
          <span className="mt-0.5 block text-xs text-neutral-400">{b.id.slice(0, 8)}</span>
        </div>
      ),
    },
    { key: 'students', header: 'Số HS', render: (b) => b.expectedStudentCount },
    { key: 'date', header: 'Ngày tham quan', render: (b) => b.desiredTourDate },
    { key: 'status', header: 'Trạng thái', render: (b) => <StatusPill status={b.status} /> },
  ]

  if (loading) return null

  return (
    <>
      <PageHeader
        eyebrow="Đặt chuyến tham quan"
        title="Danh sách booking"
        description="Toàn bộ yêu cầu đặt chuyến tham quan của trường bạn."
        actions={
          <Button icon={<Plus size={15} />} onClick={() => navigate('/school-rep/bookings/new')}>
            Tạo yêu cầu mới
          </Button>
        }
      />
      <FilterBar placeholder="Tìm theo tên booking hoặc mã..." value={search} onChange={setSearch}>
        <FilterSelect label="Trạng thái" options={BOOKING_STATUS_OPTIONS} value={statusFilter} onChange={setStatusFilter} />
      </FilterBar>
      {rows.length > 0 ? (
        <DataTable columns={columns} rows={rows} onRowClick={(b) => navigate(`/school-rep/bookings/${b.id}`)} />
      ) : (
        <p className="text-sm text-neutral-500">Trường bạn chưa có booking nào.</p>
      )}
    </>
  )
}

export default BookingListPage
