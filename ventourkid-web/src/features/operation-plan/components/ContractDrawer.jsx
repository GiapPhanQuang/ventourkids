import { useEffect, useState } from 'react'
import { ExternalLink, FileText } from 'lucide-react'

import Button from '../../../shared/components/ui/Button'
import Drawer from '../../../shared/components/ui/Drawer'
import EmptyState from '../../../shared/components/ui/EmptyState'
import StatusPill from '../../../shared/components/ui/StatusPill'
import { exportContractDoc, getContractForVersion } from '../../booking/api/bookingApi'

const STATUS_LABELS = {
  DRAFT: 'Nháp',
  PENDING_REVIEW: 'Chờ duyệt',
  APPROVED_FOR_SIGNING: 'Chờ ký',
  SIGNED: 'Đã ký',
  REJECTED: 'Bị từ chối',
}

/**
 * Xem hợp đồng trong op-plan — ưu tiên nhúng PDF đã ký (luồng upload-only).
 */
function ContractDrawer({ open, onClose, bookingVersionId }) {
  const [contract, setContract] = useState(null)
  const [loading, setLoading] = useState(false)
  const [pdfFailed, setPdfFailed] = useState(false)

  useEffect(() => {
    if (!open || !bookingVersionId) return
    let cancelled = false
    setLoading(true)
    setPdfFailed(false)
    getContractForVersion(bookingVersionId)
      .then((data) => {
        if (!cancelled) setContract(data)
      })
      .catch(() => {
        if (!cancelled) setContract(null)
      })
      .finally(() => {
        if (!cancelled) setLoading(false)
      })
    return () => {
      cancelled = true
    }
  }, [open, bookingVersionId])

  const hasSignedPdf = Boolean(contract?.signedFileUrl)
  const hasTextContent = Boolean(contract?.content?.trim()) || (contract?.clauses?.length > 0)
  const canExportWord = hasTextContent

  return (
    <Drawer
      open={open}
      onClose={onClose}
      title="Hợp đồng chuyến tham quan"
      widthClassName={hasSignedPdf ? 'w-full max-w-3xl' : 'w-full max-w-md'}
    >
      {loading ? (
        <p className="text-sm text-neutral-400">Đang tải...</p>
      ) : !contract ? (
        <EmptyState icon={FileText} title="Chưa có hợp đồng" description="Booking này chưa có hợp đồng nào." />
      ) : (
        <div className="space-y-4">
          <div className="flex items-start justify-between gap-3">
            <p className="text-sm font-medium text-neutral-900">{contract.schoolName || '—'}</p>
            <StatusPill status={contract.status} label={STATUS_LABELS[contract.status] || contract.status} />
          </div>

          <div className="grid grid-cols-2 gap-3 text-xs text-neutral-500">
            <div className="col-span-2">
              <p>Chuyến / lịch trình</p>
              <p className="mt-0.5 font-medium leading-relaxed text-neutral-900">
                {contract.tourSummary || '—'}
              </p>
            </div>
            <div>
              <p>Ngày khởi hành</p>
              <p className="mt-0.5 font-medium text-neutral-900">{contract.desiredTourDate || '—'}</p>
            </div>
            <div>
              <p>Sĩ số</p>
              <p className="mt-0.5 font-medium text-neutral-900">{contract.numberOfStudents ?? '—'}</p>
            </div>
            <div className="col-span-2">
              <p>Giá trị</p>
              <p className="mt-0.5 font-medium text-neutral-900">
                {contract.totalValue != null ? `${Number(contract.totalValue).toLocaleString('vi-VN')} đ` : '—'}
              </p>
            </div>
          </div>

          <div className="flex flex-wrap gap-2">
            {hasSignedPdf ? (
              <Button
                size="sm"
                variant="outline"
                icon={<ExternalLink size={14} />}
                onClick={() => window.open(contract.signedFileUrl, '_blank', 'noopener')}
              >
                Mở PDF tab mới
              </Button>
            ) : null}
            {canExportWord ? (
              <Button
                size="sm"
                variant="outline"
                icon={<FileText size={14} />}
                onClick={() => exportContractDoc(contract.id)}
              >
                Xuất Word
              </Button>
            ) : null}
          </div>

          {hasSignedPdf ? (
            <div className="space-y-2">
              <p className="text-xs font-medium text-neutral-600">Bản hợp đồng đã ký (PDF)</p>
              {pdfFailed ? (
                <div className="rounded-xl border border-amber-200 bg-amber-50 px-4 py-6 text-center">
                  <p className="text-sm text-amber-900">Trình duyệt không nhúng được PDF.</p>
                  <Button
                    className="mt-3"
                    size="sm"
                    onClick={() => window.open(contract.signedFileUrl, '_blank', 'noopener')}
                  >
                    Mở file PDF
                  </Button>
                </div>
              ) : (
                <iframe
                  title="Hợp đồng đã ký"
                  src={contract.signedFileUrl}
                  className="h-[70vh] w-full rounded-xl border border-neutral-200 bg-neutral-50"
                  onError={() => setPdfFailed(true)}
                />
              )}
            </div>
          ) : contract.clauses?.length > 0 ? (
            <div className="space-y-3">
              {contract.clauses.map((clause, i) => (
                <div key={i} className="rounded-xl border border-neutral-200 p-3">
                  <p className="text-xs font-semibold uppercase tracking-wide text-neutral-500">
                    Điều {i + 1}. {clause.heading}
                  </p>
                  <p className="mt-1.5 whitespace-pre-wrap text-sm text-neutral-700">{clause.body}</p>
                </div>
              ))}
            </div>
          ) : hasTextContent ? (
            <pre className="whitespace-pre-wrap rounded-xl border border-neutral-200 bg-neutral-50/60 p-3 text-sm text-neutral-700">
              {contract.content}
            </pre>
          ) : (
            <EmptyState
              icon={FileText}
              title="Chưa có bản đã ký"
              description="Hợp đồng chưa đính kèm file PDF scan."
            />
          )}
        </div>
      )}
    </Drawer>
  )
}

export default ContractDrawer
