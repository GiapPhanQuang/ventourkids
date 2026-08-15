// Shared form primitives for the resource-management screens — mirrors the inline
// Field/inputClasses used in ActivityDetailPage so all registries look consistent.
export const inputClasses =
  'w-full rounded-xl border border-neutral-200 px-4 py-2.5 text-sm outline-none focus:border-neutral-400 disabled:bg-neutral-50 disabled:text-neutral-400'

export function Field({ label, error, hint, errorCode, children }) {
  const isQaDebugMode =
    typeof window !== 'undefined' &&
    (window.__QA_DEBUG_MODE__ || localStorage.getItem('QA_DEBUG_MODE') === 'true' || process.env.NODE_ENV !== 'production')

  const codeToShow = errorCode || error?.code || error?.errorCode

  return (
    <label className="block">
      <span className="mb-1.5 flex items-center justify-between text-xs font-medium text-neutral-500">
        <span>{label}</span>
        {isQaDebugMode && codeToShow && (
          <span className="font-mono text-[10px] text-amber-600 bg-amber-50 px-1.5 py-0.5 rounded border border-amber-200">
            [{codeToShow}]
          </span>
        )}
      </span>
      {children}
      {hint ? <span className="mt-1 block text-xs text-neutral-400">{hint}</span> : null}
      {error ? (
        <span className="mt-1 flex items-center gap-1.5 text-xs text-red-500 font-medium">
          {error.message}
          {codeToShow && <span className="font-mono text-[10px] font-bold text-red-700">[{codeToShow}]</span>}
        </span>
      ) : null}
    </label>
  )
}

/**
 * Format permission error toast message cleanly: "Role [USER_ROLE] hiện tại thiếu quyền [PERMISSION]"
 */
export function formatPermissionError(role, permission) {
  return `Role ${role || 'hiện tại'} thiếu quyền ${permission}`
}
