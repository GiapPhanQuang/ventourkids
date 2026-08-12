import { Check } from 'lucide-react'

import { OP_PLAN_UI } from './opPlanUi'

/**
 * Vertical step rail for Ops / TM operation-plan workspace.
 * Primary numbered path + secondary monitor links.
 * Mobile: compact select; md+: sticky vertical rail.
 *
 * @param {{ primary: object[], secondary: object[] }} steps
 */
export default function OpPlanStepRail({ steps, active, onChange }) {
  const { primary = [], secondary = [] } = steps || {}
  const flat = [...primary, ...secondary]

  return (
    <>
      {/* Mobile / narrow: native select — avoids horizontal tab overflow */}
      <div className="mb-4 lg:hidden">
        <label htmlFor="op-plan-step-select" className={OP_PLAN_UI.label}>
          Mục đang làm
        </label>
        <select
          id="op-plan-step-select"
          value={active}
          onChange={(e) => onChange(e.target.value)}
          className={`mt-1.5 w-full cursor-pointer rounded-xl border border-slate-200 bg-white px-3 py-2.5 text-sm font-medium text-slate-900 shadow-sm transition-colors duration-200 ${OP_PLAN_UI.focusRing}`}
        >
          <optgroup label="Lộ trình chuẩn bị">
            {primary.map((item) => (
              <option key={item.id} value={item.id}>
                {item.step}. {item.id}
                {item.badge != null && item.badge !== 0 ? ` (${item.badge})` : ''}
              </option>
            ))}
          </optgroup>
          {secondary.length > 0 ? (
            <optgroup label="Theo dõi / phụ">
              {secondary.map((item) => (
                <option key={item.id} value={item.id}>
                  {item.id}
                  {item.badge != null && item.badge !== 0 ? ` (${item.badge})` : ''}
                </option>
              ))}
            </optgroup>
          ) : null}
        </select>
        {flat.find((s) => s.id === active)?.hint ? (
          <p className="mt-1.5 text-xs text-slate-500">{flat.find((s) => s.id === active).hint}</p>
        ) : null}
      </div>

      {/* Desktop: sticky vertical rail */}
      <nav
        aria-label="Lộ trình kế hoạch vận hành"
        className={`hidden lg:block ${OP_PLAN_UI.rail} sticky top-4 max-h-[calc(100vh-6rem)] overflow-y-auto p-3`}
      >
        <p className={`${OP_PLAN_UI.label} px-2 pb-2`}>Lộ trình</p>
        <ol className="space-y-0.5">
          {primary.map((item) => (
            <li key={item.id}>
              <StepButton item={item} active={active} onChange={onChange} numbered />
            </li>
          ))}
        </ol>

        {secondary.length > 0 ? (
          <>
            <div className="my-3 border-t border-slate-100" />
            <p className={`${OP_PLAN_UI.label} px-2 pb-2`}>Theo dõi</p>
            <ul className="space-y-0.5">
              {secondary.map((item) => (
                <li key={item.id}>
                  <StepButton item={item} active={active} onChange={onChange} />
                </li>
              ))}
            </ul>
          </>
        ) : null}
      </nav>
    </>
  )
}

function StepButton({ item, active, onChange, numbered = false }) {
  const Icon = item.icon
  const isActive = active === item.id
  const done = Boolean(item.done)

  return (
    <button
      type="button"
      aria-current={isActive ? 'step' : undefined}
      onClick={() => onChange(item.id)}
      title={item.hint}
      className={`flex w-full cursor-pointer items-start gap-2.5 rounded-lg px-2.5 py-2 text-left transition-colors duration-200 ${OP_PLAN_UI.focusRing} ${
        isActive ? OP_PLAN_UI.railActive : OP_PLAN_UI.railIdle
      }`}
    >
      <span
        className={`mt-0.5 flex h-6 w-6 shrink-0 items-center justify-center rounded-full text-[11px] font-bold tabular-nums ${
          isActive
            ? 'bg-blue-600 text-white'
            : done
              ? 'bg-emerald-100 text-emerald-700'
              : 'bg-slate-100 text-slate-500'
        }`}
        aria-hidden
      >
        {done && !isActive ? <Check size={13} strokeWidth={2.5} /> : numbered ? item.step : Icon ? <Icon size={13} /> : '·'}
      </span>
      <span className="min-w-0 flex-1">
        <span className="flex items-center gap-1.5">
          <span className={`block text-sm font-semibold leading-snug ${isActive ? 'text-blue-950' : 'text-slate-800'}`}>
            {item.id}
          </span>
          {item.badge != null && item.badge !== 0 ? (
            <span
              className={`rounded-full px-1.5 py-0.5 text-[10px] font-semibold tabular-nums ${
                isActive ? 'bg-blue-100 text-blue-800' : 'bg-slate-200 text-slate-600'
              }`}
            >
              {item.badge}
            </span>
          ) : null}
        </span>
        {item.hint ? (
          <span className={`mt-0.5 block text-[11px] leading-snug ${isActive ? 'text-blue-800/80' : 'text-slate-500'}`}>
            {item.hint}
          </span>
        ) : null}
      </span>
    </button>
  )
}
