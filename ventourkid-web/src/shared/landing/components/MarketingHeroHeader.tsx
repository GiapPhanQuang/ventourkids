import { ArrowUpRight, Compass } from 'lucide-react'
import { Link } from 'react-router-dom'

import { useAuthStore } from '../../../features/auth/store/authStore'
import LanguageSwitcher from '../../i18n/LanguageSwitcher'

const DEFAULT_NAV = [
  { label: 'Trang chủ', href: '/home' },
  { label: 'Gói tour', href: '/tour-packages' },
  { label: 'Tin tức', href: '/home#blog' },
  { label: 'Liên hệ', href: '/contact' },
] as const

type NavKey = (typeof DEFAULT_NAV)[number]['href']

/**
 * Shared public hero header — same chrome as /home BromoHero overlay
 * (glass pill nav, white logo, language switcher).
 */
function MarketingHeroHeader({
  activeHref,
  ctaLabel = 'Đăng nhập',
  ctaHref = '/login',
}: {
  activeHref: NavKey | string
  ctaLabel?: string
  ctaHref?: string
}) {
  const isAuthenticated = useAuthStore((state) => state.isAuthenticated)
  const resolvedCtaLabel = isAuthenticated ? 'Vào dashboard' : ctaLabel
  const resolvedCtaHref = isAuthenticated ? '/dashboard' : ctaHref

  return (
    <header className="bromo-hero-frame relative z-20 flex w-full items-center justify-between pt-4 sm:pt-8">
      <Link className="flex items-center gap-3 !text-white" to="/home" aria-label="VentourKids trang chủ">
        <span className="grid size-10 place-items-center rounded-full border-2 border-white sm:size-12">
          <Compass className="size-5 sm:size-6" strokeWidth={2.5} />
        </span>
        <span className="text-xl font-semibold leading-none sm:text-[26px]">VentourKids</span>
      </Link>

      <nav
        aria-label="Điều hướng"
        className="hidden rounded-full border border-white/35 bg-white/18 p-1.5 text-sm shadow-[inset_0_1px_0_rgba(255,255,255,0.3)] backdrop-blur-md md:flex lg:text-base"
      >
        {DEFAULT_NAV.map((item) => {
          const active = item.href === activeHref
          return (
            <Link
              key={item.label}
              to={item.href}
              className={`rounded-full px-4 py-2.5 transition lg:px-6 lg:py-3 ${
                active ? 'bg-white !text-neutral-950' : '!text-white hover:bg-white/15'
              }`}
            >
              {item.label}
            </Link>
          )
        })}
      </nav>

      <div className="flex items-center gap-2">
        <LanguageSwitcher variant="hero" />
        <Link
          to={resolvedCtaHref}
          className="hidden min-h-11 items-center gap-2 rounded-full border border-white/45 bg-white/18 py-1.5 pl-4 pr-1.5 text-sm font-medium !text-white shadow-[inset_0_1px_0_rgba(255,255,255,0.25)] backdrop-blur-md sm:inline-flex sm:pl-5"
        >
          {resolvedCtaLabel}
          <span className="grid size-8 place-items-center rounded-full bg-white text-neutral-950">
            <ArrowUpRight className="size-4" strokeWidth={2.2} />
          </span>
        </Link>
      </div>
    </header>
  )
}

export default MarketingHeroHeader
