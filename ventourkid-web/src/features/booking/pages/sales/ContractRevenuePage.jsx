import { useEffect, useMemo, useState } from 'react'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import { listContractRevenue } from '../../api/bookingApi'

function formatMoney(value) {
  if (value == null) return '—'
  return Number(value).toLocaleString('vi-VN')
}

function formatDate(iso) {
  if (!iso) return '—'
  try {
    return new Date(iso).toLocaleString('vi-VN')
  } catch {
    return iso
  }
}

function kindLabel(kind) {
  if (kind === 'CLOSED_WON_CANCELLED') return 'Đã hủy · đã trừ doanh số'
  if (kind === 'CANCELLATION') return 'Thu từ hủy'
  return 'Doanh số tour'
}

export default function ContractRevenuePage() {
  const [rows, setRows] = useState([])
  const [loading, setLoading] = useState(true)

  const load = () => {
    setLoading(true)
    listContractRevenue()
      .then((data) => setRows(Array.isArray(data) ? data : []))
      .catch((error) => {
        toast.error(error?.message || 'Không tải được doanh thu hợp đồng.')
        setRows([])
      })
      .finally(() => setLoading(false))
  }

  useEffect(() => {
    load()
  }, [])

  const salesVolume = useMemo(
    () =>
      rows
        .filter((row) => row.revenueKind !== 'CLOSED_WON_CANCELLED')
        .reduce((sum, row) => sum + Number(row.confirmedTotalAmount || 0), 0),
    [rows],
  )
  const cancelledWins = useMemo(
    () => rows.filter((row) => row.revenueKind === 'CLOSED_WON_CANCELLED'),
    [rows],
  )
  const closedCount = useMemo(
    () => rows.filter((row) => row.revenueKind !== 'CLOSED_WON_CANCELLED').length,
    [rows],
  )
  const retainedRef = useMemo(
    () => cancelledWins.reduce((sum, row) => sum + Number(row.retainedAmount || 0), 0),
    [cancelledWins],
  )

  return (
    <>
      <PageHeader
        crumbs={[
          { label: 'Sales', to: '/sales/bookings' },
          { label: 'Doanh số HĐ' },
        ]}
        title="Doanh số từ hợp đồng đã ký"
        description="Doanh số Sales = giá trị HĐ đã finalize còn hiệu lực. HĐ hủy bị trừ khỏi doanh số; cột Thu giữ lại là phần công ty giữ sau hoàn (không cộng lại vào doanh số)."
        onRefresh={load}
        refreshing={loading}
      />

      <div className="mb-4 grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <Card>
          <p className="text-xs text-slate-500">Doanh số</p>
          <p className="mt-1 text-2xl font-semibold text-slate-900">{formatMoney(salesVolume)} VND</p>
        </Card>
        <Card>
          <p className="text-xs text-slate-500">Số HĐ đã chốt</p>
          <p className="mt-1 text-2xl font-semibold text-slate-900">{closedCount}</p>
        </Card>
        <Card>
          <p className="text-xs text-slate-500">HĐ đã hủy (đã trừ)</p>
          <p className="mt-1 text-2xl font-semibold text-slate-900">{cancelledWins.length}</p>
        </Card>
        <Card>
          <p className="text-xs text-slate-500">Thu giữ lại (tham chiếu)</p>
          <p className="mt-1 text-2xl font-semibold text-slate-900">{formatMoney(retainedRef)} VND</p>
        </Card>
      </div>

      <Card>
        {loading ? (
          <p className="py-8 text-center text-sm text-slate-500">Đang tải…</p>
        ) : rows.length === 0 ? (
          <p className="py-8 text-center text-sm text-slate-500">
            Chưa có doanh số — hoàn tất HĐ sau khi xác nhận số tiền để ghi nhận.
          </p>
        ) : (
          <div className="overflow-x-auto">
            <table className="min-w-full text-left text-sm">
              <thead className="border-b border-slate-200 text-xs uppercase text-slate-500">
                <tr>
                  <th className="px-3 py-2 font-medium">Loại</th>
                  <th className="px-3 py-2 font-medium">Trường</th>
                  <th className="px-3 py-2 font-medium">Ngày tour</th>
                  <th className="px-3 py-2 font-medium">Doanh số</th>
                  <th className="px-3 py-2 font-medium">Cọc / Hoàn / Giữ lại</th>
                  <th className="px-3 py-2 font-medium">Ghi nhận</th>
                  <th className="px-3 py-2 font-medium" />
                </tr>
              </thead>
              <tbody>
                {rows.map((row) => (
                  <tr key={`${row.revenueKind}-${row.contractId}`} className="border-b border-slate-100 last:border-0">
                    <td className="px-3 py-2.5">
                      <span
                        className={`rounded-full px-2 py-0.5 text-xs font-medium ${
                          row.revenueKind === 'CLOSED_WON_CANCELLED'
                            ? 'bg-amber-50 text-amber-800'
                            : 'bg-sky-50 text-sky-800'
                        }`}
                      >
                        {kindLabel(row.revenueKind)}
                      </span>
                    </td>
                    <td className="px-3 py-2.5 font-medium text-slate-900">{row.schoolName || '—'}</td>
                    <td className="px-3 py-2.5 text-slate-600">{row.desiredTourDate || '—'}</td>
                    <td className="px-3 py-2.5 text-slate-900">{formatMoney(row.confirmedTotalAmount)}</td>
                    <td className="px-3 py-2.5 text-slate-600">
                      {row.revenueKind === 'CLOSED_WON_CANCELLED'
                        ? `Hoàn ${formatMoney(row.actualRefund)} · Giữ ${formatMoney(row.retainedAmount)}`
                        : formatMoney(row.confirmedDepositAmount)}
                    </td>
                    <td className="px-3 py-2.5 text-slate-500">{formatDate(row.revenueRecognizedAt)}</td>
                    <td className="px-3 py-2.5 text-right">
                      {row.bookingId ? (
                        <Button to={`/sales/bookings/${row.bookingId}`} size="sm" variant="ghost">
                          Booking
                        </Button>
                      ) : null}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Card>
    </>
  )
}
