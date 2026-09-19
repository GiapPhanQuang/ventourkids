import { useEffect, useMemo, useState } from 'react'
import { Eye, FileText, ShieldCheck } from 'lucide-react'

import Card from '../../../shared/components/ui/Card'
import InlineSpinner from '../../../shared/components/ui/InlineSpinner'
import { listOperationPlanInsurances } from '../api/operationPlanInsuranceApi'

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

function statusLabel(status) {
  if (status === 'VERIFIED') return { text: 'Đã xác nhận', className: 'bg-emerald-50 text-emerald-800' }
  if (status === 'PENDING') return { text: 'Chờ xác nhận', className: 'bg-amber-50 text-amber-800' }
  return { text: status || '—', className: 'bg-neutral-100 text-neutral-600' }
}

/**
 * Read-only insurance documents for school representative (ops uploads; TM verifies).
 */
function SchoolInsuranceReadOnlyPanel({ planId }) {
  const [documents, setDocuments] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [previewDocId, setPreviewDocId] = useState(null)

  useEffect(() => {
    if (!planId) {
      setDocuments([])
      setLoading(false)
      return undefined
    }
    let cancelled = false
    setLoading(true)
    setError('')
    listOperationPlanInsurances(planId)
      .then((list) => {
        if (cancelled) return
        const rows = list || []
        setDocuments(rows)
        setPreviewDocId(rows[0]?.id ?? null)
      })
      .catch((err) => {
        if (cancelled) return
        setDocuments([])
        setError(err?.message || 'Không tải được hồ sơ bảo hiểm.')
      })
      .finally(() => {
        if (!cancelled) setLoading(false)
      })
    return () => {
      cancelled = true
    }
  }, [planId])

  const previewDoc = useMemo(
    () => documents.find((d) => d.id === previewDocId) || null,
    [documents, previewDocId],
  )
  const hasVerified = documents.some((d) => d.status === 'VERIFIED')

  return (
    <Card>
      <p className="flex items-center gap-2 text-sm font-semibold text-neutral-900">
        <ShieldCheck size={15} /> Bảo hiểm chuyến đi
      </p>
      <p className="mt-1 text-xs text-neutral-400">
        Chỉ xem — file do đội vận hành tải lên; quản lý tour xác nhận trước khi tour sẵn sàng.
        {hasVerified ? <span className="ml-1 text-emerald-700">Đã có bản được xác nhận.</span> : null}
      </p>

      {loading ? (
        <div className="mt-4 flex items-center gap-2 text-sm text-neutral-500">
          <InlineSpinner size={16} /> Đang tải hồ sơ bảo hiểm…
        </div>
      ) : null}

      {!loading && error ? <p className="mt-4 text-sm text-red-600">{error}</p> : null}

      {!loading && !error && documents.length === 0 ? (
        <p className="mt-4 text-sm text-neutral-500">
          Chưa có file bảo hiểm. Hồ sơ sẽ hiện tại đây sau khi vận hành tải lên.
        </p>
      ) : null}

      {!loading && documents.length > 0 ? (
        <div className="mt-4 grid gap-4 lg:grid-cols-2">
          <div className="space-y-2">
            {documents.map((doc) => {
              const badge = statusLabel(doc.status)
              const selected = previewDocId === doc.id
              return (
                <button
                  key={doc.id}
                  type="button"
                  onClick={() => setPreviewDocId(doc.id)}
                  className={`flex w-full items-start gap-3 rounded-lg border px-3 py-2.5 text-left transition ${
                    selected
                      ? 'border-teal-300 bg-teal-50/60'
                      : 'border-neutral-100 bg-white hover:border-neutral-200'
                  }`}
                >
                  <FileText size={16} className="mt-0.5 shrink-0 text-neutral-400" />
                  <div className="min-w-0 flex-1">
                    <p className="truncate text-sm font-medium text-neutral-900">
                      {doc.originalFilename || 'File bảo hiểm'}
                    </p>
                    <div className="mt-1 flex flex-wrap items-center gap-1.5">
                      <span className={`rounded-full px-2 py-0.5 text-[11px] font-medium ${badge.className}`}>
                        {badge.text}
                      </span>
                      {doc.insurerName ? (
                        <span className="text-[11px] text-neutral-500">{doc.insurerName}</span>
                      ) : null}
                    </div>
                  </div>
                  <Eye size={14} className="mt-1 shrink-0 text-neutral-400" />
                </button>
              )
            })}
          </div>
          <div className="min-h-64">
            {previewDoc ? (
              <>
                <div className="mb-2 flex flex-wrap items-center justify-between gap-2">
                  <p className="truncate text-xs font-medium text-neutral-700">
                    {previewDoc.originalFilename || 'Xem trước'}
                  </p>
                  {previewDoc.url ? (
                    <a
                      href={previewDoc.url}
                      target="_blank"
                      rel="noreferrer"
                      className="inline-flex items-center justify-center rounded-full border border-neutral-300 bg-transparent px-4 py-2 text-xs font-medium text-neutral-950 transition hover:bg-neutral-50"
                    >
                      Mở tab mới
                    </a>
                  ) : null}
                </div>
                <DocumentPreview
                  url={previewDoc.url}
                  filename={previewDoc.originalFilename}
                  className="h-72"
                />
              </>
            ) : (
              <p className="text-sm text-neutral-400">Chọn một file để xem trước.</p>
            )}
          </div>
        </div>
      ) : null}
    </Card>
  )
}

export default SchoolInsuranceReadOnlyPanel
