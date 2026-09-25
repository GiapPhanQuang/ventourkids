import { useEffect, useMemo, useState } from 'react'
import {
  Bell,
  CalendarCheck2,
  ClipboardList,
  MapPin,
  PlusCircle,
  Star,
} from 'lucide-react'
import { Link, useNavigate } from 'react-router-dom'
import { toast } from 'sonner'

import { useAuthStore } from '../../auth/store/authStore'
import { getDisplayName } from '../../auth/accessControl'
import { listBookings } from '../../booking/api/bookingApi'
import { bookingStatusLabel } from '../../booking/constants'
import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import PageHeader from '../../../shared/components/ui/PageHeader'
import StatusPill from '../../../shared/components/ui/StatusPill'

function formatDate(value) {
  if (!value) return 'Chưa xếp ngày'
  if (typeof value === 'string' && value.match(/^\d{4}-\d{2}-\d{2}$/)) {
    const [y, m, d] = value.split('-')
    return `${d}/${m}/${y}`
  }
  return value
}

function StatCard({ icon: Icon, label, value, hint, tone = 'neutral' }) {
  const toneClass =
    tone === 'warning'
      ? 'bg-amber-50 text-amber-700'
      : tone === 'success'
        ? 'bg-emerald-50 text-emerald-700'
        : 'bg-blue-50 text-blue-700'

  return (
    <Card>
      <div className="flex items-start justify-between gap-3">
        <div>
          <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">{label}</p>
          <p className="mt-2 text-3xl font-semibold text-neutral-900">{value}</p>
          {hint ? <p className="mt-1 text-xs text-neutral-500">{hint}</p> : null}
        </div>
        <div className={`rounded-xl p-2.5 ${toneClass}`}>
          <Icon size={20} />
        </div>
      </div>
    </Card>
  )
}

function buildActionItems(bookings) {
  const items = []

  for (const booking of bookings) {
    if (booking.channel === 'OFFLINE') continue

    if (booking.status === 'PROPOSAL_SENT') {
      items.push({
        key: `${booking.id}-proposal`,
        title: `Phản hồi đề xuất: ${booking.displayName || booking.id.slice(0, 8)}`,
        meta: `${booking.expectedStudentCount} HS / ${booking.expectedTeacherCount ?? 0} GV / ${booking.expectedParentCount ?? 0} PH · Ngày tour ${formatDate(booking.desiredTourDate)}`,
        status: 'Cần phản hồi',
        tone: 'warning',
        actionLabel: 'Xem đề xuất',
        to: `/school-rep/bookings/${booking.id}/proposal`,
      })
    }

    // Booking CONFIRMED = đã xác nhận chuyến; việc còn lại là xác nhận sĩ số trên kế hoạch vận hành.
    if (booking.status === 'CONFIRMED' && !booking.schoolRosterConfirmedAt) {
      items.push({
        key: `${booking.id}-roster`,
        title: `Xác nhận sĩ số: ${booking.displayName || booking.id.slice(0, 8)}`,
        meta: `${booking.expectedStudentCount} HS / ${booking.expectedTeacherCount ?? 0} GV / ${booking.expectedParentCount ?? 0} PH`,
        status: 'Chờ xác nhận sĩ số',
        tone: 'info',
        actionLabel: 'Mở booking',
        to: `/school-rep/bookings/${booking.id}`,
      })
    }

    if (booking.status === 'COMPLETED') {
      items.push({
        key: `${booking.id}-feedback`,
        title: `Đánh giá sau tour: ${booking.displayName || booking.id.slice(0, 8)}`,
        meta: `Ngày tour ${formatDate(booking.desiredTourDate)}`,
        status: 'Có thể gửi',
        tone: 'success',
        actionLabel: 'Gửi đánh giá',
        to: `/school-rep/bookings/${booking.id}`,
      })
    }
  }

  return items.slice(0, 6)
}

function isUpcomingTour(booking) {
  if (!['CONFIRMED', 'ONGOING'].includes(booking.status)) return false
  if (!booking.desiredTourDate) return false
  const tourDate = new Date(booking.desiredTourDate)
  const now = new Date()
  const in30Days = new Date()
  in30Days.setDate(in30Days.getDate() + 30)
  return tourDate >= now && tourDate <= in30Days
}

function SchoolDashboardPage() {
  const navigate = useNavigate()
  const user = useAuthStore((state) => state.user)
  const [bookings, setBookings] = useState([])
  const [loading, setLoading] = useState(true)
  const [refreshing, setRefreshing] = useState(false)

  const loadBookings = () =>
    listBookings()
      .then(setBookings)
      .catch((error) => {
        toast.error(error?.message || 'Không tải được danh sách booking.')
      })

  useEffect(() => {
    loadBookings().finally(() => setLoading(false))
  }, [])

  const handleRefresh = async () => {
    setRefreshing(true)
    try {
      await loadBookings()
    } finally {
      setRefreshing(false)
    }
  }

  const stats = useMemo(() => {
    const active = bookings.filter((b) => !['COMPLETED', 'CANCELLED'].includes(b.status))
    const pendingAction = bookings.filter(
      (b) => b.status === 'PROPOSAL_SENT' || b.status === 'PENDING',
    )
    const upcoming = bookings.filter(isUpcomingTour)
    return {
      active: active.length,
      pendingAction: pendingAction.length,
      upcoming: upcoming.length,
      total: bookings.length,
    }
  }, [bookings])

  const recentBookings = useMemo(
    () => bookings.slice().sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt)).slice(0, 5),
    [bookings],
  )

  const actionItems = useMemo(() => buildActionItems(bookings), [bookings])

  const schoolName = user?.schoolName || 'Nhà trường'
  const displayName = getDisplayName(user) || 'Đại diện trường'

  if (loading) {
    return (
      <Card>
        <p className="text-sm text-neutral-500">Đang tải dashboard…</p>
      </Card>
    )
  }

  return (
    <>
      <PageHeader
        eyebrow={schoolName}
        title={`Xin chào, ${displayName}`}
        description="Tổng quan booking hiện tại của trường và các việc cần xử lý."
        onRefresh={handleRefresh}
        refreshing={refreshing}
        actions={
          <div className="flex flex-wrap gap-2">
            <Button icon={<PlusCircle size={16} />} onClick={() => navigate('/school-rep/bookings/new')}>
              Tạo yêu cầu
            </Button>
            <Button variant="outline" onClick={() => navigate('/tracking')}>
              Theo dõi HDV
            </Button>
            <Button variant="outline" onClick={() => navigate('/school-rep/media')}>
              Ảnh tour
            </Button>
            <Button variant="outline" onClick={() => navigate('/school-rep/incidents')}>
              Sự cố
            </Button>
            <Button variant="outline" onClick={() => navigate('/attendance/history')}>
              Điểm danh
            </Button>
          </div>
        }
      />

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <StatCard
          icon={ClipboardList}
          label="Booking đang xử lý"
          value={String(stats.active)}
          hint="Chưa hoàn thành / huỷ"
        />
        <StatCard
          icon={Bell}
          label="Cần phản hồi"
          value={String(stats.pendingAction)}
          hint="Đề xuất hoặc yêu cầu mới"
          tone="warning"
        />
        <StatCard
          icon={CalendarCheck2}
          label="Tour sắp diễn ra"
          value={String(stats.upcoming)}
          hint="Trong 30 ngày tới"
          tone="success"
        />
        <StatCard
          icon={MapPin}
          label="Tổng booking"
          value={String(stats.total)}
          hint="Từ trước tới nay"
        />
      </div>

      {actionItems.length > 0 ? (
        <div className="mt-8">
          <div className="mb-3 flex items-center justify-between">
            <h2 className="text-sm font-semibold text-neutral-900">Cần xử lý</h2>
            <Link to="/school-rep/bookings" className="text-xs font-medium text-neutral-500 hover:text-neutral-950">
              Xem tất cả booking
            </Link>
          </div>
          <Card padded={false}>
            <div className="divide-y divide-neutral-100">
              {actionItems.map((item) => (
                <div
                  key={item.key}
                  className="flex flex-wrap items-center justify-between gap-3 px-5 py-4 hover:bg-neutral-50"
                >
                  <div>
                    <div className="flex flex-wrap items-center gap-2">
                      <p className="text-sm font-semibold text-neutral-900">{item.title}</p>
                      <span
                        className={`rounded-full px-2 py-0.5 text-[11px] font-medium ${
                          item.tone === 'warning'
                            ? 'bg-amber-50 text-amber-800'
                            : item.tone === 'success'
                              ? 'bg-emerald-50 text-emerald-700'
                              : 'bg-blue-50 text-blue-700'
                        }`}
                      >
                        {item.status}
                      </span>
                    </div>
                    <p className="mt-1 text-xs text-neutral-400">{item.meta}</p>
                  </div>
                  <Button size="sm" variant="outline" onClick={() => navigate(item.to)}>
                    {item.actionLabel}
                  </Button>
                </div>
              ))}
            </div>
          </Card>
        </div>
      ) : null}

      <div className="mt-8 grid gap-6 lg:grid-cols-[1.6fr_1fr]">
        <Card padded={false}>
          <div className="flex items-center justify-between border-b border-neutral-100 p-5">
            <p className="text-sm font-semibold text-neutral-900">Booking gần đây</p>
            <Link to="/school-rep/bookings" className="text-xs font-medium text-neutral-500 hover:text-neutral-950">
              Xem tất cả
            </Link>
          </div>
          {recentBookings.length === 0 ? (
            <p className="p-5 text-sm text-neutral-500">Trường bạn chưa có booking nào.</p>
          ) : (
            <div className="divide-y divide-neutral-100">
              {recentBookings.map((booking) => (
                <Link
                  key={booking.id}
                  to={`/school-rep/bookings/${booking.id}`}
                  className="flex items-center justify-between px-5 py-4 hover:bg-neutral-50"
                >
                  <div>
                    <p className="text-sm font-medium text-neutral-900">
                      {booking.displayName || 'Chưa có tên'}
                    </p>
                    <p className="mt-0.5 text-xs text-neutral-400">
                      {booking.id.slice(0, 8)} · {booking.expectedStudentCount} HS / {booking.expectedTeacherCount ?? 0} GV / {booking.expectedParentCount ?? 0} PH · Ngày tour {formatDate(booking.desiredTourDate)}
                    </p>
                  </div>
                  <StatusPill status={booking.status} label={bookingStatusLabel(booking.status)} />
                </Link>
              ))}
            </div>
          )}
        </Card>

        <Card>
          <p className="text-sm font-semibold text-neutral-900">Khám phá VentourKids</p>
          <p className="mt-1 text-xs text-neutral-500">Xem gói tour, tin tức và liên hệ tư vấn.</p>
          <div className="mt-4 space-y-2">
            {[
              { label: 'Trang chủ', href: '/home' },
              { label: 'Gói tour', href: '/tour-packages' },
              { label: 'Tin tức', href: '/blog' },
              { label: 'Liên hệ', href: '/contact' },
            ].map((link) => (
              <a
                key={link.href}
                href={link.href}
                target="_blank"
                rel="noopener noreferrer"
                className="flex items-center justify-between rounded-lg border border-neutral-200 px-3 py-2.5 text-sm text-neutral-700 hover:bg-neutral-50"
              >
                {link.label}
                <Star size={14} className="text-neutral-300" />
              </a>
            ))}
          </div>
        </Card>
      </div>
    </>
  )
}

export default SchoolDashboardPage
