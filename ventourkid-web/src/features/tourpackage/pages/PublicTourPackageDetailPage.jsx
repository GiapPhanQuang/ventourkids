import { useEffect, useState } from 'react'
import { CalendarDays, MapPin, Tag as TagIcon, Users, Wallet } from 'lucide-react'
import { Link, useNavigate, useParams } from 'react-router-dom'

import { USER_ROLES, getUserRole } from '../../auth/accessControl'
import { useAuthStore } from '../../auth/store/authStore'
import PublicShell from '../components/PublicShell'
import { getPublicTourPackage } from '../api/publicTourPackageApi'
import { formatVnd } from '../constants'

function PublicTourPackageDetailPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const user = useAuthStore((state) => state.user)
  const isAuthenticated = useAuthStore((state) => state.isAuthenticated)
  const role = getUserRole(user)

  const [tour, setTour] = useState(null)
  const [loading, setLoading] = useState(true)
  const [notFound, setNotFound] = useState(false)

  useEffect(() => {
    getPublicTourPackage(id)
      .then(setTour)
      .catch(() => setNotFound(true))
      .finally(() => setLoading(false))
  }, [id])

  const onBookingCta = () => {
    if (!isAuthenticated) {
      navigate(`/login?redirect=/tour-packages/${id}`)
      return
    }
    navigate(`/school-rep/tours/${id}/book`)
  }

  if (loading) {
    return (
      <PublicShell>
        <p className="text-sm text-neutral-500">Đang tải gói tour...</p>
      </PublicShell>
    )
  }

  if (notFound) {
    return (
      <PublicShell>
        <div className="mx-auto max-w-md py-16 text-center">
          <h1 className="text-2xl font-medium text-neutral-950">Không tìm thấy gói tour</h1>
          <p className="mt-2 text-sm text-neutral-500">
            Gói tour không tồn tại hoặc không còn được cung cấp.
          </p>
          <Link
            to="/tour-packages"
            className="mt-6 inline-flex rounded-full bg-neutral-950 px-5 py-2.5 text-sm font-medium !text-white hover:bg-neutral-800"
          >
            Xem các gói tour khác
          </Link>
        </div>
      </PublicShell>
    )
  }

  const showCta = !isAuthenticated || role === USER_ROLES.SCHOOL_REPRESENTATIVE
  const images = tour.images ?? []
  const cover = images.find((image) => image.isCover) || images[0]
  const gallery = cover ? images.filter((image) => image.id !== cover.id) : images

  return (
    <PublicShell>
      <nav className="mb-5 text-xs text-neutral-400">
        <Link to="/tour-packages" className="hover:!text-neutral-700">Gói tour</Link>
        <span className="mx-1.5">/</span>
        <span className="text-neutral-600">{tour.name}</span>
      </nav>

      <div className="mb-7 flex flex-col justify-between gap-4 sm:flex-row sm:items-start">
        <div className="max-w-2xl">
          <h1 className="text-3xl font-medium tracking-tight text-neutral-950 sm:text-4xl">{tour.name}</h1>
          <p className="mt-2 text-sm text-neutral-500">
            {(tour.destinationNames ?? []).join(', ') || 'Đang cập nhật điểm đến'}
            {tour.durationDays ? ` · ${tour.durationDays} ngày` : ''}
            {tour.targetGrade ? ` · ${tour.targetGrade}` : ''}
          </p>
        </div>
        {showCta ? (
          <button
            type="button"
            onClick={onBookingCta}
            className="inline-flex shrink-0 items-center justify-center rounded-full bg-neutral-950 px-5 py-2.5 text-sm font-medium !text-white hover:bg-neutral-800"
          >
            Gửi yêu cầu đặt tour
          </button>
        ) : (
          <p className="max-w-56 text-xs text-neutral-400">
            Chỉ đại diện nhà trường mới có thể gửi yêu cầu đặt tour.
          </p>
        )}
      </div>

      <div className="grid gap-6 lg:grid-cols-[1.55fr_1fr]">
        <div className="space-y-5">
          <div className="overflow-hidden rounded-[18px] bg-white">
            {cover ? (
              <img src={cover.url} alt={cover.caption || tour.name} className="h-56 w-full object-cover sm:h-72" />
            ) : (
              <div
                className="flex h-56 w-full items-center justify-center bg-gradient-to-br from-neutral-100 to-neutral-200 sm:h-72"
                aria-hidden
              >
                <MapPin size={40} className="text-neutral-400" />
              </div>
            )}
          </div>

          {gallery.length > 0 ? (
            <div className="grid gap-3 sm:grid-cols-3">
              {gallery.map((image) => (
                <img
                  key={image.id}
                  src={image.url}
                  alt={image.caption || tour.name}
                  className="h-32 w-full rounded-[14px] object-cover"
                />
              ))}
            </div>
          ) : null}

          {tour.description ? (
            <section className="rounded-[18px] border border-black/5 bg-white p-5 sm:p-6">
              <h2 className="text-base font-semibold text-neutral-950">Giới thiệu</h2>
              <p className="mt-3 whitespace-pre-line text-sm leading-7 text-neutral-600">{tour.description}</p>
            </section>
          ) : null}

          <section className="rounded-[18px] border border-black/5 bg-white p-5 sm:p-6">
            <h2 className="text-base font-semibold text-neutral-950">Lịch trình dự kiến</h2>
            {(tour.itineraryItems ?? []).length > 0 ? (
              <div className="mt-4 space-y-4">
                {tour.itineraryItems.map((item, index) => (
                  <div key={`${item.startTime}-${index}`} className="flex gap-3 text-sm">
                    <span className="flex h-7 w-28 shrink-0 items-center justify-center rounded-full bg-neutral-100 text-xs font-semibold text-neutral-600">
                      {new Date(item.startTime).toLocaleString('vi-VN', {
                        day: '2-digit',
                        month: '2-digit',
                        hour: '2-digit',
                        minute: '2-digit',
                      })}
                    </span>
                    <p className="pt-1 text-neutral-600">
                      <span className="font-medium text-neutral-800">{item.activityName}</span>
                      {item.destinationName ? ` · ${item.destinationName}` : ''}
                    </p>
                  </div>
                ))}
              </div>
            ) : (
              <p className="mt-3 text-sm text-neutral-500">
                Lịch trình chi tiết sẽ được tư vấn khi nhà trường gửi yêu cầu đặt tour.
              </p>
            )}
          </section>
        </div>

        <aside className="space-y-4 lg:sticky lg:top-24 lg:self-start">
          <section className="rounded-[18px] border border-black/5 bg-white p-5 sm:p-6">
            <p className="text-xs font-medium uppercase tracking-[0.14em] text-neutral-400">Thông tin gói</p>
            <dl className="mt-4 space-y-3.5 text-sm">
              <div className="flex items-center justify-between gap-3">
                <dt className="flex items-center gap-1.5 text-neutral-500"><Wallet size={13} /> Giá / học sinh</dt>
                <dd className="font-medium text-neutral-950">{formatVnd(tour.basePrice)}</dd>
              </div>
              <div className="flex items-center justify-between gap-3">
                <dt className="flex items-center gap-1.5 text-neutral-500"><CalendarDays size={13} /> Thời lượng</dt>
                <dd className="font-medium text-neutral-950">{tour.durationDays ? `${tour.durationDays} ngày` : '—'}</dd>
              </div>
              <div className="flex items-center justify-between gap-3">
                <dt className="flex items-center gap-1.5 text-neutral-500"><Users size={13} /> Sức chứa</dt>
                <dd className="font-medium text-neutral-950">
                  {tour.minCapacity != null || tour.maxCapacity != null
                    ? `${tour.minCapacity ?? '—'} – ${tour.maxCapacity ?? '—'} học sinh`
                    : '—'}
                </dd>
              </div>
              <div className="flex items-start justify-between gap-3">
                <dt className="flex items-center gap-1.5 text-neutral-500"><MapPin size={13} /> Điểm đến</dt>
                <dd className="text-right font-medium text-neutral-950">
                  {(tour.destinationNames ?? []).join(', ') || '—'}
                </dd>
              </div>
              {(tour.tagNames ?? []).length > 0 ? (
                <div className="flex items-start justify-between gap-3">
                  <dt className="flex items-center gap-1.5 text-neutral-500"><TagIcon size={13} /> Chủ đề</dt>
                  <dd className="flex flex-wrap justify-end gap-1.5">
                    {tour.tagNames.map((name) => (
                      <span key={name} className="rounded-full bg-neutral-100 px-2.5 py-0.5 text-xs text-neutral-600">
                        {name}
                      </span>
                    ))}
                  </dd>
                </div>
              ) : null}
            </dl>
            {showCta ? (
              <button
                type="button"
                onClick={onBookingCta}
                className="mt-6 flex w-full items-center justify-center rounded-full bg-neutral-950 px-5 py-3 text-sm font-medium !text-white hover:bg-neutral-800"
              >
                Gửi yêu cầu đặt tour
              </button>
            ) : null}
          </section>
          <p className="px-1 text-xs text-neutral-400">
            Chỉ các gói tour đã công bố mới hiển thị và có thể đặt (BR-04).
          </p>
        </aside>
      </div>
    </PublicShell>
  )
}

export default PublicTourPackageDetailPage
