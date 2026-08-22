import { useEffect, useMemo, useState } from 'react'
import { CheckCircle2, ExternalLink, FileText, ScanSearch } from 'lucide-react'
import { useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import StatusPill from '../../../../shared/components/ui/StatusPill'
import { SalesBookingDetailSkeleton } from '../../components/SalesBookingSkeleton'
import {
  confirmContractAmounts,
  extractContractAmounts,
  finalizeContract,
  getBooking,
  getContract,
} from '../../api/bookingApi'
import { bookingStatusLabel } from '../../constants'

function formatMoney(value) {
  if (value == null || value === '') return '—'
  const n = Number(value)
  if (Number.isNaN(n)) return String(value)
  return n.toLocaleString('vi-VN')
}

function guessPreviewKind(url) {
  if (!url) return 'none'
  const lower = url.split('?')[0].toLowerCase()
  if (/\.(png|jpe?g|gif|webp)$/.test(lower)) return 'image'
  if (/\.(docx?|xlsx?)$/.test(lower)) return 'office'
  return 'pdf'
}

function ContractFilePreview({ url, contractId }) {
  const kind = useMemo(() => guessPreviewKind(url), [url])

  if (!url) {
    return (
      <Card className="flex h-full min-h-[28rem] flex-col items-center justify-center border-dashed border-slate-200 bg-slate-50/70 p-8 text-center">
        <span className="flex size-12 items-center justify-center rounded-full bg-white text-slate-400 shadow-sm ring-1 ring-slate-200">
          <FileText size={22} aria-hidden />
        </span>
        <p className="mt-4 text-sm font-semibold text-slate-800">Chưa có bản đã ký để xem</p>
        <p className="mt-1.5 max-w-xs text-xs leading-relaxed text-slate-500">
          Sau khi đính kèm file hợp đồng đã ký, bản xem trước sẽ hiện tại đây.
        </p>
      </Card>
    )
  }

  return (
    <Card className="flex h-full min-h-[28rem] flex-col overflow-hidden !p-0 lg:sticky lg:top-4">
      <div className="flex items-center justify-between gap-3 border-b border-slate-100 px-4 py-3">
        <div className="min-w-0">
          <p className="truncate text-sm font-semibold text-slate-900">
            Preview hợp đồng #{contractId?.slice(0, 8)}
          </p>
          <p className="mt-0.5 text-[11px] text-slate-500">Bản đã ký đã tải lên</p>
        </div>
        <a
          href={url}
          target="_blank"
          rel="noreferrer"
          className="inline-flex shrink-0 items-center gap-1.5 rounded-full border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 transition hover:border-sky-300 hover:text-sky-800"
        >
          <ExternalLink size={13} aria-hidden />
          Mở tab mới
        </a>
      </div>

      <div className="relative min-h-[24rem] flex-1 bg-slate-100/80">
        {kind === 'image' ? (
          <div className="flex h-full max-h-[min(72vh,44rem)] items-start justify-center overflow-auto p-3">
            <img src={url} alt="Preview hợp đồng đã ký" className="max-w-full rounded-lg shadow-sm" />
          </div>
        ) : kind === 'office' ? (
          <div className="flex h-full min-h-[24rem] flex-col items-center justify-center gap-3 px-6 text-center">
            <FileText size={28} className="text-slate-400" aria-hidden />
            <p className="text-sm font-medium text-slate-700">File Office không xem trực tiếp trên trình duyệt</p>
            <p className="text-xs text-slate-500">Tải xuống hoặc mở tab mới để xem nội dung.</p>
            <a
              href={url}
              target="_blank"
              rel="noreferrer"
              className="mt-1 inline-flex items-center justify-center rounded-full border border-neutral-300 bg-transparent px-4 py-2 text-xs font-medium text-neutral-950 transition hover:bg-neutral-50"
            >
              Tải / mở file
            </a>
          </div>
        ) : (
          <iframe
            title="Preview hợp đồng đã ký"
            src={url}
            className="h-[min(72vh,44rem)] w-full border-0 bg-white"
          />
        )}
      </div>
    </Card>
  )
}

function SubmitApprovalPage() {
  const { contractId } = useParams()
  const [contract, setContract] = useState(null)
  const [booking, setBooking] = useState(null)
  const [loading, setLoading] = useState(true)
  const [submitting, setSubmitting] = useState(false)
  const [extracting, setExtracting] = useState(false)
  const [confirming, setConfirming] = useState(false)
  const [justFinalized, setJustFinalized] = useState(false)
  const [totalInput, setTotalInput] = useState('')
  const [depositInput, setDepositInput] = useState('')

  const syncAmountInputs = (data) => {
    const total = data?.confirmedTotalAmount ?? data?.ocrTotalAmount ?? data?.totalValue
    const deposit = data?.confirmedDepositAmount ?? data?.ocrDepositAmount ?? data?.proposalDepositAmount
    setTotalInput(total != null ? String(total) : '')
    setDepositInput(deposit != null ? String(deposit) : '')
  }

  const reload = async () => {
    setLoading(true)
    try {
      const data = await getContract(contractId)
      setContract(data)
      syncAmountInputs(data)
      if (data?.bookingId) {
        const b = await getBooking(data.bookingId).catch(() => null)
        setBooking(b)
      } else {
        setBooking(null)
      }
    } catch (error) {
      toast.error(error?.message)
      setContract(null)
      setBooking(null)
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    void reload()
  }, [contractId])

  useEffect(() => {
    if (!contract || contract.ocrExtractedAt || contract.amountsConfirmedAt || contract.status !== 'SIGNED') {
      return undefined
    }
    let cancelled = false
    ;(async () => {
      setExtracting(true)
      try {
        const updated = await extractContractAmounts(contractId)
        if (!cancelled) {
          setContract(updated)
          syncAmountInputs(updated)
          toast.success('Đã quét số tiền từ hợp đồng (gợi ý — hãy xác nhận).')
        }
      } catch (error) {
        if (!cancelled) {
          toast.warning(error?.message || 'Không quét được VietOCR — nhập tay tổng giá trị.')
        }
      } finally {
        if (!cancelled) setExtracting(false)
      }
    })()
    return () => {
      cancelled = true
    }
  }, [contractId, contract?.id, contract?.status, contract?.ocrExtractedAt, contract?.amountsConfirmedAt])

  if (loading || !contract) {
    return <SalesBookingDetailSkeleton />
  }

  const tourConfirmed = justFinalized || booking?.status === 'CONFIRMED' || !!contract.revenueRecognizedAt
  const amountsConfirmed = !!contract.amountsConfirmedAt && contract.confirmedTotalAmount != null
  const canFinalize = contract.status === 'SIGNED' && amountsConfirmed && !tourConfirmed

  const handleExtract = async () => {
    setExtracting(true)
    try {
      const updated = await extractContractAmounts(contractId)
      setContract(updated)
      syncAmountInputs(updated)
      toast.success('Đã quét lại số tiền từ PDF.')
    } catch (error) {
      toast.error(error?.message || 'Quét VietOCR thất bại.')
    } finally {
      setExtracting(false)
    }
  }

  const handleConfirmAmounts = async () => {
    const total = Number(totalInput)
    if (!totalInput || Number.isNaN(total) || total <= 0) {
      toast.warning('Nhập tổng giá trị hợp đồng hợp lệ.')
      return
    }
    const deposit = depositInput === '' ? 0 : Number(depositInput)
    if (Number.isNaN(deposit) || deposit < 0) {
      toast.warning('Tiền cọc không hợp lệ.')
      return
    }
    setConfirming(true)
    try {
      const updated = await confirmContractAmounts(contractId, {
        confirmedTotalAmount: total,
        confirmedDepositAmount: deposit,
        currency: 'VND',
      })
      setContract(updated)
      syncAmountInputs(updated)
      toast.success('Đã xác nhận số tiền hợp đồng.')
    } catch (error) {
      toast.error(error?.message || 'Xác nhận số tiền thất bại.')
    } finally {
      setConfirming(false)
    }
  }

  const handleFinalize = async () => {
    setSubmitting(true)
    try {
      const updated = await finalizeContract(contractId)
      setContract(updated)
      setJustFinalized(true)
      if (contract.bookingId) {
        const b = await getBooking(contract.bookingId).catch(() => null)
        if (b) setBooking(b)
      }
      toast.success('Đã xác nhận chuyến và ghi nhận doanh thu từ hợp đồng.')
    } catch (error) {
      toast.error(error?.message || 'Hoàn tất hợp đồng thất bại.')
      await reload()
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <>
      <PageHeader
        crumbs={[
          { label: 'Danh sách booking', to: '/sales/bookings' },
          ...(contract.bookingId
            ? [{ label: contract.bookingId.slice(0, 8), to: `/sales/bookings/${contract.bookingId}` }]
            : []),
          { label: 'Xác nhận chuyến' },
        ]}
        title={tourConfirmed ? 'Chuyến tham quan đã xác nhận' : 'Hoàn tất hợp đồng & xác nhận chuyến tham quan'}
        description={
          tourConfirmed
            ? 'Booking đã chuyển sang vận hành. Doanh thu đã ghi nhận theo tổng giá trị HĐ đã xác nhận.'
            : 'Quét / xác nhận số tiền trên hợp đồng, rồi hoàn tất để xác nhận chuyến.'
        }
        actions={booking ? <StatusPill status={booking.status} label={bookingStatusLabel(booking.status)} /> : null}
      />

      <div className="grid items-start gap-5 lg:grid-cols-[minmax(0,26rem)_minmax(0,1fr)] xl:grid-cols-[minmax(0,28rem)_minmax(0,1fr)]">
        <Card>
          <div className="flex items-center gap-3 rounded-xl border border-slate-200 bg-slate-50 p-4">
            <span className="flex size-10 items-center justify-center rounded-full bg-white text-sky-700 shadow-sm ring-1 ring-slate-200">
              <FileText size={16} aria-hidden />
            </span>
            <div>
              <p className="text-sm font-semibold text-slate-900">Hợp đồng #{contract.id.slice(0, 8)}</p>
              <p className="mt-0.5 text-xs text-slate-500">
                {contract.signedDocumentId ? 'Đã đính kèm bản đã ký' : 'Chưa đính kèm bản đã ký'}
              </p>
            </div>
          </div>

          {contract.status === 'SIGNED' && !tourConfirmed ? (
            <div className="mt-4 space-y-3 rounded-xl border border-slate-200 bg-white p-4">
              <div className="flex flex-wrap items-start justify-between gap-2">
                <div>
                  <p className="text-sm font-semibold text-slate-900">Số tiền hợp đồng</p>
                  <p className="mt-0.5 text-[11px] text-slate-500">
                    VietOCR (nội bộ) chỉ là gợi ý. Đề xuất: HS {formatMoney(contract.studentAmount)} · GV{' '}
                    {formatMoney(contract.teacherAmount)} · PH {formatMoney(contract.parentAmount)} · tổng{' '}
                    {formatMoney(contract.totalValue)} · cọc {formatMoney(contract.proposalDepositAmount)}.
                  </p>
                </div>
                <Button size="sm" variant="outline" icon={<ScanSearch size={14} />} disabled={extracting} onClick={handleExtract}>
                  {extracting ? 'Đang quét…' : 'Quét VietOCR'}
                </Button>
              </div>
              {contract.ocrExtractedAt ? (
                <p className="text-[11px] text-slate-500">
                  VietOCR: tổng {formatMoney(contract.ocrTotalAmount)} · cọc {formatMoney(contract.ocrDepositAmount)}
                  {contract.ocrConfidence != null ? ` · tin cậy ${(Number(contract.ocrConfidence) * 100).toFixed(0)}%` : ''}
                </p>
              ) : extracting ? (
                <p className="text-[11px] text-sky-700">Đang quét số tiền từ PDF…</p>
              ) : null}
              <div className="grid gap-3 sm:grid-cols-2">
                <label className="text-xs font-medium text-slate-700">
                  Tổng giá trị HĐ (VND)
                  <input
                    type="number"
                    min="0"
                    step="1000"
                    className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
                    value={totalInput}
                    onChange={(e) => setTotalInput(e.target.value)}
                    disabled={!!contract.revenueRecognizedAt}
                  />
                </label>
                <label className="text-xs font-medium text-slate-700">
                  Tiền cọc (VND)
                  <input
                    type="number"
                    min="0"
                    step="1000"
                    className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
                    value={depositInput}
                    onChange={(e) => setDepositInput(e.target.value)}
                    disabled={!!contract.revenueRecognizedAt}
                  />
                </label>
              </div>
              <Button size="sm" disabled={confirming || !!contract.revenueRecognizedAt} onClick={handleConfirmAmounts}>
                {confirming ? 'Đang lưu…' : amountsConfirmed ? 'Cập nhật số tiền đã xác nhận' : 'Xác nhận số tiền'}
              </Button>
              {amountsConfirmed ? (
                <p className="text-[11px] text-emerald-700">
                  Đã xác nhận: tổng {formatMoney(contract.confirmedTotalAmount)} · cọc{' '}
                  {formatMoney(contract.confirmedDepositAmount)}
                </p>
              ) : (
                <p className="text-[11px] text-amber-700">Cần xác nhận số tiền trước khi hoàn tất chuyến.</p>
              )}
            </div>
          ) : null}

          {tourConfirmed ? (
            <div className="mt-4 space-y-3 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-4">
              <p className="flex items-start gap-2 text-sm font-semibold text-emerald-900">
                <CheckCircle2 size={18} className="mt-0.5 shrink-0" aria-hidden />
                Chuyến đi đã được xác nhận
              </p>
              <p className="text-xs leading-relaxed text-emerald-800">
                Doanh thu ghi nhận: <span className="font-semibold">{formatMoney(contract.confirmedTotalAmount)} VND</span>
                {contract.confirmedDepositAmount != null
                  ? ` (cọc ${formatMoney(contract.confirmedDepositAmount)})`
                  : ''}
                . Hệ thống đã tạo kế hoạch vận hành.
              </p>
              <div className="flex flex-wrap gap-2 pt-1">
                {contract.bookingId ? (
                  <Button to={`/sales/bookings/${contract.bookingId}`} size="sm">
                    Xem booking
                  </Button>
                ) : null}
                <Button to="/sales/bookings" variant="outline" size="sm">
                  Về danh sách booking
                </Button>
              </div>
            </div>
          ) : (
            <>
              <p className="mt-4 flex items-start gap-2 text-xs leading-relaxed text-slate-600">
                <CheckCircle2 size={14} className="mt-0.5 shrink-0 text-emerald-500" aria-hidden />
                Sau khi hoàn tất, booking chuyển sang{' '}
                <span className="font-semibold text-slate-800">đã xác nhận chuyến</span> và ghi nhận doanh thu theo tổng
                HĐ đã xác nhận.
              </p>
              <div className="mt-5 flex flex-wrap gap-2">
                <Button disabled={submitting || !canFinalize} onClick={handleFinalize}>
                  {submitting ? 'Đang xác nhận…' : 'Hoàn tất & xác nhận chuyến tham quan'}
                </Button>
                <Button to="/sales/bookings" variant="ghost">
                  Quay lại
                </Button>
              </div>
              {contract.status !== 'SIGNED' ? (
                <p className="mt-2 text-xs text-slate-500" role="status">
                  Chỉ hoàn tất được sau khi bản scan có chữ ký đã được đính kèm.
                </p>
              ) : !amountsConfirmed ? (
                <p className="mt-2 text-xs text-amber-700" role="status">
                  Xác nhận số tiền hợp đồng ở trên trước khi hoàn tất.
                </p>
              ) : null}
            </>
          )}
        </Card>

        <ContractFilePreview url={contract.signedFileUrl} contractId={contract.id} />
      </div>
    </>
  )
}

export default SubmitApprovalPage
