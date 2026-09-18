import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { toast } from 'sonner'
import { Ban, RefreshCw } from 'lucide-react'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import EmptyState from '../../../../shared/components/ui/EmptyState'
import InlineSpinner from '../../../../shared/components/ui/InlineSpinner'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import TourCancellationPanel from '../../components/TourCancellationPanel'
import { getBooking, listOpenTourCancellationRequests } from '../../api/bookingApi'

const GROUNDS_LABEL = {
  SCHOOL: 'Nhà trường hủy',
  OPERATOR_FAULT: 'Lỗi Bên B',
  FORCE_MAJEURE: 'Bất khả kháng',
}

const BAND_LABEL = {
  GTE14: '≥ 14 ngày',
  D7_13: '7–13 ngày',
  D3_6: '3–6 ngày',
  LT3: 'Dưới 3 ngày / đã qua ngày đi',
  FULL_REFUND: 'Hoàn gần như toàn bộ',
}

function money(value) {
  if (value == null || value === '') return '—'
  const n = Number(value)
  if (Number.isNaN(n)) return String(value)
  return `${n.toLocaleString('vi-VN')} ₫`
}

function formatWhen(iso) {
  if (!iso) return '—'
  try {
    return new Date(iso).toLocaleString('vi-VN')
  } catch {
    return String(iso)
  }
}

export default function TourCancellationRequestsPage() {
  const [rows, setRows] = useState([])
  const [bookingsById, setBookingsById] = useState({})
  const [loading, setLoading] = useState(true)
  const [selectedId, setSelectedId] = useState(null)

  const reload = useCallback(async () => {
    setLoading(true)
    try {
      const requests = await listOpenTourCancellationRequests()
      setRows(requests)
      const ids = [...new Set(requests.map((r) => r.bookingId).filter(Boolean))]
      const bookings = await Promise.all(
        ids.map((id) => getBooking(id).catch(() => null)),
      )
      const map = {}
      ids.forEach((id, index) => {
        if (bookings[index]) map[id] = bookings[index]
      })
      setBookingsById(map)
      setSelectedId((current) => {
        if (current && requests.some((r) => r.id === current)) return current
        return requests[0]?.id || null
      })
    } catch (error) {
      toast.error(error?.message || 'Không tải được danh sách yêu cầu hủy chuyến.')
      setRows([])
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    reload()
  }, [reload])

  const selected = rows.find((r) => r.id === selectedId) || null
  const selectedBooking = selected ? bookingsById[selected.bookingId] : null

  return (
    <>
      <PageHeader
        crumbs={[{ label: 'Quản lý tour' }, { label: 'Yêu cầu hủy chuyến' }]}
        title="Yêu cầu hủy chuyến"
        description="Danh sách yêu cầu hủy chuyến đã chốt (đã chấp nhận đề xuất / đã xác nhận) đang chờ Tour Manager duyệt hoặc thực thi."
        actions={
          <Button
            size="sm"
            variant="outline"
            icon={loading ? <InlineSpinner size={14} /> : <RefreshCw size={14} />}
            onClick={reload}
            disabled={loading}
          >
            Làm mới
          </Button>
        }
      />

      {loading ? (
        <div className="flex h-48 items-center justify-center">
          <InlineSpinner />
        </div>
      ) : rows.length === 0 ? (
        <EmptyState
          icon={Ban}
          title="Không có yêu cầu đang chờ"
          description="Khi nhà trường hoặc Sales gửi yêu cầu hủy chuyến đã chốt, chúng sẽ xuất hiện tại đây."
        />
      ) : (
        <div className="grid gap-5 xl:grid-cols-[minmax(0,22rem)_minmax(0,1fr)]">
          <Card className="h-fit p-0 overflow-hidden">
            <ul className="divide-y divide-slate-100">
              {rows.map((row) => {
                const booking = bookingsById[row.bookingId]
                const title =
                  booking?.displayName ||
                  booking?.schoolName ||
                  `Booking ${String(row.bookingId).slice(0, 8)}…`
                const active = row.id === selectedId
                return (
                  <li key={row.id}>
                    <button
                      type="button"
                      onClick={() => setSelectedId(row.id)}
                      className={`w-full px-4 py-3 text-left transition ${
                        active ? 'bg-rose-50 border-l-4 border-l-rose-500' : 'hover:bg-slate-50 border-l-4 border-l-transparent'
                      }`}
                    >
                      <p className="text-sm font-semibold text-slate-900 line-clamp-2">{title}</p>
                      <p className="mt-1 text-xs text-slate-500">
                        {GROUNDS_LABEL[row.grounds] || row.grounds} · Gợi ý hoàn {money(row.suggestedRefund)}
                      </p>
                      <p className="mt-0.5 text-xs text-slate-400">{formatWhen(row.createdAt)}</p>
                    </button>
                  </li>
                )
              })}
            </ul>
          </Card>

          <div className="space-y-4">
            {selected ? (
              <Card>
                <div className="flex flex-wrap items-start justify-between gap-3">
                  <div>
                    <p className="text-sm font-semibold text-slate-900">
                      {selectedBooking?.displayName ||
                        selectedBooking?.schoolName ||
                        'Chi tiết yêu cầu hủy'}
                    </p>
                    <p className="mt-1 text-xs text-slate-500">
                      {BAND_LABEL[selected.policyBand] || selected.policyBand}
                      {selected.daysUntilTour != null
                        ? ` · ${selected.daysUntilTour} ngày tới ngày đi`
                        : ''}
                      {selected.requestedBy ? ` · Người xin: ${selected.requestedBy}` : ''}
                      {selected.requestChannel ? ` · Kênh: ${selected.requestChannel}` : ''}
                    </p>
                    {selected.reason ? (
                      <p className="mt-2 rounded-lg bg-slate-50 px-3 py-2 text-sm text-slate-700">
                        {selected.reason}
                      </p>
                    ) : null}
                  </div>
                  {selected.bookingId ? (
                    <Button
                      size="sm"
                      variant="outline"
                      to={`/sales/bookings/${selected.bookingId}`}
                    >
                      Mở booking
                    </Button>
                  ) : null}
                </div>

                {!selectedBooking ? (
                  <p className="mt-4 text-sm text-amber-700">
                    Không tải được booking — thử làm mới hoặc mở booking thủ công.
                    {selected.bookingId ? (
                      <>
                        {' '}
                        <Link className="underline" to={`/sales/bookings/${selected.bookingId}`}>
                          {selected.bookingId}
                        </Link>
                      </>
                    ) : null}
                  </p>
                ) : (
                  <TourCancellationPanel
                    key={selected.id}
                    booking={selectedBooking}
                    mode="manager"
                    initialOpen
                    pendingRequest={selected}
                    onDone={reload}
                  />
                )}
              </Card>
            ) : null}
          </div>
        </div>
      )}
    </>
  )
}
