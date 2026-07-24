import { useEffect, useState } from 'react'
import { toast } from 'sonner'
import { FileText, ShieldCheck, Trash2, Upload } from 'lucide-react'

import Card from '../../../shared/components/ui/Card'
import EmptyState from '../../../shared/components/ui/EmptyState'
import {
  deleteOperationPlanInsurance,
  listOperationPlanInsurances,
  uploadOperationPlanInsurance,
} from '../api/operationPlanInsuranceApi'

const MAX_SIZE_BYTES = 10 * 1024 * 1024
const ACCEPTED_TYPES = ['application/pdf', 'image/jpeg', 'image/png', 'image/webp']

/**
 * Bảo hiểm du lịch (G16) — chỉ mở sau khi roster đã chốt (OperationPlanWorkspacePage chỉ hiện tab
 * này khi plan.rosterLockedAt != null). Chỉ là danh sách file scan/PDF đính kèm, giống cơ chế
 * signed-file của Contract (xem UploadContractPage) — không có form nhập liệu cấu trúc.
 */
function InsuranceTab({ plan, canEdit }) {
  const [documents, setDocuments] = useState([])
  const [loading, setLoading] = useState(true)
  const [uploading, setUploading] = useState(false)
  const [fileError, setFileError] = useState('')

  const reload = () => {
    listOperationPlanInsurances(plan.id)
      .then(setDocuments)
      .catch(() => setDocuments([]))
      .finally(() => setLoading(false))
  }

  useEffect(() => {
    reload()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [plan.id])

  const handleFileChange = async (event) => {
    const file = event.target.files?.[0]
    event.target.value = ''
    if (!file) return
    if (!ACCEPTED_TYPES.includes(file.type) || file.size > MAX_SIZE_BYTES) {
      setFileError('Chỉ chấp nhận PDF hoặc ảnh (JPG/PNG/WebP), tối đa 10MB.')
      return
    }
    setFileError('')
    setUploading(true)
    try {
      await uploadOperationPlanInsurance(plan.id, file)
      toast.success('Đã tải lên bảo hiểm.')
      reload()
    } catch (error) {
      toast.error(error?.message || 'Tải lên không thành công.')
    } finally {
      setUploading(false)
    }
  }

  const handleDelete = async (documentId) => {
    try {
      await deleteOperationPlanInsurance(plan.id, documentId)
      toast.success('Đã xoá bảo hiểm.')
      setDocuments((list) => list.filter((d) => d.id !== documentId))
    } catch (error) {
      toast.error(error?.message || 'Xoá không thành công.')
    }
  }

  if (!loading && documents.length === 0 && !canEdit) {
    return (
      <EmptyState icon={ShieldCheck} title="Chưa có bảo hiểm nào" description="Chưa có bảo hiểm nào được tải lên." />
    )
  }

  return (
    <div className="space-y-4">
      <p className="text-xs text-neutral-500">
        Tải lên bản scan/PDF bảo hiểm du lịch cho chuyến — nên tải sau khi đã chốt danh sách để biết chắc số người
        cần bảo hiểm.
      </p>

      {canEdit && (
        <Card>
          <label className="flex cursor-pointer flex-col items-center justify-center rounded-xl border-2 border-dashed border-neutral-200 px-6 py-8 text-center hover:bg-neutral-50/60">
            <span className="mb-3 flex size-12 items-center justify-center rounded-full bg-neutral-100">
              <Upload size={20} className="text-neutral-500" />
            </span>
            <p className="text-sm font-medium text-neutral-800">
              {uploading ? 'Đang tải lên…' : 'Bấm để chọn bản scan PDF hoặc ảnh'}
            </p>
            <p className="mt-1 text-xs text-neutral-400">PDF, JPG, PNG — tối đa 10MB</p>
            <input
              hidden
              type="file"
              accept="application/pdf,image/*"
              disabled={uploading}
              onChange={handleFileChange}
            />
          </label>
          {fileError && <p className="mt-2 text-xs text-red-500">{fileError}</p>}
        </Card>
      )}

      {documents.length > 0 ? (
        <div className="grid gap-3 sm:grid-cols-2">
          {documents.map((doc) => (
            <Card key={doc.id} className="flex items-center justify-between gap-3">
              <a
                href={doc.url}
                target="_blank"
                rel="noreferrer"
                className="flex min-w-0 items-center gap-2 text-sm text-neutral-800 hover:text-neutral-950"
              >
                <FileText size={16} className="shrink-0 text-neutral-400" />
                <span className="truncate">{doc.originalFilename}</span>
              </a>
              {canEdit && (
                <button
                  onClick={() => handleDelete(doc.id)}
                  className="shrink-0 text-neutral-400 hover:text-red-500"
                  title="Xoá bảo hiểm"
                >
                  <Trash2 size={15} />
                </button>
              )}
            </Card>
          ))}
        </div>
      ) : (
        !loading && (
          <EmptyState icon={ShieldCheck} title="Chưa có bảo hiểm nào" description="Tải lên ở khung phía trên." />
        )
      )}
    </div>
  )
}

export default InsuranceTab
