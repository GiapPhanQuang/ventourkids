import { useEffect } from 'react'
import { Link } from 'react-router-dom'

import BrandLogo from '../../../shared/landing/components/BrandLogo'
import MarketingHeroHeader from '../../../shared/landing/components/MarketingHeroHeader'
import { volcanoImage } from '../../../shared/landing/data/landingData'

/**
 * Public chrome for guest discovery pages — same cinematic language as
 * /blog and /tour-packages list (photo hero + glass header + white body).
 */
function PublicShell({
  activeHref,
  hero,
  heroImage,
  heroAlt = '',
  heroOverlay = 'full',
  children,
}) {
  useEffect(() => {
    document.documentElement.classList.add('landing-page-html')
    document.body.classList.add('landing-page-body')
    return () => {
      document.documentElement.classList.remove('landing-page-html')
      document.body.classList.remove('landing-page-body')
    }
  }, [])

  return (
    <main className="min-h-screen overflow-x-clip bg-[#efefef] font-sans text-neutral-950">
      <section className="relative isolate min-h-[62vh] overflow-hidden rounded-b-[18px] bg-neutral-950 text-white sm:min-h-[68vh] sm:rounded-b-[24px]">
        <img
          alt={heroAlt}
          className="absolute inset-0 size-full object-cover"
          src={heroImage || volcanoImage}
        />
        {hero && heroOverlay === 'full' ? (
          <>
            <div className="absolute inset-0 bg-gradient-to-b from-black/35 via-black/25 to-black/55" />
            <div className="absolute inset-0 bg-[radial-gradient(circle_at_20%_12%,rgba(255,255,255,0.22),transparent_34%),radial-gradient(circle_at_80%_0%,rgba(255,137,75,0.26),transparent_40%),linear-gradient(100deg,rgba(0,0,0,0.16),transparent_42%,rgba(0,0,0,0.1))]" />
          </>
        ) : (
          <div className="absolute inset-0 bg-gradient-to-b from-black/40 via-black/5 to-black/55" />
        )}

        <MarketingHeroHeader activeHref={activeHref} />

        {hero ? (
          <div className="relative z-10 mx-auto flex max-w-[1120px] flex-col justify-end px-5 pb-14 pt-16 sm:pb-16 sm:pt-20 md:pb-20">
            {hero}
          </div>
        ) : (
          <div className="relative z-10 h-[42vh] sm:h-[48vh]" aria-hidden />
        )}
      </section>

      <section className="bg-white">
        <div className="mx-auto max-w-[1120px] px-5 py-10 md:py-14">{children}</div>
      </section>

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

export default PublicShell
