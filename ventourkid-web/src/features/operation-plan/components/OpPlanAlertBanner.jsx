import { AlertTriangle, Info, Radio } from 'lucide-react'

const VARIANTS = {
  info: {
    wrap: 'border-sky-200 bg-sky-50 text-sky-900',
    icon: Info,
    iconClass: 'text-sky-600',
  },
  warning: {
    wrap: 'border-amber-200 bg-amber-50 text-amber-900',
    icon: AlertTriangle,
    iconClass: 'text-amber-600',
  },
  ops: {
    wrap: 'border-blue-200 bg-gradient-to-r from-blue-50 to-slate-50 text-slate-800',
    icon: Radio,
    iconClass: 'text-blue-600',
  },
}

export default function OpPlanAlertBanner({ variant = 'info', title, children }) {
  const cfg = VARIANTS[variant] || VARIANTS.info
  const Icon = cfg.icon

  return (
    <div className={`mb-4 flex gap-3 rounded-xl border px-4 py-3 text-sm ${cfg.wrap}`}>
      <Icon size={16} className={`mt-0.5 shrink-0 ${cfg.iconClass}`} aria-hidden />
      <div className="min-w-0 flex-1">
        {title ? <p className="font-medium">{title}</p> : null}
        <div className={title ? 'mt-1 text-[13px] leading-relaxed opacity-90' : ''}>{children}</div>
      </div>
    </div>
  )
}
