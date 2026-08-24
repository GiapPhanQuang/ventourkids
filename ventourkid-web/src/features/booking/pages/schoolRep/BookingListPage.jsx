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
import { BOOKING_STATUS_OPTIONS, bookingStatusLabel } from '../../constants'

function BookingListPage() {
  const navigate = useNavigate()
  const [bookings, setBookings] = useState([])
  const [loading, setLoading] = useState(true)
  const [refreshing, setRefreshing] = useState(false)
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState('')

  const loadBookings = () =>
    listBookings()
      .then(setBookings)
      .catch((error) => toast.error(error?.message || 'Không tải được danh sách booking.'))

  useEffect(() => {
    loadBookings().finally(() => setLoading(false))
  }, [])

  const handleRefresh = async () => {
    setRefreshing(true)
    try {
      await loadBookings()
    } finally {
      setRefreshing(false)
    }
  }

  const rows = useMemo(() => {
    return bookings
      .filter((b) => {
        const matchesStatus = !statusFilter || b.status === statusFilter
        const matchesSearch =
          !search ||
          b.id.toLowerCase().includes(search.toLowerCase()) ||
          (b.displayName || '').toLowerCase().includes(search.toLowerCase()) ||
          (b.salesStaffName || '').toLowerCase().includes(search.toLowerCase())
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
          <span className="mt-0.5 flex flex-wrap items-center gap-1.5 text-xs text-neutral-400">
            <span>{b.id.slice(0, 8)}</span>
            {b.channel === 'OFFLINE' ? (
              <span className="rounded bg-amber-50 px-1.5 py-0.5 font-medium text-amber-800">
                Sales quản lý
              </span>
            ) : null}
          </span>
        </div>
      ),
    },
    { key: 'students', header: 'HS', render: (b) => b.expectedStudentCount ?? '—' },
    { key: 'teachers', header: 'GV', render: (b) => b.expectedTeacherCount ?? '—' },
    { key: 'parents', header: 'PH', render: (b) => b.expectedParentCount ?? '—' },
    { key: 'date', header: 'Ngày tham quan', render: (b) => b.desiredTourDate },
    {
      key: 'sales',
      header: 'Sales phụ trách',
      render: (b) => (
        <span className={b.salesStaffName ? 'font-medium text-neutral-800' : 'text-amber-700'}>
          {b.salesStaffName || 'Đang phân công'}
        </span>
      ),
    },
    { key: 'status', header: 'Trạng thái', render: (b) => <StatusPill status={b.status} label={bookingStatusLabel(b.status)} /> },
  ]

  if (loading) return null

  return (
    <>
      <PageHeader
        eyebrow="Đặt chuyến tham quan"
        title="Danh sách booking"
        description="Yêu cầu do trường tạo trên hệ thống. Booking do Sales quản lý (OFFLINE) vẫn hiện để xem — không phản hồi đề xuất / hủy trên portal."
        onRefresh={handleRefresh}
        refreshing={refreshing}
        actions={
          <Button icon={<Plus size={15} />} onClick={() => navigate('/school-rep/bookings/new')}>
            Tạo yêu cầu mới
          </Button>
        }
      />
      <FilterBar placeholder="Tìm theo tên booking, mã hoặc sales phụ trách..." value={search} onChange={setSearch}>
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
