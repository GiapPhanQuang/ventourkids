import { useEffect, useMemo, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { toast } from 'sonner'
import {
  CheckCircle2,
  ClipboardList,
  FileText,
  Inbox,
  MessageSquare,
  Plus,
} from 'lucide-react'

import Button from '../../../../shared/components/ui/Button'
import DataTable from '../../../../shared/components/ui/DataTable'
import EmptyState from '../../../../shared/components/ui/EmptyState'
import FilterBar, { FilterSelect } from '../../../../shared/components/ui/FilterBar'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import StatusPill from '../../../../shared/components/ui/StatusPill'
import SalesBookingMetricCard from '../../components/SalesBookingMetricCard'
import { SalesBookingPageSkeleton, SalesBookingTableSkeleton } from '../../components/SalesBookingSkeleton'
import { listBookings } from '../../api/bookingApi'
import { BOOKING_STATUS_LABELS, BOOKING_STATUS_OPTIONS } from '../../constants'

const STATUS_FILTER_OPTIONS = BOOKING_STATUS_OPTIONS.map((status) => ({
  value: status,
  label: BOOKING_STATUS_LABELS[status] || status,
}))

const METRIC_FILTERS = {
  all: null,
  pending: ['PENDING'],
  consulting: ['IN_CONSULTATION', 'PROPOSAL_SENT'],
  closing: ['ACCEPTED', 'CONFIRMED'],
}

function BookingQueuePage() {
  const navigate = useNavigate()
  const [bookings, setBookings] = useState([])
  const [loading, setLoading] = useState(true)
  const [refreshing, setRefreshing] = useState(false)
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState('')
  const [metricKey, setMetricKey] = useState('all')

  const fetchBookings = () =>
    listBookings()
      .then(setBookings)
      .catch((error) => toast.error(error?.message || 'Không tải được danh sách booking.'))

  useEffect(() => {
    fetchBookings().finally(() => setLoading(false))
  }, [])

  const handleRefresh = async () => {
    setRefreshing(true)
    try {
      await fetchBookings()
    } finally {
      setRefreshing(false)
    }
  }

  const counts = useMemo(() => {
    const pending = bookings.filter((b) => b.status === 'PENDING').length
    const consulting = bookings.filter((b) => b.status === 'IN_CONSULTATION' || b.status === 'PROPOSAL_SENT').length
    const closing = bookings.filter((b) => b.status === 'ACCEPTED' || b.status === 'CONFIRMED').length
    return { all: bookings.length, pending, consulting, closing }
  }, [bookings])

  const rows = useMemo(() => {
    const metricStatuses = METRIC_FILTERS[metricKey]
    return bookings
      .filter((b) => {
        const matchesMetric = !metricStatuses || metricStatuses.includes(b.status)
        const matchesStatus = !statusFilter || b.status === statusFilter
        const matchesSearch =
          !search ||
          b.id.toLowerCase().includes(search.toLowerCase()) ||
          (b.displayName || '').toLowerCase().includes(search.toLowerCase()) ||
          (b.schoolName || '').toLowerCase().includes(search.toLowerCase())
        return matchesMetric && matchesStatus && matchesSearch
      })
      .sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt))
  }, [bookings, statusFilter, search, metricKey])

  const handleMetricClick = (key) => {
    setMetricKey((prev) => (prev === key ? 'all' : key))
    if (key !== 'all') setStatusFilter('')
  }

  const columns = [
    {
      key: 'name',
      header: 'Booking',
      render: (b) => (
        <div>
          <div className="flex flex-wrap items-center gap-2">
            <span className="font-medium text-slate-900">{b.displayName || b.schoolName || 'Chưa có tên'}</span>
            {b.channel === 'OFFLINE' ? (
              <span className="inline-flex rounded-full bg-amber-50 px-2 py-0.5 text-[11px] font-medium text-amber-700">
                Offline
              </span>
            ) : null}
          </div>
          <span className="mt-0.5 block text-xs text-slate-400">
            {b.schoolName && b.displayName ? `${b.schoolName} · ` : ''}
            {b.id.slice(0, 8)}
          </span>
          {b.desiredTourDate ? (
            <p className="mt-0.5 text-xs text-slate-500 sm:hidden">{b.desiredTourDate}</p>
          ) : null}
        </div>
      ),
    },
    {
      key: 'students',
      header: 'Số HS',
      render: (b) => (
        <span className="tabular-nums font-medium text-slate-800">{b.expectedStudentCount ?? '—'}</span>
      ),
    },
    {
      key: 'date',
      header: 'Ngày tham quan',
      render: (b) => <span className="text-slate-700">{b.desiredTourDate || '—'}</span>,
    },
    {
      key: 'status',
      header: 'Trạng thái',
      render: (b) => <StatusPill status={b.status} label={BOOKING_STATUS_LABELS[b.status]} />,
    },
  ]

  if (loading) return <SalesBookingPageSkeleton />

  return (
    <>
      <PageHeader
        eyebrow="Nhân viên kinh doanh"
        title="Danh sách booking"
        description="Theo dõi và xử lý các booking được phân cho bạn — từ tiếp nhận đến xác nhận chuyến."
        onRefresh={handleRefresh}
        refreshing={refreshing}
        actions={
          <Button icon={<Plus size={15} />} onClick={() => navigate('/sales/bookings/new')}>
            Tạo booking offline
          </Button>
        }
      />

      <div className="mb-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <SalesBookingMetricCard
          icon={ClipboardList}
          label="Tất cả"
          value={counts.all}
          hint="Booking đang phụ trách"
          tone="neutral"
          active={metricKey === 'all'}
          onClick={() => handleMetricClick('all')}
        />
        <SalesBookingMetricCard
          icon={Inbox}
          label="Chờ tiếp nhận"
          value={counts.pending}
          hint="Cần nhận xử lý"
          tone={counts.pending > 0 ? 'warning' : 'neutral'}
          active={metricKey === 'pending'}
          onClick={() => handleMetricClick('pending')}
        />
        <SalesBookingMetricCard
          icon={MessageSquare}
          label="Đang tư vấn / đề xuất"
          value={counts.consulting}
          hint="Đang tư vấn hoặc đã gửi đề xuất"
          tone={counts.consulting > 0 ? 'info' : 'neutral'}
          active={metricKey === 'consulting'}
          onClick={() => handleMetricClick('consulting')}
        />
        <SalesBookingMetricCard
          icon={CheckCircle2}
          label="Sắp / đã chốt"
          value={counts.closing}
          hint="Trường chấp nhận hoặc đã xác nhận"
          tone={counts.closing > 0 ? 'success' : 'neutral'}
          active={metricKey === 'closing'}
          onClick={() => handleMetricClick('closing')}
        />
      </div>

      <FilterBar
        placeholder="Tìm theo tên booking, trường hoặc mã..."
        value={search}
        onChange={setSearch}
      >
        <FilterSelect
          label="Tất cả trạng thái"
          options={STATUS_FILTER_OPTIONS}
          value={statusFilter}
          onChange={(v) => {
            setStatusFilter(v)
            if (v) setMetricKey('all')
          }}
        />
      </FilterBar>

      {refreshing ? (
        <SalesBookingTableSkeleton rows={4} />
      ) : rows.length === 0 ? (
        <EmptyState
          icon={metricKey === 'pending' ? Inbox : FileText}
          title={search || statusFilter || metricKey !== 'all' ? 'Không tìm thấy booking phù hợp' : 'Chưa có booking nào'}
          description={
            search || statusFilter || metricKey !== 'all'
              ? 'Thử từ khoá khác, đổi bộ lọc hoặc bấm metric “Tất cả”.'
              : 'Các booking được phân cho bạn sẽ hiện ở đây. Có thể tạo booking offline cho trường chưa dùng hệ thống.'
          }
          action={
            !search && !statusFilter && metricKey === 'all' ? (
              <Button icon={<Plus size={15} />} onClick={() => navigate('/sales/bookings/new')}>
                Tạo booking offline
              </Button>
            ) : null
          }
        />
      ) : (
        <DataTable columns={columns} rows={rows} onRowClick={(b) => navigate(`/sales/bookings/${b.id}`)} />
      )}
    </>
  )
}

export default BookingQueuePage
