import { useEffect, useMemo, useState } from 'react'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import { hasAnyPermission, PERMISSIONS } from '../../auth/accessControl'
import { useAuthStore } from '../../auth/store/authStore'
import { getTourSettlement, saveTourSettlement, downloadSettlementAppendix } from '../api/tourSettlementApi'
import { ActualHeadcountEvidence } from './ActualHeadcountEvidence'
import { OP_PLAN_UI } from './opPlanUi'

function money(value) {
  if (value == null || value === '') return '—'
  return `${Number(value).toLocaleString('vi-VN')} đ`
}

function count(value) {
  return value == null ? '—' : String(value)
}

const OUTCOME_LABEL = {
  PENDING: 'Chưa chốt',
  NO_ADJUSTMENT: 'Không phụ lục — giữ số hợp đồng',
  APPENDIX_INCREASE: 'Phụ lục / công nợ tăng (thu thêm)',
  APPENDIX_DECREASE: 'Phụ lục giảm / hoàn (ít hơn HĐ)',
}

export default function HeadcountSettlementCard({ planId, plan }) {
  const user = useAuthStore((s) => s.user)
  const canEdit = hasAnyPermission(user, [
    PERMISSIONS.OPERATIONPLAN_MANAGE,
    PERMISSIONS.OPERATIONPLAN_APPROVE,
    PERMISSIONS.BOOKING_MANAGE,
  ])
  const [data, setData] = useState(null)
  const [loading, setLoading] = useState(true)
  const [busy, setBusy] = useState(false)
  const [students, setStudents] = useState('')
  const [teachers, setTeachers] = useState('')
  const [parents, setParents] = useState('')
  const [note, setNote] = useState('')

  const load = async () => {
    const next = await getTourSettlement(planId)
    setData(next)
    setStudents(String(next.billed?.students ?? ''))
    setTeachers(String(next.billed?.teachers ?? ''))
    setParents(String(next.billed?.parents ?? ''))
    setNote(next.note || '')
  }

  useEffect(() => {
    if (!planId) return
    setLoading(true)
    load()
      .catch((error) => toast.error(error?.message || 'Không tải được bảng quyết toán.'))
      .finally(() => setLoading(false))
  }, [planId])

  const confirmed = data?.status === 'CONFIRMED'
  const previewTotal = useMemo(() => {
    const priceHs = Number(data?.contracted?.pricePerStudent || 0)
    const priceGv = Number(data?.contracted?.pricePerTeacher || 0)
    const pricePh = Number(data?.contracted?.pricePerParent || 0)
    return Number(students || 0) * priceHs
      + Number(teachers || 0) * priceGv
      + Number(parents || 0) * pricePh
  }, [data, students, teachers, parents])

  if (!planId) return null
  if (loading) {
    return (
      <Card className={`${OP_PLAN_UI.surface} p-4`}>
        <p className="text-sm text-slate-500">Đang tải bảng quyết toán sĩ số…</p>
      </Card>
    )
  }
  if (!data) return null

  const apply = async (payload, successMsg) => {
    setBusy(true)
    try {
      const next = await saveTourSettlement(planId, payload)
      setData(next)
      setStudents(String(next.billed?.students ?? ''))
      setTeachers(String(next.billed?.teachers ?? ''))
      setParents(String(next.billed?.parents ?? ''))
      setNote(next.note || '')
      toast.success(successMsg)
      return next
    } catch (error) {
      toast.error(error?.message || 'Không lưu được quyết toán.')
      return null
    } finally {
      setBusy(false)
    }
  }

  const downloadAppendix = async (successMsg) => {
    setBusy(true)
    try {
      await downloadSettlementAppendix(planId)
      toast.success(successMsg)
    } catch (error) {
      toast.error(error?.message || 'Không tải được phụ lục Word.')
    } finally {
      setBusy(false)
    }
  }

  const billedPayload = (confirm) => ({
    billedStudents: Number(students || 0),
    billedTeachers: Number(teachers || 0),
    billedParents: Number(parents || 0),
    note,
    confirm,
  })

  return (
    <Card className={`${OP_PLAN_UI.surface} space-y-3 p-4`}>
      <div>
        <h3 className="text-sm font-semibold text-slate-900">Quyết toán sĩ số ngày đi</h3>
        <p className="mt-1 text-xs leading-relaxed text-slate-500">
          Hợp đồng đã chốt không bị ghi đè. HDV khai sĩ số (+ ảnh) là số liệu ngày đi.
          Sales/Ops chốt số thanh toán → hệ thống sinh phụ lục Word (quốc hiệu, hai bên, bảng sĩ số–tiền, chữ ký) để in và ký với trường.
        </p>
      </div>

      {!data.hasActualHeadcount ? (
        <p className="rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-xs text-amber-900">
          Chưa có sĩ số HDV. Có thể chốt “giữ nguyên hợp đồng”, hoặc chờ HDV khai rồi thanh toán theo ngày đi.
        </p>
      ) : null}

      <div className="overflow-x-auto">
        <table className="w-full min-w-[560px] border-collapse text-sm">
          <thead>
            <tr className="bg-slate-50 text-left text-slate-700">
              <th className="border border-slate-200 px-2 py-2">Hạng</th>
              <th className="border border-slate-200 px-2 py-2">Hợp đồng / đề xuất</th>
              <th className="border border-slate-200 px-2 py-2">HDV ngày đi</th>
              <th className="border border-slate-200 px-2 py-2">Chốt thanh toán</th>
            </tr>
          </thead>
          <tbody>
            {[
              ['Học sinh', 'students', students, setStudents],
              ['Giáo viên', 'teachers', teachers, setTeachers],
              ['Phụ huynh', 'parents', parents, setParents],
            ].map(([label, key, value, setValue]) => (
              <tr key={key}>
                <td className="border border-slate-200 px-2 py-2 font-medium">{label}</td>
                <td className="border border-slate-200 px-2 py-2">{count(data.contracted?.[key])}</td>
                <td className="border border-slate-200 px-2 py-2">{count(data.actual?.[key])}</td>
                <td className="border border-slate-200 px-2 py-2">
                  {confirmed || !canEdit ? (
                    count(data.billed?.[key])
                  ) : (
                    <input
                      type="number"
                      min="0"
                      className="w-24 rounded border border-slate-300 px-2 py-1 text-sm"
                      value={value}
                      onChange={(e) => setValue(e.target.value)}
                    />
                  )}
                </td>
              </tr>
            ))}
            <tr>
              <td className="border border-slate-200 px-2 py-2 font-medium">Thành tiền</td>
              <td className="border border-slate-200 px-2 py-2">{money(data.contracted?.total)}</td>
              <td className="border border-slate-200 px-2 py-2">{money(data.actual?.total)}</td>
              <td className="border border-slate-200 px-2 py-2 font-semibold">
                {confirmed ? money(data.billed?.total) : money(previewTotal)}
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <ActualHeadcountEvidence
        plan={plan}
        extraRows={data.evidence}
        hideWhenEmpty={!data.hasActualHeadcount}
        emptyMessage="Đã có sĩ số HDV nhưng chưa có ảnh giấy xác nhận."
      />

      <div className="grid gap-2 text-xs text-slate-600 sm:grid-cols-2">
        <p>Cọc đã ghi nhận: <strong>{money(data.contracted?.depositAmount)}</strong></p>
        <p>
          Công nợ còn lại (theo số chốt − cọc):{' '}
          <strong>{money((confirmed ? Number(data.billed?.total || 0) : previewTotal) - Number(data.contracted?.depositAmount || 0))}</strong>
        </p>
        <p>Chênh lệch so với HĐ: <strong>{money(confirmed ? data.deltaAmount : previewTotal - Number(data.contracted?.total || 0))}</strong></p>
        <p>Kết luận: <strong>{OUTCOME_LABEL[data.outcome] || data.outcome}</strong></p>
      </div>

      {canEdit && !confirmed ? (
        <>
          <label className="block text-xs font-medium text-slate-700">
            Ghi chú phụ lục / lý do
            <textarea
              className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
              rows={3}
              value={note}
              onChange={(e) => setNote(e.target.value)}
              placeholder="Ví dụ: 2 HS ốm không đi — giảm theo sĩ số HDV; 3 PH phát sinh tính thêm."
            />
          </label>
          <div className="flex flex-wrap gap-2">
            <Button
              size="sm"
              variant="outline"
              disabled={busy || !data.hasActualHeadcount}
              onClick={() => {
                setStudents(String(data.actual?.students ?? 0))
                setTeachers(String(data.actual?.teachers ?? 0))
                setParents(String(data.actual?.parents ?? 0))
              }}
            >
              Theo sĩ số HDV
            </Button>
            <Button
              size="sm"
              variant="outline"
              disabled={busy}
              onClick={() => {
                setStudents(String(data.contracted?.students ?? 0))
                setTeachers(String(data.contracted?.teachers ?? 0))
                setParents(String(data.contracted?.parents ?? 0))
              }}
            >
              Giữ nguyên hợp đồng
            </Button>
            <Button
              size="sm"
              variant="outline"
              disabled={busy}
              onClick={() => apply(billedPayload(false), 'Đã lưu nháp quyết toán.')}
            >
              Lưu nháp
            </Button>
            <Button
              size="sm"
              variant="outline"
              disabled={busy}
              onClick={() => downloadAppendix('Đã tải dự thảo phụ lục Word.')}
            >
              Xem dự thảo Word
            </Button>
            <Button
              size="sm"
              disabled={busy}
              onClick={async () => {
                const next = await apply(billedPayload(true), 'Đã chốt quyết toán và sinh phụ lục pháp lý.')
                if (next) {
                  await downloadAppendix('Đã tải phụ lục Word để in/ký với trường.')
                }
              }}
            >
              Chốt phụ lục / công nợ
            </Button>
          </div>
        </>
      ) : null}

      {confirmed ? (
        <div className="space-y-2">
          <p className="rounded-lg border border-emerald-200 bg-emerald-50 px-3 py-2 text-xs text-emerald-900">
            Đã chốt {data.confirmedAt ? new Date(data.confirmedAt).toLocaleString('vi-VN') : ''}.
            Số hợp đồng đã ký giữ nguyên. File phụ lục (Word) dùng để in, ký với trường.
            {data.note ? ` Ghi chú: ${data.note}` : ''}
          </p>
          <Button
            size="sm"
            disabled={busy}
            onClick={() => downloadAppendix('Đã tải phụ lục hợp đồng Word.')}
          >
            Tải phụ lục Word (ký với trường)
          </Button>
        </div>
      ) : null}
    </Card>
  )
}
