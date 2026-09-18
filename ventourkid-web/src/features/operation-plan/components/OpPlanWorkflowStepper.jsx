import { Check } from 'lucide-react'

import { WORKFLOW_STEPS } from './opPlanUi'

const ACTIVE_STATUSES = new Set(WORKFLOW_STEPS.map((s) => s.key))

function stepIndex(status) {
  if (status === 'PENDING_PLANNING') return -1
  if (status === 'CANCELLED') return -2
  return WORKFLOW_STEPS.findIndex((s) => s.key === status)
}

export default function OpPlanWorkflowStepper({ status }) {
  const current = stepIndex(status)
  if (status === 'CANCELLED') {
    return (
      <div className="mb-5 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-800">
        Kế hoạch đã huỷ — chỉ xem lại dữ liệu, không thao tác vận hành.
      </div>
    )
  }
  if (!ACTIVE_STATUSES.has(status) && status !== 'PENDING_PLANNING') {
    return null
  }

  return (
    <nav aria-label="Tiến trình kế hoạch vận hành" className="mb-5 overflow-x-auto">
      <ol className="flex min-w-max items-center gap-1">
        {WORKFLOW_STEPS.map((step, i) => {
          const done = current > i
          const active = current === i
          const upcoming = current < i
          return (
            <li key={step.key} className="flex items-center">
              {i > 0 ? (
                <span
                  className={`mx-1 hidden h-px w-6 sm:block ${done ? 'bg-emerald-400' : 'bg-slate-200'}`}
                  aria-hidden
                />
              ) : null}
              <span
                className={`inline-flex items-center gap-1.5 rounded-full px-3 py-1.5 text-xs font-medium transition-colors ${
                  active
                    ? 'bg-blue-600 text-white shadow-sm'
                    : done
                      ? 'bg-emerald-50 text-emerald-800'
                      : upcoming
                        ? 'bg-slate-100 text-slate-400'
                        : 'bg-slate-100 text-slate-500'
                }`}
              >
                <span
                  className={`flex h-4 min-w-4 items-center justify-center rounded-full text-[10px] font-bold tabular-nums ${
                    active
                      ? 'bg-white/20 text-white'
                      : done
                        ? 'bg-emerald-200 text-emerald-900'
                        : 'bg-slate-200 text-slate-500'
                  }`}
                  aria-hidden
                >
                  {done ? <Check size={10} strokeWidth={3} /> : i + 1}
                </span>
                {i + 1}. {step.label}
              </span>
            </li>
          )
        })}
      </ol>
    </nav>
  )
}
