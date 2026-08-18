import { useEffect, useState } from 'react'
import { ClipboardCheck } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import { toast } from 'sonner'

import DataTable from '../../../shared/components/ui/DataTable'
import EmptyState from '../../../shared/components/ui/EmptyState'
import PageHeader from '../../../shared/components/ui/PageHeader'
import StatusPill from '../../../shared/components/ui/StatusPill'
import { findOperationPlanQueue } from '../api/operationPlanApi'
import { STATUS_LABELS } from '../constants'

function OperationPlanReviewQueuePage() {
  const navigate = useNavigate()
  const [plans, setPlans] = useState([])
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    findOperationPlanQueue({ status: 'IN_REVIEW' })
      .then(setPlans)
      .catch((error) => toast.error(error?.message || 'Không tải được danh sách chờ duyệt.'))
      .finally(() => setLoading(false))
  }, [])

  const columns = [
    {
      key: 'schoolName',
      header: 'Trường / Tour',
      render: (p) => (
        <div>
          <span className="font-medium text-neutral-900">{p.tourName || p.schoolName || '—'}</span>
          {p.tourName && p.schoolName ? (
            <p className="mt-0.5 text-xs text-neutral-500">{p.schoolName}</p>
          ) : null}
        </div>
      ),
    },
    { key: 'plannedDate', header: 'Ngày đi', render: (p) => p.plannedDate || '—' },
    { key: 'expectedStudentCount', header: 'HS', render: (p) => <span className="tabular-nums font-medium text-slate-800">{p.expectedStudentCount ?? '—'}</span> },
    { key: 'expectedTeacherCount', header: 'GV', render: (p) => <span className="tabular-nums font-medium text-slate-800">{p.expectedTeacherCount ?? '—'}</span> },
    { key: 'expectedParentCount', header: 'PH', render: (p) => <span className="tabular-nums font-medium text-slate-800">{p.expectedParentCount ?? '—'}</span> },
    { key: 'expectedTourGuideCount', header: 'HDV', render: (p) => <span className="tabular-nums font-medium text-slate-800">{p.expectedTourGuideCount ?? '—'}</span> },
    { key: 'status', header: 'Trạng thái', render: (p) => <StatusPill status={p.status} label={STATUS_LABELS[p.status]} /> },
  ]

  if (loading) return null

  return (
    <>
      <PageHeader
        eyebrow="Quản lý tour"
        title="Duyệt kế hoạch vận hành"
        description="Các kế hoạch vận hành operator đã gửi, đang chờ duyệt."
      />
      {plans.length > 0 ? (
        <DataTable columns={columns} rows={plans} onRowClick={(p) => navigate(`/tour-manager/operation-plans/${p.id}/review`)} />
      ) : (
        <EmptyState icon={ClipboardCheck} title="Không có kế hoạch chờ duyệt" />
      )}
    </>
  )
}

export default OperationPlanReviewQueuePage
