import { useEffect, useMemo, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { toast } from 'sonner'

import DataTable from '../../../../shared/components/ui/DataTable'
import EmptyState from '../../../../shared/components/ui/EmptyState'
import FilterBar, { FilterSelect } from '../../../../shared/components/ui/FilterBar'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import StatusPill from '../../../../shared/components/ui/StatusPill'
import { listBookings } from '../../api/bookingApi'
import { BOOKING_STATUS_OPTIONS } from '../../constants'
import { Inbox } from 'lucide-react'

function BookingQueuePage() {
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
        eyebrow="Nhân viên kinh doanh"
        title="Danh sách booking"
        description="Các booking được phân cho bạn xử lý."
      />
      <FilterBar placeholder="Tìm theo tên booking hoặc mã..." value={search} onChange={setSearch}>
        <FilterSelect label="Trạng thái" options={BOOKING_STATUS_OPTIONS} value={statusFilter} onChange={setStatusFilter} />
      </FilterBar>
      {rows.length === 0 ? (
        <EmptyState icon={Inbox} title="Chưa có booking nào" description="Các booking được phân cho bạn sẽ hiện ở đây." />
      ) : (
        <DataTable columns={columns} rows={rows} onRowClick={(b) => navigate(`/sales/bookings/${b.id}`)} />
      )}
    </>
  )
}

export default BookingQueuePage
