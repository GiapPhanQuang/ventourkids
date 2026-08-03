import { SALES_BOOKING_UI } from './salesBookingUi'

/**
 * Segmented icon tabs for Sales booking detail.
 * @param {{ id: string, icon?: import('react').ComponentType, badge?: number|string }[]} tabs
 */
export default function SalesBookingTabs({ tabs, active, onChange }) {
  return (
    <div className="overflow-x-auto rounded-xl border border-slate-200 bg-slate-50/60 p-1">
      <div className="flex min-w-max items-center gap-0.5" role="tablist" aria-label="Chi tiết booking">
        {tabs.map((tab) => {
          const Icon = tab.icon
          const isActive = active === tab.id
          return (
            <button
              key={tab.id}
              type="button"
              role="tab"
              aria-selected={isActive}
              onClick={() => onChange(tab.id)}
              className={`inline-flex cursor-pointer items-center gap-1.5 whitespace-nowrap rounded-lg px-3 py-2 text-sm font-medium transition-all duration-200 ${SALES_BOOKING_UI.focusRing} ${
                isActive
                  ? 'bg-white text-slate-900 shadow-sm ring-1 ring-slate-200/80'
                  : 'text-slate-500 hover:bg-white/70 hover:text-slate-800'
              }`}
            >
              {Icon ? <Icon size={14} className={isActive ? 'text-sky-700' : 'text-slate-400'} aria-hidden /> : null}
              {tab.id}
              {tab.badge != null && tab.badge !== 0 ? (
                <span
                  className={`rounded-full px-1.5 py-0.5 text-[10px] font-semibold tabular-nums ${
                    isActive ? 'bg-sky-100 text-sky-800' : 'bg-slate-200 text-slate-600'
                  }`}
                >
                  {tab.badge}
                </span>
              ) : null}
            </button>
          )
        })}
      </div>
    </div>
  )
}
