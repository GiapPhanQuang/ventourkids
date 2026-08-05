import Card from '../../../shared/components/ui/Card'
import { SALES_BOOKING_UI } from './salesBookingUi'

const TONE_STYLES = {
  neutral: {
    icon: 'bg-slate-100 text-slate-600',
    value: 'text-slate-900',
    hint: 'text-slate-500',
  },
  info: {
    icon: 'bg-sky-50 text-sky-700',
    value: 'text-sky-950',
    hint: 'text-sky-800',
  },
  success: {
    icon: 'bg-emerald-50 text-emerald-600',
    value: 'text-emerald-900',
    hint: 'text-emerald-700',
  },
  warning: {
    icon: 'bg-amber-50 text-amber-600',
    value: 'text-amber-900',
    hint: 'text-amber-700',
  },
  danger: {
    icon: 'bg-red-50 text-red-600',
    value: 'text-red-900',
    hint: 'text-red-700',
  },
}

export default function SalesBookingMetricCard({
  icon: Icon,
  label,
  value,
  hint,
  tone = 'neutral',
  active = false,
  onClick,
}) {
  const styles = TONE_STYLES[tone] || TONE_STYLES.neutral
  const interactive = typeof onClick === 'function'

  return (
    <Card
      className={`transition-all duration-200 ${SALES_BOOKING_UI.focusRing} ${
        interactive ? 'cursor-pointer hover:border-sky-200 hover:shadow-sm' : ''
      } ${active ? 'border-sky-300 ring-1 ring-sky-200' : ''}`}
      onClick={onClick}
      role={interactive ? 'button' : undefined}
      tabIndex={interactive ? 0 : undefined}
      aria-pressed={interactive ? active : undefined}
      onKeyDown={
        interactive
          ? (e) => {
              if (e.key === 'Enter' || e.key === ' ') {
                e.preventDefault()
                onClick()
              }
            }
          : undefined
      }
    >
      <div className="flex items-start justify-between gap-3">
        <p className="text-[11px] font-semibold uppercase tracking-wide text-slate-500">{label}</p>
        {Icon ? (
          <span className={`flex size-8 shrink-0 items-center justify-center rounded-lg ${styles.icon}`}>
            <Icon size={15} aria-hidden />
          </span>
        ) : null}
      </div>
      <p className={`mt-3 text-xl font-semibold tabular-nums ${styles.value}`}>{value}</p>
      {hint ? <p className={`mt-1.5 text-xs leading-relaxed ${styles.hint}`}>{hint}</p> : null}
    </Card>
  )
}
