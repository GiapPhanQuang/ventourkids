import { ArrowUpRight, Compass } from 'lucide-react'
import { motion } from 'motion/react'
import type { ReactNode } from 'react'

const heroImage =
  'https://images.unsplash.com/photo-1505993597083-3bd19fb75e57?auto=format&fit=crop&w=2400&q=90'

const activeVolcanoImage =
  'https://images.unsplash.com/photo-1513597839793-5362a50bdb2c?auto=format&fit=crop&w=900&q=90'

const railImages = [
  'https://images.unsplash.com/photo-1687226014417-b22aaaa288e7?auto=format&fit=crop&w=700&q=90',
  'https://images.unsplash.com/photo-1500534314209-a25ddb2bd429?auto=format&fit=crop&w=700&q=90',
  'https://images.unsplash.com/photo-1505993597083-3bd19fb75e57?auto=format&fit=crop&w=700&q=90',
]

const avatarImages = [
  'https://images.unsplash.com/photo-1527631746610-bca00a040d60?auto=format&fit=crop&w=120&q=80',
  'https://images.unsplash.com/photo-1500648767791-00dcc994a43e?auto=format&fit=crop&w=120&q=80',
  'https://images.unsplash.com/photo-1494790108377-be9c29b29330?auto=format&fit=crop&w=120&q=80',
  'https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d?auto=format&fit=crop&w=120&q=80',
]

const navItems = ['Home', 'Packages', 'Gallery', 'How it works', 'Contact']

const fadeIn = {
  initial: { opacity: 0, y: 24 },
  animate: { opacity: 1, y: 0 },
  transition: { duration: 0.7, ease: 'easeOut' },
}

function HeroLogo() {
  return (
    <a className="flex items-center gap-3 text-white" href="#home" aria-label="VentourKids home">
      <span className="grid size-9 place-items-center rounded-full border-2 border-white">
        <Compass size={22} strokeWidth={2.5} />
      </span>
      <span className="text-[22px] font-semibold leading-none">VentourKids</span>
    </a>
  )
}

function HeroButton({ children, compact = false }: { children: ReactNode; compact?: boolean }) {
  return (
    <motion.a
      className={`inline-flex items-center rounded-full border border-white/45 bg-white/18 text-sm font-medium text-white shadow-[inset_0_1px_0_rgba(255,255,255,0.25)] backdrop-blur-md ${
        compact ? 'gap-2 py-1 pl-4 pr-1' : 'gap-3 py-2 pl-5 pr-2'
      }`}
      href="#packages"
      whileHover={{ scale: 1.04 }}
      whileTap={{ scale: 0.98 }}
    >
      {children}
      <span className="grid size-[30px] place-items-center rounded-full bg-white text-neutral-950">
        <ArrowUpRight size={17} strokeWidth={2.2} />
      </span>
    </motion.a>
  )
}

function BromoHero() {
  return (
    <motion.section
      {...fadeIn}
      className="relative min-h-[760px] overflow-hidden rounded-b-[24px] bg-neutral-950 text-white md:h-[761px]"
      id="home"
    >
      <img
        alt="Mount Bromo sunrise landscape"
        className="absolute inset-0 size-full object-cover object-center"
        src={heroImage}
      />
      <div className="absolute inset-0 bg-gradient-to-b from-black/10 via-black/16 to-black/8" />
      <div className="absolute inset-0 bg-[radial-gradient(circle_at_78%_5%,rgba(255,137,75,0.24),transparent_34%),linear-gradient(90deg,rgba(0,0,0,0.08),transparent_42%,rgba(0,0,0,0.06))]" />

      <header className="relative z-20 mx-auto flex w-full max-w-[888px] items-center justify-between px-5 pt-[28px] md:px-0">
        <HeroLogo />

        <nav className="hidden rounded-full border border-white/35 bg-white/18 p-1 text-[13px] shadow-[inset_0_1px_0_rgba(255,255,255,0.3)] backdrop-blur-md md:flex">
          {navItems.map((item, index) => (
            <a
              className={`rounded-full px-5 py-2.5 transition ${
                index === 0 ? 'bg-white !text-neutral-950' : 'text-white hover:bg-white/15'
              }`}
              href={`#${item.toLowerCase().replaceAll(' ', '-')}`}
              key={item}
            >
              {item}
            </a>
          ))}
        </nav>

        <HeroButton compact>Book now</HeroButton>
      </header>

      <div className="relative z-10 mx-auto mt-[68px] flex max-w-[820px] flex-col items-center px-5 text-center">
        <span className="rounded-full bg-white/18 px-5 py-2 text-sm font-medium shadow-[inset_0_1px_0_rgba(255,255,255,0.22)] backdrop-blur-md">
          East Java's Natural Wonder
        </span>
        <h1 className="mt-4 text-[clamp(42px,6.6vw,58px)] font-light leading-[1.08] tracking-normal">
          Unforgettable Mount Bromo
          <br />
          <span className="font-semibold">Sunrise Experience</span>
        </h1>
      </div>

      <motion.article
        className="absolute bottom-[56px] left-1/2 z-10 w-[278px] -translate-x-1/2 rounded-[18px] border border-white/25 bg-white/13 p-5 text-white shadow-[0_18px_50px_rgba(0,0,0,0.18)] backdrop-blur-md md:left-[12.15%] md:w-[276px] md:translate-x-0"
        whileHover={{ y: -8 }}
      >
        <div className="flex items-center gap-3">
          <div className="flex -space-x-2">
            {avatarImages.map((image) => (
              <img
                alt=""
                className="size-[28px] rounded-full border-2 border-white object-cover"
                key={image}
                src={image}
              />
            ))}
          </div>
          <span className="rounded-full bg-white/20 px-2 py-1 text-[11px]">50+</span>
          <span className="text-[13px] font-medium">People Joined</span>
        </div>
        <p className="mt-4 text-[13px] leading-5 text-white/90">
          Travel through volcanic landscapes, golden skies, and timeless beauty with expertly guided Mount Bromo tours.
        </p>
        <div className="mt-[18px]">
          <HeroButton compact>Book now</HeroButton>
        </div>
      </motion.article>

      <div className="absolute bottom-[56px] left-[45.65%] z-10 hidden items-end gap-3 lg:flex">
        <motion.article className="w-[240px]" whileHover={{ y: -8 }}>
          <img
            alt="Active volcano walk"
            className="h-[194px] w-full rounded-[28px] object-cover"
            src={activeVolcanoImage}
          />
          <h2 className="mt-4 text-[15px] font-medium">Active Volcano Walk</h2>
          <p className="mt-1.5 max-w-[232px] text-[10px] leading-4 text-white/75">
            Walk to the edge of Mount Bromo's active crater and experience its raw, powerful beauty up close.
          </p>
        </motion.article>

        {railImages.map((image) => (
          <motion.img
            alt=""
            className="h-[238px] w-[136px] rounded-[28px] object-cover"
            key={image}
            src={image}
            whileHover={{ y: -8 }}
          />
        ))}
      </div>
    </motion.section>
  )
}

export default BromoHero
