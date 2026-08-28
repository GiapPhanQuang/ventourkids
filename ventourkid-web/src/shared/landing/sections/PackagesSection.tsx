import { ArrowRight, MapPin } from 'lucide-react'
import { motion, useReducedMotion, useScroll, useSpring, useTransform } from 'motion/react'
import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'

import { listPublicTourPackages } from '../../../features/tourpackage/api/publicTourPackageApi'
import { formatVnd } from '../../../features/tourpackage/constants'
import SectionLabel from '../components/SectionLabel'
import { fadeUp, volcanoImage } from '../data/landingData'

const imageSpring = {
  damping: 32,
  mass: 0.28,
  stiffness: 100,
}

const PREVIEW_LIMIT = 4

type PublicPackageCard = {
  id: string
  name: string
  description?: string | null
  basePrice?: number | string | null
  durationDays?: number | null
  targetGrade?: string | null
  destinationNames?: string[]
  images?: Array<{ url?: string; caption?: string; isCover?: boolean }>
}

function coverUrl(pkg: PublicPackageCard) {
  const cover = (pkg.images ?? []).find((image) => image.isCover) || pkg.images?.[0]
  return cover?.url || null
}

function PackagesSection() {
  const sectionRef = useRef<HTMLElement>(null)
  const reduceMotion = useReducedMotion()
  const { scrollYProgress } = useScroll({
    target: sectionRef,
    offset: ['start end', 'end start'],
  })
  const smoothProgress = useSpring(scrollYProgress, imageSpring)
  const imageY = useTransform(smoothProgress, [0, 1], [-42, 42])
  const imageScale = useTransform(smoothProgress, [0, 1], [1.08, 1.02])

  const [packages, setPackages] = useState<PublicPackageCard[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    listPublicTourPackages()
      .then((data) => {
        if (!active) return
        const rows = Array.isArray(data) ? data : []
        setPackages(rows.slice(0, PREVIEW_LIMIT))
      })
      .catch(() => {
        if (active) setError('Không tải được gói tour. Vui lòng thử lại sau.')
      })
      .finally(() => {
        if (active) setLoading(false)
      })
    return () => {
      active = false
    }
  }, [])

  const featuredImage = coverUrl(packages[0] ?? { id: '', name: '' }) || volcanoImage
  const featuredTitle = packages[0]?.name || 'Khám phá hành trình trải nghiệm cho học sinh'

  return (
    <motion.section
      {...fadeUp}
      className="flex items-center py-16 md:min-h-screen md:py-20 lg:py-24"
      id="packages"
      ref={sectionRef}
    >
      <div className="mx-auto w-full max-w-[1120px] px-5">
        <SectionLabel>Gói tour</SectionLabel>
        <div className="mx-auto max-w-[980px] text-center">
          <h2 className="text-4xl font-medium leading-tight tracking-normal text-neutral-950 sm:text-5xl md:text-6xl lg:text-[86px] lg:leading-none">
            Gói trải nghiệm <span className="text-neutral-500">đã công bố</span>
            <br />
            dành cho nhà trường
          </h2>
          <p className="mx-auto mt-5 max-w-[720px] text-base leading-7 text-neutral-500 sm:mt-6 sm:text-lg sm:leading-8">
            Chọn gói phù hợp khối lớp và thời lượng — xem chi tiết lịch trình rồi gửi yêu cầu đặt tour trực tiếp.
          </p>
        </div>

        {loading ? (
          <p className="mt-12 text-center text-sm text-neutral-500">Đang tải gói tour...</p>
        ) : null}
        {error ? <p className="mt-12 text-center text-sm text-red-500">{error}</p> : null}

        {!loading && !error && packages.length === 0 ? (
          <p className="mt-12 text-center text-sm text-neutral-500">
            Chưa có gói tour công bố. Quay lại sau hoặc xem trang danh sách.
          </p>
        ) : null}

        {!loading && !error && packages.length > 0 ? (
          <div className="mt-10 grid items-stretch gap-6 sm:mt-12 md:grid-cols-2 lg:grid-cols-[1.35fr_1fr_1fr]">
            <motion.article
              className="relative min-h-[340px] overflow-hidden rounded-[18px] sm:min-h-[420px] sm:rounded-[22px] md:col-span-2 lg:col-span-1 lg:row-span-2 lg:min-h-[560px]"
              whileHover={{ y: -8 }}
            >
              <Link className="absolute inset-0 block" to={`/tour-packages/${packages[0].id}`}>
                <motion.img
                  alt={packages[0].name}
                  className="absolute inset-0 size-full object-cover"
                  src={featuredImage}
                  style={reduceMotion ? undefined : { scale: imageScale, y: imageY }}
                />
                <div className="absolute inset-0 bg-gradient-to-t from-black/55 via-transparent to-transparent" />
                <h3 className="absolute bottom-6 left-5 right-5 max-w-[360px] text-3xl font-light leading-tight text-white sm:bottom-10 sm:left-8 sm:right-auto sm:text-[46px]">
                  {featuredTitle}
                </h3>
              </Link>
            </motion.article>

            {packages.map((pkg) => {
              const image = coverUrl(pkg)
              const destinations =
                (pkg.destinationNames ?? []).length > 0
                  ? pkg.destinationNames!.join(', ')
                  : 'Đang cập nhật điểm đến'
              const meta = [
                pkg.durationDays ? `${pkg.durationDays} ngày` : null,
                pkg.targetGrade || null,
              ]
                .filter(Boolean)
                .join(' · ')

              return (
                <motion.article className="group flex h-full flex-col" key={pkg.id} whileHover={{ y: -8 }}>
                  {image ? (
                    <img
                      alt={pkg.name}
                      className="h-[200px] w-full shrink-0 rounded-[16px] object-cover sm:h-[220px]"
                      src={image}
                    />
                  ) : (
                    <div
                      aria-hidden
                      className="flex h-[200px] w-full shrink-0 items-center justify-center rounded-[16px] bg-gradient-to-br from-neutral-100 to-neutral-200 sm:h-[220px]"
                    >
                      <MapPin size={28} className="text-neutral-400" />
                    </div>
                  )}
                  <h3 className="mt-4 line-clamp-2 min-h-[3.25rem] text-xl font-semibold">{pkg.name}</h3>
                  <p className="mt-2 flex min-h-5 items-center gap-1.5 text-xs text-neutral-400">
                    <MapPin size={12} className="shrink-0" />
                    <span className="line-clamp-1">{destinations}</span>
                  </p>
                  <p className="mt-3 flex-1 line-clamp-2 text-sm leading-6 text-neutral-500">
                    {pkg.description?.trim() || meta || 'Xem chi tiết lịch trình và điều kiện đặt tour.'}
                  </p>
                  <div className="mt-5 flex shrink-0 flex-col items-start gap-4 sm:flex-row sm:items-center sm:justify-between">
                    <p className="text-lg font-medium sm:text-xl">{formatVnd(pkg.basePrice)} / học sinh</p>
                    <motion.div whileHover={{ scale: 1.04 }} whileTap={{ scale: 0.98 }}>
                      <Link
                        aria-label={`Xem chi tiết ${pkg.name}`}
                        className="inline-flex shrink-0 items-center gap-3 rounded-full border border-neutral-200 px-5 py-3 text-sm !text-neutral-950 hover:bg-neutral-50"
                        to={`/tour-packages/${pkg.id}`}
                      >
                        Xem chi tiết <ArrowRight size={16} />
                      </Link>
                    </motion.div>
                  </div>
                </motion.article>
              )
            })}
          </div>
        ) : null}

        <div className="mt-10 flex justify-center">
          <motion.div whileHover={{ scale: 1.04 }} whileTap={{ scale: 0.98 }}>
            <Link
              className="inline-flex items-center gap-3 rounded-full bg-neutral-950 px-6 py-3 text-sm font-medium !text-white hover:bg-neutral-800"
              to="/tour-packages"
            >
              Xem tất cả gói tour <ArrowRight size={16} className="!text-white" />
            </Link>
          </motion.div>
        </div>
      </div>
    </motion.section>
  )
}

export default PackagesSection
