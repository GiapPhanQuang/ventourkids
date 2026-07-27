import { useEffect, useState } from 'react'
import { AlertCircle } from 'lucide-react'
import { toast } from 'sonner'

import Card from '../../../shared/components/ui/Card'
import EmptyState from '../../../shared/components/ui/EmptyState'
import { rosterApi } from '../../roster/api/rosterApi'

/** Lọc học sinh có notes (dị ứng, sức khoẻ...) — tự tải API notes (giải mã riêng). */
function NotesTab({ plan }) {
  const [flagged, setFlagged] = useState([])
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    let cancelled = false
    async function load() {
      if (!plan?.bookingId) {
        setFlagged([])
        setLoading(false)
        return
      }
      setLoading(true)
      try {
        const notes = await rosterApi.listStudentNotes(plan.bookingId)
        if (!cancelled) setFlagged(notes || [])
      } catch (error) {
        if (!cancelled) {
          toast.error(error?.message || 'Không tải được lưu ý đặc biệt.')
          setFlagged([])
        }
      } finally {
        if (!cancelled) setLoading(false)
      }
    }
    void load()
    return () => {
      cancelled = true
    }
  }, [plan?.bookingId])

  if (loading) {
    return <p className="py-8 text-center text-sm text-neutral-500">Đang tải lưu ý...</p>
  }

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
              <p className="text-sm font-medium text-neutral-900">{s.fullNameMasked || 'N/A'}</p>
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
