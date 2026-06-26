import { Sparkles } from 'lucide-react'
import type { ReactNode } from 'react'

function SectionLabel({ children }: { children: ReactNode }) {
  return (
    <div className="mb-8 flex items-center justify-center gap-2">
      <span className="rounded-full border border-neutral-200 bg-white px-5 py-3 text-sm text-neutral-900 shadow-sm">
        {children}
      </span>
      <span className="grid size-11 place-items-center rounded-full border border-neutral-200 bg-white shadow-sm">
        <Sparkles size={17} />
      </span>
    </div>
  )
}

export default SectionLabel
