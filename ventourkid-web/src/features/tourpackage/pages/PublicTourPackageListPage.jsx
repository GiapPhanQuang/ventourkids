import { useEffect, useMemo, useState } from 'react'
import { CalendarDays, MapPin, Users } from 'lucide-react'
import { Link } from 'react-router-dom'

import PublicShell from '../components/PublicShell'
import { listPublicTourPackages } from '../api/publicTourPackageApi'
import { formatVnd } from '../constants'

const inputClasses =
  'w-full rounded-full border border-neutral-200 bg-white px-4 py-2.5 text-sm outline-none transition focus:border-neutral-400'

function coverOf(tour) {
  return (tour.images ?? []).find((image) => image.isCover) || tour.images?.[0] || null
}

function PublicTourPackageListPage() {
  const [packages, setPackages] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)

  const [keyword, setKeyword] = useState('')
  const [gradeFilter, setGradeFilter] = useState('')
  const [durationFilter, setDurationFilter] = useState('')
  const [destinationFilter, setDestinationFilter] = useState('')
  const [tagFilter, setTagFilter] = useState('')
  const [maxPriceFilter, setMaxPriceFilter] = useState('')

  useEffect(() => {
    listPublicTourPackages()
      .then(setPackages)
      .catch(() => setError('Không tải được danh sách gói tour. Vui lòng thử lại sau.'))
      .finally(() => setLoading(false))
  }, [])

  const gradeOptions = useMemo(
    () => [...new Set(packages.map((p) => p.targetGrade).filter(Boolean))],
    [packages],
  )
  const durationOptions = useMemo(
    () => [...new Set(packages.map((p) => p.durationDays).filter(Boolean))].sort((a, b) => a - b),
    [packages],
  )
  const destinationOptions = useMemo(
    () => [...new Set(packages.flatMap((p) => p.destinationNames ?? []))],
    [packages],
  )
  const tagOptions = useMemo(
    () => [...new Set(packages.flatMap((p) => p.tagNames ?? []))],
    [packages],
  )

  const rows = useMemo(() => {
    const search = keyword.trim().toLowerCase()
    return packages.filter((p) => {
      if (search && !p.name?.toLowerCase().includes(search)) return false
      if (gradeFilter && p.targetGrade !== gradeFilter) return false
      if (durationFilter && String(p.durationDays) !== durationFilter) return false
      if (destinationFilter && !(p.destinationNames ?? []).includes(destinationFilter)) return false
      if (tagFilter && !(p.tagNames ?? []).includes(tagFilter)) return false
      if (maxPriceFilter && (p.basePrice == null || Number(p.basePrice) > Number(maxPriceFilter))) return false
      return true
    })
  }, [packages, keyword, gradeFilter, durationFilter, destinationFilter, tagFilter, maxPriceFilter])

  return (
    <PublicShell>
      <div className="mb-7 max-w-2xl">
        <p className="text-xs font-medium uppercase tracking-[0.16em] text-neutral-500">Gói tour</p>
        <h1 className="mt-2 text-3xl font-medium tracking-tight text-neutral-950 sm:text-4xl">
          Gói trải nghiệm cho học sinh
        </h1>
        <p className="mt-2 text-sm leading-6 text-neutral-500">
          Lọc theo khối lớp, thời lượng và điểm đến — mở chi tiết để xem lịch trình và gửi yêu cầu đặt tour.
        </p>
      </div>

      <section
        aria-label="Bộ lọc gói tour"
        className="mb-8 rounded-[18px] border border-black/5 bg-white p-4 sm:p-5"
      >
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-6">
          <input
            className={`${inputClasses} sm:col-span-2 xl:col-span-2`}
            placeholder="Tìm theo tên gói tour..."
            value={keyword}
            onChange={(event) => setKeyword(event.target.value)}
          />
          <select className={inputClasses} value={gradeFilter} onChange={(event) => setGradeFilter(event.target.value)}>
            <option value="">Khối lớp</option>
            {gradeOptions.map((grade) => <option key={grade} value={grade}>{grade}</option>)}
          </select>
          <select className={inputClasses} value={durationFilter} onChange={(event) => setDurationFilter(event.target.value)}>
            <option value="">Số ngày</option>
            {durationOptions.map((days) => <option key={days} value={String(days)}>{days} ngày</option>)}
          </select>
          <select className={inputClasses} value={destinationFilter} onChange={(event) => setDestinationFilter(event.target.value)}>
            <option value="">Điểm đến</option>
            {destinationOptions.map((name) => <option key={name} value={name}>{name}</option>)}
          </select>
          <select className={inputClasses} value={tagFilter} onChange={(event) => setTagFilter(event.target.value)}>
            <option value="">Chủ đề</option>
            {tagOptions.map((name) => <option key={name} value={name}>{name}</option>)}
          </select>
        </div>
        <div className="mt-3 flex flex-wrap items-center gap-3">
          <span className="text-xs font-medium text-neutral-500">Giá tối đa / học sinh</span>
          <input
            type="number"
            className="w-44 rounded-full border border-neutral-200 bg-white px-4 py-2 text-sm outline-none focus:border-neutral-400"
            placeholder="VNĐ"
            value={maxPriceFilter}
            onChange={(event) => setMaxPriceFilter(event.target.value)}
          />
          {!loading && !error ? (
            <span className="text-xs text-neutral-400">{rows.length} gói phù hợp</span>
          ) : null}
        </div>
      </section>

      {loading ? <p className="text-sm text-neutral-500">Đang tải gói tour...</p> : null}
      {error ? <p className="text-sm text-red-500">{error}</p> : null}

      {!loading && !error ? (
        rows.length > 0 ? (
          <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
            {rows.map((tour) => {
              const cover = coverOf(tour)
              return (
                <Link
                  key={tour.id}
                  to={`/tour-packages/${tour.id}`}
                  className="group block overflow-hidden rounded-[16px] bg-white transition hover:-translate-y-1 hover:shadow-[0_18px_40px_rgba(0,0,0,0.08)]"
                >
                  {cover ? (
                    <img
                      src={cover.url}
                      alt={cover.caption || tour.name}
                      className="h-[200px] w-full object-cover transition duration-500 group-hover:scale-[1.03] sm:h-[220px]"
                    />
                  ) : (
                    <div
                      className="flex h-[200px] w-full items-center justify-center bg-gradient-to-br from-neutral-100 to-neutral-200 sm:h-[220px]"
                      aria-hidden
                    >
                      <MapPin size={28} className="text-neutral-400" />
                    </div>
                  )}
                  <div className="p-5">
                    <h2 className="line-clamp-2 text-lg font-semibold leading-snug text-neutral-950">
                      {tour.name}
                    </h2>
                    <p className="mt-2 flex items-center gap-1.5 text-xs text-neutral-400">
                      <MapPin size={12} />
                      <span className="line-clamp-1">
                        {(tour.destinationNames ?? []).length > 0
                          ? tour.destinationNames.join(', ')
                          : 'Đang cập nhật'}
                      </span>
                    </p>
                    <p className="mt-1.5 flex items-center gap-1.5 text-xs text-neutral-400">
                      <CalendarDays size={12} />
                      {tour.durationDays ? `${tour.durationDays} ngày` : 'Thời lượng linh hoạt'}
                      {tour.targetGrade ? ` · ${tour.targetGrade}` : ''}
                    </p>
                    {tour.maxCapacity ? (
                      <p className="mt-1.5 flex items-center gap-1.5 text-xs text-neutral-400">
                        <Users size={12} /> Tối đa {tour.maxCapacity} học sinh
                      </p>
                    ) : null}
                    <div className="mt-4 flex items-center justify-between gap-3">
                      <p className="text-base font-medium text-neutral-950">{formatVnd(tour.basePrice)}</p>
                      <span className="text-xs font-medium text-neutral-500 group-hover:text-neutral-950">
                        Xem chi tiết →
                      </span>
                    </div>
                  </div>
                </Link>
              )
            })}
          </div>
        ) : (
          <p className="rounded-[16px] border border-dashed border-neutral-300 bg-white/60 py-12 text-center text-sm text-neutral-500">
            Không có gói tour nào phù hợp với bộ lọc hiện tại.
          </p>
        )
      ) : null}
    </PublicShell>
  )
}

export default PublicTourPackageListPage
