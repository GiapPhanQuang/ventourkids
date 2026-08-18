import { useEffect, useState } from 'react'
import { Flag } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import { toast } from 'sonner'

import DataTable from '../../../shared/components/ui/DataTable'
import EmptyState from '../../../shared/components/ui/EmptyState'
import PageHeader from '../../../shared/components/ui/PageHeader'
import StatusPill from '../../../shared/components/ui/StatusPill'
import { findOperationPlanQueue } from '../api/operationPlanApi'
import { STATUS_LABELS } from '../constants'

/** Tour Manager — list COMPLETED plans for post-tour report & feedback review. */
function CompletedTourReportsPage() {
  const navigate = useNavigate()
  const [plans, setPlans] = useState([])
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    findOperationPlanQueue({ status: 'COMPLETED' })
      .then(setPlans)
      .catch((error) => toast.error(error?.message || 'Không tải được danh sách tour đã hoàn tất.'))
      .finally(() => setLoading(false))
  }, [])

  const columns = [
    {
      key: 'schoolName',
      header: 'Trường',
      render: (p) => <span className="font-medium text-neutral-900">{p.schoolName || '—'}</span>,
    },
    { key: 'plannedDate', header: 'Ngày đi', render: (p) => p.plannedDate || '—' },
    { key: 'expectedStudentCount', header: 'HS', render: (p) => <span className="tabular-nums font-medium text-slate-800">{p.expectedStudentCount ?? '—'}</span> },
    { key: 'expectedTeacherCount', header: 'GV', render: (p) => <span className="tabular-nums font-medium text-slate-800">{p.expectedTeacherCount ?? '—'}</span> },
    { key: 'expectedParentCount', header: 'PH', render: (p) => <span className="tabular-nums font-medium text-slate-800">{p.expectedParentCount ?? '—'}</span> },
    { key: 'expectedTourGuideCount', header: 'HDV', render: (p) => <span className="tabular-nums font-medium text-slate-800">{p.expectedTourGuideCount ?? '—'}</span> },
    {
      key: 'status',
      header: 'Trạng thái',
      render: (p) => <StatusPill status={p.status} label={STATUS_LABELS[p.status]} />,
    },
  ]

  if (loading) return null

  return (
    <>
      <PageHeader
        eyebrow="Quản lý tour"
        title="Báo cáo sau tour"
        description="Các chuyến đã hoàn tất — xem báo cáo vận hành và feedback từ nhà trường / phụ huynh."
      />
      {plans.length > 0 ? (
        <DataTable
          columns={columns}
          rows={plans}
          onRowClick={(p) => navigate(`/tour-manager/operation-plans/${p.id}/post-tour-report`)}
        />
      ) : (
        <EmptyState icon={Flag} title="Chưa có tour hoàn tất" description="Khi plan chuyển COMPLETED sẽ hiện tại đây." />
      )}
    </>
  )
}

export default CompletedTourReportsPage
