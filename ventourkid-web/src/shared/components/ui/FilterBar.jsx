import { Search } from 'lucide-react'

// Ported from 03-Design/ui_prototype/src/shared/components/FilterBar.tsx — extended with
// controlled value/onChange (prototype's inputs were static mocks with no state).
export default function FilterBar({ placeholder = 'Tìm kiếm...', value, onChange, children }) {
  return (
    <div className="mb-4 flex flex-wrap items-center gap-3">
      <div className="flex min-w-[220px] flex-1 items-center gap-2 rounded-full border border-neutral-200 bg-white px-4 py-2.5 text-sm text-neutral-400">
        <Search size={15} />
        <input
          placeholder={placeholder}
          value={value ?? ''}
          onChange={(e) => onChange?.(e.target.value)}
          className="w-full bg-transparent text-neutral-900 outline-none placeholder:text-neutral-400"
        />
      </div>
      {children}
    </div>
  )
}

export function FilterSelect({ label, options, value, onChange }) {
  return (
    <select
      value={value ?? ''}
      onChange={(e) => onChange?.(e.target.value)}
      className="rounded-full border border-neutral-200 bg-white px-4 py-2.5 text-sm text-neutral-600 outline-none"
    >
      <option value="">{label}</option>
      {options.map((opt) => (
        <option key={opt} value={opt}>
          {opt}
        </option>
      ))}
    </select>
  )
}
