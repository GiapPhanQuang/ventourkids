// Shared form primitives for the resource-management screens — mirrors the inline
// Field/inputClasses used in ActivityDetailPage so all registries look consistent.
export const inputClasses =
  'w-full rounded-xl border border-neutral-200 px-4 py-2.5 text-sm outline-none focus:border-neutral-400 disabled:bg-neutral-50 disabled:text-neutral-400'

export function Field({ label, error, hint, children }) {
  return (
    <label className="block">
      <span className="mb-1.5 block text-xs font-medium text-neutral-500">{label}</span>
      {children}
      {hint ? <span className="mt-1 block text-xs text-neutral-400">{hint}</span> : null}
      {error ? <span className="mt-1 block text-xs text-red-500">{error.message}</span> : null}
    </label>
  )
}
