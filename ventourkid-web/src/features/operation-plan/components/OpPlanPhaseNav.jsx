import { useEffect, useMemo } from 'react'

import { OP_PLAN_UI, findPhaseIdForSection } from './opPlanUi'

/**
 * Segmented phase navigation + section chips inside the active phase.
 * Progressive disclosure: only show tools for the current job cluster.
 *
 * @param {{ phases: object[], all?: object[] }} model — from buildWorkspacePhases
 * @param {string} active — section id (e.g. "Phân xe")
 * @param {(sectionId: string) => void} onChange
 */
export default function OpPlanPhaseNav({ model, active, onChange }) {
  const phases = model?.phases || []
  const phaseId = useMemo(() => findPhaseIdForSection(phases, active), [phases, active])
  const activePhase = phases.find((p) => p.id === phaseId) || phases[0]
  const sections = activePhase?.sections || []

  // If active section was removed (e.g. consent not yet unlocked), snap to first of phase.
  useEffect(() => {
    if (!activePhase) return
    if (!activePhase.sections.some((s) => s.id === active) && activePhase.sections[0]) {
      onChange(activePhase.sections[0].id)
    }
  }, [active, activePhase, onChange])

  const selectPhase = (nextPhase) => {
    if (nextPhase.id === phaseId) return
    const keep = nextPhase.sections.find((s) => s.id === active)
    onChange(keep?.id || nextPhase.sections[0]?.id)
  }

  if (!phases.length) return null

  return (
    <div className="space-y-3">
      {/* Phase segmented control — step numbers + labels (not color alone) */}
      <div
        role="tablist"
        aria-label="Giai đoạn kế hoạch vận hành"
        className="flex flex-col gap-2 rounded-xl border border-slate-200 bg-slate-50/80 p-1.5 sm:flex-row sm:items-stretch"
      >
        {phases.map((phase) => {
          const isActive = phase.id === phaseId
          return (
            <button
              key={phase.id}
              type="button"
              role="tab"
              aria-selected={isActive}
              aria-controls={`op-phase-panel-${phase.id}`}
              onClick={() => selectPhase(phase)}
              className={`flex min-w-0 flex-1 cursor-pointer items-start gap-2.5 rounded-lg px-3 py-2.5 text-left transition-colors duration-200 ${OP_PLAN_UI.focusRing} ${
                isActive
                  ? 'bg-white text-slate-900 shadow-sm ring-1 ring-slate-200/90'
                  : 'text-slate-600 hover:bg-white/70 hover:text-slate-900'
              }`}
            >
              <span
                className={`mt-0.5 flex h-6 w-6 shrink-0 items-center justify-center rounded-full text-[11px] font-bold tabular-nums ${
                  isActive ? 'bg-blue-600 text-white' : 'bg-slate-200 text-slate-600'
                }`}
                aria-hidden
              >
                {phase.step}
              </span>
              <span className="min-w-0">
                <span className="block text-sm font-semibold leading-snug">
                  <span className="sm:hidden">
                    {phase.step}. {phase.shortLabel || phase.label}
                  </span>
                  <span className="hidden sm:inline">
                    {phase.step}. {phase.label}
                  </span>
                </span>
                <span className={`mt-0.5 hidden text-[11px] leading-snug sm:block ${isActive ? 'text-slate-500' : 'text-slate-400'}`}>
                  {phase.description}
                </span>
              </span>
            </button>
          )
        })}
      </div>

      {/* Sections within phase */}
      <div
        id={`op-phase-panel-${activePhase?.id}`}
        role="tabpanel"
        aria-label={activePhase?.label}
        className={`${OP_PLAN_UI.surface} p-1.5`}
      >
        <div className="flex flex-wrap gap-1" role="tablist" aria-label={`Mục trong ${activePhase?.label || 'giai đoạn'}`}>
          {sections.map((section, index) => {
            const Icon = section.icon
            const isActive = active === section.id
            const sectionNumber = index + 1
            return (
              <button
                key={section.id}
                type="button"
                role="tab"
                aria-selected={isActive}
                title={section.hint}
                onClick={() => onChange(section.id)}
                className={`inline-flex cursor-pointer items-center gap-1.5 rounded-lg px-3 py-2 text-sm font-medium transition-colors duration-200 ${OP_PLAN_UI.focusRing} ${
                  isActive
                    ? 'bg-blue-50 text-blue-900 ring-1 ring-blue-200'
                    : 'text-slate-600 hover:bg-slate-50 hover:text-slate-900'
                }`}
              >
                <span
                  className={`flex h-5 w-5 shrink-0 items-center justify-center rounded-full text-[10px] font-bold tabular-nums ${
                    isActive ? 'bg-blue-600 text-white' : 'bg-slate-200 text-slate-600'
                  }`}
                  aria-hidden
                >
                  {sectionNumber}
                </span>
                {Icon ? <Icon size={14} className={isActive ? 'text-blue-600' : 'text-slate-400'} aria-hidden /> : null}
                {section.id}
                {section.badge != null && section.badge !== 0 ? (
                  <span
                    className={`rounded-full px-1.5 py-0.5 text-[10px] font-semibold tabular-nums ${
                      isActive ? 'bg-blue-100 text-blue-800' : 'bg-slate-200 text-slate-600'
                    }`}
                  >
                    {section.badge}
                  </span>
                ) : null}
              </button>
            )
          })}
        </div>
        {sections.find((s) => s.id === active)?.hint ? (
          <p className="mt-2 border-t border-slate-100 px-2 pt-2 text-xs text-slate-500">
            {sections.find((s) => s.id === active).hint}
          </p>
        ) : null}
      </div>
    </div>
  )
}
