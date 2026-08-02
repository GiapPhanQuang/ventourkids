import { useEffect, useState } from 'react'
import { AlertCircle } from 'lucide-react'
import { toast } from 'sonner'

import Card from '../../../shared/components/ui/Card'
import EmptyState from '../../../shared/components/ui/EmptyState'
import { rosterApi } from '../../roster/api/rosterApi'

const SEVERITY_STYLE = {
  CRITICAL: 'bg-red-50 text-red-800',
  MEDIUM: 'bg-amber-50 text-amber-800',
  LOW: 'bg-sky-50 text-sky-800',
  NONE: 'bg-neutral-100 text-neutral-600',
}

/** Lưu ý sức khoẻ / dị ứng có cấu trúc + notes tự do (G17). */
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
        const rows = await rosterApi.listStudentMedical(plan.bookingId)
        if (!cancelled) setFlagged(rows || [])
      } catch (error) {
        if (!cancelled) {
          toast.error(error?.message || 'Không tải được lưu ý sức khoẻ.')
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
        title="Không có lưu ý sức khoẻ / dị ứng"
        description='Import cột food_allergy / severity / diet, hoặc ghi "notes". Học sinh CRITICAL dị ứng đồ ăn cần xác nhận G17 tại checkpoint MEAL.'
      />
    )
  }

  const criticalCount = flagged.filter((s) => s.severity === 'CRITICAL').length

  return (
    <div className="space-y-3">
      <p className="text-xs text-neutral-500">
        {flagged.length} học sinh có lưu ý
        {criticalCount > 0 ? ` · ${criticalCount} CRITICAL` : ''} — phổ biến cho HDV/xe trước khởi hành.
      </p>
      <Card>
        {flagged.map((s) => (
          <div
            key={s.rosterStudentId || s.id}
            className="space-y-1 border-b border-neutral-100 py-3 last:border-0"
          >
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div className="min-w-0">
                <p className="text-sm font-medium text-neutral-900">{s.fullName || s.fullNameMasked || 'N/A'}</p>
                <p className="text-xs text-neutral-500">{s.className || '—'}</p>
              </div>
              <span
                className={`rounded px-1.5 py-0.5 text-[10px] font-medium ${
                  SEVERITY_STYLE[s.severity] || SEVERITY_STYLE.NONE
                }`}
              >
                {s.severity || 'NONE'}
              </span>
            </div>
            {s.foodAllergies ? (
              <p className="text-sm text-amber-800">
                <span className="font-medium">Dị ứng đồ ăn:</span> {s.foodAllergies}
              </p>
            ) : null}
            {s.dietaryRestrictions ? (
              <p className="text-sm text-neutral-700">
                <span className="font-medium">Chế độ ăn:</span> {s.dietaryRestrictions}
              </p>
            ) : null}
            {s.medications ? (
              <p className="text-sm text-neutral-700">
                <span className="font-medium">Thuốc:</span> {s.medications}
              </p>
            ) : null}
            {s.emergencyNote ? (
              <p className="text-sm text-red-700">
                <span className="font-medium">Khẩn cấp:</span> {s.emergencyNote}
              </p>
            ) : null}
            {s.notes ? <p className="text-sm text-neutral-600">Notes: {s.notes}</p> : null}
          </div>
        ))}
      </Card>
    </div>
  )
}

export default NotesTab
