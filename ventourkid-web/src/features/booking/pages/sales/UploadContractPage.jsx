import { useEffect, useState } from 'react'
import { FileUp } from 'lucide-react'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import { getActiveProposal, uploadContract } from '../../api/bookingApi'

const MAX_SIZE_BYTES = 10 * 1024 * 1024

function UploadContractPage() {
  // Route /sales/bookings/:id/contract/upload cung cấp bookingId — hợp đồng gắn với
  // BookingVersion (ADR-02/04), nên phải resolve version active của booking này trước.
  const { id: bookingId } = useParams()
  const navigate = useNavigate()
  const [bookingVersionId, setBookingVersionId] = useState(null)
  const [file, setFile] = useState(null)
  const [error, setError] = useState('')
  const [uploading, setUploading] = useState(false)

  useEffect(() => {
    getActiveProposal(bookingId)
      .then((proposal) => setBookingVersionId(proposal.id))
      .catch((err) => toast.error(err?.message || 'Không tìm thấy đề xuất đã chấp nhận cho booking này.'))
  }, [bookingId])

  const handleFileChange = (event) => {
    const selected = event.target.files?.[0]
    if (!selected) return
    if (selected.type !== 'application/pdf' || selected.size > MAX_SIZE_BYTES) {
      setError('Chỉ chấp nhận file PDF, tối đa 10MB.')
      setFile(null)
      return
    }
    setError('')
    setFile(selected)
  }

  const handleContinue = async () => {
    setUploading(true)
    try {
      const contract = await uploadContract(bookingVersionId, file)
      toast.success('Đã upload hợp đồng.')
      navigate(`/sales/contracts/${contract.id}/submit`)
    } catch (err) {
      toast.error(err?.message || 'Upload hợp đồng thất bại.')
    } finally {
      setUploading(false)
    }
  }

  return (
    <>
      <PageHeader
        crumbs={[
          { label: 'Booking Queue', to: '/sales/bookings' },
          { label: bookingId, to: `/sales/bookings/${bookingId}` },
          { label: 'Upload hợp đồng' },
        ]}
        title="Upload Hợp đồng"
        description="Đề xuất đã được nhà trường chấp nhận. Upload file hợp đồng PDF để gửi Tour Manager duyệt."
      />
      <Card className="max-w-xl">
        <label className="flex cursor-pointer flex-col items-center justify-center rounded-xl border-2 border-dashed border-neutral-200 px-6 py-14 text-center hover:bg-neutral-50/60">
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
        {error && <p className="mt-2 text-xs text-red-500">{error}</p>}
        <div className="mt-5 flex gap-2">
          <Button disabled={!file || !bookingVersionId || uploading} onClick={handleContinue}>
            Tiếp tục
          </Button>
          <Button to={`/sales/bookings/${bookingId}`} variant="ghost">
            Huỷ
          </Button>
        </div>
      </Card>
    </>
  )
}

export default UploadContractPage
