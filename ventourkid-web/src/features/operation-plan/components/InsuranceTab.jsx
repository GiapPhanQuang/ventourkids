import { useEffect, useState } from 'react'
import { toast } from 'sonner'
import { FileText, ShieldCheck, Trash2, Upload } from 'lucide-react'

import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import EmptyState from '../../../shared/components/ui/EmptyState'
import InlineSpinner from '../../../shared/components/ui/InlineSpinner'
import {
  deleteOperationPlanInsurance,
  listOperationPlanInsurances,
  uploadOperationPlanInsurance,
  verifyOperationPlanInsurance,
} from '../api/operationPlanInsuranceApi'

const MAX_SIZE_BYTES = 10 * 1024 * 1024
const ACCEPTED_TYPES = ['application/pdf', 'image/jpeg', 'image/png', 'image/webp']

/**
 * Bảo hiểm du lịch (G16) — upload PENDING; TM (canVerify) xác nhận VERIFIED.
 */
function InsuranceTab({ plan, canEdit, canVerify = false }) {
  const [documents, setDocuments] = useState([])
  const [loading, setLoading] = useState(true)
  const [uploading, setUploading] = useState(false)
  const [verifyingId, setVerifyingId] = useState(null)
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
      toast.success('Đã tải lên bảo hiểm (chờ TM xác nhận).')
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

  const handleVerify = async (documentId) => {
    setVerifyingId(documentId)
    try {
      await verifyOperationPlanInsurance(plan.id, documentId)
      toast.success('Đã xác nhận bảo hiểm (VERIFIED).')
      reload()
    } catch (error) {
      toast.error(error?.message || 'Xác nhận không thành công.')
    } finally {
      setVerifyingId(null)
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
        Tải scan/PDF bảo hiểm sau khi chốt sĩ số. Gate G16 cần ít nhất một file ở trạng thái{' '}
        <b>VERIFIED</b> (Tour Manager xác nhận).
      </p>

      {canEdit && (
        <Card>
          <label className="flex cursor-pointer flex-col items-center justify-center rounded-xl border-2 border-dashed border-neutral-200 px-6 py-8 text-center hover:bg-neutral-50/60">
            <span className="mb-3 flex size-12 items-center justify-center rounded-full bg-neutral-100">
              {uploading ? (
                <InlineSpinner size={20} />
              ) : (
                <Upload size={20} className="text-neutral-500" />
              )}
            </span>
            <p className="text-sm font-medium text-neutral-800">
              {uploading ? 'Đang tải lên… vui lòng chờ' : 'Bấm để chọn bản scan PDF hoặc ảnh'}
            </p>
            <p className="mt-1 text-xs text-neutral-400">PDF, JPG, PNG — tối đa 10MB · sau upload = PENDING</p>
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
          {documents.map((doc) => {
            const verified = doc.status === 'VERIFIED'
            return (
              <Card key={doc.id} className="flex flex-col gap-2">
                <div className="flex items-center justify-between gap-3">
                  <a
                    href={doc.url}
                    target="_blank"
                    rel="noreferrer"
                    className="flex min-w-0 items-center gap-2 text-sm text-neutral-800 hover:text-neutral-950"
                  >
                    <FileText size={16} className="shrink-0 text-neutral-400" />
                    <span className="truncate">{doc.originalFilename}</span>
                  </a>
                  <span
                    className={`shrink-0 rounded px-1.5 py-0.5 text-[10px] font-medium ${
                      verified ? 'bg-emerald-50 text-emerald-800' : 'bg-amber-50 text-amber-800'
                    }`}
                  >
                    {verified ? 'VERIFIED' : 'PENDING'}
                  </span>
                </div>
                <div className="flex flex-wrap justify-end gap-2">
                  {canVerify && !verified && (
                    <Button
                      size="sm"
                      variant="outline"
                      icon={
                        verifyingId === doc.id ? (
                          <InlineSpinner size={14} />
                        ) : (
                          <ShieldCheck size={14} />
                        )
                      }
                      disabled={verifyingId === doc.id}
                      onClick={() => handleVerify(doc.id)}
                    >
                      {verifyingId === doc.id ? 'Đang xác nhận…' : 'Xác nhận'}
                    </Button>
                  )}
                  {canEdit && (
                    <button
                      type="button"
                      onClick={() => handleDelete(doc.id)}
                      className="inline-flex items-center gap-1 rounded-lg px-2 py-1 text-xs text-red-600 hover:bg-red-50"
                    >
                      <Trash2 size={14} /> Xoá
                    </button>
                  )}
                </div>
              </Card>
            )
          })}
        </div>
      ) : null}
    </div>
  )
}

export default InsuranceTab
