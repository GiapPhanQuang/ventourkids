import { LoaderCircle } from 'lucide-react'

import Card from '../../../shared/components/ui/Card'

export function SalesBookingPageSkeleton({ label = 'Đang tải danh sách booking…' }) {
  return (
    <div className="animate-pulse space-y-6" aria-busy="true" aria-label={label}>
      <div className="space-y-3 border-b border-slate-200 pb-6">
        <div className="flex items-center gap-2 text-sm font-medium text-slate-500">
          <LoaderCircle size={16} className="animate-spin text-sky-700" aria-hidden />
          {label}
        </div>
        <div className="h-3 w-36 rounded bg-slate-200" />
        <div className="h-8 w-56 max-w-full rounded bg-slate-200" />
        <div className="h-4 w-80 max-w-full rounded bg-slate-100" />
      </div>
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        {[1, 2, 3, 4].map((i) => (
          <Card key={i}>
            <div className="h-3 w-20 rounded bg-slate-200" />
            <div className="mt-4 h-7 w-16 rounded bg-slate-200" />
            <div className="mt-2 h-3 w-full rounded bg-slate-100" />
          </Card>
        ))}
      </div>
      <div className="h-11 rounded-full bg-slate-100" />
      <SalesBookingTableSkeleton rows={6} />
    </div>
  )
}

export function SalesBookingDetailSkeleton() {
  return (
    <div className="animate-pulse space-y-6" aria-busy="true" aria-label="Đang tải chi tiết booking">
      <div className="space-y-3 border-b border-slate-200 pb-6">
        <div className="flex items-center gap-2 text-sm font-medium text-slate-500">
          <LoaderCircle size={16} className="animate-spin text-sky-700" aria-hidden />
          Đang tải chi tiết booking…
        </div>
        <div className="h-3 w-48 rounded bg-slate-200" />
        <div className="h-8 w-72 max-w-full rounded bg-slate-200" />
      </div>
      <div className="h-24 rounded-2xl bg-slate-100" />
      <div className="h-11 rounded-xl bg-slate-100" />
      <div className="grid gap-4 sm:grid-cols-2">
        {[1, 2, 3, 4].map((i) => (
          <Card key={i}>
            <div className="h-3 w-28 rounded bg-slate-200" />
            <div className="mt-4 space-y-2">
              <div className="h-4 w-full rounded bg-slate-100" />
              <div className="h-4 w-5/6 rounded bg-slate-100" />
              <div className="h-4 w-4/6 rounded bg-slate-100" />
            </div>
          </Card>
        ))}
      </div>
    </div>
  )
}

export function SalesBookingTableSkeleton({ rows = 5 }) {
  return (
    <div className="animate-pulse overflow-hidden rounded-xl border border-slate-200 bg-white" aria-busy="true">
      <div className="border-b border-slate-100 bg-slate-50 px-4 py-3">
        <div className="h-4 w-48 rounded bg-slate-200" />
      </div>
      {Array.from({ length: rows }).map((_, i) => (
        <div key={i} className="flex gap-4 border-b border-slate-50 px-4 py-4 last:border-0">
          <div className="h-4 flex-1 rounded bg-slate-100" />
          <div className="hidden h-4 w-16 rounded bg-slate-100 sm:block" />
          <div className="h-4 w-24 rounded bg-slate-100" />
          <div className="h-4 w-20 rounded bg-slate-100" />
        </div>
      ))}
    </div>
  )
}

export function SalesBookingTabSkeleton({ label = 'Đang tải nội dung…' }) {
  return (
    <div
      className="rounded-xl border border-slate-200 bg-white px-5 py-12 text-center shadow-sm"
      role="status"
      aria-live="polite"
    >
      <LoaderCircle size={24} className="mx-auto animate-spin text-sky-700" aria-hidden />
      <p className="mt-3 text-sm font-medium text-slate-700">{label}</p>
      <p className="mt-1 text-xs text-slate-500">Dữ liệu sẽ hiển thị ngay khi sẵn sàng.</p>
    </div>
  )
}
