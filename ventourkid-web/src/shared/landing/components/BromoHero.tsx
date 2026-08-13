import { ArrowUpRight } from 'lucide-react'
import { motion, useReducedMotion, useScroll, useSpring, useTransform } from 'motion/react'
import { useRef, type ReactNode } from 'react'
import { Link } from 'react-router-dom'

import { useAuthStore } from '../../../features/auth/store/authStore'
import { BRAND_MARK_SRC } from '../../branding/brandAssets'
import LanguageSwitcher from '../../i18n/LanguageSwitcher'

const heroVideo = '/videos/home-banner.mp4'

const heritageImage =
  'https://images.unsplash.com/photo-1528127269322-539801943592?auto=format&fit=crop&w=900&q=90'

const railImages = [
  'https://images.unsplash.com/photo-1578662996442-48f60103fc96?auto=format&fit=crop&w=700&q=90',
  'https://images.unsplash.com/photo-1441974231531-c6227db76b6e?auto=format&fit=crop&w=700&q=90',
  'https://images.unsplash.com/photo-1578749556568-bc2c40e68b61?auto=format&fit=crop&w=700&q=90',
]

const featureCards = [
  {
    description: 'Khám phá làng cổ, di tích và câu chuyện văn hóa gần gũi với chương trình học.',
    image: heritageImage,
    title: 'Di sản & lịch sử',
  },
  {
    description: 'Hoạt động bảo tàng, STEM và trải nghiệm thực hành giúp các em học qua làm.',
    image: railImages[0],
    title: 'STEM & bảo tàng',
  },
  {
    description: 'Tour ngoài trời gắn kết lớp, rèn kỹ năng sống và tinh thần đồng đội.',
    image: railImages[1],
    title: 'Ngoài trời an toàn',
  },
  {
    description: 'Tham quan làng nghề, tìm hiểu quy trình thủ công và giá trị lao động.',
    image: railImages[2],
    title: 'Làng nghề truyền thống',
  },
]

const navItems = [
  { label: 'Trang chủ', href: '#home' },
  { label: 'Gói tour', href: '/tour-packages' },
  { label: 'Tin tức', href: '/blog' },
  { label: 'Ứng dụng', href: '#mobile-app' },
  { label: 'Liên hệ', href: '/contact' },
]

const heroMotion = {
  hidden: { opacity: 0 },
  show: {
    opacity: 1,
    transition: {
      duration: 0.45,
      ease: 'easeOut',
      staggerChildren: 0.12,
    },
  },
}

const videoMotion = {
  hidden: { opacity: 0, scale: 1.05 },
  show: {
    opacity: 1,
    scale: 1,
    transition: { duration: 1.1, ease: 'easeOut' },
  },
}

const riseMotion = {
  hidden: { opacity: 0, y: 28 },
  show: {
    opacity: 1,
    y: 0,
    transition: { duration: 0.7, ease: 'easeOut' },
  },
}

const softScaleMotion = {
  hidden: { opacity: 0, y: 20, scale: 0.96 },
  show: {
    opacity: 1,
    y: 0,
    scale: 1,
    transition: { duration: 0.65, ease: 'easeOut' },
  },
}

const scrollSpring = {
  damping: 30,
  mass: 0.25,
  stiffness: 110,
}

function HeroLogo() {
  return (
    <motion.a
      className="flex items-center gap-3 !text-white"
      href="#home"
      aria-label="VentourKids trang chủ"
      variants={riseMotion}
      whileHover={{ y: -2 }}
    >
      <img
        className="size-10 rounded-full border-2 border-white object-contain sm:size-14"
        src={BRAND_MARK_SRC}
        alt=""
        aria-hidden="true"
      />
      <span className="text-xl font-semibold leading-none sm:text-[30px]">VentourKids</span>
    </motion.a>
  )
}

function HeroButton({
  children,
  compact = false,
  href = '/tour-packages',
}: {
  children: ReactNode
  compact?: boolean
  href?: string
}) {
  return (
    <motion.a
      className={`inline-flex min-h-11 items-center rounded-full border border-white/45 bg-white/18 font-medium !text-white shadow-[inset_0_1px_0_rgba(255,255,255,0.25)] backdrop-blur-md ${
        compact ? 'gap-2 py-1.5 pl-4 pr-1.5 text-sm sm:pl-5 sm:text-base' : 'gap-3 py-2.5 pl-5 pr-2 text-sm sm:pl-6 sm:text-base'
      }`}
      href={href}
      whileHover={{ scale: 1.04 }}
      whileTap={{ scale: 0.98 }}
    >
      {children}
      <span className="grid size-8 shrink-0 place-items-center rounded-full bg-white text-neutral-950 sm:size-9">
        <ArrowUpRight className="size-4 sm:size-[19px]" strokeWidth={2.2} />
      </span>
    </motion.a>
  )
}

function BromoHero() {
  const isAuthenticated = useAuthStore((state) => state.isAuthenticated)
  const ctaLabel = isAuthenticated ? 'Vào dashboard' : 'Đăng nhập'
  const ctaHref = isAuthenticated ? '/dashboard' : '/login'
  const heroRef = useRef<HTMLElement>(null)
  const reduceMotion = useReducedMotion()
  const { scrollYProgress } = useScroll({
    target: heroRef,
    offset: ['start start', 'end start'],
  })
  const smoothProgress = useSpring(scrollYProgress, scrollSpring)
  const mediaY = useTransform(smoothProgress, [0, 1], [0, 128])
  const mediaScale = useTransform(smoothProgress, [0, 1], [1, 1.08])
  const contentY = useTransform(smoothProgress, [0, 1], [0, -54])
  const contentOpacity = useTransform(smoothProgress, [0, 0.92], [1, 0.58])

  return (
    <motion.section
      animate="show"
      className="relative min-h-[760px] overflow-hidden rounded-b-[18px] bg-neutral-950 text-white sm:h-[100svh] sm:min-h-[680px] sm:rounded-b-[24px] lg:h-screen lg:min-h-[720px]"
      id="home"
      initial="hidden"
      ref={heroRef}
      variants={heroMotion}
    >
      <motion.video
        aria-label="Video banner tour trải nghiệm học sinh VentourKids"
        autoPlay
        className="absolute inset-0 size-full object-cover object-center"
        loop
        muted
        playsInline
        preload="auto"
        style={reduceMotion ? undefined : { scale: mediaScale, y: mediaY }}
        variants={videoMotion}
      >
        <source src={heroVideo} type="video/mp4" />
      </motion.video>
      <motion.div className="absolute inset-0 bg-gradient-to-b from-black/18 via-black/14 to-black/26" variants={videoMotion} />
      <motion.div
        className="absolute inset-0 bg-[radial-gradient(circle_at_50%_22%,rgba(255,255,255,0.2),transparent_30%),radial-gradient(circle_at_78%_5%,rgba(255,137,75,0.26),transparent_34%),linear-gradient(90deg,rgba(0,0,0,0.16),transparent_42%,rgba(0,0,0,0.12))]"
        variants={videoMotion}
      />

      <motion.header
        className="bromo-hero-frame relative z-20 flex w-full items-center justify-between pt-4 sm:pt-8"
        variants={riseMotion}
      >
        <HeroLogo />

        <motion.nav
          className="hidden rounded-full border border-white/35 bg-white/18 p-1.5 text-sm shadow-[inset_0_1px_0_rgba(255,255,255,0.3)] backdrop-blur-md md:flex lg:text-base"
          variants={riseMotion}
        >
          {navItems.map((item, index) => (
            <motion.a
              className={`rounded-full px-4 py-2.5 transition lg:px-6 lg:py-3 ${
                index === 0 ? 'bg-white !text-neutral-950' : '!text-white hover:bg-white/15'
              }`}
              href={item.href}
              key={item.label}
              whileHover={{ y: -2 }}
              whileTap={{ scale: 0.97 }}
            >
              {item.label}
            </motion.a>
          ))}
        </motion.nav>

        <motion.div className="flex items-center gap-2" variants={riseMotion}>
          <LanguageSwitcher variant="hero" />
          <div className="hidden sm:block">
            <Link
              to={ctaHref}
              className="inline-flex min-h-11 items-center gap-2 rounded-full border border-white/45 bg-white/18 py-1.5 pl-4 pr-1.5 text-sm font-medium !text-white shadow-[inset_0_1px_0_rgba(255,255,255,0.25)] backdrop-blur-md sm:pl-5 sm:text-base"
            >
              {ctaLabel}
              <span className="grid size-8 shrink-0 place-items-center rounded-full bg-white text-neutral-950 sm:size-9">
                <ArrowUpRight className="size-4 sm:size-[19px]" strokeWidth={2.2} />
              </span>
            </Link>
          </div>
        </motion.div>
      </motion.header>

      <motion.div
        className="relative z-10 mx-auto mt-12 flex max-w-[1100px] flex-col items-center px-5 text-center sm:mt-16 lg:mt-20"
        style={reduceMotion ? undefined : { opacity: contentOpacity, y: contentY }}
        variants={riseMotion}
      >
        <motion.span
          className="rounded-full bg-white/18 px-5 py-2.5 text-sm font-medium shadow-[inset_0_1px_0_rgba(255,255,255,0.22)] backdrop-blur-md sm:px-7 sm:py-3 sm:text-xl"
          variants={softScaleMotion}
        >
          Tour trải nghiệm cho học sinh
        </motion.span>
        <motion.h1
          className="mt-5 max-w-full text-[42px] font-light leading-[1.04] tracking-normal sm:mt-6 sm:text-[64px] md:text-[76px] lg:text-[84px] xl:text-[88px]"
          variants={riseMotion}
        >
          Hành trình
          <br className="sm:hidden" /> học qua trải nghiệm
          <br />
          <span className="font-semibold">
            an toàn
            <br className="sm:hidden" /> & ý nghĩa
          </span>
        </motion.h1>
      </motion.div>

      <motion.article
        className="bromo-hero-left absolute bottom-4 left-0 right-0 z-10 mx-auto w-[calc(100%-2rem)] max-w-[280px] rounded-[18px] border border-white/25 bg-white/14 p-3 text-white shadow-[0_22px_62px_rgba(0,0,0,0.22)] backdrop-blur-md sm:bottom-7 sm:max-w-[320px] sm:rounded-[22px] sm:p-4 md:left-[var(--bromo-hero-edge)] md:right-auto md:mx-0 md:w-[320px] lg:bottom-8 xl:bottom-10 xl:max-w-[340px] xl:p-5"
        variants={softScaleMotion}
        whileHover={{ y: -8, scale: 1.015 }}
      >
        <div className="flex flex-wrap items-center gap-2.5 sm:gap-3">
          <div className="flex -space-x-2">
            {['01', '02', '03', '04'].map((item) => (
              <span
                className="grid size-7 place-items-center rounded-full border-2 border-white bg-white/18 text-[9px] font-semibold text-white sm:size-9 sm:text-[10px] xl:size-10"
                key={item}
              >
                {item}
              </span>
            ))}
          </div>
          <span className="rounded-full bg-white/20 px-2.5 py-1 text-[11px] sm:text-xs">50+</span>
          <span className="basis-full text-xs font-medium sm:basis-auto sm:text-sm xl:text-base">Trường đã đồng hành</span>
        </div>
        <p className="mt-3 text-xs leading-5 text-white/90 sm:mt-4 sm:text-sm sm:leading-6 xl:text-[15px]">
          Gói tour công bố sẵn, lịch trình rõ ràng — nhà trường chọn gói và gửi yêu cầu đặt chỉ trong vài bước.
        </p>
        <div className="mt-4 sm:mt-5">
          <HeroButton compact>Xem gói tour</HeroButton>
        </div>
      </motion.article>

      <motion.div
        className="bromo-hero-right absolute bottom-8 z-10 hidden items-end gap-2.5 2xl:gap-3.5"
        variants={riseMotion}
      >
        {featureCards.map((card) => (
          <motion.article
            className="group relative z-0 w-[108px] shrink-0 origin-bottom overflow-visible hover:z-30 2xl:w-[136px]"
            key={card.title}
            variants={softScaleMotion}
            whileHover={{ y: -14, scale: 1.08 }}
            transition={{ type: 'spring', stiffness: 250, damping: 18 }}
          >
            <div className="overflow-hidden rounded-[20px] shadow-[0_24px_55px_rgba(0,0,0,0.28)] 2xl:rounded-[26px]">
              <img
                alt={card.title}
                className="h-[170px] w-full object-cover transition-transform duration-500 group-hover:scale-110 2xl:h-[220px]"
                src={card.image}
              />
            </div>
            <div className="mt-3 min-h-[96px] translate-y-3 rounded-[18px] border border-white/25 bg-black/38 p-3 text-white opacity-0 shadow-[0_18px_44px_rgba(0,0,0,0.28)] backdrop-blur-md transition-all duration-300 group-hover:translate-y-0 group-hover:opacity-100 2xl:min-h-[112px] 2xl:rounded-[22px] 2xl:p-3.5">
              <h2 className="text-xs font-semibold leading-tight 2xl:text-sm">{card.title}</h2>
              <p className="mt-1.5 text-[10px] leading-4 text-white/78 2xl:text-[11px] 2xl:leading-5">{card.description}</p>
            </div>
          </motion.article>
        ))}
      </motion.div>
    </motion.section>
  )
}

export default BromoHero
