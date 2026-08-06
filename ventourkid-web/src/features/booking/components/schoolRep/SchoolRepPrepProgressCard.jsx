import { ClipboardList } from 'lucide-react'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import StatusPill from '../../../../shared/components/ui/StatusPill'
import { STATUS_LABELS } from '../../../operation-plan/constants'
import { summarizePrepTasks } from '../../utils/schoolRepPrepUtils'

function ProgressBar({ value, tone = 'neutral' }) {
  const barClass =
    tone === 'danger'
      ? 'bg-red-500'
      : tone === 'warning'
        ? 'bg-amber-500'
        : tone === 'success'
          ? 'bg-emerald-500'
          : 'bg-blue-500'

  return (
    <div className="h-2 overflow-hidden rounded-full bg-neutral-100">
      <div className={`h-full rounded-full transition-all ${barClass}`} style={{ width: `${Math.min(100, value)}%` }} />
    </div>
  )
}

export default function SchoolRepPrepProgressCard({ plan, bookingId, compact = false }) {
  if (!plan) return null

  const prep = summarizePrepTasks(plan.prepTasks)
  const tone = prep.importantPending > 0 ? 'warning' : prep.total > 0 ? 'success' : 'neutral'

  return (
    <Card className={compact ? '' : 'sm:col-span-2'}>
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <p className="flex items-center gap-2 text-xs font-medium uppercase tracking-wide text-neutral-400">
            <ClipboardList size={13} /> Tiến độ chuẩn bị & vận hành
          </p>
          <div className="mt-2 flex flex-wrap items-center gap-2">
            <StatusPill status={plan.status} label={STATUS_LABELS[plan.status] || plan.status} />
            {plan.schoolRosterConfirmedAt ? (
              <span className="rounded-full bg-emerald-50 px-2 py-0.5 text-[11px] font-medium text-emerald-700">
                Đã xác nhận sĩ số
              </span>
            ) : (
              <span className="rounded-full bg-amber-50 px-2 py-0.5 text-[11px] font-medium text-amber-800">
                Chưa xác nhận sĩ số
              </span>
            )}
          </div>
        </div>
        {!compact ? (
          <Button to={`/school-rep/bookings/${bookingId}/plan`} size="sm" variant="outline">
            Xem kế hoạch vận hành
          </Button>
        ) : null}
      </div>

      <div className="mt-4 space-y-3">
        <div>
          <div className="mb-1.5 flex items-center justify-between text-xs text-neutral-500">
            <span>Việc chuẩn bị ({prep.done}/{prep.total})</span>
            <span className="font-medium text-neutral-700">{prep.percent}%</span>
          </div>
          <ProgressBar value={prep.percent} tone={tone} />
        </div>
        <div>
          <div className="mb-1.5 flex items-center justify-between text-xs text-neutral-500">
            <span>Việc quan trọng ({prep.importantDone}/{prep.importantTotal})</span>
            <span className="font-medium text-neutral-700">{prep.importantPercent}%</span>
          </div>
          <ProgressBar
            value={prep.importantPercent}
            tone={prep.importantPending > 0 ? 'danger' : 'success'}
          />
        </div>
        <p className="text-xs text-neutral-400">
          {plan.checkpoints?.length || 0} điểm dừng · {plan.vehicles?.length || 0} xe
          {prep.importantPending > 0 ? ` · ${prep.importantPending} việc quan trọng chưa xong` : ''}
        </p>
      </div>

      {compact ? (
        <div className="mt-4">
          <Button to={`/school-rep/bookings/${bookingId}/plan`} size="sm">
            Xem chi tiết kế hoạch
          </Button>
        </div>
      ) : null}
    </Card>
  )
}
