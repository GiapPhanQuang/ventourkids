import { useEffect, useState } from 'react'
import { ExternalLink, FileDown, FileText } from 'lucide-react'

import Button from '../../../shared/components/ui/Button'
import Drawer from '../../../shared/components/ui/Drawer'
import EmptyState from '../../../shared/components/ui/EmptyState'
import StatusPill from '../../../shared/components/ui/StatusPill'
import { exportContractDoc, getContractForVersion } from '../../booking/api/bookingApi'

const STATUS_LABELS = {
  DRAFT: 'Nháp',
  PENDING_REVIEW: 'Chờ duyệt',
  APPROVED_FOR_SIGNING: 'Đã duyệt, chờ ký',
  SIGNED: 'Đã ký',
  REJECTED: 'Bị từ chối',
}

/**
 * Xem lại hợp đồng cho operator — read-only, mở/đóng nhanh từ bất kỳ tab nào trong Operation Plan
 * workspace (drawer đè lên, không mất ngữ cảnh tab đang làm) thay vì 1 tab riêng hay panel cố định
 * song song (2026-07-24, xem ADR trong trao đổi — chọn drawer để cân bằng "xem nhanh" vs "không
 * chiếm diện tích thao tác").
 */
function ContractDrawer({ open, onClose, bookingVersionId }) {
  const [contract, setContract] = useState(null)
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    if (!open || !bookingVersionId) return
    getContractForVersion(bookingVersionId)
      .then(setContract)
      .catch(() => setContract(null))
      .finally(() => setLoading(false))
  }, [open, bookingVersionId])

  return (
    <Drawer open={open} onClose={onClose} title="Hợp đồng chuyến tham quan">
      {loading ? (
        <p className="text-sm text-neutral-400">Đang tải...</p>
      ) : !contract ? (
        <EmptyState icon={FileText} title="Chưa có hợp đồng" description="Booking này chưa có hợp đồng nào." />
      ) : (
        <div className="space-y-4">
          <div className="flex items-start justify-between gap-3">
            <p className="text-sm font-medium text-neutral-900">{contract.schoolName}</p>
            <StatusPill status={contract.status} label={STATUS_LABELS[contract.status] || contract.status} />
          </div>

          <div className="grid grid-cols-2 gap-3 text-xs text-neutral-500">
            <div>
              <p>Chuyến</p>
              <p className="mt-0.5 font-medium text-neutral-900">{contract.tourSummary || '—'}</p>
            </div>
            <div>
              <p>Ngày khởi hành</p>
              <p className="mt-0.5 font-medium text-neutral-900">{contract.desiredTourDate || '—'}</p>
            </div>
            <div>
              <p>Sĩ số</p>
              <p className="mt-0.5 font-medium text-neutral-900">{contract.numberOfStudents}</p>
            </div>
            <div>
              <p>Giá trị</p>
              <p className="mt-0.5 font-medium text-neutral-900">
                {contract.totalValue != null ? `${Number(contract.totalValue).toLocaleString('vi-VN')} đ` : '—'}
              </p>
            </div>
          </div>

          <div className="flex flex-wrap gap-2">
            <Button
              size="sm"
              variant="outline"
              icon={<FileDown size={14} />}
              onClick={() => exportContractDoc(contract.id)}
            >
              Xuất Word
            </Button>
            {contract.signedFileUrl && (
              <Button
                size="sm"
                variant="outline"
                icon={<ExternalLink size={14} />}
                onClick={() => window.open(contract.signedFileUrl, '_blank', 'noopener')}
              >
                Xem bản đã ký
              </Button>
            )}
          </div>

          {contract.clauses?.length > 0 ? (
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
          ) : (
            <pre className="whitespace-pre-wrap rounded-xl border border-neutral-200 bg-neutral-50/60 p-3 text-sm text-neutral-700">
              {contract.content || 'Chưa có nội dung.'}
            </pre>
          )}
        </div>
      )}
    </Drawer>
  )
}

export default ContractDrawer
