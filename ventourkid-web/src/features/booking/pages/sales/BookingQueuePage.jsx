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
    return bookings.filter((b) => {
      const matchesStatus = !statusFilter || b.status === statusFilter
      const matchesSearch = !search || b.id.toLowerCase().includes(search.toLowerCase())
      return matchesStatus && matchesSearch
    })
  }, [bookings, statusFilter, search])

  const columns = [
    { key: 'id', header: 'Mã booking', render: (b) => <span className="font-medium text-neutral-900">{b.id}</span> },
    { key: 'students', header: 'Số HS', render: (b) => b.expectedStudentCount },
    { key: 'date', header: 'Ngày tour', render: (b) => b.desiredTourDate },
    { key: 'status', header: 'Trạng thái', render: (b) => <StatusPill status={b.status} /> },
  ]

  if (loading) return null

  return (
    <>
      <PageHeader
        eyebrow="Sales Staff"
        title="Booking Queue"
        description="Danh sách yêu cầu đặt tour được phân công cho bạn."
      />
      <FilterBar placeholder="Tìm theo mã booking..." value={search} onChange={setSearch}>
        <FilterSelect label="Trạng thái" options={BOOKING_STATUS_OPTIONS} value={statusFilter} onChange={setStatusFilter} />
      </FilterBar>
      {rows.length === 0 ? (
        <EmptyState icon={Inbox} title="Chưa có booking nào" description="Booking được assign cho bạn sẽ hiện ở đây." />
      ) : (
        <DataTable columns={columns} rows={rows} onRowClick={(b) => navigate(`/sales/bookings/${b.id}`)} />
      )}
    </>
  )
}

export default BookingQueuePage
