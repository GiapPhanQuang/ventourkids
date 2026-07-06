import { useEffect, useState } from 'react'
import { FileUp, Printer } from 'lucide-react'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import { attachSignedFile, createContractDraft, getActiveProposal } from '../../api/bookingApi'

const MAX_SIZE_BYTES = 10 * 1024 * 1024

function UploadContractPage() {
  // Route /sales/bookings/:id/contract/upload cung cấp bookingId — hợp đồng gắn với
  // BookingVersion (ADR-02/04), nên phải resolve version active của booking này trước.
  const { id: bookingId } = useParams()
  const navigate = useNavigate()
  const [bookingVersionId, setBookingVersionId] = useState(null)
  const [contract, setContract] = useState(null)
  const [draftContent, setDraftContent] = useState('')
  const [creating, setCreating] = useState(false)
  const [file, setFile] = useState(null)
  const [fileError, setFileError] = useState('')
  const [attaching, setAttaching] = useState(false)

  useEffect(() => {
    getActiveProposal(bookingId)
      .then((proposal) => setBookingVersionId(proposal.id))
      .catch((err) => toast.error(err?.message || 'Không tìm thấy đề xuất đã chấp nhận cho booking này.'))
  }, [bookingId])

  const handleCreateDraft = async () => {
    setCreating(true)
    try {
      // Để trống nội dung -> backend tự sinh từ thông tin booking/đề xuất đã chấp nhận.
      const created = await createContractDraft(bookingVersionId, { content: draftContent })
      setContract(created)
      toast.success('Đã tạo hợp đồng nháp. In ra để ký với nhà trường, sau đó đính kèm bản scan bên dưới.')
    } catch (err) {
      toast.error(err?.message || 'Không thể tạo hợp đồng.')
    } finally {
      setCreating(false)
    }
  }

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

  const handleAttachAndContinue = async () => {
    setAttaching(true)
    try {
      const updated = await attachSignedFile(contract.id, file)
      toast.success('Đã đính kèm bản hợp đồng đã ký.')
      navigate(`/sales/contracts/${updated.id}/submit`)
    } catch (err) {
      toast.error(err?.message || 'Đính kèm file thất bại.')
    } finally {
      setAttaching(false)
    }
  }

  return (
    <>
      <PageHeader
        crumbs={[
          { label: 'Booking Queue', to: '/sales/bookings' },
          { label: bookingId, to: `/sales/bookings/${bookingId}` },
          { label: 'Hợp đồng' },
        ]}
        title="Tạo & Upload Hợp đồng"
        description="Đề xuất đã được nhà trường chấp nhận. Tạo nội dung hợp đồng, in ra ký với nhà trường, rồi đính kèm bản scan đã ký."
      />

      <Card className="max-w-2xl">
        <p className="text-sm font-semibold text-neutral-900">Bước 1 — Nội dung hợp đồng</p>
        {!contract ? (
          <>
            <textarea
              rows={8}
              className="mt-3 w-full rounded-xl border border-neutral-200 px-4 py-2.5 text-sm outline-none"
              placeholder="Để trống để hệ thống tự sinh nội dung từ thông tin booking/đề xuất đã chấp nhận — bạn có thể tự viết nội dung khác nếu muốn."
              value={draftContent}
              onChange={(event) => setDraftContent(event.target.value)}
            />
            <div className="mt-3">
              <Button disabled={!bookingVersionId || creating} onClick={handleCreateDraft}>
                Tạo hợp đồng nháp
              </Button>
            </div>
          </>
        ) : (
          <>
            <pre className="mt-3 max-h-96 overflow-y-auto whitespace-pre-wrap rounded-xl border border-neutral-200 bg-neutral-50/60 p-4 text-sm text-neutral-700">
              {contract.content}
            </pre>
            <div className="mt-3">
              <Button variant="outline" icon={<Printer size={14} />} onClick={() => window.print()}>
                In hợp đồng
              </Button>
            </div>
          </>
        )}
      </Card>

      {contract && (
        <Card className="mt-6 max-w-2xl">
          <p className="text-sm font-semibold text-neutral-900">Bước 2 — Đính kèm bản đã ký</p>
          <p className="mt-1 text-xs text-neutral-400">
            Sau khi in và ký tay với nhà trường, scan lại và upload file PDF tại đây.
          </p>
          <label className="mt-3 flex cursor-pointer flex-col items-center justify-center rounded-xl border-2 border-dashed border-neutral-200 px-6 py-14 text-center hover:bg-neutral-50/60">
            <span className="mb-4 flex size-12 items-center justify-center rounded-full bg-neutral-100">
              <FileUp size={20} className="text-neutral-500" />
            </span>
            <p className="text-sm font-medium text-neutral-800">{file ? file.name : 'Bấm để chọn file PDF hợp đồng'}</p>
            <p className="mt-1 text-xs text-neutral-400">tối đa 10MB</p>
            <input hidden type="file" accept="application/pdf" onChange={handleFileChange} />
            <span className="mt-4 inline-flex items-center justify-center gap-2 rounded-full border border-neutral-300 px-4 py-2 text-xs font-medium text-neutral-950">
              Chọn file
            </span>
          </label>
          {fileError && <p className="mt-2 text-xs text-red-500">{fileError}</p>}
          <div className="mt-5 flex gap-2">
            <Button disabled={!file || attaching} onClick={handleAttachAndContinue}>
              Đính kèm & tiếp tục
            </Button>
            <Button to={`/sales/bookings/${bookingId}`} variant="ghost">
              Huỷ
            </Button>
          </div>
        </Card>
      )}
    </>
  )
}

export default UploadContractPage
