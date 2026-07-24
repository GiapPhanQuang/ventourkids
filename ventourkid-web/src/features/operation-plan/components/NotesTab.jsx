import { AlertCircle } from 'lucide-react'

import Card from '../../../shared/components/ui/Card'
import EmptyState from '../../../shared/components/ui/EmptyState'

/** Lọc riêng học sinh có notes (dị ứng, sức khoẻ...) để lead operator/HDV xem nhanh trước chuyến đi. */
function NotesTab({ students }) {
  const flagged = students.filter((s) => s.notes && s.notes.trim())

  if (flagged.length === 0) {
    return (
      <EmptyState
        icon={AlertCircle}
        title="Không có lưu ý đặc biệt nào"
        description='Học sinh có ghi chú (dị ứng, sức khoẻ...) trong cột "notes"/"Lưu ý đặc biệt" của file import sẽ hiện ở đây.'
      />
    )
  }

  return (
    <div className="space-y-3">
      <p className="text-xs text-neutral-500">
        {flagged.length} học sinh có lưu ý đặc biệt — nên phổ biến cho HDV/tài xế phụ trách xe của các em trước
        khi khởi hành.
      </p>
      <Card>
        {flagged.map((s) => (
          <div
            key={s.id}
            className="flex items-start justify-between gap-3 border-b border-neutral-100 py-3 last:border-0"
          >
            <div className="min-w-0 shrink-0">
              <p className="text-sm font-medium text-neutral-900">{s.fullName || s.fullNameMasked}</p>
              <p className="text-xs text-neutral-500">{s.className || '—'}</p>
            </div>
            <p className="text-right text-sm text-amber-700">{s.notes}</p>
          </div>
        ))}
      </Card>
    </div>
  )
}

export default NotesTab
