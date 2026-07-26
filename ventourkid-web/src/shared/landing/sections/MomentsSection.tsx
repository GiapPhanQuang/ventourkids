import { ArrowLeft, ArrowRight, ArrowUpRight } from 'lucide-react'
import { motion, useReducedMotion, useScroll, useSpring, useTransform } from 'motion/react'
import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'

import { listPublicTourPackages } from '../../../features/tourpackage/api/publicTourPackageApi'
import SectionLabel from '../components/SectionLabel'
import { fadeUp, momentsFallback, type MomentCard } from '../data/landingData'

const rowSpring = {
  damping: 30,
  mass: 0.28,
  stiffness: 95,
}

const GALLERY_LIMIT = 8

type PublicPackageCard = {
  id: string
  name: string
  description?: string | null
  destinationNames?: string[]
  images?: Array<{ url?: string; caption?: string; isCover?: boolean }>
}

function coverUrl(pkg: PublicPackageCard) {
  const cover = (pkg.images ?? []).find((image) => image.isCover) || pkg.images?.[0]
  return cover?.url || null
}

function toMomentCards(packages: PublicPackageCard[]): MomentCard[] {
  return packages
    .map((pkg, index) => {
      const image = coverUrl(pkg)
      if (!image) return null
      const destinations = (pkg.destinationNames ?? []).filter(Boolean).join(', ')
      return {
        title: pkg.name,
        description: destinations || pkg.description?.trim() || 'Xem chi tiết lịch trình tour.',
        image,
        wide: index % 4 === 3,
        href: `/tour-packages/${pkg.id}`,
      } satisfies MomentCard
    })
    .filter((item): item is MomentCard => item != null)
    .slice(0, GALLERY_LIMIT)
}

function MomentsSection() {
  const sectionRef = useRef<HTMLElement>(null)
  const galleryRef = useRef<HTMLDivElement>(null)
  const reduceMotion = useReducedMotion()
  const { scrollYProgress } = useScroll({
    target: sectionRef,
    offset: ['start end', 'end start'],
  })
  const smoothProgress = useSpring(scrollYProgress, rowSpring)
  const rowX = useTransform(smoothProgress, [0, 1], [42, -88])

  const [items, setItems] = useState<MomentCard[]>(momentsFallback)
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    let active = true
    listPublicTourPackages()
      .then((data) => {
        if (!active) return
        const cards = toMomentCards(Array.isArray(data) ? data : [])
        if (cards.length > 0) setItems(cards)
      })
      .catch(() => {
        /* keep fallback moments */
      })
      .finally(() => {
        if (active) setLoading(false)
      })
    return () => {
      active = false
    }
  }, [])

  const scrollGallery = (direction: -1 | 1) => {
    const gallery = galleryRef.current
    if (!gallery) return
    gallery.scrollBy({
      behavior: reduceMotion ? 'auto' : 'smooth',
      left: direction * Math.min(gallery.clientWidth * 0.78, 560),
    })
  }

  return (
    <motion.section
      {...fadeUp}
      className="flex flex-col justify-center overflow-hidden py-16 md:min-h-screen md:py-20 lg:py-24"
      id="gallery"
      ref={sectionRef}
    >
      <div>
        <SectionLabel>Khoảnh khắc</SectionLabel>
        <div className="mx-auto max-w-[940px] px-5 text-center">
          <h2 className="text-4xl font-medium leading-tight tracking-normal text-neutral-950 sm:text-5xl md:text-6xl lg:text-[86px] lg:leading-none">
            Hành trình <span className="text-neutral-500">đáng nhớ</span> từ các gói tour
          </h2>
          <p className="mx-auto mt-5 max-w-[680px] text-base leading-7 text-neutral-500 sm:mt-6 sm:text-lg sm:leading-8">
            Ảnh cover từ các gói đã công bố — mở chi tiết để xem lịch trình và gửi yêu cầu đặt tour.
          </p>
        </div>

        {loading ? (
          <p className="mt-10 text-center text-sm text-neutral-500">Đang tải khoảnh khắc...</p>
        ) : null}

        <div className="landing-gallery-scroll mt-10 overflow-x-auto px-4 pb-3 sm:mt-16" ref={galleryRef}>
          <motion.div
            className="flex min-w-max items-end justify-start gap-4 lg:justify-center"
            style={reduceMotion ? undefined : { x: rowX }}
          >
            {items.map((moment, index) => {
              const body = (
                <>
                  <img
                    alt={moment.title}
                    className={`${index % 2 === 0 ? 'h-[280px] sm:h-[350px]' : 'h-[240px] sm:h-[290px]'} w-full object-cover`}
                    src={moment.image}
                  />
                  {moment.wide ? (
                    <div className="relative p-4 pr-14">
                      <h3 className="line-clamp-2 text-base font-medium">{moment.title}</h3>
                      <p className="mt-2 line-clamp-2 text-sm leading-6 text-neutral-500">{moment.description}</p>
                      <span className="absolute right-4 top-5 grid size-9 place-items-center rounded-full border border-neutral-200">
                        <ArrowUpRight size={15} />
                      </span>
                    </div>
                  ) : null}
                </>
              )

              return (
                <motion.article
                  className={`${moment.wide ? 'w-[280px] sm:w-[310px]' : 'w-[240px] sm:w-[270px]'} overflow-hidden rounded-[18px] bg-white shadow-sm`}
                  key={`${moment.title}-${index}`}
                  whileHover={{ y: -8 }}
                >
                  {moment.href ? (
                    <Link className="block !text-inherit" to={moment.href} aria-label={moment.title}>
                      {body}
                    </Link>
                  ) : (
                    body
                  )}
                </motion.article>
              )
            })}
          </motion.div>
        </div>
        <div className="mx-auto mt-8 flex max-w-[560px] items-center justify-center gap-4 px-5 sm:mt-10 sm:gap-8">
          <motion.button
            aria-label="Cuộn gallery sang trái"
            className="grid size-11 shrink-0 place-items-center rounded-full border border-neutral-200 sm:size-12"
            onClick={() => scrollGallery(-1)}
            whileHover={{ scale: 1.05 }}
            whileTap={{ scale: 0.96 }}
          >
            <ArrowLeft size={18} />
          </motion.button>
          <div className="h-1 w-full max-w-[400px] rounded-full bg-neutral-100">
            <div className="h-1 w-[40%] rounded-full bg-neutral-950" />
          </div>
          <motion.button
            aria-label="Cuộn gallery sang phải"
            className="grid size-11 shrink-0 place-items-center rounded-full border border-neutral-200 sm:size-12"
            onClick={() => scrollGallery(1)}
            whileHover={{ scale: 1.05 }}
            whileTap={{ scale: 0.96 }}
          >
            <ArrowRight size={18} />
          </motion.button>
        </div>
      </div>
    </motion.section>
  )
}

export default MomentsSection
