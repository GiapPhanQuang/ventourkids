import { useEffect, useMemo, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { CalendarDays, ClipboardCheck, School } from 'lucide-react'
import { toast } from 'sonner'

import EmptyState from '../../../shared/components/ui/EmptyState'
import PageHeader from '../../../shared/components/ui/PageHeader'
import StatusPill from '../../../shared/components/ui/StatusPill'
import {
  listActiveAttendanceTours,
  listAttendanceTourHistory,
  listUpcomingAttendanceTours,
} from '../api/attendanceApi'
import { formatDate, tourStatusLabel } from '../utils/attendanceLabels'

const TABS = [
  { id: 'active', label: 'Đang chạy' },
  { id: 'upcoming', label: 'Sắp tới' },
  { id: 'history', label: 'Đã xong' },
]

function AttendanceHistoryPage() {
  const navigate = useNavigate()
  const [tab, setTab] = useState('active')
  const [tours, setTours] = useState([])
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    let cancelled = false
    setLoading(true)
    const loader = tab === 'upcoming'
      ? listUpcomingAttendanceTours()
      : tab === 'history'
        ? listAttendanceTourHistory()
        : listActiveAttendanceTours()

    loader
      .then((data) => {
        if (!cancelled) setTours(Array.isArray(data) ? data : [])
      })
      .catch((error) => {
        if (!cancelled) {
          setTours([])
          toast.error(error?.message || 'Không tải được danh sách tour.')
        }
      })
      .finally(() => {
        if (!cancelled) setLoading(false)
      })

    return () => {
      cancelled = true
    }
  }, [tab])

  const countsHint = useMemo(() => `${tours.length} tour`, [tours.length])

  return (
    <>
      <PageHeader
        eyebrow="Điểm danh"
        title="Lịch sử điểm danh"
        description="Xem sĩ số và trạng thái điểm danh của học sinh theo từng hoạt động trong tour."
      />

      <div className="mb-5 flex flex-wrap gap-2">
        {TABS.map((item) => {
          const active = tab === item.id
          return (
            <button
              key={item.id}
              type="button"
              onClick={() => setTab(item.id)}
              className={`cursor-pointer rounded-full px-4 py-2 text-sm font-medium transition-colors duration-200 ${
                active
                  ? 'bg-slate-900 text-white'
                  : 'border border-slate-200 bg-white text-slate-600 hover:bg-slate-50'
              }`}
            >
              {item.label}
            </button>
          )
        })}
      </div>

      {loading ? (
        <div className="rounded-xl border border-slate-200 bg-white px-5 py-10 text-sm text-slate-500">
          Đang tải danh sách tour…
        </div>
      ) : tours.length === 0 ? (
        <EmptyState
          icon={ClipboardCheck}
          title="Chưa có tour để xem điểm danh"
          description="Tour được phân công sẽ hiện tại đây sau khi có lịch trình điểm danh."
        />
      ) : (
        <div className="grid gap-3">
          <p className="text-xs font-medium uppercase tracking-wide text-slate-400">{countsHint}</p>
          {tours.map((tour) => {
            const tourId = tour.tourId || tour.id
            return (
              <button
                key={tourId}
                type="button"
                onClick={() => navigate(`/attendance/history/${tourId}`)}
                className="cursor-pointer rounded-xl border border-slate-200 bg-white p-5 text-left transition-colors duration-200 hover:border-sky-200 hover:bg-sky-50/40"
              >
                <div className="flex flex-col gap-3 sm:flex-row sm:items-start sm:justify-between">
                  <div className="min-w-0">
                    <p className="truncate text-base font-semibold text-slate-900">{tour.tourName || 'Tour chưa đặt tên'}</p>
                    <div className="mt-2 flex flex-wrap items-center gap-x-4 gap-y-1 text-sm text-slate-500">
                      <span className="inline-flex items-center gap-1.5">
                        <School size={14} />
                        {tour.schoolName || 'Chưa rõ trường'}
                      </span>
                      <span className="inline-flex items-center gap-1.5">
                        <CalendarDays size={14} />
                        {formatDate(tour.tourDate)}
                      </span>
                      <span>{tour.rosterCount ?? 0} học sinh</span>
                    </div>
                  </div>
                  <StatusPill status={tour.status} label={tourStatusLabel(tour.status)} />
                </div>
              </button>
            )
          })}
        </div>
      )}
    </>
  )
}

export default AttendanceHistoryPage
