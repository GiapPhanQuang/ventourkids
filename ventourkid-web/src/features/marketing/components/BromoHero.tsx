import { ArrowUpRight, Compass } from 'lucide-react'
import { motion, useReducedMotion, useScroll, useSpring, useTransform } from 'motion/react'
import { useRef, type ReactNode } from 'react'

const heroVideo = '/videos/home-banner.mp4'

const activeVolcanoImage =
  'https://images.unsplash.com/photo-1513597839793-5362a50bdb2c?auto=format&fit=crop&w=900&q=90'

const railImages = [
  'https://images.unsplash.com/photo-1687226014417-b22aaaa288e7?auto=format&fit=crop&w=700&q=90',
  'https://images.unsplash.com/photo-1500534314209-a25ddb2bd429?auto=format&fit=crop&w=700&q=90',
  'https://images.unsplash.com/photo-1505993597083-3bd19fb75e57?auto=format&fit=crop&w=700&q=90',
]

const featureCards = [
  {
    description: "Walk to the edge of Mount Bromo's active crater and feel the volcanic landscape up close.",
    image: activeVolcanoImage,
    title: 'Active Volcano Walk',
  },
  {
    description: 'Cross the sand sea by jeep before the first light reaches the ridge.',
    image: railImages[0],
    title: 'Jeep Ridge Trail',
  },
  {
    description: 'Move through quiet highland paths, open valleys, and soft morning mist.',
    image: railImages[1],
    title: 'Misty Highlands',
  },
  {
    description: 'Watch the crater, cliffs, and sky turn gold from a calm sunrise lookout.',
    image: railImages[2],
    title: 'Sunrise Lookout',
  },
]

const navItems = ['Home', 'Packages', 'Gallery', 'How it works', 'Contact']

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
      className="flex items-center gap-3 text-white"
      href="#home"
      aria-label="VentourKids home"
      variants={riseMotion}
      whileHover={{ y: -2 }}
    >
      <span className="grid size-12 place-items-center rounded-full border-2 border-white sm:size-14">
        <Compass size={28} strokeWidth={2.5} />
      </span>
      <span className="text-[24px] font-semibold leading-none sm:text-[30px]">VentourKids</span>
    </motion.a>
  )
}

function HeroButton({
  children,
  compact = false,
  href = '/login',
}: {
  children: ReactNode
  compact?: boolean
  href?: string
}) {
  return (
    <motion.a
      className={`inline-flex items-center rounded-full border border-white/45 bg-white/18 text-sm font-medium text-white shadow-[inset_0_1px_0_rgba(255,255,255,0.25)] backdrop-blur-md ${
        compact ? 'gap-2 py-1.5 pl-5 pr-1.5 text-base' : 'gap-3 py-2.5 pl-6 pr-2 text-base'
      }`}
      href={href}
      whileHover={{ scale: 1.04 }}
      whileTap={{ scale: 0.98 }}
    >
      {children}
      <span className="grid size-9 place-items-center rounded-full bg-white text-neutral-950">
        <ArrowUpRight size={19} strokeWidth={2.2} />
      </span>
    </motion.a>
  )
}

function BromoHero() {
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
      className="relative h-[100svh] min-h-[560px] overflow-hidden rounded-b-[24px] bg-neutral-950 text-white sm:min-h-[680px] lg:min-h-[720px] lg:h-screen"
      id="home"
      initial="hidden"
      ref={heroRef}
      variants={heroMotion}
    >
      <motion.video
        aria-label="Mount Bromo travel banner"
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
        className="bromo-hero-frame relative z-20 flex w-full items-center justify-between pt-5 sm:pt-8"
        variants={riseMotion}
      >
        <HeroLogo />

        <motion.nav
          className="hidden rounded-full border border-white/35 bg-white/18 p-1.5 text-[16px] shadow-[inset_0_1px_0_rgba(255,255,255,0.3)] backdrop-blur-md md:flex"
          variants={riseMotion}
        >
          {navItems.map((item, index) => (
            <motion.a
              className={`rounded-full px-6 py-3 transition ${
                index === 0 ? 'bg-white !text-neutral-950' : 'text-white hover:bg-white/15'
              }`}
              href={`#${item.toLowerCase().replaceAll(' ', '-')}`}
              key={item}
              whileHover={{ y: -2 }}
              whileTap={{ scale: 0.97 }}
            >
              {item}
            </motion.a>
          ))}
        </motion.nav>

        <motion.div className="hidden sm:block" variants={riseMotion}>
          <HeroButton compact>Book now</HeroButton>
        </motion.div>
      </motion.header>

      <motion.div
        className="relative z-10 mx-auto mt-[clamp(42px,8svh,86px)] flex max-w-[1100px] flex-col items-center px-5 text-center"
        style={reduceMotion ? undefined : { opacity: contentOpacity, y: contentY }}
        variants={riseMotion}
      >
        <motion.span
          className="rounded-full bg-white/18 px-7 py-3 text-lg font-medium shadow-[inset_0_1px_0_rgba(255,255,255,0.22)] backdrop-blur-md sm:text-xl"
          variants={softScaleMotion}
        >
          East Java's Natural Wonder
        </motion.span>
        <motion.h1
          className="mt-6 max-w-full text-[clamp(40px,10vw,52px)] font-light leading-[1.02] tracking-normal sm:text-[clamp(62px,7.4vw,96px)]"
          variants={riseMotion}
        >
          Unforgettable
          <br className="sm:hidden" /> Mount Bromo
          <br />
          <span className="font-semibold">
            Sunrise
            <br className="sm:hidden" /> Experience
          </span>
        </motion.h1>
      </motion.div>

      <motion.article
        className="bromo-hero-left absolute bottom-5 z-10 w-[calc(100%-3rem)] max-w-[340px] -translate-x-1/2 rounded-[28px] border border-white/25 bg-white/14 p-6 text-white shadow-[0_22px_62px_rgba(0,0,0,0.22)] backdrop-blur-md sm:bottom-8 sm:max-w-[380px] md:w-[380px] md:translate-x-0 lg:bottom-8 xl:bottom-[56px]"
        variants={softScaleMotion}
        whileHover={{ y: -10, scale: 1.02 }}
      >
        <div className="flex items-center gap-4">
          <div className="flex -space-x-2">
            {['01', '02', '03', '04'].map((item) => (
              <span
                className="grid size-11 place-items-center rounded-full border-2 border-white bg-white/18 text-[11px] font-semibold text-white"
                key={item}
              >
                {item}
              </span>
            ))}
          </div>
          <span className="rounded-full bg-white/20 px-3 py-1 text-sm">50+</span>
          <span className="text-lg font-medium">People Joined</span>
        </div>
        <p className="mt-5 text-base leading-7 text-white/90">
          Travel through volcanic landscapes, golden skies, and timeless beauty with expertly guided Mount Bromo tours.
        </p>
        <div className="mt-6">
          <HeroButton compact>Book now</HeroButton>
        </div>
      </motion.article>

      <motion.div
        className="bromo-hero-right absolute bottom-6 z-10 hidden items-end gap-3.5 xl:flex xl:bottom-8"
        variants={riseMotion}
      >
        {featureCards.map((card) => (
          <motion.article
            className="group relative z-0 w-[160px] shrink-0 origin-bottom overflow-visible hover:z-30"
            key={card.title}
            variants={softScaleMotion}
            whileHover={{ y: -22, scale: 1.2 }}
            transition={{ type: 'spring', stiffness: 250, damping: 18 }}
          >
            <div className="overflow-hidden rounded-[30px] shadow-[0_24px_55px_rgba(0,0,0,0.28)]">
              <img
                alt={card.title}
                className="h-[252px] w-full object-cover transition-transform duration-500 group-hover:scale-110"
                src={card.image}
              />
            </div>
            <div className="mt-4 min-h-[118px] translate-y-4 rounded-[24px] border border-white/25 bg-black/38 p-4 text-white opacity-0 shadow-[0_18px_44px_rgba(0,0,0,0.28)] backdrop-blur-md transition-all duration-300 group-hover:translate-y-0 group-hover:opacity-100">
              <h2 className="text-sm font-semibold leading-tight">{card.title}</h2>
              <p className="mt-2 text-[11px] leading-5 text-white/78">{card.description}</p>
            </div>
          </motion.article>
        ))}
      </motion.div>
    </motion.section>
  )
}

export default BromoHero
