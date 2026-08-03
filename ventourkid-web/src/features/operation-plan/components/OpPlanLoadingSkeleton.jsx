import Card from '../../../shared/components/ui/Card'
import { LoaderCircle } from 'lucide-react'

export function OpPlanPageSkeleton() {
  return (
    <div className="animate-pulse space-y-6" aria-busy="true" aria-label="Đang tải">
      <div className="space-y-3 border-b border-slate-200 pb-6">
        <div className="flex items-center gap-2 text-sm font-medium text-slate-500">
          <LoaderCircle size={16} className="animate-spin text-blue-600" aria-hidden />
          Đang tải kế hoạch vận hành…
        </div>
        <div className="h-3 w-32 rounded bg-slate-200" />
        <div className="h-8 w-64 max-w-full rounded bg-slate-200" />
        <div className="h-4 w-96 max-w-full rounded bg-slate-100" />
      </div>
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        {[1, 2, 3, 4].map((i) => (
          <Card key={i}>
            <div className="h-3 w-20 rounded bg-slate-200" />
            <div className="mt-4 h-7 w-24 rounded bg-slate-200" />
            <div className="mt-2 h-3 w-full rounded bg-slate-100" />
          </Card>
        ))}
      </div>
      <div className="h-11 rounded-xl bg-slate-100" />
      <Card>
        <div className="space-y-3">
          <div className="h-4 w-full rounded bg-slate-100" />
          <div className="h-4 w-5/6 rounded bg-slate-100" />
          <div className="h-4 w-4/6 rounded bg-slate-100" />
        </div>
      </Card>
    </div>
  )
}

/** Kept compact so lazy-loaded tabs do not leave a blank workspace. */
export function OpPlanTabSkeleton({ label = 'Đang tải nội dung…' }) {
  return (
    <div className="rounded-xl border border-slate-200 bg-white px-5 py-12 text-center shadow-sm" role="status" aria-live="polite">
      <LoaderCircle size={24} className="mx-auto animate-spin text-blue-600" aria-hidden />
      <p className="mt-3 text-sm font-medium text-slate-700">{label}</p>
      <p className="mt-1 text-xs text-slate-500">Dữ liệu sẽ hiển thị ngay khi sẵn sàng.</p>
    </div>
  )
}

export function OpPlanTableSkeleton({ rows = 5 }) {
  return (
    <div className="animate-pulse overflow-hidden rounded-xl border border-slate-200 bg-white" aria-busy="true">
      <div className="border-b border-slate-100 bg-slate-50 px-4 py-3">
        <div className="h-4 w-48 rounded bg-slate-200" />
      </div>
      {Array.from({ length: rows }).map((_, i) => (
        <div key={i} className="flex gap-4 border-b border-slate-50 px-4 py-4 last:border-0">
          <div className="h-4 flex-1 rounded bg-slate-100" />
          <div className="h-4 w-20 rounded bg-slate-100" />
          <div className="h-4 w-16 rounded bg-slate-100" />
        </div>
      ))}
    </div>
  )
}
