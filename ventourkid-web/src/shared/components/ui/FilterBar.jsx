import { Search } from 'lucide-react'

// Ported from 03-Design/ui_prototype/src/shared/components/FilterBar.tsx — extended with
// controlled value/onChange (prototype's inputs were static mocks with no state).
// options: string[] or { value, label }[]
export default function FilterBar({ placeholder = 'Tìm kiếm...', value, onChange, children }) {
  return (
    <div className="mb-4 flex flex-wrap items-center gap-3">
      <label className="flex min-w-[220px] flex-1 cursor-text items-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-2.5 text-sm text-slate-400 transition duration-200 focus-within:border-sky-700 focus-within:ring-2 focus-within:ring-sky-700/20">
        <Search size={15} aria-hidden />
        <span className="sr-only">{placeholder}</span>
        <input
          placeholder={placeholder}
          value={value ?? ''}
          onChange={(e) => onChange?.(e.target.value)}
          className="w-full bg-transparent text-slate-900 outline-none placeholder:text-slate-400"
        />
      </label>
      {children}
    </div>
  )
}

export function FilterSelect({ label, options, value, onChange, id }) {
  return (
    <select
      id={id}
      aria-label={label}
      value={value ?? ''}
      onChange={(e) => onChange?.(e.target.value)}
      className="cursor-pointer rounded-full border border-slate-200 bg-white px-4 py-2.5 text-sm text-slate-600 outline-none transition duration-200 focus:border-sky-700 focus:ring-2 focus:ring-sky-700/20"
    >
      <option value="">{label}</option>
      {options.map((opt) => {
        const optionValue = typeof opt === 'object' ? opt.value : opt
        const optionLabel = typeof opt === 'object' ? opt.label : opt
        return (
          <option key={optionValue} value={optionValue}>
            {optionLabel}
          </option>
        )
      })}
    </select>
  )
}
