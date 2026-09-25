import { useEffect, useMemo, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { toast } from 'sonner'
import { CheckCircle2, Clock3, History, Inbox, UserCheck, Users } from 'lucide-react'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import DataTable from '../../../../shared/components/ui/DataTable'
import EmptyState from '../../../../shared/components/ui/EmptyState'
import FilterBar from '../../../../shared/components/ui/FilterBar'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import StatusPill from '../../../../shared/components/ui/StatusPill'
import SalesBookingMetricCard from '../../components/SalesBookingMetricCard'
import { listAssignableSalesStaff, listBookingTransferHistory, listBookings } from '../../api/bookingApi'
import { bookingStatusLabel } from '../../constants'
import { displayPersonName } from '../../../roster/constants'

const RECEIVING_STATUSES = ['PENDING']
const PROCESSING_STATUSES = ['IN_CONSULTATION', 'PROPOSAL_SENT', 'ACCEPTED']
const HISTORY_STATUSES = ['CONFIRMED', 'CANCELLED', 'COMPLETED']

function isReceiving(booking) {
  return RECEIVING_STATUSES.includes(booking.status)
}

function isProcessing(booking) {
  return PROCESSING_STATUSES.includes(booking.status)
}

function isHistory(booking) {
  return HISTORY_STATUSES.includes(booking.status)
}

function salesState(summary) {
  if (summary.processingCount > 0) return { label: 'Đang xử lý booking', tone: 'info' }
  if (summary.receivingCount > 0) return { label: 'Đang nhận booking', tone: 'warning' }
  return { label: 'Đang rảnh', tone: 'success' }
}

function stateClasses(tone, active) {
  const classes = {
    success: active ? 'border-emerald-300 bg-emerald-50' : 'border-slate-200 bg-white hover:border-emerald-200',
    warning: active ? 'border-amber-300 bg-amber-50' : 'border-slate-200 bg-white hover:border-amber-200',
    info: active ? 'border-sky-300 bg-sky-50' : 'border-slate-200 bg-white hover:border-sky-200',
  }
  return classes[tone] || classes.info
}

function assignmentLabel(type) {
  return {
    AUTO_ASSIGN: 'Tự động gán',
    SALE_DECLINE: 'Sale báo bận / từ chối',
    MANAGER_REASSIGN: 'Manager chuyển giao',
  }[type] || type
}

function bookingName(booking) {
  return booking?.displayName || booking?.schoolName || 'Booking'
}

export default function SalesWorkloadPage() {
  const navigate = useNavigate()
  const [salesStaff, setSalesStaff] = useState([])
  const [bookings, setBookings] = useState([])
  const [transferHistory, setTransferHistory] = useState([])
  const [selectedSalesId, setSelectedSalesId] = useState('')
  const [search, setSearch] = useState('')
  const [loading, setLoading] = useState(true)
  const [refreshing, setRefreshing] = useState(false)

  const fetchData = async () => {
    const [nextSales, nextBookings, nextHistory] = await Promise.all([
      listAssignableSalesStaff(),
      listBookings(),
      listBookingTransferHistory().catch(() => []),
    ])
    setSalesStaff(nextSales)
    setBookings(nextBookings)
    setTransferHistory(nextHistory)
    setSelectedSalesId((current) => current || nextSales[0]?.profileId || '')
  }

  useEffect(() => {
    fetchData()
      .catch((error) => toast.error(error?.message || 'Không tải được trạng thái sales.'))
      .finally(() => setLoading(false))
  }, [])

  const handleRefresh = async () => {
    setRefreshing(true)
    try {
      await fetchData()
    } catch (error) {
      toast.error(error?.message || 'Không tải được trạng thái sales.')
    } finally {
      setRefreshing(false)
    }
  }

  const summaries = useMemo(() => {
    return salesStaff.map((sales) => {
      const owned = bookings.filter((booking) => booking.salesStaffProfileId === sales.profileId)
      const receiving = owned.filter(isReceiving)
      const processing = owned.filter(isProcessing)
      const history = owned.filter(isHistory)
      return {
        ...sales,
        receiving,
        processing,
        history,
        activeBookings: [...receiving, ...processing].sort((a, b) => new Date(b.updatedAt) - new Date(a.updatedAt)),
        receivingCount: receiving.length,
        processingCount: processing.length,
        historyCount: history.length,
      }
    })
  }, [bookings, salesStaff])

  const filteredSummaries = useMemo(() => {
    const term = search.trim().toLowerCase()
    if (!term) return summaries
    return summaries.filter((summary) =>
      [displayPersonName(summary.fullName, summary.fullNameMasked, ''), summary.email]
        .filter(Boolean)
        .some((value) => value.toLowerCase().includes(term)),
    )
  }, [search, summaries])

  const selectedSummary = summaries.find((summary) => summary.profileId === selectedSalesId) || summaries[0]
  const selectedHistoryBookings = useMemo(() => {
    if (!selectedSummary) return []
    return [...selectedSummary.history].sort((a, b) => new Date(b.updatedAt) - new Date(a.updatedAt))
  }, [selectedSummary])

  const selectedTransfers = useMemo(() => {
    if (!selectedSummary) return []
    return transferHistory
      .filter((item) =>
        item.fromSalesProfileId === selectedSummary.profileId || item.toSalesProfileId === selectedSummary.profileId,
      )
      .slice(0, 12)
  }, [selectedSummary, transferHistory])

  const totals = useMemo(() => {
    const free = summaries.filter((summary) => summary.receivingCount === 0 && summary.processingCount === 0).length
    return {
      sales: summaries.length,
      free,
      receiving: summaries.reduce((sum, item) => sum + item.receivingCount, 0),
      processing: summaries.reduce((sum, item) => sum + item.processingCount, 0),
    }
  }, [summaries])

  const bookingColumns = [
    {
      key: 'booking',
      header: 'Booking',
      render: (booking) => (
        <div>
          <p className="font-medium text-slate-900">{bookingName(booking)}</p>
          <p className="mt-0.5 text-xs text-slate-500">{booking.id.slice(0, 8)}</p>
        </div>
      ),
    },
    {
      key: 'school',
      header: 'Trường',
      render: (booking) => booking.schoolName || '—',
    },
    {
      key: 'date',
      header: 'Ngày đi',
      render: (booking) => booking.desiredTourDate || '—',
    },
    {
      key: 'status',
      header: 'Trạng thái',
      render: (booking) => <StatusPill status={booking.status} label={bookingStatusLabel(booking.status)} />,
    },
  ]

  const historyColumns = [
    ...bookingColumns,
    {
      key: 'updated',
      header: 'Cập nhật',
      render: (booking) => (booking.updatedAt ? new Date(booking.updatedAt).toLocaleString('vi-VN') : '—'),
    },
  ]

  if (loading) {
    return (
      <div className="space-y-5">
        <div className="h-24 animate-pulse rounded-xl bg-slate-100" />
        <div className="grid gap-4 lg:grid-cols-[360px_1fr]">
          <div className="h-96 animate-pulse rounded-xl bg-slate-100" />
          <div className="h-96 animate-pulse rounded-xl bg-slate-100" />
        </div>
      </div>
    )
  }

  return (
    <>
      <PageHeader
        eyebrow="Quản lý tour"
        title="Trạng thái nhân viên sales"
        description="Theo dõi sales đang rảnh, đang nhận booking, đang xử lý booking và lịch sử chuyển giao."
        onRefresh={handleRefresh}
        refreshing={refreshing}
        actions={<Button to="/sales/bookings" variant="outline">Theo dõi booking</Button>}
      />

      <div className="mb-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <SalesBookingMetricCard icon={Users} label="Tổng sales" value={totals.sales} hint="Tài khoản sales active" />
        <SalesBookingMetricCard icon={CheckCircle2} label="Đang rảnh" value={totals.free} hint="Không có booking active" tone="success" />
        <SalesBookingMetricCard icon={Inbox} label="Đang nhận" value={totals.receiving} hint="Booking chờ tiếp nhận chưa có sales" tone="warning" />
        <SalesBookingMetricCard icon={Clock3} label="Đang xử lý" value={totals.processing} hint="Tư vấn, đề xuất, accepted" tone="info" />
      </div>

      <div className="grid gap-5 lg:grid-cols-[360px_1fr]">
        <section>
          <FilterBar
            placeholder="Tìm sales theo tên hoặc email..."
            value={search}
            onChange={setSearch}
          />
          <div className="mt-4 space-y-3">
            {filteredSummaries.length === 0 ? (
              <EmptyState icon={Users} title="Không có sales phù hợp" description="Thử đổi từ khóa tìm kiếm." />
            ) : (
              filteredSummaries.map((summary) => {
                const state = salesState(summary)
                const active = selectedSummary?.profileId === summary.profileId
                return (
                  <button
                    key={summary.profileId}
                    type="button"
                    onClick={() => setSelectedSalesId(summary.profileId)}
                    className={`w-full rounded-xl border p-4 text-left transition ${stateClasses(state.tone, active)}`}
                  >
                    <div className="flex items-start justify-between gap-3">
                      <div className="min-w-0">
                        <p className="truncate text-sm font-semibold text-slate-900">{displayPersonName(summary.fullName, summary.fullNameMasked)}</p>
                        <p className="mt-0.5 truncate text-xs text-slate-500">{summary.email || 'Chưa có email'}</p>
                      </div>
                      <span className="shrink-0 rounded-full bg-white px-2 py-1 text-[11px] font-semibold text-slate-700">
                        {state.label}
                      </span>
                    </div>
                    <div className="mt-3 grid grid-cols-3 gap-2 text-center text-xs">
                      <span className="rounded-lg bg-white/70 px-2 py-1.5 text-slate-700">
                        Nhận <b>{summary.receivingCount}</b>
                      </span>
                      <span className="rounded-lg bg-white/70 px-2 py-1.5 text-slate-700">
                        Xử lý <b>{summary.processingCount}</b>
                      </span>
                      <span className="rounded-lg bg-white/70 px-2 py-1.5 text-slate-700">
                        Lịch sử <b>{summary.historyCount}</b>
                      </span>
                    </div>
                  </button>
                )
              })
            )}
          </div>
        </section>

        <section className="space-y-5">
          {!selectedSummary ? (
            <EmptyState icon={UserCheck} title="Chưa có sales active" description="Khi có tài khoản sales active, trạng thái sẽ hiện tại đây." />
          ) : (
            <>
              <Card>
                <div className="flex flex-wrap items-start justify-between gap-3">
                  <div>
                    <p className="text-base font-semibold text-slate-900">{displayPersonName(selectedSummary.fullName, selectedSummary.fullNameMasked)}</p>
                    <p className="mt-1 text-sm text-slate-500">{selectedSummary.email || 'Chưa có email'}</p>
                  </div>
                  <span className="rounded-full bg-slate-100 px-3 py-1 text-xs font-semibold text-slate-700">
                    {salesState(selectedSummary).label}
                  </span>
                </div>
              </Card>

              <div>
                <div className="mb-3 flex items-center justify-between gap-3">
                  <div>
                    <h2 className="text-sm font-semibold text-slate-900">Booking đang phụ trách</h2>
                    <p className="mt-0.5 text-xs text-slate-500">Bao gồm booking đang nhận và đang tư vấn/xử lý.</p>
                  </div>
                </div>
                {selectedSummary.activeBookings.length === 0 ? (
                  <EmptyState icon={CheckCircle2} title="Sales đang rảnh" description="Không có booking active đang gán cho sales này." />
                ) : (
                  <DataTable
                    columns={bookingColumns}
                    rows={selectedSummary.activeBookings}
                    onRowClick={(booking) => navigate(`/sales/bookings/${booking.id}`)}
                  />
                )}
              </div>

              <div>
                <div className="mb-3">
                  <h2 className="text-sm font-semibold text-slate-900">Lịch sử xử lý</h2>
                  <p className="mt-0.5 text-xs text-slate-500">Booking đã chốt, hủy hoặc hoàn thành còn đang ghi nhận cho sales này.</p>
                </div>
                {selectedHistoryBookings.length === 0 ? (
                  <EmptyState icon={History} title="Chưa có lịch sử booking" description="Các booking đã kết thúc sẽ hiện ở đây." />
                ) : (
                  <DataTable
                    columns={historyColumns}
                    rows={selectedHistoryBookings}
                    onRowClick={(booking) => navigate(`/sales/bookings/${booking.id}`)}
                  />
                )}
              </div>

              <Card>
                <div className="mb-3">
                  <h2 className="text-sm font-semibold text-slate-900">Lịch sử chuyển giao</h2>
                  <p className="mt-0.5 text-xs text-slate-500">Các lần auto-assign, sale báo bận hoặc manager đổi sales.</p>
                </div>
                {selectedTransfers.length === 0 ? (
                  <p className="text-sm text-slate-500">Chưa có lịch sử chuyển giao cho sales này.</p>
                ) : (
                  <ol className="relative space-y-0 border-l border-slate-200 pl-5">
                    {selectedTransfers.map((item) => (
                      <li key={item.id} className="relative pb-5 last:pb-0">
                        <span className="absolute -left-[1.4rem] top-1.5 size-2.5 rounded-full bg-sky-700 ring-4 ring-white" />
                        <p className="text-sm font-medium text-slate-900">
                          {assignmentLabel(item.assignmentType)} · {item.bookingDisplayName || item.bookingId?.slice(0, 8)}
                        </p>
                        <p className="mt-0.5 text-xs text-slate-500">
                          {(item.fromSalesName || 'Chưa có sales')} → {(item.toSalesName || 'Chưa có sales')} · {new Date(item.createdAt).toLocaleString('vi-VN')}
                        </p>
                        {item.reason ? <p className="mt-1 text-xs text-slate-600">Lý do: {item.reason}</p> : null}
                      </li>
                    ))}
                  </ol>
                )}
              </Card>
            </>
          )}
        </section>
      </div>
    </>
  )
}
