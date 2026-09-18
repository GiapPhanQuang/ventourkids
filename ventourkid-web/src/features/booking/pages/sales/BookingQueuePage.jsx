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

import { getUserRole, ROLE_LABELS, USER_ROLES } from '../../../auth/accessControl'
import { useAuthStore } from '../../../auth/store/authStore'
import Button from '../../../../shared/components/ui/Button'
import DataTable from '../../../../shared/components/ui/DataTable'
import EmptyState from '../../../../shared/components/ui/EmptyState'
import FilterBar, { FilterSelect } from '../../../../shared/components/ui/FilterBar'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import StatusPill from '../../../../shared/components/ui/StatusPill'
import SalesBookingMetricCard from '../../components/SalesBookingMetricCard'
import AssignSalesDialog from '../../components/AssignSalesDialog'
import { SalesBookingPageSkeleton, SalesBookingTableSkeleton } from '../../components/SalesBookingSkeleton'
import { claimBooking, listBookings } from '../../api/bookingApi'
import { BOOKING_STATUS_LABELS, BOOKING_STATUS_OPTIONS } from '../../constants'

const STATUS_FILTER_OPTIONS = BOOKING_STATUS_OPTIONS

const METRIC_FILTERS = {
  all: null,
  queue: null,
  consulting: ['IN_CONSULTATION', 'PROPOSAL_SENT'],
  closing: ['ACCEPTED', 'CONFIRMED'],
}

const UNASSIGNED_OPERATOR = '__unassigned__'

function isUnclaimed(booking) {
  return !booking.salesStaffProfileId && booking.status === 'PENDING'
}

function matchesSearch(booking, search) {
  if (!search) return true
  const term = search.toLowerCase()
  return (
    booking.id.toLowerCase().includes(term) ||
    (booking.displayName || '').toLowerCase().includes(term) ||
    (booking.schoolName || '').toLowerCase().includes(term) ||
    (booking.salesStaffName || '').toLowerCase().includes(term) ||
    (booking.operatorStaffName || '').toLowerCase().includes(term)
  )
}

function BookingNameCell({ booking }) {
  return (
    <div>
      <div className="flex flex-wrap items-center gap-2">
        <span className="font-medium text-slate-900">{booking.displayName || booking.schoolName || 'Chưa có tên'}</span>
        {booking.channel === 'OFFLINE' ? (
          <span className="inline-flex rounded-full bg-amber-50 px-2 py-0.5 text-[11px] font-medium text-amber-700">
            Offline
          </span>
        ) : null}
      </div>
      <span className="mt-0.5 block text-xs text-slate-400">
        {booking.schoolName && booking.displayName ? `${booking.schoolName} · ` : ''}
        {booking.id.slice(0, 8)}
      </span>
      {booking.desiredTourDate ? (
        <p className="mt-0.5 text-xs text-slate-500 sm:hidden">{booking.desiredTourDate}</p>
      ) : null}
    </div>
  )
}

function SalesOwnerCell({ booking }) {
  if (!booking.salesStaffProfileId) {
    return <span className="text-amber-700">Chưa nhận</span>
  }
  return <span className="font-medium text-slate-800">{booking.salesStaffName || 'Sales'}</span>
}

const OPERATOR_ASSIGNABLE_STATUSES = ['CONFIRMED', 'ONGOING']
const TERMINAL_PLAN_STATUSES = ['COMPLETED', 'CANCELLED']
const TERMINAL_BOOKING_STATUSES = ['COMPLETED', 'CANCELLED']

function isTerminalPlan(booking) {
  // Cancelled bookings often have no plan — still lock sales/operator reassignment.
  return TERMINAL_PLAN_STATUSES.includes(booking?.operationPlanStatus)
    || TERMINAL_BOOKING_STATUSES.includes(booking?.status)
}

function canAssignOperatorToBooking(booking) {
  return OPERATOR_ASSIGNABLE_STATUSES.includes(booking.status)
    && !booking.operatorStaffProfileId
    && !isTerminalPlan(booking)
}

function canReassignOperatorToBooking(booking) {
  return Boolean(
    booking.operationPlanId
    && booking.operatorStaffProfileId
    && !isTerminalPlan(booking),
  )
}

function OperatorOwnerCell({ booking }) {
  if (booking.operatorStaffProfileId) {
    return <span className="font-medium text-slate-800">{booking.operatorStaffName || 'Operator'}</span>
  }
  if (!booking.operationPlanId) {
    return <span className="text-slate-400">Chưa có kế hoạch</span>
  }
  return <span className="text-slate-400">Chưa nhận</span>
}

function needsAssign(booking, allowReassignSales = false) {
  const canReassign = allowReassignSales && booking.salesStaffProfileId && !isTerminalPlan(booking)
  const canReassignOperator = allowReassignSales && canReassignOperatorToBooking(booking)
  return isUnclaimed(booking)
    || canAssignOperatorToBooking(booking)
    || canReassign
    || canReassignOperator
}

function assignActionLabel(booking, allowReassignSales) {
  const canReassignSales = allowReassignSales && booking.salesStaffProfileId && !isTerminalPlan(booking)
  const canReassignOperator = allowReassignSales && canReassignOperatorToBooking(booking)
  const canAssignOperator = canAssignOperatorToBooking(booking)
  if (canReassignSales && canReassignOperator) return 'Đổi'
  if (canReassignOperator && !canAssignOperator) return 'Đổi VH'
  if (booking.salesStaffProfileId && canAssignOperator) return 'Gán VH'
  if (canReassignSales) return 'Đổi sale'
  return 'Gán'
}

function BookingQueuePage() {
  const navigate = useNavigate()
  const user = useAuthStore((state) => state.user)
  const isSalesActor = getUserRole(user) === USER_ROLES.SALES_STAFF
  const canAssignSales = [USER_ROLES.TOUR_MANAGER, USER_ROLES.ADMIN].includes(getUserRole(user))
  const roleLabel = ROLE_LABELS[getUserRole(user)] || 'Nhân viên'

  const [bookings, setBookings] = useState([])
  const [loading, setLoading] = useState(true)
  const [refreshing, setRefreshing] = useState(false)
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState('')
  const [salesFilter, setSalesFilter] = useState('')
  const [operatorFilter, setOperatorFilter] = useState('')
  const [metricKey, setMetricKey] = useState('all')
  const [claimingId, setClaimingId] = useState(null)
  const [assignTarget, setAssignTarget] = useState(null)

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

  const unclaimed = useMemo(
    () => bookings.filter(isUnclaimed).sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt)),
    [bookings],
  )
  const assigned = useMemo(() => bookings.filter((booking) => !isUnclaimed(booking)), [bookings])

  const counts = useMemo(() => {
    const pool = isSalesActor ? assigned : bookings
    const consulting = pool.filter((b) => b.status === 'IN_CONSULTATION' || b.status === 'PROPOSAL_SENT').length
    const closing = pool.filter((b) => b.status === 'ACCEPTED' || b.status === 'CONFIRMED').length
    return {
      all: isSalesActor ? assigned.length : bookings.length,
      queue: unclaimed.length,
      consulting,
      closing,
    }
  }, [assigned, bookings, isSalesActor, unclaimed])

  const salesFilterOptions = useMemo(() => {
    const names = new Map()
    bookings.forEach((booking) => {
      if (booking.salesStaffProfileId) {
        names.set(booking.salesStaffProfileId, booking.salesStaffName || 'Sales')
      }
    })
    return [...names.entries()]
      .map(([value, label]) => ({ value, label }))
      .sort((a, b) => a.label.localeCompare(b.label, 'vi'))
  }, [bookings])

  const operatorFilterOptions = useMemo(() => {
    const names = new Map()
    let hasUnassigned = false
    bookings.forEach((booking) => {
      if (booking.operatorStaffProfileId) {
        names.set(booking.operatorStaffProfileId, booking.operatorStaffName || 'Operator')
      } else {
        hasUnassigned = true
      }
    })
    const options = [...names.entries()]
      .map(([value, label]) => ({ value, label }))
      .sort((a, b) => a.label.localeCompare(b.label, 'vi'))
    if (hasUnassigned) {
      options.unshift({ value: UNASSIGNED_OPERATOR, label: 'Chưa nhận' })
    }
    return options
  }, [bookings])

  const queueRows = useMemo(
    () => unclaimed.filter((booking) => matchesSearch(booking, search)),
    [unclaimed, search],
  )

  const assignedRows = useMemo(() => {
    const metricStatuses = METRIC_FILTERS[metricKey]
    const source = isSalesActor ? assigned : bookings
    return source
      .filter((b) => {
        if (metricKey === 'queue' && !isUnclaimed(b)) return false
        const matchesMetric = !metricStatuses || metricStatuses.includes(b.status)
        const matchesStatus = !statusFilter || b.status === statusFilter
        const matchesSales = !salesFilter || b.salesStaffProfileId === salesFilter
        const matchesOperator =
          !operatorFilter ||
          (operatorFilter === UNASSIGNED_OPERATOR
            ? !b.operatorStaffProfileId
            : b.operatorStaffProfileId === operatorFilter)
        return matchesMetric && matchesStatus && matchesSales && matchesOperator && matchesSearch(b, search)
      })
      .sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt))
  }, [assigned, bookings, isSalesActor, metricKey, operatorFilter, salesFilter, search, statusFilter])

  const handleMetricClick = (key) => {
    setMetricKey((prev) => (prev === key ? 'all' : key))
    if (key !== 'all') {
      setStatusFilter('')
      if (key === 'queue') setSalesFilter('')
    }
  }

  const handleClaim = async (bookingId) => {
    setClaimingId(bookingId)
    try {
      await claimBooking(bookingId)
      toast.success('Đã nhận booking.')
      navigate(`/sales/bookings/${bookingId}`)
    } catch (error) {
      if (error?.code === 'BKG_ALREADY_CLAIMED' || error?.details?.code === 'BKG_ALREADY_CLAIMED') {
        toast.error('Booking đã có người nhận.')
        await fetchBookings()
      } else {
        toast.error(error?.message || 'Không nhận được booking.')
      }
    } finally {
      setClaimingId(null)
    }
  }

  const baseColumns = [
    {
      key: 'name',
      header: 'Booking',
      render: (b) => <BookingNameCell booking={b} />,
    },
    {
      key: 'students',
      header: 'HS',
      render: (b) => (
        <span className="tabular-nums font-medium text-slate-800">{b.expectedStudentCount ?? '—'}</span>
      ),
    },
    {
      key: 'teachers',
      header: 'GV',
      render: (b) => (
        <span className="tabular-nums font-medium text-slate-800">{b.expectedTeacherCount ?? '—'}</span>
      ),
    },
    {
      key: 'parents',
      header: 'PH',
      render: (b) => (
        <span className="tabular-nums font-medium text-slate-800">{b.expectedParentCount ?? '—'}</span>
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

  const salesOwnerColumn = {
    key: 'sales',
    header: 'Nhân viên sale',
    render: (b) => <SalesOwnerCell booking={b} />,
  }

  const operatorOwnerColumn = {
    key: 'operator',
    header: 'Nhân viên vận hành',
    render: (b) => <OperatorOwnerCell booking={b} />,
  }

  const assignColumn = {
    key: 'action',
    header: 'Gán',
    render: (b) =>
      needsAssign(b, canAssignSales) ? (
        <Button
          size="sm"
          variant="outline"
          className="min-w-[5.5rem] whitespace-nowrap"
          onClick={(event) => {
            event.stopPropagation()
            setAssignTarget(b)
          }}
        >
          {assignActionLabel(b, canAssignSales)}
        </Button>
      ) : null,
  }

  const assignedColumns = isSalesActor
    ? baseColumns
    : [...baseColumns, salesOwnerColumn, operatorOwnerColumn, ...(canAssignSales ? [assignColumn] : [])]

  const queueColumns = isSalesActor
    ? [
        ...baseColumns,
        {
          key: 'action',
          header: '',
          render: (b) => (
            <Button
              size="sm"
              disabled={claimingId === b.id}
              onClick={(event) => {
                event.stopPropagation()
                handleClaim(b.id)
              }}
            >
              {claimingId === b.id ? 'Đang nhận…' : 'Nhận'}
            </Button>
          ),
        },
      ]
    : [...baseColumns, salesOwnerColumn, operatorOwnerColumn, ...(canAssignSales ? [assignColumn] : [])]

  const showQueue = isSalesActor && (metricKey === 'all' || metricKey === 'queue')
  const showAssigned = isSalesActor ? metricKey !== 'queue' : true
  const showStatusFilter = isSalesActor ? showAssigned : true

  if (loading) return <SalesBookingPageSkeleton />

  return (
    <>
      <PageHeader
        eyebrow={isSalesActor ? 'Nhân viên kinh doanh' : roleLabel}
        title={isSalesActor ? 'Danh sách booking' : 'Theo dõi booking'}
        description={
          isSalesActor
            ? 'Nhận yêu cầu từ trường trên hàng đợi chung, rồi xử lý các booking đã nhận — từ đề xuất đến xác nhận chuyến.'
            : 'Xem toàn bộ booking, gán nhân viên sale/vận hành, và theo dõi ai đang phụ trách từng booking.'
        }
        onRefresh={handleRefresh}
        refreshing={refreshing}
        actions={
          isSalesActor ? (
            <Button icon={<Plus size={15} />} onClick={() => navigate('/sales/bookings/new')}>
              Tạo booking offline
            </Button>
          ) : null
        }
      />

      <div className="mb-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <SalesBookingMetricCard
          icon={Inbox}
          label="Yêu cầu chờ nhận"
          value={counts.queue}
          hint={isSalesActor ? 'Trường gửi — sale nào cũng nhận được' : 'Chưa có sales nhận'}
          tone={counts.queue > 0 ? 'warning' : 'neutral'}
          active={metricKey === 'queue'}
          onClick={() => handleMetricClick('queue')}
        />
        <SalesBookingMetricCard
          icon={ClipboardList}
          label={isSalesActor ? 'Của tôi' : 'Tất cả'}
          value={counts.all}
          hint={isSalesActor ? 'Booking đã nhận hoặc tự tạo' : 'Mọi booking trên hệ thống'}
          tone="neutral"
          active={metricKey === 'all'}
          onClick={() => handleMetricClick('all')}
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
        placeholder={
          isSalesActor
            ? 'Tìm theo tên booking, trường hoặc mã...'
            : 'Tìm theo tên booking, trường, mã, nhân viên sale hoặc vận hành...'
        }
        value={search}
        onChange={setSearch}
      >
        {showStatusFilter ? (
          <FilterSelect
            label="Tất cả trạng thái"
            options={STATUS_FILTER_OPTIONS}
            value={statusFilter}
            onChange={(v) => {
              setStatusFilter(v)
              if (v) setMetricKey('all')
            }}
          />
        ) : null}
        {!isSalesActor ? (
          <>
            <FilterSelect
              label="Tất cả nhân viên sale"
              options={salesFilterOptions}
              value={salesFilter}
              onChange={(v) => {
                setSalesFilter(v)
                if (v && metricKey === 'queue') setMetricKey('all')
              }}
            />
            <FilterSelect
              label="Tất cả nhân viên vận hành"
              options={operatorFilterOptions}
              value={operatorFilter}
              onChange={(v) => {
                setOperatorFilter(v)
                if (v && metricKey === 'queue') setMetricKey('all')
              }}
            />
          </>
        ) : null}
      </FilterBar>

      {refreshing ? (
        <SalesBookingTableSkeleton rows={4} />
      ) : (
        <div className="space-y-8">
          {showQueue ? (
            <section>
              <div className="mb-3">
                <h2 className="text-sm font-semibold text-slate-900">Yêu cầu chờ nhận</h2>
                <p className="mt-0.5 text-xs text-slate-500">
                  Booking trường vừa gửi, chưa có sales phụ trách. Ai nhận trước sẽ xử lý.
                </p>
              </div>
              {queueRows.length === 0 ? (
                <EmptyState
                  icon={Inbox}
                  title={search ? 'Không tìm thấy yêu cầu phù hợp' : 'Không có yêu cầu chờ nhận'}
                  description={
                    search
                      ? 'Thử từ khoá khác hoặc xoá ô tìm kiếm.'
                      : 'Khi nhà trường gửi booking mới, yêu cầu sẽ hiện ở đây để mọi sales nhận.'
                  }
                />
              ) : (
                <DataTable
                  columns={queueColumns}
                  rows={queueRows}
                  onRowClick={(b) => navigate(`/sales/bookings/${b.id}`)}
                />
              )}
            </section>
          ) : null}

          {showAssigned ? (
            <section>
              {isSalesActor && showQueue ? (
                <div className="mb-3">
                  <h2 className="text-sm font-semibold text-slate-900">Booking của tôi</h2>
                  <p className="mt-0.5 text-xs text-slate-500">Các booking bạn đã nhận hoặc tự tạo.</p>
                </div>
              ) : !isSalesActor ? (
                <div className="mb-3">
                  <h2 className="text-sm font-semibold text-slate-900">
                    {metricKey === 'queue' ? 'Yêu cầu chờ nhận' : 'Danh sách booking'}
                  </h2>
                  <p className="mt-0.5 text-xs text-slate-500">
                    {metricKey === 'queue'
                      ? 'Chưa có nhân viên kinh doanh nhận. Bấm Gán để giao cho một sales, hoặc chờ họ tự nhận.'
                      : 'Cột Nhân viên sale và Nhân viên vận hành cho biết ai đang phụ trách từng booking.'}
                  </p>
                </div>
              ) : null}
              {assignedRows.length === 0 ? (
                <EmptyState
                  icon={metricKey === 'consulting' || metricKey === 'closing' ? FileText : ClipboardList}
                  title={
                    search || statusFilter || salesFilter || operatorFilter || metricKey !== 'all'
                      ? 'Không tìm thấy booking phù hợp'
                      : isSalesActor
                        ? 'Chưa có booking nào'
                        : 'Chưa có booking trên hệ thống'
                  }
                  description={
                    search || statusFilter || salesFilter || operatorFilter || metricKey !== 'all'
                      ? `Thử từ khoá khác, đổi bộ lọc hoặc bấm metric “${isSalesActor ? 'Của tôi' : 'Tất cả'}”.`
                      : isSalesActor
                        ? 'Nhận một yêu cầu ở bảng trên, hoặc tạo booking offline cho trường chưa dùng hệ thống.'
                        : 'Khi nhà trường gửi yêu cầu hoặc sales tạo booking, danh sách sẽ hiện ở đây.'
                  }
                  action={
                    isSalesActor && !search && !statusFilter && metricKey === 'all' ? (
                      <Button icon={<Plus size={15} />} onClick={() => navigate('/sales/bookings/new')}>
                        Tạo booking offline
                      </Button>
                    ) : null
                  }
                />
              ) : (
                <DataTable
                  columns={assignedColumns}
                  rows={assignedRows}
                  onRowClick={(b) => navigate(`/sales/bookings/${b.id}`)}
                />
              )}
            </section>
          ) : null}
        </div>
      )}

      <AssignSalesDialog
        open={Boolean(assignTarget)}
        booking={assignTarget}
        onClose={() => setAssignTarget(null)}
        onAssigned={fetchBookings}
        allowReassignSales={canAssignSales}
        allowReassignOperator={canAssignSales}
      />
    </>
  )
}

export default BookingQueuePage
