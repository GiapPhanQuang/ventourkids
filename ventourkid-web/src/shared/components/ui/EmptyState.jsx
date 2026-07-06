// Ported from 03-Design/ui_prototype/src/shared/components/EmptyState.tsx
export default function EmptyState({ icon: Icon, title, description, action }) {
  return (
    <div className="flex flex-col items-center justify-center rounded-xl border border-dashed border-neutral-200 bg-neutral-50/60 px-6 py-16 text-center">
      <span className="mb-4 flex size-12 items-center justify-center rounded-full bg-white shadow-sm">
        <Icon size={22} className="text-neutral-400" />
      </span>
      <p className="text-sm font-semibold text-neutral-800">{title}</p>
      {description && <p className="mt-1.5 max-w-sm text-sm text-neutral-500">{description}</p>}
      {action && <div className="mt-5">{action}</div>}
    </div>
  )
}
