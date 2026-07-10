import { ChevronRight } from 'lucide-react'
import { Link } from 'react-router-dom'

// Ported from 03-Design/ui_prototype/src/shared/components/PageHeader.tsx
export default function PageHeader({ eyebrow, title, description, actions, crumbs }) {
  return (
    <div className="mb-6 flex flex-col gap-4 border-b border-neutral-200 pb-6 sm:flex-row sm:items-end sm:justify-between">
      <div>
        {crumbs && crumbs.length > 0 && (
          <div className="mb-2 flex items-center gap-1.5 text-xs text-neutral-400">
            {crumbs.map((c, i) => (
              <span key={i} className="flex items-center gap-1.5">
                {c.to ? (
                  <Link to={c.to} className="hover:text-neutral-600">
                    {c.label}
                  </Link>
                ) : (
                  <span className="text-neutral-500">{c.label}</span>
                )}
                {i < crumbs.length - 1 && <ChevronRight size={12} />}
              </span>
            ))}
          </div>
        )}
        {eyebrow && <p className="mb-1 text-xs font-semibold uppercase tracking-wide text-neutral-400">{eyebrow}</p>}
        <h1 className="text-2xl font-semibold text-neutral-950 sm:text-3xl">{title}</h1>
        {description && <p className="mt-1.5 max-w-2xl text-sm text-neutral-500">{description}</p>}
      </div>
      {actions && <div className="flex shrink-0 items-center gap-2">{actions}</div>}
    </div>
  )
}
