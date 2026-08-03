import { useEffect, useState } from 'react'
import { CheckCircle2, FileUp } from 'lucide-react'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import StatusPill from '../../../../shared/components/ui/StatusPill'
import BookingSummaryHeader from '../../components/BookingSummaryHeader'
import {
  attachSignedFile,
  createContractDraft,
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

  const reload = () => {
    getBooking(bookingId).then(setBooking).catch(() => setBooking(null))
    getActiveProposal(bookingId)
      .then((proposal) => {
        setBookingVersionId(proposal.id)
        getContractForVersion(proposal.id).then(setContract).catch(() => setContract(null))
      })
      .catch((err) => toast.error(err?.message || 'Không tìm thấy đề xuất của booking này.'))
  }

  useEffect(reload, [bookingId])

  const handleFileChange = (event) => {
    const selected = event.target.files?.[0]
    if (!selected) return
    if (selected.type !== 'application/pdf' || selected.size > MAX_SIZE_BYTES) {
      setFileError('Chỉ chấp nhận file PDF, tối đa 10MB.')
      setFile(null)
      return
    }
    setFileError('')
    setFile(selected)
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

  const status = contract?.status
  const canUpload = !contract || ['DRAFT', 'PENDING_REVIEW', 'APPROVED_FOR_SIGNING'].includes(status)

  return (
    <>
      <PageHeader
        crumbs={[
          { label: 'Danh sách booking', to: '/sales/bookings' },
          { label: bookingId, to: `/sales/bookings/${bookingId}` },
          { label: 'Hợp đồng' },
        ]}
        title="Upload hợp đồng đã ký"
        description="Đính kèm bản scan PDF đã ký với trường, rồi hoàn tất để xác nhận chuyến."
        onRefresh={reload}
        actions={contract ? <StatusPill status={contract.status} /> : null}
      />

      <BookingSummaryHeader booking={booking} />

      <Card className="max-w-2xl">
        {status === 'SIGNED' ? (
          <div className="flex items-center justify-between gap-3 rounded-xl bg-emerald-50 px-4 py-3">
            <p className="flex items-center gap-2 text-sm text-emerald-700">
              <CheckCircle2 size={15} /> Bản ký đã đính kèm — sang bước hoàn tất.
            </p>
            <Button to={`/sales/contracts/${contract.id}/submit`} size="sm">
              Hoàn tất & xác nhận
            </Button>
          </div>
        ) : canUpload ? (
          <>
            <p className="text-sm font-semibold text-neutral-900">Đính kèm hợp đồng đã ký (PDF)</p>
            <p className="mt-1 text-xs text-neutral-400">
              In và ký ngoài hệ thống với nhà trường, sau đó upload bản scan tại đây.
            </p>
            <label className="mt-4 flex cursor-pointer flex-col items-center justify-center rounded-xl border-2 border-dashed border-neutral-200 px-6 py-10 text-center hover:bg-neutral-50/60">
              <span className="mb-3 flex size-12 items-center justify-center rounded-full bg-neutral-100">
                <FileUp size={20} className="text-neutral-500" />
              </span>
              <p className="text-sm font-medium text-neutral-800">
                {file ? file.name : 'Bấm để chọn bản scan PDF đã ký'}
              </p>
              <p className="mt-1 text-xs text-neutral-400">tối đa 10MB</p>
              <input hidden type="file" accept="application/pdf" onChange={handleFileChange} />
            </label>
            {fileError && <p className="mt-2 text-xs text-red-500">{fileError}</p>}
            <div className="mt-4 flex gap-2">
              <Button disabled={!file || !bookingVersionId || busy} onClick={handleAttach}>
                Đính kèm & tiếp tục
              </Button>
              <Button to={`/sales/bookings/${bookingId}`} variant="ghost">
                Quay lại
              </Button>
            </div>
          </>
        ) : (
          <p className="text-sm text-neutral-600">Trạng thái hợp đồng hiện tại không cho phép upload thêm.</p>
        )}
      </Card>
    </>
  )
}

export default UploadContractPage
