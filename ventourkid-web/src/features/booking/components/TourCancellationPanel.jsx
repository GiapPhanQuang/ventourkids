import { useEffect, useState } from 'react'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import {
  executeTourCancellation,
  getTourCancellationQuote,
  listTourCancellations,
  rejectTourCancellation,
  requestTourCancellation,
} from '../api/bookingApi'

const GROUNDS_OPTIONS = [
  { value: 'SCHOOL', label: 'Nhà trường hủy (Bên A)' },
  { value: 'OPERATOR_FAULT', label: 'Lỗi Bên B (VentourKids)' },
  { value: 'FORCE_MAJEURE', label: 'Bất khả kháng' },
]

const BAND_LABELS = {
  GTE14: '≥ 14 ngày trước ngày đi',
  D7_13: '7–13 ngày trước ngày đi',
  D3_6: '3–6 ngày trước ngày đi',
  LT3: 'dưới 3 ngày trước ngày đi (hoặc đã qua ngày đi dự kiến)',
  FULL_REFUND: 'lỗi Bên B / bất khả kháng',
}

function money(value) {
  if (value == null || value === '') return '—'
  const n = Number(value)
  if (Number.isNaN(n)) return String(value)
  return n.toLocaleString('vi-VN') + ' ₫'
}

function formatDaysUntilLabel(days, tourDate) {
  const dateLabel = tourDate || 'ngày đi dự kiến'
  if (days == null || Number.isNaN(Number(days))) {
    return `Ngày đi dự kiến: ${dateLabel}`
  }
  const n = Number(days)
  if (n > 0) {
    return `Còn ${n} ngày tới ${dateLabel}`
  }
  if (n === 0) {
    return `Hôm nay là ngày đi dự kiến (${dateLabel})`
  }
  return `Đã quá ngày đi dự kiến ${Math.abs(n)} ngày (ngày ghi trên booking: ${dateLabel}) — chưa khởi hành thì vẫn có thể hủy; chính sách hoàn áp dụng như dưới 3 ngày`
}

function panelDisclaimer(mode) {
  if (mode === 'school') {
    return 'Chỉ dùng khi đề xuất đã được chấp nhận hoặc chuyến đã được xác nhận. Gửi yêu cầu để VentourKids xem xét; số hoàn (nếu có) do Tour Manager ghi nhận theo số ngày còn lại tới ngày đi — hệ thống không tự chuyển khoản. Sau khi hủy, HĐ bị trừ khỏi doanh thu tour; phần giữ lại (đã thu − hoàn) vào “Thu từ hủy”, không cộng lại doanh thu.'
  }
  if (mode === 'sales') {
    return 'Chỉ dùng khi booking đã chấp nhận đề xuất hoặc đã xác nhận chuyến. Gửi yêu cầu thay nhà trường; số hoàn do Tour Manager chốt — không tự hoàn qua cổng thanh toán. Sau hủy, HĐ bị trừ khỏi doanh số Sales; phần giữ lại (đã thu − hoàn) vào Thu từ hủy, không cộng lại doanh số.'
  }
  return 'Chỉ dùng khi booking đã chấp nhận đề xuất hoặc đã xác nhận chuyến (chưa sang đang diễn ra). Hệ thống ghi nhận số hoàn gợi ý theo số ngày còn lại; không tự chuyển khoản. Sau hủy: doanh thu tour = 0 cho HĐ này; phần giữ lại (đã thu − hoàn) vào chỉ tiêu Thu từ hủy.'
}

function applyPendingRequest(request, setters) {
  if (!request) return
  const { setGrounds, setReason, setRequestedBy, setRequestChannel } = setters
  if (request.grounds) setGrounds(request.grounds)
  if (request.reason?.trim()) setReason(request.reason.trim())
  if (request.requestedBy?.trim()) setRequestedBy(request.requestedBy.trim())
  if (request.requestChannel?.trim()) setRequestChannel(request.requestChannel.trim())
}

/**
 * Late tour cancellation panel — TM execute/approve, Sales request on behalf, School request.
 */
export default function TourCancellationPanel({
  booking,
  mode = 'manager', // manager | sales | school
  onDone,
  initialOpen = false,
  /** Open REQUESTED cancellation row (from manager inbox) — prefill reason/grounds. */
  pendingRequest = null,
}) {
  const [open, setOpen] = useState(Boolean(initialOpen))
  const [grounds, setGrounds] = useState(pendingRequest?.grounds || 'SCHOOL')
  const [reason, setReason] = useState(pendingRequest?.reason?.trim() || '')
  const [requestedBy, setRequestedBy] = useState(pendingRequest?.requestedBy?.trim() || '')
  const [requestChannel, setRequestChannel] = useState(
    pendingRequest?.requestChannel?.trim() || 'PHONE',
  )
  const [fixedFee, setFixedFee] = useState('0')
  const [nonRefundableCost, setNonRefundableCost] = useState('0')
  const [amountPaid, setAmountPaid] = useState('')
  const [actualRefund, setActualRefund] = useState('')
  const [overrideNote, setOverrideNote] = useState('')
  const [quote, setQuote] = useState(null)
  const [loadingQuote, setLoadingQuote] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [prefilledFromRequest, setPrefilledFromRequest] = useState(
    Boolean(pendingRequest?.reason?.trim()),
  )

  const isManager = mode === 'manager'
  const isSales = mode === 'sales'
  const eligible = booking && ['ACCEPTED', 'CONFIRMED'].includes(booking.status)

  useEffect(() => {
    if (!open) return
    if (!pendingRequest) return
    applyPendingRequest(pendingRequest, {
      setGrounds,
      setReason,
      setRequestedBy,
      setRequestChannel,
    })
    if (pendingRequest.reason?.trim()) setPrefilledFromRequest(true)
  }, [open, pendingRequest])

  useEffect(() => {
    if (!open || !eligible || !isManager) return undefined
    let cancelled = false
    const load = async () => {
      setLoadingQuote(true)
      try {
        const params = {
          grounds,
          fixedFee: fixedFee || 0,
          nonRefundableCost: nonRefundableCost || 0,
        }
        if (amountPaid !== '') params.amountPaid = amountPaid
        const data = await getTourCancellationQuote(booking.id, params)
        if (cancelled) return
        setQuote(data)
        if (actualRefund === '' && data?.suggestedRefund != null) {
          setActualRefund(String(data.suggestedRefund))
        }
        // Prefill from open school/sales request when manager opens cancel from booking detail.
        if (data?.hasOpenRequest && !pendingRequest) {
          try {
            const rows = await listTourCancellations(booking.id)
            if (cancelled) return
            const openReq = (Array.isArray(rows) ? rows : []).find(
              (row) => row.status === 'REQUESTED',
            )
            if (openReq) {
              applyPendingRequest(openReq, {
                setGrounds,
                setReason,
                setRequestedBy,
                setRequestChannel,
              })
              if (openReq.reason?.trim()) setPrefilledFromRequest(true)
            }
          } catch {
            /* quote still usable without prefill */
          }
        }
      } catch (error) {
        if (!cancelled) toast.error(error?.message || 'Không tải được gợi ý hoàn tiền')
      } finally {
        if (!cancelled) setLoadingQuote(false)
      }
    }
    load()
    return () => {
      cancelled = true
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps -- refresh quote when fee inputs change
  }, [open, grounds, fixedFee, nonRefundableCost, amountPaid, booking?.id, eligible, isManager, pendingRequest])

  if (!eligible) return null

  const suggested = quote?.suggestedRefund != null ? Number(quote.suggestedRefund) : null
  const actualNum = actualRefund !== '' ? Number(actualRefund) : null
  const refundDiffers =
    suggested != null && actualNum != null && !Number.isNaN(actualNum) && actualNum !== suggested
  const hasOpenRequest = Boolean(pendingRequest) || Boolean(quote?.hasOpenRequest)

  const handleRequest = async () => {
    if (!reason.trim()) {
      toast.error('Nhập lý do hủy chuyến.')
      return
    }
    if ((isSales || isManager) && (!requestedBy.trim() || !requestChannel)) {
      toast.error('Nhập người yêu cầu hủy và kênh tiếp nhận.')
      return
    }
    setSubmitting(true)
    try {
      await requestTourCancellation(booking.id, {
        grounds,
        reason: reason.trim(),
        requestedBy: requestedBy.trim() || undefined,
        requestChannel: isSales || isManager ? requestChannel : undefined,
      })
      toast.success('Đã gửi yêu cầu hủy chuyến. Chờ Tour Manager duyệt.')
      setOpen(false)
      onDone?.()
    } catch (error) {
      toast.error(error?.message || 'Không gửi được yêu cầu hủy chuyến.')
    } finally {
      setSubmitting(false)
    }
  }

  const handleExecute = async () => {
    if (!reason.trim()) {
      toast.error(
        hasOpenRequest
          ? 'Thiếu lý do từ yêu cầu đang chờ — làm mới trang hoặc nhập bổ sung.'
          : 'Nhập lý do hủy chuyến.',
      )
      return
    }
    if (refundDiffers && !overrideNote.trim()) {
      toast.error('Số hoàn lệch gợi ý — bắt buộc ghi chú override.')
      return
    }
    setSubmitting(true)
    try {
      await executeTourCancellation(booking.id, {
        grounds,
        reason: reason.trim(),
        amountPaid: amountPaid !== '' ? Number(amountPaid) : undefined,
        fixedFee: Number(fixedFee || 0),
        nonRefundableCost: Number(nonRefundableCost || 0),
        actualRefund: actualRefund !== '' ? Number(actualRefund) : undefined,
        overrideNote: overrideNote.trim() || undefined,
        requestedBy: requestedBy.trim() || undefined,
        requestChannel: requestChannel || undefined,
      })
      toast.success('Đã hủy chuyến và ghi nhận hoàn tiền (không tự chuyển khoản).')
      setOpen(false)
      onDone?.()
    } catch (error) {
      toast.error(error?.message || 'Không hủy được chuyến.')
    } finally {
      setSubmitting(false)
    }
  }

  const handleRejectOpenRequest = async () => {
    const note = window.prompt('Lý do từ chối yêu cầu hủy chuyến')
    if (note === null) return
    if (!note.trim()) {
      toast.error('Cần lý do từ chối.')
      return
    }
    setSubmitting(true)
    try {
      await rejectTourCancellation(booking.id, note.trim())
      toast.success('Đã từ chối yêu cầu hủy chuyến.')
      onDone?.()
    } catch (error) {
      toast.error(error?.message || 'Không từ chối được yêu cầu.')
    } finally {
      setSubmitting(false)
    }
  }

  const bandLabel = BAND_LABELS[quote?.policyBand] || quote?.policyBand

  return (
    <div className="mt-4">
      {!open ? (
        <div className="flex flex-wrap gap-2">
          <Button variant="danger" size="sm" onClick={() => setOpen(true)}>
            {isManager ? 'Hủy chuyến' : 'Yêu cầu hủy chuyến'}
          </Button>
          {isManager && (pendingRequest || quote?.hasOpenRequest) ? (
            <Button variant="outline" size="sm" disabled={submitting} onClick={handleRejectOpenRequest}>
              Từ chối yêu cầu đang mở
            </Button>
          ) : null}
        </div>
      ) : (
        <Card className="border-rose-200 bg-rose-50/40">
          <p className="text-sm font-semibold text-rose-950">
            {isManager ? 'Hủy chuyến đã chốt' : 'Yêu cầu hủy chuyến đã chốt'}
          </p>
          <p className="mt-1 text-xs leading-relaxed text-rose-800">{panelDisclaimer(mode)}</p>

          <div className="mt-4 grid gap-3 sm:grid-cols-2">
            <label className="text-xs font-medium text-slate-600">
              Lý do hủy
              <select
                className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm"
                value={grounds}
                onChange={(e) => setGrounds(e.target.value)}
              >
                {GROUNDS_OPTIONS.map((opt) => (
                  <option key={opt.value} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </label>
            {(isSales || isManager) && (
              <>
                <label className="text-xs font-medium text-slate-600">
                  Người yêu cầu hủy
                  <input
                    className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm"
                    value={requestedBy}
                    onChange={(e) => setRequestedBy(e.target.value)}
                    placeholder="VD: Nguyễn Văn A - đại diện trường"
                  />
                </label>
                <label className="text-xs font-medium text-slate-600">
                  Kênh tiếp nhận
                  <select
                    className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm"
                    value={requestChannel}
                    onChange={(e) => setRequestChannel(e.target.value)}
                  >
                    <option value="PHONE">Điện thoại</option>
                    <option value="ZALO">Zalo</option>
                    <option value="EMAIL">Email</option>
                    <option value="IN_PERSON">Trực tiếp</option>
                    <option value="OTHER">Khác</option>
                  </select>
                </label>
              </>
            )}
          </div>

          {isManager ? (
            <div className="mt-3 grid gap-3 sm:grid-cols-2">
              <label className="text-xs font-medium text-slate-600">
                Số đã thu (mặc định = cọc)
                <input
                  type="number"
                  className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm"
                  value={amountPaid}
                  onChange={(e) => setAmountPaid(e.target.value)}
                  placeholder={quote?.amountPaid != null ? String(quote.amountPaid) : ''}
                />
              </label>
              {grounds === 'SCHOOL' ? (
                <label className="text-xs font-medium text-slate-600">
                  Phí cố định (≥14 ngày)
                  <input
                    type="number"
                    className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm"
                    value={fixedFee}
                    onChange={(e) => setFixedFee(e.target.value)}
                  />
                </label>
              ) : (
                <label className="text-xs font-medium text-slate-600">
                  Chi phí bắt buộc không hoàn
                  <input
                    type="number"
                    className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm"
                    value={nonRefundableCost}
                    onChange={(e) => setNonRefundableCost(e.target.value)}
                  />
                </label>
              )}
              <label className="text-xs font-medium text-slate-600">
                Số hoàn thực tế
                <input
                  type="number"
                  className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm"
                  value={actualRefund}
                  onChange={(e) => setActualRefund(e.target.value)}
                />
              </label>
              {refundDiffers ? (
                <label className="text-xs font-medium text-slate-600 sm:col-span-2">
                  Ghi chú override (bắt buộc)
                  <input
                    className="mt-1 w-full rounded-lg border border-amber-300 bg-white px-3 py-2 text-sm"
                    value={overrideNote}
                    onChange={(e) => setOverrideNote(e.target.value)}
                  />
                </label>
              ) : null}
            </div>
          ) : null}

          {isManager && quote ? (
            <div className="mt-3 rounded-lg border border-rose-100 bg-white/80 px-3 py-2 text-xs text-slate-700">
              {loadingQuote ? (
                <span>Đang tính gợi ý…</span>
              ) : (
                <>
                  <p>{formatDaysUntilLabel(quote.daysUntilTour, quote.desiredTourDate)}</p>
                  <p className="mt-1">
                    Mốc chính sách: <strong>{bandLabel}</strong> — {quote.description}
                  </p>
                  <p className="mt-1">
                    Cọc: {money(quote.depositAmount)} · Đã thu: {money(quote.amountPaid)} · Gợi ý hoàn:{' '}
                    <strong>{money(quote.suggestedRefund)}</strong>
                  </p>
                  {hasOpenRequest ? (
                    <p className="mt-1 text-amber-700">
                      Có yêu cầu hủy đang chờ duyệt — lý do bên dưới đã lấy từ yêu cầu đó; xác nhận sẽ thực thi yêu cầu.
                    </p>
                  ) : null}
                </>
              )}
            </div>
          ) : null}

          <label className="mt-3 block text-xs font-medium text-slate-600">
            Lý do chi tiết{' '}
            {prefilledFromRequest ? (
              <span className="font-normal text-slate-500">(từ yêu cầu đang chờ)</span>
            ) : (
              <span className="text-rose-600">*</span>
            )}
            <textarea
              rows={3}
              className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm"
              value={reason}
              onChange={(e) => {
                setReason(e.target.value)
                setPrefilledFromRequest(false)
              }}
              placeholder="VD: trường đổi kế hoạch năm học…"
            />
          </label>

          <div className="mt-4 flex flex-wrap gap-2">
            {isManager ? (
              <Button variant="danger" size="sm" disabled={submitting} onClick={handleExecute}>
                {submitting ? 'Đang hủy…' : 'Xác nhận hủy chuyến'}
              </Button>
            ) : (
              <Button variant="danger" size="sm" disabled={submitting} onClick={handleRequest}>
                {submitting ? 'Đang gửi…' : 'Gửi yêu cầu hủy'}
              </Button>
            )}
            <Button variant="ghost" size="sm" disabled={submitting} onClick={() => setOpen(false)}>
              Quay lại
            </Button>
          </div>
        </Card>
      )}
    </div>
  )
}
