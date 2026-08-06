import { useEffect, useMemo, useState } from 'react'
import { toast } from 'sonner'
import { Eye, FileText, ShieldCheck, Trash2, Upload, X } from 'lucide-react'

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

const isPdfName = (name = '') => /\.pdf$/i.test(name)
const isImageName = (name = '') => /\.(jpe?g|png|webp)$/i.test(name)

function DocumentPreview({ url, filename, className = '' }) {
  if (!url) {
    return (
      <div className={`flex items-center justify-center rounded-lg bg-neutral-50 text-xs text-neutral-400 ${className}`}>
        Không có bản xem trước
      </div>
    )
  }
  if (isPdfName(filename) || url.toLowerCase().includes('.pdf')) {
    return (
      <iframe
        title={filename || 'Xem trước bảo hiểm'}
        src={url}
        className={`w-full rounded-lg border border-neutral-200 bg-white ${className}`}
      />
    )
  }
  if (isImageName(filename)) {
    return (
      <img
        src={url}
        alt={filename || 'Bản scan bảo hiểm'}
        className={`mx-auto max-h-full w-full rounded-lg border border-neutral-200 object-contain ${className}`}
      />
    )
  }
  return (
    <div className={`flex flex-col items-center justify-center gap-2 rounded-lg bg-neutral-50 p-4 text-center ${className}`}>
      <FileText size={28} className="text-neutral-400" />
      <p className="text-xs text-neutral-500">Không xem trước được định dạng này.</p>
      <a href={url} target="_blank" rel="noreferrer" className="text-xs font-medium text-teal-700 hover:underline">
        Mở file
      </a>
    </div>
  )
}

/**
 * Bảo hiểm cả đoàn (G16) — upload PDF/ảnh; preview cho Operator + TM; TM xác nhận VERIFIED.
 */
function InsuranceTab({ plan, canEdit, canVerify = false }) {
  const [documents, setDocuments] = useState([])
  const [loading, setLoading] = useState(true)
  const [uploading, setUploading] = useState(false)
  const [verifyingId, setVerifyingId] = useState(null)
  const [fileError, setFileError] = useState('')
  const [pendingFile, setPendingFile] = useState(null)
  const [pendingPreviewUrl, setPendingPreviewUrl] = useState(null)
  const [previewDocId, setPreviewDocId] = useState(null)

  const reload = () => {
    listOperationPlanInsurances(plan.id)
      .then((list) => {
        setDocuments(list)
        setPreviewDocId((current) => {
          if (current && list.some((d) => d.id === current)) return current
          return list[0]?.id ?? null
        })
      })
      .catch(() => setDocuments([]))
      .finally(() => setLoading(false))
  }

  useEffect(() => {
    reload()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [plan.id])

  useEffect(() => {
    if (!pendingFile) {
      setPendingPreviewUrl(null)
      return undefined
    }
    const objectUrl = URL.createObjectURL(pendingFile)
    setPendingPreviewUrl(objectUrl)
    setPreviewDocId(null)
    return () => URL.revokeObjectURL(objectUrl)
  }, [pendingFile])

  const handleFilePick = (event) => {
    const file = event.target.files?.[0]
    event.target.value = ''
    if (!file) return
    if (!ACCEPTED_TYPES.includes(file.type) || file.size > MAX_SIZE_BYTES) {
      setFileError('Chỉ chấp nhận PDF hoặc ảnh (JPG/PNG/WebP), tối đa 10MB.')
      setPendingFile(null)
      return
    }
    setFileError('')
    setPendingFile(file)
  }

  const clearPending = () => {
    setPendingFile(null)
    setFileError('')
    if (documents[0]) setPreviewDocId(documents[0].id)
  }

  const handleUpload = async () => {
    if (!pendingFile) {
      toast.warning('Chọn file scan/PDF bảo hiểm.')
      return
    }
    setUploading(true)
    try {
      await uploadOperationPlanInsurance(plan.id, pendingFile)
      toast.success('Đã tải lên bảo hiểm (chờ TM xác nhận).')
      clearPending()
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
      setDocuments((list) => {
        const next = list.filter((d) => d.id !== documentId)
        setPreviewDocId((current) => (current === documentId ? next[0]?.id ?? null : current))
        return next
      })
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

  const selectDocument = (documentId) => {
    setPendingFile(null)
    setPreviewDocId(documentId)
  }

  const hasVerified = useMemo(() => documents.some((d) => d.status === 'VERIFIED'), [documents])
  const previewDoc = documents.find((d) => d.id === previewDocId) || null
  const showingPending = Boolean(pendingPreviewUrl)
  const previewTitle = showingPending
    ? pendingFile?.name || 'File mới chọn'
    : previewDoc?.originalFilename || null

  if (!loading && documents.length === 0 && !canEdit) {
    return (
      <EmptyState icon={ShieldCheck} title="Chưa có bảo hiểm nào" description="Chưa có bảo hiểm nào được tải lên." />
    )
  }

  return (
    <div className="space-y-4">
      <p className="text-xs text-neutral-500">
        Tải scan/PDF bảo hiểm cả đoàn. Gate G16 cần ít nhất một file ở trạng thái <b>VERIFIED</b> (Tour Manager xác nhận).
        {hasVerified ? <span className="ml-1 text-emerald-700">Đã có bản VERIFIED.</span> : null}
      </p>

      <div className="grid gap-4 lg:grid-cols-2">
        {/* Left: upload + document list */}
        <div className="space-y-3">
          {canEdit && (
            <Card>
              <p className="mb-3 text-sm font-medium text-neutral-800">Thêm bảo hiểm cả đoàn</p>
              <div className="flex flex-col gap-3">
                <label className="flex cursor-pointer flex-col items-center justify-center rounded-xl border-2 border-dashed border-neutral-200 bg-neutral-50 px-4 py-6 text-center hover:bg-neutral-100/80">
                  <span className="mb-2 flex size-10 items-center justify-center rounded-full bg-neutral-100">
                    {uploading ? <InlineSpinner size={18} /> : <Upload size={18} className="text-neutral-500" />}
                  </span>
                  <p className="text-sm font-medium text-neutral-800">
                    {pendingFile ? pendingFile.name : 'Chọn bản scan PDF hoặc ảnh'}
                  </p>
                  <p className="mt-1 text-xs text-neutral-400">PDF, JPG, PNG — tối đa 10MB</p>
                  <input
                    hidden
                    type="file"
                    accept="application/pdf,image/jpeg,image/png,image/webp"
                    disabled={uploading}
                    onChange={handleFilePick}
                  />
                </label>

                {fileError && <p className="text-xs text-red-500">{fileError}</p>}

                <div className="flex flex-wrap justify-end gap-2">
                  {pendingFile && (
                    <Button size="sm" variant="outline" icon={<X size={14} />} onClick={clearPending}>
                      Bỏ chọn
                    </Button>
                  )}
                  <Button
                    size="sm"
                    disabled={uploading || !pendingFile}
                    icon={uploading ? <InlineSpinner size={14} /> : <Upload size={14} />}
                    onClick={handleUpload}
                  >
                    {uploading ? 'Đang tải lên…' : 'Tải lên bảo hiểm'}
                  </Button>
                </div>
              </div>
            </Card>
          )}

          {documents.length > 0 ? (
            <div className="space-y-2">
              {documents.map((doc) => {
                const verified = doc.status === 'VERIFIED'
                const selected = !showingPending && previewDocId === doc.id
                return (
                  <Card
                    key={doc.id}
                    className={`flex flex-col gap-2 ${selected ? 'ring-2 ring-teal-500/40' : ''}`}
                  >
                    <button
                      type="button"
                      onClick={() => selectDocument(doc.id)}
                      className="flex w-full items-center justify-between gap-3 text-left"
                    >
                      <span className="flex min-w-0 items-center gap-2 text-sm text-neutral-800">
                        <FileText size={16} className="shrink-0 text-neutral-400" />
                        <span className="truncate">{doc.originalFilename}</span>
                      </span>
                      <span
                        className={`shrink-0 rounded px-1.5 py-0.5 text-[10px] font-medium ${
                          verified ? 'bg-emerald-50 text-emerald-800' : 'bg-amber-50 text-amber-800'
                        }`}
                      >
                        {verified ? 'VERIFIED' : 'PENDING'}
                      </span>
                    </button>

                    <div className="flex flex-wrap justify-end gap-2">
                      <Button
                        size="sm"
                        variant="outline"
                        icon={<Eye size={14} />}
                        onClick={() => selectDocument(doc.id)}
                      >
                        Xem
                      </Button>
                      {canVerify && !verified && (
                        <Button
                          size="sm"
                          variant="outline"
                          icon={verifyingId === doc.id ? <InlineSpinner size={14} /> : <ShieldCheck size={14} />}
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
          ) : canEdit ? (
            <p className="text-xs text-neutral-400">Chưa có file bảo hiểm nào được tải lên.</p>
          ) : null}
        </div>

        {/* Right: preview pane */}
        <Card className="flex min-h-[28rem] flex-col gap-3 lg:sticky lg:top-4 lg:h-[calc(100vh-10rem)]">
          <div className="flex items-center justify-between gap-2">
            <p className="truncate text-sm font-medium text-neutral-800">
              {previewTitle || 'Xem trước bảo hiểm'}
            </p>
            {showingPending ? (
              <span className="shrink-0 rounded bg-sky-50 px-1.5 py-0.5 text-[10px] font-medium text-sky-800">
                Chưa tải lên
              </span>
            ) : previewDoc ? (
              <span
                className={`shrink-0 rounded px-1.5 py-0.5 text-[10px] font-medium ${
                  previewDoc.status === 'VERIFIED'
                    ? 'bg-emerald-50 text-emerald-800'
                    : 'bg-amber-50 text-amber-800'
                }`}
              >
                {previewDoc.status === 'VERIFIED' ? 'VERIFIED' : 'PENDING'}
              </span>
            ) : null}
          </div>

          <div className="min-h-0 flex-1">
            {showingPending ? (
              <DocumentPreview
                url={pendingPreviewUrl}
                filename={pendingFile?.name}
                className="h-full min-h-[24rem]"
              />
            ) : previewDoc ? (
              <DocumentPreview
                url={previewDoc.url}
                filename={previewDoc.originalFilename}
                className="h-full min-h-[24rem]"
              />
            ) : (
              <div className="flex h-full min-h-[24rem] flex-col items-center justify-center gap-2 rounded-lg bg-neutral-50 text-center">
                <Eye size={28} className="text-neutral-300" />
                <p className="text-xs text-neutral-400">
                  {canEdit ? 'Chọn file để xem trước hoặc tải lên.' : 'Chọn một file bên trái để xem.'}
                </p>
              </div>
            )}
          </div>
        </Card>
      </div>
    </div>
  )
}

export default InsuranceTab
