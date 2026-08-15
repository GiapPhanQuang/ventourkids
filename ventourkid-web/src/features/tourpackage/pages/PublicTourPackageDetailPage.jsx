import { useEffect, useState } from 'react'
import { CalendarDays, MapPin, Tag as TagIcon, Users, Wallet } from 'lucide-react'
import { Link, useNavigate, useParams } from 'react-router-dom'

import { USER_ROLES, getUserRole } from '../../auth/accessControl'
import { useAuthStore } from '../../auth/store/authStore'
import PublicShell from '../components/PublicShell'
import { getPublicTourPackage } from '../api/publicTourPackageApi'
import { formatVnd } from '../constants'
import { volcanoImage } from '../../../shared/landing/data/landingData'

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
    setLoading(true)
    setNotFound(false)
    getPublicTourPackage(id)
      .then((data) => {
        if (!data || (data.status && data.status !== 'PUBLISHED')) {
          setTour(null)
          setNotFound(true)
        } else {
          setTour(data)
          setNotFound(false)
        }
      })
      .catch(() => {
        setTour(null)
        setNotFound(true)
      })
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
      <PublicShell activeHref="/tour-packages" heroImage={volcanoImage} heroAlt="">
        <p className="text-sm text-neutral-500">Đang tải chi tiết gói tour…</p>
      </PublicShell>
    )
  }

  if (notFound || !tour) {
    return (
      <PublicShell activeHref="/tour-packages" heroImage={volcanoImage} heroAlt="">
        <div className="mx-auto max-w-md py-6 text-center">
          <h1 className="text-2xl font-semibold tracking-tight text-neutral-950">Không tìm thấy gói tour</h1>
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
  const destinations = (tour.destinationNames ?? []).join(', ')
  const meta = [destinations || null, tour.durationDays ? `${tour.durationDays} ngày` : null, tour.targetGrade || null]
    .filter(Boolean)
    .join(' · ')

  // Group itinerary by Day -> Destination -> Activity
  const groupedItinerary = (tour.itineraryItems ?? []).length > 0
    ? (() => {
        const dayMap = new Map()
        tour.itineraryItems.forEach((item) => {
          const dayNo = item.dayNo ?? 1
          if (!dayMap.has(dayNo)) {
            dayMap.set(dayNo, new Map())
          }
          const destMap = dayMap.get(dayNo)
          const destName =
            item.destinationName ||
            (item.kind === 'PICKUP' ? 'Điểm đón (Tại trường)' : item.kind === 'DROPOFF' ? 'Điểm trả (Tại trường)' : 'Điểm đến')
          if (!destMap.has(destName)) {
            destMap.set(destName, [])
          }
          destMap.get(destName).push(item)
        })

        return Array.from(dayMap.entries())
          .sort(([d1], [d2]) => d1 - d2)
          .map(([dayNo, destMap]) => ({
            dayNo,
            destinations: Array.from(destMap.entries()).map(([destName, itemList]) => ({
              destinationName: destName,
              activities: itemList.sort((a, b) => (a.timeOfDay || '').localeCompare(b.timeOfDay || '')),
            })),
          }))
      })()
    : []

  return (
    <PublicShell
      activeHref="/tour-packages"
      heroImage={cover?.url || volcanoImage}
      heroAlt={cover?.caption || tour.name}
      heroOverlay="bottom"
      hero={
        <h1 className="max-w-[16ch] text-4xl font-semibold leading-[1.05] tracking-tight text-white sm:text-5xl md:text-6xl lg:text-[64px] lg:leading-none">
          {tour.name}
        </h1>
      }
    >
      <div className="grid gap-6 lg:grid-cols-[1.55fr_1fr]">
        <div className="space-y-5">
          {meta || !showCta ? (
            <header>
              {meta ? <p className="text-sm leading-6 text-neutral-500 sm:text-base">{meta}</p> : null}
              {!showCta ? (
                <p className={`${meta ? 'mt-3' : ''} max-w-sm text-xs text-neutral-400`}>
                  Chỉ đại diện nhà trường mới có thể gửi yêu cầu đặt tour.
                </p>
              ) : null}
            </header>
          ) : null}
          {gallery.length > 0 ? (
            <div className="grid gap-3 sm:grid-cols-3">
              {gallery.map((image) => (
                <img
                  key={image.id}
                  src={image.url}
                  alt={image.caption || tour.name}
                  className="h-32 w-full rounded-[18px] object-cover"
                />
              ))}
            </div>
          ) : null}

          {tour.description ? (
            <section>
              <h2 className="text-xl font-semibold tracking-tight text-neutral-950">Giới thiệu</h2>
              <p className="mt-3 whitespace-pre-line text-sm leading-7 text-neutral-600 sm:text-base">
                {tour.description}
              </p>
            </section>
          ) : null}

          <section className="space-y-4">
            <h2 className="text-xl font-semibold tracking-tight text-neutral-950">Lịch trình dự kiến</h2>
            {groupedItinerary.length > 0 ? (
              <div className="mt-4 space-y-6">
                {groupedItinerary.map(({ dayNo, destinations }) => (
                  <div key={dayNo} className="rounded-2xl border border-neutral-200 bg-white p-5 shadow-sm">
                    <div className="mb-4 flex items-center gap-2 border-b border-neutral-100 pb-3">
                      <span className="flex h-7 px-3.5 items-center justify-center rounded-full bg-neutral-950 text-xs font-semibold text-white shadow-sm">
                        Ngày {dayNo}
                      </span>
                    </div>

                    <div className="space-y-5">
                      {destinations.map(({ destinationName, activities }) => (
                        <div key={destinationName} className="space-y-2.5">
                          <div className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wide text-blue-600">
                            <MapPin size={13} />
                            <span>{destinationName}</span>
                          </div>

                          <div className="space-y-2 pl-4 border-l-2 border-neutral-100">
                            {activities.map((act, idx) => (
                              <div key={act.id || idx} className="flex items-start gap-3 rounded-xl bg-neutral-50 p-3">
                                <span className="shrink-0 rounded-md border border-neutral-200 bg-white px-2 py-1 text-xs font-bold text-neutral-700">
                                  {act.timeOfDay || '—'}
                                </span>
                                <div className="min-w-0 flex-1">
                                  <p className="text-sm font-semibold text-neutral-900">
                                    {act.title || act.activityName}
                                  </p>
                                  {act.description && (
                                    <p className="mt-1 text-xs leading-relaxed text-neutral-500">{act.description}</p>
                                  )}
                                </div>
                              </div>
                            ))}
                          </div>
                        </div>
                      ))}
                    </div>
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

        <aside className="space-y-4 lg:sticky lg:top-8 lg:self-start">
          <section className="rounded-[22px] border border-neutral-100 bg-[#efefef]/50 p-5 sm:p-6">
            <p className="text-xs font-medium uppercase tracking-[0.14em] text-neutral-400">Thông tin gói</p>
            <dl className="mt-4 space-y-3.5 text-sm">
              <div className="flex items-center justify-between gap-3">
                <dt className="flex items-center gap-1.5 text-neutral-500">
                  <Wallet size={13} /> Giá / học sinh
                </dt>
                <dd className="font-medium text-neutral-950">{formatVnd(tour.basePrice)}</dd>
              </div>
              <div className="flex items-center justify-between gap-3">
                <dt className="flex items-center gap-1.5 text-neutral-500">
                  <CalendarDays size={13} /> Thời lượng
                </dt>
                <dd className="font-medium text-neutral-950">
                  {tour.durationDays ? `${tour.durationDays} ngày` : '—'}
                </dd>
              </div>
              <div className="flex items-center justify-between gap-3">
                <dt className="flex items-center gap-1.5 text-neutral-500">
                  <Users size={13} /> Sức chứa
                </dt>
                <dd className="font-medium text-neutral-950">
                  {tour.minCapacity != null || tour.maxCapacity != null
                    ? `${tour.minCapacity ?? '—'} – ${tour.maxCapacity ?? '—'} học sinh`
                    : '—'}
                </dd>
              </div>
              <div className="flex items-start justify-between gap-3">
                <dt className="flex items-center gap-1.5 text-neutral-500">
                  <MapPin size={13} /> Điểm đến
                </dt>
                <dd className="text-right font-medium text-neutral-950">{destinations || '—'}</dd>
              </div>
              {(tour.tagNames ?? []).length > 0 ? (
                <div className="flex items-start justify-between gap-3">
                  <dt className="flex items-center gap-1.5 text-neutral-500">
                    <TagIcon size={13} /> Chủ đề
                  </dt>
                  <dd className="flex flex-wrap justify-end gap-1.5">
                    {tour.tagNames.map((name) => (
                      <span key={name} className="rounded-full bg-white px-2.5 py-0.5 text-xs text-neutral-600">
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
