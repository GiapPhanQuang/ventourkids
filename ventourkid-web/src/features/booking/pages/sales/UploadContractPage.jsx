import { useEffect, useState } from 'react'
import { ArrowRight, CheckCircle2, Download, FileText, FileUp, RefreshCw, ShieldCheck } from 'lucide-react'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import ConfirmDialog from '../../../../shared/components/ConfirmDialog'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import StatusPill from '../../../../shared/components/ui/StatusPill'
import ContractRichTextEditor from '../../components/ContractRichTextEditor'
import BookingSummaryHeader from '../../components/BookingSummaryHeader'
import { SalesBookingDetailSkeleton } from '../../components/SalesBookingSkeleton'
import {
  attachSignedFile,
  createContractDraft,
  exportContractDoc,
  getActiveProposal,
  getBooking,
  getContractForVersion,
  regenerateContractFromActiveTemplate,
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
  const [regenerateConfirmOpen, setRegenerateConfirmOpen] = useState(false)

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

  const handleRegenerateFromActiveTemplate = async () => {
    if (!contract || contract.status !== 'DRAFT') return
    setRegenerateConfirmOpen(false)
    setBusy(true)
    try {
      const regenerated = await regenerateContractFromActiveTemplate(contract.id)
      setContract(regenerated)
      toast.success('Đã áp dụng mẫu hợp đồng đang áp dụng cho bản nháp.')
    } catch (err) {
      toast.error(err?.message || 'Không thể áp dụng lại mẫu hợp đồng.')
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

      <div className="grid gap-6 xl:grid-cols-[minmax(0,1fr)_22rem]">
        <Card padded={false} className="overflow-hidden shadow-sm">
          <div className="flex flex-col gap-4 border-b border-slate-200 bg-gradient-to-r from-slate-50 to-sky-50/70 px-5 py-4 sm:flex-row sm:items-center sm:justify-between">
            <div className="flex min-w-0 items-start gap-3">
              <span className="flex size-10 shrink-0 items-center justify-center rounded-xl bg-white text-sky-700 shadow-sm ring-1 ring-sky-100"><FileText size={20} aria-hidden /></span>
              <div>
                <p className="text-sm font-semibold text-slate-950">Bản nháp hợp đồng</p>
                <p className="mt-0.5 text-xs leading-relaxed text-slate-500">Kiểm tra nội dung trước khi gửi trường ký và tải bản DOCX.</p>
              </div>
            </div>
            {contract?.content ? <div className="flex shrink-0 flex-wrap gap-2">
              {contract.status === 'DRAFT' ? <Button size="sm" variant="outline" disabled={busy} onClick={() => setRegenerateConfirmOpen(true)}>
                <RefreshCw size={15} aria-hidden /> Áp dụng mẫu hiện hành
              </Button> : null}
              <Button size="sm" variant="outline" onClick={() => exportContractDoc(contract.id)}>
                <Download size={15} aria-hidden /> Tải DOCX
              </Button>
            </div> : null}
          </div>
          {contract?.content ? (
            <div className="bg-slate-100/60 p-3 sm:p-5"><ContractRichTextEditor value={contract.content} readOnly height={690} /></div>
          ) : (
            <div className="flex min-h-[520px] flex-col items-center justify-center px-6 text-center">
              <span className="flex size-14 items-center justify-center rounded-2xl bg-sky-50 text-sky-700"><FileText size={26} aria-hidden /></span>
              <p className="mt-4 text-base font-semibold text-slate-900">Chưa có bản nháp để xem trước</p>
              <p className="mt-2 max-w-sm text-sm leading-relaxed text-slate-500">Tạo bản nháp từ template đang áp dụng. Thông tin trường, lịch đi và số lượng người đi cùng sẽ được ghép tự động.</p>
              <Button className="mt-5" disabled={busy || !bookingVersionId} onClick={handleCreateDraft}>
                <FileText size={16} aria-hidden /> {busy ? 'Đang tạo…' : 'Tạo bản nháp hợp đồng'}
              </Button>
            </div>
          )}
        </Card>

        <aside className="space-y-5">
          <Card className="border-sky-100 bg-gradient-to-br from-white to-sky-50/50 shadow-sm">
            <div className="flex items-center gap-2 text-sm font-semibold text-slate-900"><ShieldCheck size={18} className="text-sky-700" aria-hidden /> Quy trình ký hợp đồng</div>
            <ol className="mt-4 space-y-4 text-sm">
              <li className="flex gap-3"><span className="flex size-6 shrink-0 items-center justify-center rounded-full bg-sky-700 text-xs font-bold text-white">1</span><span className="leading-relaxed text-slate-700">Tạo và kiểm tra bản nháp từ mẫu hợp đồng.</span></li>
              <li className="flex gap-3"><span className={`flex size-6 shrink-0 items-center justify-center rounded-full text-xs font-bold ${contract ? 'bg-sky-100 text-sky-800' : 'bg-slate-100 text-slate-500'}`}>2</span><span className="leading-relaxed text-slate-700">Tải DOCX, gửi nhà trường ký.</span></li>
              <li className="flex gap-3"><span className={`flex size-6 shrink-0 items-center justify-center rounded-full text-xs font-bold ${file || status === 'SIGNED' ? 'bg-emerald-100 text-emerald-800' : 'bg-slate-100 text-slate-500'}`}>3</span><span className="leading-relaxed text-slate-700">Đính kèm bản scan PDF đã ký để hoàn tất.</span></li>
            </ol>
          </Card>

          {status === 'SIGNED' ? (
            <Card className="border-emerald-200 bg-emerald-50 shadow-sm">
              <CheckCircle2 size={23} className="text-emerald-700" aria-hidden />
              <p className="mt-3 text-sm font-semibold text-emerald-950">Bản ký đã được đính kèm</p>
              <p className="mt-1 text-xs leading-relaxed text-emerald-800">Bạn có thể hoàn tất để xác nhận chuyến tham quan.</p>
              <Button className="mt-4 w-full" to={`/sales/contracts/${contract.id}/submit`} size="sm"><ArrowRight size={15} aria-hidden /> Hoàn tất & xác nhận</Button>
            </Card>
          ) : canUpload ? (
            <Card className="border-slate-200 shadow-sm">
              <p className="text-sm font-semibold text-slate-900">Bản scan đã ký</p>
              <p className="mt-1 text-xs leading-relaxed text-slate-500">Tải lên PDF có chữ ký, tối đa 10MB.</p>
              <label
                className={`mt-4 flex cursor-pointer flex-col items-center justify-center rounded-xl border-2 border-dashed px-4 py-7 text-center transition-colors duration-200 ${dragOver ? 'border-sky-600 bg-sky-50' : file ? 'border-sky-300 bg-sky-50/40' : 'border-slate-200 hover:border-sky-300 hover:bg-slate-50/60'}`}
                onDragOver={(e) => { e.preventDefault(); setDragOver(true) }}
                onDragLeave={() => setDragOver(false)}
                onDrop={(e) => { e.preventDefault(); setDragOver(false); acceptFile(e.dataTransfer.files?.[0]) }}
              >
                <span className="mb-3 flex size-11 items-center justify-center rounded-full bg-sky-50 text-sky-700"><FileUp size={19} aria-hidden /></span>
                <p className="text-sm font-medium text-slate-800">{file ? file.name : 'Chọn hoặc kéo thả PDF'}</p>
                <p className="mt-1 text-xs text-slate-500">Chỉ nhận tệp PDF</p>
                <input hidden type="file" accept="application/pdf" onChange={handleFileChange} />
              </label>
              {fileError ? <p className="mt-2 text-xs text-red-600" role="alert">{fileError}</p> : null}
              <Button className="mt-4 w-full" disabled={!file || !bookingVersionId || busy} onClick={handleAttach}>
                {busy ? 'Đang đính kèm…' : 'Đính kèm & tiếp tục'} <ArrowRight size={15} aria-hidden />
              </Button>
              <Button className="mt-2 w-full" to={`/sales/bookings/${bookingId}`} variant="ghost" size="sm">Quay lại booking</Button>
            </Card>
          ) : <Card className="text-sm leading-relaxed text-slate-600">Trạng thái hợp đồng hiện tại không cho phép upload thêm.</Card>}
        </aside>
      </div>
      <ConfirmDialog
        open={regenerateConfirmOpen}
        title="Áp dụng mẫu hợp đồng hiện hành?"
        description="Nội dung bản nháp hiện tại sẽ được thay bằng mẫu đang áp dụng. Thao tác này chỉ thực hiện khi hợp đồng còn ở trạng thái Nháp."
        confirmText="Áp dụng mẫu"
        cancelText="Giữ bản nháp"
        onClose={() => setRegenerateConfirmOpen(false)}
        onConfirm={handleRegenerateFromActiveTemplate}
      />
    </>
  )
}

export default UploadContractPage
