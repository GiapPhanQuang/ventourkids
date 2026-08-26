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

  const totalRevenue = useMemo(
    () => rows.reduce((sum, row) => sum + Number(row.confirmedTotalAmount || 0), 0),
    [rows],
  )

  return (
    <>
      <PageHeader
        crumbs={[
          { label: 'Sales', to: '/sales/bookings' },
          { label: 'Doanh thu HĐ' },
        ]}
        title="Doanh thu từ hợp đồng đã ký"
        description="Tổng giá trị HĐ bạn đã finalize. Ghi nhận khi xác nhận số tiền rồi hoàn tất hợp đồng — không phải cổng thanh toán, không gồm HĐ của sale khác."
        onRefresh={load}
        refreshing={loading}
      />

      <div className="mb-4 grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
        <Card>
          <p className="text-xs text-slate-500">Tổng doanh thu đã ghi nhận</p>
          <p className="mt-1 text-2xl font-semibold text-slate-900">{formatMoney(totalRevenue)} VND</p>
        </Card>
        <Card>
          <p className="text-xs text-slate-500">Số hợp đồng</p>
          <p className="mt-1 text-2xl font-semibold text-slate-900">{rows.length}</p>
        </Card>
      </div>

      <Card>
        {loading ? (
          <p className="py-8 text-center text-sm text-slate-500">Đang tải…</p>
        ) : rows.length === 0 ? (
          <p className="py-8 text-center text-sm text-slate-500">
            Chưa có doanh thu — hoàn tất HĐ sau khi xác nhận số tiền để ghi nhận.
          </p>
        ) : (
          <div className="overflow-x-auto">
            <table className="min-w-full text-left text-sm">
              <thead className="border-b border-slate-200 text-xs uppercase text-slate-500">
                <tr>
                  <th className="px-3 py-2 font-medium">Trường</th>
                  <th className="px-3 py-2 font-medium">Ngày tour</th>
                  <th className="px-3 py-2 font-medium">Tổng HĐ</th>
                  <th className="px-3 py-2 font-medium">Cọc</th>
                  <th className="px-3 py-2 font-medium">Ghi nhận</th>
                  <th className="px-3 py-2 font-medium" />
                </tr>
              </thead>
              <tbody>
                {rows.map((row) => (
                  <tr key={row.contractId} className="border-b border-slate-100 last:border-0">
                    <td className="px-3 py-2.5 font-medium text-slate-900">{row.schoolName || '—'}</td>
                    <td className="px-3 py-2.5 text-slate-600">{row.desiredTourDate || '—'}</td>
                    <td className="px-3 py-2.5 text-slate-900">{formatMoney(row.confirmedTotalAmount)}</td>
                    <td className="px-3 py-2.5 text-slate-600">{formatMoney(row.confirmedDepositAmount)}</td>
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
