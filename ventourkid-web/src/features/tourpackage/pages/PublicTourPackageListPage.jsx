import { useEffect, useMemo, useState } from 'react'
import { CalendarDays, MapPin, Users } from 'lucide-react'
import { Link } from 'react-router-dom'

import Card from '../../../shared/components/ui/Card'
import PublicShell from '../components/PublicShell'
import { listPublicTourPackages } from '../api/publicTourPackageApi'
import { formatVnd } from '../constants'

const inputClasses =
  'w-full rounded-xl border border-neutral-200 bg-white px-4 py-2.5 text-sm outline-none focus:border-neutral-400'

// UC-PUB-02/03 — public browse + filter. Works fully logged-out (BR-69):
// the API call carries no credentials and the route sits outside
// ProtectedRoute (KTBMS-TOURPACKAGE-EDS-003).
function PublicTourPackageListPage() {
  const [packages, setPackages] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)

  // UC-PUB-03 filters — applied client-side over the PUBLISHED-only payload.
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
      <div className="mb-6">
        <p className="text-xs font-semibold uppercase tracking-wider text-neutral-400">VentourKids</p>
        <h1 className="mt-1 text-2xl font-bold text-neutral-950">Gói tour trải nghiệm cho học sinh</h1>
        <p className="mt-1.5 max-w-2xl text-sm text-neutral-500">
          Khám phá các gói tour đã được công bố — nhà trường có thể gửi yêu cầu đặt tour trực tiếp từ trang chi tiết.
        </p>
      </div>

      <div className="mb-6 grid gap-3 sm:grid-cols-3 lg:grid-cols-6">
        <input
          className={`${inputClasses} sm:col-span-3 lg:col-span-2`}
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
      <div className="mb-6 flex items-center gap-3">
        <span className="text-xs font-medium text-neutral-500">Giá tối đa/học sinh:</span>
        <input
          type="number"
          className="w-44 rounded-xl border border-neutral-200 bg-white px-3 py-2 text-sm outline-none focus:border-neutral-400"
          placeholder="VNĐ"
          value={maxPriceFilter}
          onChange={(event) => setMaxPriceFilter(event.target.value)}
        />
      </div>

      {loading ? <p className="text-sm text-neutral-500">Đang tải gói tour...</p> : null}
      {error ? <p className="text-sm text-red-500">{error}</p> : null}

      {!loading && !error ? (
        rows.length > 0 ? (
          <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
            {rows.map((tour) => (
              <Link key={tour.id} to={`/tour-packages/${tour.id}`}>
                <Card padded={false} className="h-full overflow-hidden transition-shadow hover:shadow-md">
                  {(() => {
                    const cover = (tour.images ?? []).find((image) => image.isCover) || tour.images?.[0]
                    return cover ? (
                      <img src={cover.url} alt={cover.caption || tour.name} className="h-32 w-full object-cover" />
                    ) : (
                      <div
                        className="flex h-32 w-full items-center justify-center bg-gradient-to-br from-neutral-100 to-neutral-200"
                        aria-hidden
                      >
                        <MapPin size={28} className="text-neutral-400" />
                      </div>
                    )
                  })()}
                  <div className="p-4">
                    <p className="line-clamp-2 text-sm font-semibold text-neutral-900">{tour.name}</p>
                    <p className="mt-1.5 flex items-center gap-1.5 text-xs text-neutral-400">
                      <MapPin size={12} />
                      {(tour.destinationNames ?? []).length > 0 ? tour.destinationNames.join(', ') : 'Đang cập nhật'}
                    </p>
                    <p className="mt-1 flex items-center gap-1.5 text-xs text-neutral-400">
                      <CalendarDays size={12} />
                      {tour.durationDays ? `${tour.durationDays} ngày` : 'Thời lượng linh hoạt'}
                      {tour.targetGrade ? ` · ${tour.targetGrade}` : ''}
                    </p>
                    {tour.maxCapacity ? (
                      <p className="mt-1 flex items-center gap-1.5 text-xs text-neutral-400">
                        <Users size={12} /> Tối đa {tour.maxCapacity} học sinh
                      </p>
                    ) : null}
                    <p className="mt-3 text-sm font-semibold text-neutral-950">{formatVnd(tour.basePrice)}</p>
                  </div>
                </Card>
              </Link>
            ))}
          </div>
        ) : (
          <p className="text-sm text-neutral-500">Không có gói tour nào phù hợp với bộ lọc hiện tại.</p>
        )
      ) : null}
    </PublicShell>
  )
}

export default PublicTourPackageListPage
