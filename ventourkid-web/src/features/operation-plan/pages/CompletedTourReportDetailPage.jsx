import { useCallback, useEffect, useState } from 'react'
import { Download, RefreshCw } from 'lucide-react'
import { useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import EmptyState from '../../../shared/components/ui/EmptyState'
import PageHeader from '../../../shared/components/ui/PageHeader'
import StatusPill from '../../../shared/components/ui/StatusPill'
import { getOperationPlan } from '../api/operationPlanApi'
import {
  exportClosingReportDoc,
  getTourClosingChecklist,
} from '../api/tourClosingApi'
import { STATUS_LABELS } from '../constants'
import { ClosingReportView } from '../components/ClosingTab'
import { OpPlanTableSkeleton } from '../components/OpPlanLoadingSkeleton'
import { OP_PLAN_UI } from '../components/opPlanUi'

/** Tour Manager — read-only post-tour report + feedback for a COMPLETED plan. */
function CompletedTourReportDetailPage() {
  const { id } = useParams()
  const [plan, setPlan] = useState(null)
  const [checklist, setChecklist] = useState(null)
  const [loading, setLoading] = useState(true)
  const [busy, setBusy] = useState(false)

  const load = useCallback(() => {
    setLoading(true)
    Promise.all([getOperationPlan(id), getTourClosingChecklist(id)])
      .then(([planData, closing]) => {
        setPlan(planData)
        setChecklist(closing)
      })
      .catch((error) => toast.error(error?.message || 'Không tải được báo cáo sau tour.'))
      .finally(() => setLoading(false))
  }, [id])

  useEffect(() => {
    load()
  }, [load])

  if (loading) return <OpPlanTableSkeleton />

  if (!plan) {
    return (
      <EmptyState
        title="Không tìm thấy kế hoạch"
        action={<Button to="/tour-manager/post-tour-reports">Quay lại danh sách</Button>}
      />
    )
  }

  if (plan.status !== 'COMPLETED') {
    return (
      <>
        <PageHeader
          crumbs={[
            { label: 'Báo cáo sau tour', to: '/tour-manager/post-tour-reports' },
            { label: plan.schoolName || plan.id },
          ]}
          title={plan.schoolName || 'Kế hoạch vận hành'}
          actions={<StatusPill status={plan.status} label={STATUS_LABELS[plan.status]} />}
        />
        <Card>
          <p className="text-sm text-amber-800">
            Báo cáo sau tour chỉ dành cho plan <strong>COMPLETED</strong>. Trạng thái hiện tại:{' '}
            {STATUS_LABELS[plan.status] || plan.status}.
          </p>
        </Card>
      </>
    )
  }

  const feedbacks = checklist?.feedbacks || []
  const snapshot = checklist?.reportSnapshot

  return (
    <>
      <PageHeader
        crumbs={[
          { label: 'Báo cáo sau tour', to: '/tour-manager/post-tour-reports' },
          { label: plan.schoolName || plan.id },
        ]}
        title={plan.schoolName || 'Báo cáo sau tour'}
        description={`Ngày vận hành: ${plan.plannedDate || '—'} · ${plan.expectedStudentCount ?? 0} HS / ${plan.expectedTeacherCount ?? 0} GV / ${plan.expectedParentCount ?? 0} PH / ${plan.expectedTourGuideCount ?? 0} HDV`}
        onRefresh={load}
        actions={
          <>
            <StatusPill status={plan.status} label={STATUS_LABELS[plan.status]} />
            <Button
              size="sm"
              variant="outline"
              icon={<RefreshCw size={14} />}
              onClick={load}
            >
              Làm mới
            </Button>
            <Button
              size="sm"
              icon={<Download size={14} />}
              disabled={busy || !snapshot}
              onClick={async () => {
                setBusy(true)
                try {
                  await exportClosingReportDoc(plan.id)
                  toast.success('Đã tải file Word báo cáo')
                } catch (error) {
                  toast.error(error?.message || 'Không tải được file Word')
                } finally {
                  setBusy(false)
                }
              }}
            >
              Tải Word
            </Button>
          </>
        }
      />

      <div className="space-y-4">
        <Card className={`${OP_PLAN_UI.surface} space-y-3 p-4`}>
          <h4 className="text-sm font-semibold text-slate-900">Báo cáo vận hành</h4>
          {snapshot ? (
            <ClosingReportView snapshot={snapshot} />
          ) : (
            <p className="text-xs text-slate-500">
              Chưa có snapshot báo cáo. Operator có thể regenerate từ workspace đóng tour.
            </p>
          )}
        </Card>

        <Card className={`${OP_PLAN_UI.surface} p-4`}>
          <h4 className="mb-2 text-sm font-semibold">Feedback đã nhận</h4>
          {feedbacks.length > 0 ? (
            <ul className="space-y-2 text-sm">
              {feedbacks.map((f) => (
                <li
                  key={f.id || `${f.actorRole}-${f.submittedAt}`}
                  className="rounded-lg border border-slate-200 px-3 py-2"
                >
                  <div className="font-medium">
                    {f.actorRole === 'SCHOOL_REPRESENTATIVE'
                      ? 'Đại diện trường'
                      : f.actorRole === 'PARENT'
                        ? 'Phụ huynh'
                        : f.actorRole === 'TEACHER' || f.actorRole === 'HOMEROOM_TEACHER'
                          ? 'Giáo viên'
                          : f.actorRole}{' '}
                    · {f.rating}/5
                  </div>
                  <div className="text-xs text-slate-600">{f.comment || '—'}</div>
                  {f.submittedAt ? (
                    <div className="mt-1 text-[11px] text-slate-400">
                      {new Date(f.submittedAt).toLocaleString('vi-VN')}
                    </div>
                  ) : null}
                </li>
              ))}
            </ul>
          ) : (
            <p className="text-xs text-slate-500">Chưa có feedback từ đại diện trường / giáo viên / phụ huynh.</p>
          )}
        </Card>
      </div>
    </>
  )
}

export default CompletedTourReportDetailPage
