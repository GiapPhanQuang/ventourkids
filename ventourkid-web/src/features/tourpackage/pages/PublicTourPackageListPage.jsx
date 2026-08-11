import { useEffect, useMemo, useRef, useState } from 'react'
import {
  ArrowRight,
  LoaderCircle,
  MapPin,
  RefreshCw,
  Search,
  X,
} from 'lucide-react'
import { Link } from 'react-router-dom'
import { motion, useReducedMotion, useScroll, useSpring, useTransform } from 'motion/react'

import { listPublicTourPackages } from '../api/publicTourPackageApi'
import { formatVnd } from '../constants'
import BrandLogo from '../../../shared/landing/components/BrandLogo'
import MarketingHeroHeader from '../../../shared/landing/components/MarketingHeroHeader'
import { fadeUp, volcanoImage } from '../../../shared/landing/data/landingData'

const fieldClass =
  'h-11 w-full rounded-full border border-neutral-200 bg-white px-4 text-sm text-neutral-900 outline-none transition placeholder:text-neutral-400 focus:border-neutral-900'

const TOUR_PACKAGE_CACHE_PREFIX = 'ventourkid.publicTourPackages'
const TOUR_PACKAGE_CACHE_VERSION = 2
const TOUR_PACKAGE_CACHE_TTL_MS = 30 * 60 * 1000

function cacheKeyOf(filters = {}) {
  const normalized = Object.keys(filters)
    .sort()
    .reduce((acc, key) => {
      const value = filters[key]
      if (value !== undefined && value !== null && String(value).trim() !== '') {
        acc[key] = String(value).trim()
      }
      return acc
    }, {})

  return `${TOUR_PACKAGE_CACHE_PREFIX}:v${TOUR_PACKAGE_CACHE_VERSION}:${JSON.stringify(normalized)}`
}

function readCachedPackages(filters) {
  if (typeof window === 'undefined') return null
  try {
    const raw = window.localStorage.getItem(cacheKeyOf(filters))
    if (!raw) return null
    const cached = JSON.parse(raw)
    if (!Array.isArray(cached?.data) || Date.now() - Number(cached.savedAt || 0) > TOUR_PACKAGE_CACHE_TTL_MS) {
      return null
    }
    return cached.data
  } catch {
    return null
  }
}

function writeCachedPackages(filters, data) {
  if (typeof window === 'undefined' || !Array.isArray(data)) return
  try {
    window.localStorage.setItem(
      cacheKeyOf(filters),
      JSON.stringify({
        data,
        savedAt: Date.now(),
      }),
    )
  } catch {
    // Ignore storage quota/private-mode failures; the API response still renders.
  }
}

function coverOf(tour) {
  if (!tour) return null
  return (tour.images ?? []).find((image) => image.isCover) || tour.images?.[0] || null
}

function LoadingState() {
  return (
    <div className="flex flex-col items-center justify-center py-24" role="status" aria-live="polite">
      <LoaderCircle className="animate-spin text-neutral-800" size={36} strokeWidth={2} />
      <p className="mt-4 text-base font-medium text-neutral-900">Đang tải gói tour…</p>
    </div>
  )
}

function EmptyState({ hasFilters, onReset }) {
  return (
    <div className="py-20 text-center">
      <h2 className="text-2xl font-semibold text-neutral-900">
        {hasFilters ? 'Không có gói phù hợp' : 'Chưa có gói tour công khai'}
      </h2>
      <p className="mx-auto mt-3 max-w-md text-base leading-7 text-neutral-500">
        {hasFilters
          ? 'Thử bỏ bớt bộ lọc hoặc đổi từ khóa để xem thêm lựa chọn.'
          : 'Hiện chưa có gói tour nào được mở bán. Vui lòng quay lại sau.'}
      </p>
      {hasFilters ? (
        <button
          className="mt-6 inline-flex h-11 items-center gap-2 rounded-full bg-neutral-950 px-5 text-sm font-medium !text-white"
          onClick={onReset}
          type="button"
        >
          <X size={16} />
          Xóa bộ lọc
        </button>
      ) : null}
    </div>
  )
}

function ErrorState({ message, onRetry, retrying }) {
  return (
    <div className="py-20 text-center" role="alert">
      <h2 className="text-2xl font-semibold text-neutral-900">Không tải được danh sách</h2>
      <p className="mx-auto mt-3 max-w-md text-base leading-7 text-neutral-500">{message}</p>
      <button
        className="mt-6 inline-flex h-11 items-center gap-2 rounded-full bg-neutral-950 px-5 text-sm font-medium !text-white disabled:opacity-60"
        disabled={retrying}
        onClick={onRetry}
        type="button"
      >
        <RefreshCw className={retrying ? 'animate-spin' : ''} size={16} />
        {retrying ? 'Đang tải lại…' : 'Thử lại'}
      </button>
    </div>
  )
}

function FeaturedCard({ tour }) {
  const cover = coverOf(tour)
  const image = cover?.url || volcanoImage
  const destinations = (tour.destinationNames ?? []).join(', ')

  return (
    <motion.article className="relative min-h-[380px] overflow-hidden rounded-[22px] sm:min-h-[480px] lg:min-h-full" whileHover={{ y: -6 }}>
      <Link className="absolute inset-0 block" to={`/tour-packages/${tour.id}`}>
        <img alt={tour.name} className="absolute inset-0 size-full object-cover" src={image} />
        <div className="absolute inset-0 bg-gradient-to-t from-black/70 via-black/20 to-transparent" />
        <div className="absolute bottom-0 left-0 right-0 p-6 sm:p-8">
          {tour.durationDays || tour.targetGrade ? (
            <p className="text-sm text-white/75">
              {[tour.durationDays ? `${tour.durationDays} ngày` : null, tour.targetGrade].filter(Boolean).join(' · ')}
            </p>
          ) : null}
          <h2 className="mt-2 max-w-[420px] text-3xl font-semibold leading-tight text-white sm:text-4xl lg:text-[42px] lg:leading-none">
            {tour.name}
          </h2>
          {destinations ? (
            <p className="mt-3 flex items-center gap-1.5 text-sm text-white/80">
              <MapPin size={14} />
              <span className="line-clamp-1">{destinations}</span>
            </p>
          ) : null}
          <p className="mt-5 text-lg font-medium text-white">{formatVnd(tour.basePrice)} / học sinh</p>
        </div>
      </Link>
    </motion.article>
  )
}

function PackageCard({ tour }) {
  const cover = coverOf(tour)
  const destinations =
    (tour.destinationNames ?? []).length > 0 ? tour.destinationNames.join(', ') : 'Đang cập nhật điểm đến'
  const meta = [tour.durationDays ? `${tour.durationDays} ngày` : null, tour.targetGrade || null]
    .filter(Boolean)
    .join(' · ')

  return (
    <motion.article className="group" whileHover={{ y: -6 }}>
      <Link to={`/tour-packages/${tour.id}`} className="block focus-visible:outline-none">
        {cover ? (
          <img
            alt={cover.caption || tour.name}
            className="h-[210px] w-full rounded-[18px] object-cover sm:h-[230px]"
            loading="lazy"
            src={cover.url}
          />
        ) : (
          <div className="flex h-[210px] w-full items-center justify-center rounded-[18px] bg-neutral-200 sm:h-[230px]">
            <MapPin className="text-neutral-400" size={28} />
          </div>
        )}
        <h3 className="mt-4 line-clamp-2 text-xl font-semibold leading-snug tracking-tight">{tour.name}</h3>
        <p className="mt-2 flex items-center gap-1.5 text-xs text-neutral-400">
          <MapPin size={12} />
          <span className="line-clamp-1">{destinations}</span>
        </p>
        <p className="mt-3 min-h-[44px] line-clamp-2 text-sm leading-6 text-neutral-500">
          {tour.description?.trim() || meta || 'Xem chi tiết lịch trình và điều kiện đặt tour.'}
        </p>
        <div className="mt-5 flex flex-col items-start gap-3 sm:flex-row sm:items-center sm:justify-between">
          <p className="text-lg font-medium">{formatVnd(tour.basePrice)} / học sinh</p>
          <span className="inline-flex items-center gap-2 rounded-full border border-neutral-200 px-4 py-2.5 text-sm text-neutral-950 transition group-hover:border-neutral-900">
            Xem chi tiết <ArrowRight size={15} />
          </span>
        </div>
      </Link>
    </motion.article>
  )
}

function PublicTourPackageListPage() {
  const heroRef = useRef(null)
  const reduceMotion = useReducedMotion()
  const { scrollYProgress } = useScroll({
    target: heroRef,
    offset: ['start start', 'end start'],
  })
  const smooth = useSpring(scrollYProgress, { stiffness: 90, damping: 28, mass: 0.3 })
  const imageY = useTransform(smooth, [0, 1], [0, 70])
  const imageScale = useTransform(smooth, [0, 1], [1.06, 1])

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

  useEffect(() => {
    document.documentElement.classList.add('landing-page-html')
    document.body.classList.add('landing-page-body')
    return () => {
      document.documentElement.classList.remove('landing-page-html')
      document.body.classList.remove('landing-page-body')
    }
  }, [])

  const activeFilters = useMemo(() => {
    const filters = {}
    if (keyword.trim()) filters.keyword = keyword.trim()
    if (gradeFilter) filters.targetGrade = gradeFilter
    if (durationFilter) filters.durationDays = durationFilter
    if (destinationFilter) filters.destinationName = destinationFilter
    if (tagFilter) filters.tag = tagFilter
    if (maxPriceFilter) filters.maxPrice = maxPriceFilter
    return filters
  }, [keyword, gradeFilter, durationFilter, destinationFilter, tagFilter, maxPriceFilter])

  const loadPackages = async ({ filters = activeFilters, isRetry = false } = {}) => {
    if (!isRetry) {
      const cached = readCachedPackages(filters)
      if (cached) {
        setPackages(cached)
        setError(null)
        setLoading(false)
        setRetrying(false)
        return
      }
    }

    if (isRetry) setRetrying(true)
    else setLoading(true)
    setError(null)
    try {
      const data = await listPublicTourPackages(filters)
      const safeData = Array.isArray(data) ? data : []
      setPackages(safeData)
      writeCachedPackages(filters, safeData)
    } catch {
      setError('Không tải được danh sách gói tour. Vui lòng thử lại sau.')
      setPackages([])
    } finally {
      setLoading(false)
      setRetrying(false)
    }
  }

  useEffect(() => {
    const timer = window.setTimeout(() => {
      loadPackages({ filters: activeFilters })
    }, keyword.trim() ? 300 : 0)
    return () => window.clearTimeout(timer)
  }, [activeFilters])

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

  const featured = rows[0]
  const rest = rows.slice(1)
  const heroImageSrc = coverOf(featured)?.url || volcanoImage

  return (
    <main className="min-h-screen overflow-x-clip bg-[#efefef] font-sans text-neutral-950">
      <section
        ref={heroRef}
        className="relative isolate min-h-[72vh] overflow-hidden rounded-b-[18px] bg-neutral-950 text-white sm:min-h-[78vh] sm:rounded-b-[24px]"
      >
        <motion.img
          alt="Gói trải nghiệm VentourKids"
          className="absolute inset-0 size-full object-cover"
          src={heroImageSrc}
          style={reduceMotion ? undefined : { y: imageY, scale: imageScale }}
        />
        <div className="absolute inset-0 bg-gradient-to-b from-black/35 via-black/25 to-black/55" />
        <div className="absolute inset-0 bg-[radial-gradient(circle_at_50%_22%,rgba(255,255,255,0.16),transparent_30%),linear-gradient(90deg,rgba(0,0,0,0.18),transparent_42%,rgba(0,0,0,0.12))]" />

        {/* Header hòa vào ảnh — cùng pattern BromoHero /home */}
        <MarketingHeroHeader activeHref="/tour-packages" />

        <div className="relative z-10 mx-auto flex max-w-[1100px] flex-col justify-end px-5 pb-14 pt-20 sm:pb-16 sm:pt-24 md:pb-20">
          <p className="text-sm font-medium tracking-[0.2em] text-white/70 uppercase">VentourKids</p>
          <h1 className="mt-4 max-w-[880px] text-4xl font-semibold leading-[1.05] tracking-tight text-white sm:text-5xl md:text-6xl lg:text-[68px] lg:leading-none">
            Gói trải nghiệm đã công bố
            <span className="block font-light text-white/75">dành cho nhà trường</span>
          </h1>
          <p className="mt-5 max-w-[560px] text-base leading-7 text-white/85 sm:text-lg">
            Lọc theo khối lớp, thời lượng và điểm đến — mở chi tiết để xem lịch trình rồi gửi yêu cầu đặt tour.
          </p>
        </div>
      </section>

      <div className="bg-white">
        <div className="mx-auto max-w-[1120px] px-5 py-10 md:py-14">
          <section aria-label="Bộ lọc gói tour" className="border-b border-neutral-100 pb-8">
            <div className="flex flex-wrap items-end justify-between gap-3">
              <div>
                <p className="text-sm font-medium tracking-[0.16em] text-neutral-400 uppercase">Tìm gói</p>
                <p className="mt-1 text-sm text-neutral-500">
                  {!loading && !error ? `${rows.length} gói phù hợp` : 'Đang tải gói tour...'}
                </p>
              </div>
              {hasFilters ? (
                <button
                  className="inline-flex items-center gap-1.5 text-sm font-medium text-neutral-600 hover:text-neutral-950"
                  onClick={resetFilters}
                  type="button"
                >
                  <X size={15} />
                  Xóa bộ lọc
                </button>
              ) : null}
            </div>

            <div className="mt-5 grid gap-3 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-6">
              <div className="relative sm:col-span-2 xl:col-span-2">
                <Search className="pointer-events-none absolute left-4 top-1/2 -translate-y-1/2 text-neutral-400" size={16} />
                <label className="sr-only" htmlFor="tour-package-search">
                  Tìm theo tên gói tour
                </label>
                <input
                  className={`${fieldClass} pl-11`}
                  id="tour-package-search"
                  placeholder="Tìm theo tên gói…"
                  value={keyword}
                  onChange={(event) => setKeyword(event.target.value)}
                />
              </div>
              <select className={fieldClass} disabled={loading} value={gradeFilter} onChange={(e) => setGradeFilter(e.target.value)}>
                <option value="">Khối lớp</option>
                {gradeOptions.map((grade) => (
                  <option key={grade} value={grade}>
                    {grade}
                  </option>
                ))}
              </select>
              <select
                className={fieldClass}
                disabled={loading}
                value={durationFilter}
                onChange={(e) => setDurationFilter(e.target.value)}
              >
                <option value="">Số ngày</option>
                {durationOptions.map((days) => (
                  <option key={days} value={String(days)}>
                    {days} ngày
                  </option>
                ))}
              </select>
              <select
                className={fieldClass}
                disabled={loading}
                value={destinationFilter}
                onChange={(e) => setDestinationFilter(e.target.value)}
              >
                <option value="">Điểm đến</option>
                {destinationOptions.map((name) => (
                  <option key={name} value={name}>
                    {name}
                  </option>
                ))}
              </select>
              <select className={fieldClass} disabled={loading} value={tagFilter} onChange={(e) => setTagFilter(e.target.value)}>
                <option value="">Chủ đề</option>
                {tagOptions.map((name) => (
                  <option key={name} value={name}>
                    {name}
                  </option>
                ))}
              </select>
            </div>

            <div className="mt-3 flex flex-wrap items-center gap-3">
              <label className="text-sm text-neutral-500" htmlFor="filter-max-price">
                Giá tối đa / học sinh
              </label>
              <input
                className="h-11 w-44 rounded-full border border-neutral-200 bg-white px-4 text-sm outline-none focus:border-neutral-900"
                disabled={loading}
                id="filter-max-price"
                inputMode="numeric"
                placeholder="VNĐ"
                type="number"
                value={maxPriceFilter}
                onChange={(event) => setMaxPriceFilter(event.target.value)}
              />
            </div>
          </section>

          <section aria-busy={loading || retrying} aria-label="Danh sách gói tour" className="pt-10">
            {loading ? <LoadingState /> : null}
            {!loading && error ? (
              <ErrorState message={error} onRetry={() => loadPackages({ isRetry: true })} retrying={retrying} />
            ) : null}

            {!loading && !error && rows.length > 0 ? (
              <motion.div {...fadeUp}>
                <div className="grid gap-8 lg:grid-cols-[1.25fr_1fr] lg:gap-10">
                  {featured ? <FeaturedCard tour={featured} /> : null}
                  <div className="grid gap-8 sm:grid-cols-2 lg:grid-cols-1 lg:content-start">
                    {rest.slice(0, 2).map((tour) => (
                      <PackageCard key={tour.id} tour={tour} />
                    ))}
                  </div>
                </div>
                {rest.length > 2 ? (
                  <div className="mt-10 grid gap-8 sm:grid-cols-2 lg:grid-cols-3">
                    {rest.slice(2).map((tour) => (
                      <PackageCard key={tour.id} tour={tour} />
                    ))}
                  </div>
                ) : null}
              </motion.div>
            ) : null}

            {!loading && !error && rows.length === 0 ? (
              <EmptyState hasFilters={hasFilters} onReset={resetFilters} />
            ) : null}
          </section>
        </div>
      </div>

      <footer className="border-t border-neutral-200/80 bg-white">
        <div className="mx-auto flex max-w-[1120px] flex-col items-start justify-between gap-4 px-5 py-8 text-sm text-neutral-500 sm:flex-row sm:items-center">
          <BrandLogo />
          <p>© 2026 VentourKids</p>
          <div className="flex gap-5">
            <Link className="hover:text-neutral-900" to="/home">
              Trang chủ
            </Link>
            <Link className="hover:text-neutral-900" to="/contact">
              Liên hệ
            </Link>
          </div>
        </div>
      </footer>
    </main>
  )
}

export default PublicTourPackageListPage
