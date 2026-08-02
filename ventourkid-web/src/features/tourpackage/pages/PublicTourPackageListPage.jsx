import { useEffect, useMemo, useState } from 'react'
import {
  ArrowRight,
  CalendarDays,
  Filter,
  LoaderCircle,
  MapPin,
  RefreshCw,
  Search,
  Users,
  X,
} from 'lucide-react'
import { Link } from 'react-router-dom'

import PublicShell from '../components/PublicShell'
import { listPublicTourPackages } from '../api/publicTourPackageApi'
import { formatVnd } from '../constants'

const fieldClass =
  'h-12 w-full rounded-xl border border-neutral-200 bg-neutral-50 px-4 text-base text-neutral-900 outline-none transition placeholder:text-neutral-400 focus:border-orange-500 focus:bg-white focus:ring-2 focus:ring-orange-500/25'

function coverOf(tour) {
  return (tour.images ?? []).find((image) => image.isCover) || tour.images?.[0] || null
}

function LoadingState() {
  return (
    <div
      className="flex flex-col items-center justify-center rounded-2xl border border-neutral-200 bg-white px-6 py-20 shadow-[0_2px_8px_rgba(15,23,42,0.04)]"
      role="status"
      aria-live="polite"
    >
      <LoaderCircle
        aria-hidden
        className="animate-spin text-orange-600"
        size={40}
        strokeWidth={2.25}
      />
      <p className="mt-4 text-base font-semibold text-neutral-900">Đang tải gói tour...</p>
      <p className="mt-1 text-sm text-neutral-500">Vui lòng chờ trong giây lát</p>
      <span className="sr-only">Đang tải danh sách gói tour</span>
    </div>
  )
}

function EmptyState({ hasFilters, onReset }) {
  return (
    <div className="rounded-2xl border border-dashed border-neutral-300 bg-white px-6 py-16 text-center shadow-[0_2px_8px_rgba(15,23,42,0.03)]">
      <div className="mx-auto grid size-14 place-items-center rounded-2xl bg-orange-50 text-orange-600">
        <Search size={26} strokeWidth={2.2} />
      </div>
      <h2 className="mt-5 text-xl font-bold text-neutral-900">
        {hasFilters ? 'Không có gói phù hợp' : 'Chưa có gói tour công khai'}
      </h2>
      <p className="mx-auto mt-2 max-w-md text-base leading-7 text-neutral-600">
        {hasFilters
          ? 'Thử bỏ bớt bộ lọc hoặc đổi từ khóa để xem thêm lựa chọn phù hợp khối lớp của bạn.'
          : 'Hiện chưa có gói tour nào được mở bán. Vui lòng quay lại sau.'}
      </p>
      {hasFilters ? (
        <button
          className="mt-6 inline-flex h-12 cursor-pointer items-center gap-2 rounded-xl bg-neutral-900 px-5 text-base font-semibold text-white transition hover:bg-neutral-800"
          onClick={onReset}
          type="button"
        >
          <X size={18} />
          Xóa bộ lọc
        </button>
      ) : null}
    </div>
  )
}

function ErrorState({ message, onRetry, retrying }) {
  return (
    <div
      className="rounded-2xl border border-red-200 bg-red-50 px-6 py-14 text-center"
      role="alert"
    >
      <h2 className="text-xl font-bold text-red-900">Không tải được danh sách</h2>
      <p className="mx-auto mt-2 max-w-md text-base leading-7 text-red-800">{message}</p>
      <button
        className="mt-6 inline-flex h-12 cursor-pointer items-center gap-2 rounded-xl bg-neutral-900 px-5 text-base font-semibold text-white transition hover:bg-neutral-800 disabled:cursor-not-allowed disabled:opacity-60"
        disabled={retrying}
        onClick={onRetry}
        type="button"
      >
        <RefreshCw className={retrying ? 'animate-spin' : ''} size={18} />
        {retrying ? 'Đang tải lại...' : 'Thử lại'}
      </button>
    </div>
  )
}

function PackageCard({ tour }) {
  const cover = coverOf(tour)
  const destinations = tour.destinationNames ?? []
  const tags = (tour.tagNames ?? []).slice(0, 3)

  return (
    <Link
      to={`/tour-packages/${tour.id}`}
      className="group flex cursor-pointer flex-col overflow-hidden rounded-2xl border border-neutral-200 bg-white shadow-[0_2px_8px_rgba(15,23,42,0.04)] transition duration-200 hover:-translate-y-1 hover:border-orange-200 hover:shadow-[0_16px_40px_rgba(15,23,42,0.1)] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-orange-500 focus-visible:ring-offset-2"
    >
      <div className="relative overflow-hidden bg-neutral-100">
        {cover ? (
          <img
            alt={cover.caption || tour.name}
            className="h-[220px] w-full object-cover transition duration-300 group-hover:scale-[1.03]"
            loading="lazy"
            src={cover.url}
          />
        ) : (
          <div className="flex h-[220px] w-full items-center justify-center bg-gradient-to-br from-orange-50 to-neutral-100" aria-hidden>
            <MapPin className="text-orange-300" size={36} />
          </div>
        )}
        {tour.durationDays ? (
          <span className="absolute left-3 top-3 rounded-lg bg-white px-2.5 py-1 text-sm font-semibold text-neutral-900 shadow-sm">
            {tour.durationDays} ngày
          </span>
        ) : null}
      </div>

      <div className="flex flex-1 flex-col p-5">
        {tags.length > 0 ? (
          <div className="mb-3 flex flex-wrap gap-1.5">
            {tags.map((tag) => (
              <span
                key={tag}
                className="rounded-md bg-orange-50 px-2 py-0.5 text-xs font-semibold text-orange-700"
              >
                {tag}
              </span>
            ))}
          </div>
        ) : null}

        <h2 className="line-clamp-2 text-lg font-bold leading-snug text-neutral-900 group-hover:text-orange-700">
          {tour.name}
        </h2>

        <ul className="mt-3 space-y-2 text-sm leading-5 text-neutral-600">
          <li className="flex items-start gap-2">
            <MapPin className="mt-0.5 shrink-0 text-neutral-400" size={16} />
            <span className="line-clamp-1">
              {destinations.length > 0 ? destinations.join(', ') : 'Điểm đến đang cập nhật'}
            </span>
          </li>
          <li className="flex items-center gap-2">
            <CalendarDays className="shrink-0 text-neutral-400" size={16} />
            <span>
              {tour.durationDays ? `${tour.durationDays} ngày` : 'Thời lượng linh hoạt'}
              {tour.targetGrade ? ` · ${tour.targetGrade}` : ''}
            </span>
          </li>
          {tour.maxCapacity ? (
            <li className="flex items-center gap-2">
              <Users className="shrink-0 text-neutral-400" size={16} />
              <span>Tối đa {tour.maxCapacity} học sinh</span>
            </li>
          ) : null}
        </ul>

        <div className="mt-auto flex items-end justify-between gap-3 border-t border-neutral-100 pt-4">
          <div>
            <p className="text-xs font-medium uppercase tracking-wide text-neutral-500">Giá / học sinh</p>
            <p className="mt-0.5 text-lg font-bold text-neutral-900">{formatVnd(tour.basePrice)}</p>
          </div>
          <span className="inline-flex items-center gap-1 text-sm font-semibold text-orange-700 transition group-hover:gap-2">
            Chi tiết
            <ArrowRight size={16} />
          </span>
        </div>
      </div>
    </Link>
  )
}

function PublicTourPackageListPage() {
  const [packages, setPackages] = useState([])
  const [loading, setLoading] = useState(true)
  const [retrying, setRetrying] = useState(false)
  const [error, setError] = useState(null)

  const [keyword, setKeyword] = useState('')
  const [gradeFilter, setGradeFilter] = useState('')
  const [durationFilter, setDurationFilter] = useState('')
  const [destinationFilter, setDestinationFilter] = useState('')
  const [tagFilter, setTagFilter] = useState('')
  const [maxPriceFilter, setMaxPriceFilter] = useState('')

  const loadPackages = async ({ isRetry = false } = {}) => {
    if (isRetry) setRetrying(true)
    else setLoading(true)
    setError(null)
    try {
      const data = await listPublicTourPackages()
      setPackages(Array.isArray(data) ? data : [])
    } catch {
      setError('Không tải được danh sách gói tour. Vui lòng thử lại sau.')
      setPackages([])
    } finally {
      setLoading(false)
      setRetrying(false)
    }
  }

  useEffect(() => {
    loadPackages()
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

  const hasFilters = Boolean(
    keyword.trim() || gradeFilter || durationFilter || destinationFilter || tagFilter || maxPriceFilter,
  )

  const resetFilters = () => {
    setKeyword('')
    setGradeFilter('')
    setDurationFilter('')
    setDestinationFilter('')
    setTagFilter('')
    setMaxPriceFilter('')
  }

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
      {/* Page hero */}
      <header className="mb-8 max-w-3xl">
        <p className="text-sm font-semibold uppercase tracking-[0.14em] text-orange-700">Khám phá gói tour</p>
        <h1 className="mt-3 text-3xl font-bold tracking-tight text-neutral-900 sm:text-4xl lg:text-[2.75rem] lg:leading-tight">
          Gói trải nghiệm cho học sinh
        </h1>
        <p className="mt-3 text-base leading-7 text-neutral-600 sm:text-lg sm:leading-8">
          Lọc theo khối lớp, thời lượng và điểm đến. Mở chi tiết để xem lịch trình và gửi yêu cầu đặt tour cho nhà trường.
        </p>
      </header>

      {/* Filters */}
      <section
        aria-label="Bộ lọc gói tour"
        className="mb-8 rounded-2xl border border-neutral-200 bg-white p-5 shadow-[0_2px_8px_rgba(15,23,42,0.04)] sm:p-6"
      >
        <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-2 text-base font-semibold text-neutral-900">
            <Filter className="text-orange-600" size={18} />
            Bộ lọc
          </div>
          {hasFilters ? (
            <button
              className="inline-flex cursor-pointer items-center gap-1.5 text-sm font-semibold text-neutral-600 transition hover:text-neutral-900"
              onClick={resetFilters}
              type="button"
            >
              <X size={16} />
              Xóa bộ lọc
            </button>
          ) : null}
        </div>

        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-6">
          <div className="relative sm:col-span-2 xl:col-span-2">
            <Search
              aria-hidden
              className="pointer-events-none absolute left-4 top-1/2 -translate-y-1/2 text-neutral-400"
              size={18}
            />
            <label className="sr-only" htmlFor="tour-package-search">
              Tìm theo tên gói tour
            </label>
            <input
              className={`${fieldClass} pl-11`}
              id="tour-package-search"
              placeholder="Tìm theo tên gói tour..."
              value={keyword}
              onChange={(event) => setKeyword(event.target.value)}
            />
          </div>

          <div>
            <label className="sr-only" htmlFor="filter-grade">Khối lớp</label>
            <select
              className={fieldClass}
              disabled={loading}
              id="filter-grade"
              value={gradeFilter}
              onChange={(event) => setGradeFilter(event.target.value)}
            >
              <option value="">Khối lớp</option>
              {gradeOptions.map((grade) => (
                <option key={grade} value={grade}>{grade}</option>
              ))}
            </select>
          </div>

          <div>
            <label className="sr-only" htmlFor="filter-duration">Số ngày</label>
            <select
              className={fieldClass}
              disabled={loading}
              id="filter-duration"
              value={durationFilter}
              onChange={(event) => setDurationFilter(event.target.value)}
            >
              <option value="">Số ngày</option>
              {durationOptions.map((days) => (
                <option key={days} value={String(days)}>{days} ngày</option>
              ))}
            </select>
          </div>

          <div>
            <label className="sr-only" htmlFor="filter-destination">Điểm đến</label>
            <select
              className={fieldClass}
              disabled={loading}
              id="filter-destination"
              value={destinationFilter}
              onChange={(event) => setDestinationFilter(event.target.value)}
            >
              <option value="">Điểm đến</option>
              {destinationOptions.map((name) => (
                <option key={name} value={name}>{name}</option>
              ))}
            </select>
          </div>

          <div>
            <label className="sr-only" htmlFor="filter-tag">Chủ đề</label>
            <select
              className={fieldClass}
              disabled={loading}
              id="filter-tag"
              value={tagFilter}
              onChange={(event) => setTagFilter(event.target.value)}
            >
              <option value="">Chủ đề</option>
              {tagOptions.map((name) => (
                <option key={name} value={name}>{name}</option>
              ))}
            </select>
          </div>
        </div>

        <div className="mt-4 flex flex-wrap items-center gap-3 border-t border-neutral-100 pt-4">
          <label className="text-sm font-semibold text-neutral-700" htmlFor="filter-max-price">
            Giá tối đa / học sinh
          </label>
          <input
            className="h-12 w-48 rounded-xl border border-neutral-200 bg-neutral-50 px-4 text-base outline-none transition focus:border-orange-500 focus:bg-white focus:ring-2 focus:ring-orange-500/25"
            disabled={loading}
            id="filter-max-price"
            inputMode="numeric"
            placeholder="VNĐ"
            type="number"
            value={maxPriceFilter}
            onChange={(event) => setMaxPriceFilter(event.target.value)}
          />
          {!loading && !error ? (
            <p aria-live="polite" className="text-sm font-medium text-neutral-500">
              {rows.length} gói phù hợp
            </p>
          ) : null}
        </div>
      </section>

      {/* Results */}
      <section aria-busy={loading || retrying} aria-label="Danh sách gói tour">
        {loading ? <LoadingState /> : null}

        {!loading && error ? (
          <ErrorState
            message={error}
            onRetry={() => loadPackages({ isRetry: true })}
            retrying={retrying}
          />
        ) : null}

        {!loading && !error && rows.length > 0 ? (
          <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
            {rows.map((tour) => (
              <PackageCard key={tour.id} tour={tour} />
            ))}
          </div>
        ) : null}

        {!loading && !error && rows.length === 0 ? (
          <EmptyState hasFilters={hasFilters} onReset={resetFilters} />
        ) : null}
      </section>
    </PublicShell>
  )
}

export default PublicTourPackageListPage
