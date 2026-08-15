import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import {
  ArrowRight,
  LoaderCircle,
  MapPin,
  RefreshCw,
  Search,
  X,
} from 'lucide-react'
import { Link, useSearchParams } from 'react-router-dom'
import { motion, useReducedMotion, useScroll, useSpring, useTransform } from 'motion/react'

import { listPublicTourPackages } from '../api/publicTourPackageApi'
import { formatVnd } from '../constants'
import BrandLogo from '../../../shared/landing/components/BrandLogo'
import MarketingHeroHeader from '../../../shared/landing/components/MarketingHeroHeader'
import Pagination from '../../../shared/components/ui/Pagination'
import { fadeUp, volcanoImage } from '../../../shared/landing/data/landingData'

const fieldClass =
  'h-11 w-full rounded-full border border-neutral-200 bg-white px-4 text-sm text-neutral-900 outline-none transition placeholder:text-neutral-400 focus:border-neutral-900'

function coverOf(tour) {
  if (!tour) return null
  return (tour.images ?? []).find((image) => image.isCover) || tour.images?.[0] || null
}

function LoadingState() {
  return (
    <div className="flex flex-col items-center justify-center py-24" role="status" aria-live="polite">
      <LoaderCircle className="animate-spin text-neutral-800" size={36} strokeWidth={2} />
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

function PackageCard({ tour }) {
  const cover = coverOf(tour)
  const destinations =
    (tour.destinationNames ?? []).length > 0 ? tour.destinationNames.join(', ') : 'Đang cập nhật điểm đến'
  const meta = [
    tour.durationDays ? `${tour.durationDays} ngày` : null,
    tour.targetGrade ? `Khối ${tour.targetGrade}` : null,
  ]
    .filter(Boolean)
    .join(' · ')

  const tags = tour.tagNames ?? []

  return (
    <motion.article className="group" whileHover={{ y: -6 }}>
      <Link to={`/tour-packages/${tour.id}`} className="block focus-visible:outline-none">
        <div className="relative overflow-hidden rounded-[18px]">
          {cover ? (
            <img
              alt={cover.caption || tour.name}
              className="h-[210px] w-full object-cover transition-transform duration-300 group-hover:scale-105 sm:h-[230px]"
              loading="lazy"
              src={cover.url}
            />
          ) : (
            <div className="flex h-[210px] w-full items-center justify-center bg-neutral-200 sm:h-[230px]">
              <MapPin className="text-neutral-400" size={28} />
            </div>
          )}
          {meta && (
            <span className="absolute left-3 top-3 rounded-full bg-neutral-950/80 px-3 py-1 text-xs font-semibold text-white backdrop-blur-md">
              {meta}
            </span>
          )}
        </div>
        
        <h3 className="mt-4 line-clamp-2 text-xl font-semibold leading-snug tracking-tight group-hover:text-neutral-700 transition-colors">
          {tour.name}
        </h3>
        
        <p className="mt-2 flex items-center gap-1.5 text-xs text-neutral-500 font-medium">
          <MapPin size={13} className="text-neutral-400 shrink-0" />
          <span className="line-clamp-1">{destinations}</span>
        </p>

        {tags.length > 0 && (
          <div className="mt-2.5 flex flex-wrap gap-1.5">
            {tags.slice(0, 3).map((t) => (
              <span key={t} className="rounded-md bg-neutral-100 px-2 py-0.5 text-[11px] font-semibold text-neutral-600">
                #{t}
              </span>
            ))}
          </div>
        )}

        <p className="mt-3 min-h-[44px] line-clamp-2 text-sm leading-6 text-neutral-500">
          {tour.description?.trim() || 'Xem chi tiết lịch trình và điều kiện đặt tour.'}
        </p>

        <div className="mt-5 flex flex-col items-start gap-3 sm:flex-row sm:items-center sm:justify-between">
          <p className="text-lg font-medium">{formatVnd(tour.basePrice)} / học sinh</p>
          <span className="inline-flex items-center gap-2 rounded-full border border-neutral-200 px-4 py-2.5 text-sm text-neutral-950 transition group-hover:border-neutral-900 group-hover:bg-neutral-950 group-hover:text-white">
            Xem chi tiết <ArrowRight size={15} />
          </span>
        </div>
      </Link>
    </motion.article>
  )
}

function PublicTourPackageListPage() {
  const heroRef = useRef(null)
  const latestLoadIdRef = useRef(0)
  const reduceMotion = useReducedMotion()
  const [searchParams, setSearchParams] = useSearchParams()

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

  const keyword = searchParams.get('q') || ''
  const gradeFilter = searchParams.get('grade') || ''
  const durationFilter = searchParams.get('duration') || ''
  const destinationFilter = searchParams.get('dest') || ''
  const tagFilter = searchParams.get('tag') || ''
  const maxPriceFilter = searchParams.get('maxPrice') || ''
  const currentPage = Math.max(1, Number(searchParams.get('page')) || 1)
  const pageSize = 6

  const updateParam = (key, val) => {
    setSearchParams((prev) => {
      const next = new URLSearchParams(prev)
      if (val) {
        next.set(key, val)
      } else {
        next.delete(key)
      }
      if (key !== 'page') {
        next.delete('page')
      }
      return next
    })
  }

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

  const loadPackages = useCallback(async ({ filters = activeFilters, isRetry = false } = {}) => {
    const loadId = latestLoadIdRef.current + 1
    latestLoadIdRef.current = loadId

    if (isRetry) setRetrying(true)
    else setLoading(true)
    setError(null)
    try {
      const data = await listPublicTourPackages(filters)
      if (loadId !== latestLoadIdRef.current) return
      const safeData = Array.isArray(data) ? data : []
      setPackages(safeData)
    } catch {
      if (loadId !== latestLoadIdRef.current) return
      setError('Không tải được danh sách gói tour. Vui lòng thử lại sau.')
      setPackages([])
    } finally {
      if (loadId === latestLoadIdRef.current) {
        setLoading(false)
        setRetrying(false)
      }
    }
  }, [activeFilters])

  useEffect(() => {
    const timer = window.setTimeout(() => {
      loadPackages({ filters: activeFilters })
    }, keyword.trim() ? 300 : 0)
    return () => window.clearTimeout(timer)
  }, [activeFilters, keyword, loadPackages])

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
    setSearchParams(new URLSearchParams())
  }

  const totalPages = Math.max(1, Math.ceil(packages.length / pageSize))
  const paginatedPackages = useMemo(() => {
    const start = (currentPage - 1) * pageSize
    return packages.slice(start, start + pageSize)
  }, [packages, currentPage, pageSize])

  const heroImageSrc = volcanoImage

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
                  onChange={(event) => updateParam('q', event.target.value)}
                />
              </div>
              <select className={fieldClass} disabled={loading} value={gradeFilter} onChange={(e) => updateParam('grade', e.target.value)}>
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
                onChange={(e) => updateParam('duration', e.target.value)}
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
                onChange={(e) => updateParam('dest', e.target.value)}
              >
                <option value="">Điểm đến</option>
                {destinationOptions.map((name) => (
                  <option key={name} value={name}>
                    {name}
                  </option>
                ))}
              </select>
              <select className={fieldClass} disabled={loading} value={tagFilter} onChange={(e) => updateParam('tag', e.target.value)}>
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
                onChange={(event) => updateParam('maxPrice', event.target.value)}
              />
            </div>

            {hasFilters && (
              <div className="mt-4 flex flex-wrap items-center gap-2 pt-2 border-t border-neutral-100">
                <span className="text-xs font-semibold text-neutral-400 uppercase tracking-wider">Đang lọc:</span>
                {keyword && (
                  <span className="inline-flex items-center gap-1.5 rounded-full bg-neutral-900 px-3 py-1 text-xs font-medium text-white shadow-sm">
                    &quot;{keyword}&quot;
                    <button type="button" onClick={() => updateParam('q', '')} className="hover:text-neutral-300">
                      <X size={12} />
                    </button>
                  </span>
                )}
                {gradeFilter && (
                  <span className="inline-flex items-center gap-1.5 rounded-full bg-neutral-900 px-3 py-1 text-xs font-medium text-white shadow-sm">
                    Khối {gradeFilter}
                    <button type="button" onClick={() => updateParam('grade', '')} className="hover:text-neutral-300">
                      <X size={12} />
                    </button>
                  </span>
                )}
                {durationFilter && (
                  <span className="inline-flex items-center gap-1.5 rounded-full bg-neutral-900 px-3 py-1 text-xs font-medium text-white shadow-sm">
                    {durationFilter} ngày
                    <button type="button" onClick={() => updateParam('duration', '')} className="hover:text-neutral-300">
                      <X size={12} />
                    </button>
                  </span>
                )}
                {destinationFilter && (
                  <span className="inline-flex items-center gap-1.5 rounded-full bg-neutral-900 px-3 py-1 text-xs font-medium text-white shadow-sm">
                    {destinationFilter}
                    <button type="button" onClick={() => updateParam('dest', '')} className="hover:text-neutral-300">
                      <X size={12} />
                    </button>
                  </span>
                )}
                {tagFilter && (
                  <span className="inline-flex items-center gap-1.5 rounded-full bg-neutral-950 px-3.5 py-1 text-xs font-semibold text-white shadow">
                    Thẻ: {tagFilter}
                    <button type="button" onClick={() => updateParam('tag', '')} className="hover:text-amber-300">
                      <X size={13} />
                    </button>
                  </span>
                )}
                {maxPriceFilter && (
                  <span className="inline-flex items-center gap-1.5 rounded-full bg-neutral-900 px-3 py-1 text-xs font-medium text-white shadow-sm">
                    &lt;= {formatVnd(Number(maxPriceFilter))}
                    <button type="button" onClick={() => updateParam('maxPrice', '')} className="hover:text-neutral-300">
                      <X size={12} />
                    </button>
                  </span>
                )}
              </div>
            )}
          </section>

          <section aria-busy={loading || retrying} aria-label="Danh sách gói tour" className="pt-10">
            {loading ? <LoadingState /> : null}
            {!loading && error ? (
              <ErrorState message={error} onRetry={() => loadPackages({ isRetry: true })} retrying={retrying} />
            ) : null}

            {!loading && !error && packages.length > 0 ? (
              <>
                <motion.div {...fadeUp} className="grid gap-8 sm:grid-cols-2 lg:grid-cols-3">
                  {paginatedPackages.map((tour) => (
                    <PackageCard key={tour.id} tour={tour} />
                  ))}
                </motion.div>
                <div className="mt-10 border-t border-neutral-100 pt-6">
                  <Pagination
                    currentPage={currentPage}
                    totalPages={totalPages}
                    onPageChange={(page) => updateParam('page', page > 1 ? String(page) : '')}
                    pageSize={pageSize}
                    totalItems={packages.length}
                  />
                </div>
              </>
            ) : null}

            {!loading && !error && packages.length === 0 ? (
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
