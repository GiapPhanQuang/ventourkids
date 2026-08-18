import { useEffect, useState } from 'react'
import { CheckCircle2, Download, FileUp } from 'lucide-react'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import StatusPill from '../../../../shared/components/ui/StatusPill'
import BookingSummaryHeader from '../../components/BookingSummaryHeader'
import { SalesBookingDetailSkeleton } from '../../components/SalesBookingSkeleton'
import {
  attachSignedFile,
  createContractDraft,
  exportContractDoc,
  getActiveProposal,
  getBooking,
  getContractForVersion,
} from '../../api/bookingApi'

const MAX_SIZE_BYTES = 10 * 1024 * 1024

/**
 * Luồng hợp đồng rút gọn: upload PDF đã ký → hoàn tất xác nhận chuyến.
 * Không còn tạo từ template / duyệt nội dung Tour Manager.
 */
function UploadContractPage() {
  const { id: bookingId } = useParams()
  const navigate = useNavigate()
  const [booking, setBooking] = useState(null)
  const [bookingVersionId, setBookingVersionId] = useState(null)
  const [contract, setContract] = useState(null)
  const [busy, setBusy] = useState(false)
  const [file, setFile] = useState(null)
  const [fileError, setFileError] = useState('')
  const [loading, setLoading] = useState(true)
  const [dragOver, setDragOver] = useState(false)

  const reload = async () => {
    try {
      const b = await getBooking(bookingId).catch(() => null)
      setBooking(b)
      const proposal = await getActiveProposal(bookingId)
      setBookingVersionId(proposal.id)
      const c = await getContractForVersion(proposal.id).catch(() => null)
      setContract(c)
    } catch (err) {
      toast.error(err?.message || 'Không tìm thấy đề xuất của booking này.')
    }
  }

  useEffect(() => {
    setLoading(true)
    reload().finally(() => setLoading(false))
  }, [bookingId])

  const acceptFile = (selected) => {
    if (!selected) return
    if (selected.type !== 'application/pdf' || selected.size > MAX_SIZE_BYTES) {
      setFileError('Chỉ chấp nhận file PDF, tối đa 10MB.')
      setFile(null)
      return
    }
    setFileError('')
    setFile(selected)
  }

  const handleFileChange = (event) => {
    acceptFile(event.target.files?.[0])
  }

  const handleAttach = async () => {
    if (!file || !bookingVersionId) return
    setBusy(true)
    try {
      let target = contract
      if (!target) {
        target = await createContractDraft(bookingVersionId, {})
        setContract(target)
      }
      const updated = await attachSignedFile(target.id, file)
      setContract(updated)
      toast.success('Đã đính kèm bản hợp đồng đã ký.')
      navigate(`/sales/contracts/${updated.id}/submit`)
    } catch (err) {
      toast.error(err?.message || 'Đính kèm file thất bại.')
    } finally {
      setBusy(false)
    }
  }

  const handleCreateDraft = async () => {
    if (!bookingVersionId) return
    setBusy(true)
    try {
      const created = await createContractDraft(bookingVersionId)
      setContract(created)
      toast.success('Đã tạo bản nháp hợp đồng từ template đang áp dụng.')
    } catch (err) {
      toast.error(err?.message || 'Không thể tạo bản nháp hợp đồng.')
    } finally {
      setBusy(false)
    }
  }

  if (loading && !booking) return <SalesBookingDetailSkeleton />

  const status = contract?.status
  const canUpload = !contract || ['DRAFT', 'PENDING_REVIEW', 'APPROVED_FOR_SIGNING'].includes(status)

  return (
    <>
      <PageHeader
        crumbs={[
          { label: 'Danh sách booking', to: '/sales/bookings' },
          { label: bookingId.slice(0, 8), to: `/sales/bookings/${bookingId}` },
          { label: 'Hợp đồng' },
        ]}
        title="Tạo và ký hợp đồng"
        description="Hợp đồng được tạo từ mẫu đang áp dụng với dữ liệu của đề xuất đã được trường chấp nhận."
        onRefresh={() => {
          setLoading(true)
          reload().finally(() => setLoading(false))
        }}
        refreshing={loading}
        actions={contract ? <StatusPill status={contract.status} /> : null}
      />

      <BookingSummaryHeader booking={booking} />

      <Card className="max-w-2xl">
        {contract && contract.status !== 'SIGNED' ? (
          <div className="mb-5 rounded-xl border border-sky-200 bg-sky-50 px-4 py-3 text-sm text-sky-950">
            <p className="font-semibold">Bản nháp hợp đồng đã sẵn sàng để nhà trường ký.</p>
            <p className="mt-1 text-xs leading-relaxed">Tải file Word, gửi cho nhà trường ký, rồi đính kèm bản scan PDF đã ký bên dưới.</p>
            <Button className="mt-3" size="sm" variant="outline" onClick={() => exportContractDoc(contract.id)}>
              <Download size={15} aria-hidden /> Tải hợp đồng Word
            </Button>
          </div>
        ) : null}
        {status === 'SIGNED' ? (
          <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3">
            <p className="flex items-center gap-2 text-sm font-medium text-emerald-800">
              <CheckCircle2 size={15} aria-hidden /> Bản ký đã đính kèm — sang bước hoàn tất.
            </p>
            <Button to={`/sales/contracts/${contract.id}/submit`} size="sm">
              Hoàn tất & xác nhận
            </Button>
          </div>
        ) : canUpload ? (
          <>
            {!contract ? (
              <div className="mb-5 rounded-xl border border-sky-200 bg-sky-50 px-4 py-3 text-sm text-sky-950">
                <p className="font-semibold">Tạo hợp đồng trước khi gửi trường ký</p>
                <p className="mt-1 text-xs leading-relaxed">Hệ thống lấy template ACTIVE và điền dữ liệu của đề xuất đã chấp nhận.</p>
                <Button className="mt-3" size="sm" disabled={busy || !bookingVersionId} onClick={handleCreateDraft}>
                  {busy ? 'Đang tạo…' : 'Tạo bản nháp từ template'}
                </Button>
              </div>
            ) : null}
            <p className="text-sm font-semibold text-slate-900">Đính kèm hợp đồng đã ký (PDF)</p>
            <p className="mt-1 text-xs leading-relaxed text-slate-500">
              Nếu chưa có bản nháp, hệ thống sẽ tạo từ template ACTIVE khi bạn đính kèm lần đầu.
            </p>
            <label
              className={`mt-4 flex cursor-pointer flex-col items-center justify-center rounded-xl border-2 border-dashed px-6 py-10 text-center transition-colors duration-200 ${
                dragOver
                  ? 'border-sky-600 bg-sky-50'
                  : file
                    ? 'border-sky-300 bg-sky-50/40'
                    : 'border-slate-200 hover:border-sky-300 hover:bg-slate-50/60'
              }`}
              onDragOver={(e) => {
                e.preventDefault()
                setDragOver(true)
              }}
              onDragLeave={() => setDragOver(false)}
              onDrop={(e) => {
                e.preventDefault()
                setDragOver(false)
                acceptFile(e.dataTransfer.files?.[0])
              }}
            >
              <span className="mb-3 flex size-12 items-center justify-center rounded-full bg-sky-50 text-sky-700">
                <FileUp size={20} aria-hidden />
              </span>
              <p className="text-sm font-medium text-slate-800">
                {file ? file.name : 'Kéo thả hoặc bấm để chọn bản scan PDF đã ký'}
              </p>
              <p className="mt-1 text-xs text-slate-500">tối đa 10MB · PDF only</p>
              <input hidden type="file" accept="application/pdf" onChange={handleFileChange} />
            </label>
            {fileError ? (
              <p className="mt-2 text-xs text-red-600" role="alert">
                {fileError}
              </p>
            ) : null}
            <div className="mt-5 flex flex-wrap gap-2">
              <Button disabled={!file || !bookingVersionId || busy} onClick={handleAttach}>
                {busy ? 'Đang đính kèm…' : 'Đính kèm & tiếp tục'}
              </Button>
              <Button to={`/sales/bookings/${bookingId}`} variant="ghost">
                Quay lại
              </Button>
            </div>
          </>
        ) : (
          <p className="text-sm text-slate-600">Trạng thái hợp đồng hiện tại không cho phép upload thêm.</p>
        )}
      </Card>
    </>
  )
}

export default UploadContractPage
