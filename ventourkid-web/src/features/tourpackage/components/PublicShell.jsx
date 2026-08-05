import { Link, NavLink } from 'react-router-dom'

import { useAuthStore } from '../../auth/store/authStore'
import BrandLogo from '../../../shared/landing/components/BrandLogo'
import LanguageSwitcher from '../../../shared/i18n/LanguageSwitcher'

const navLinkClass = ({ isActive }) =>
  `rounded-full px-3.5 py-2.5 text-sm font-medium transition focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-neutral-900 focus-visible:ring-offset-2 ${
    isActive ? 'bg-neutral-950 !text-white' : 'text-neutral-600 hover:bg-neutral-100 hover:!text-neutral-950'
  }`

/**
 * Public chrome for guest discovery pages — aligned with landing visual language.
 */
function PublicShell({ children, bare = false }) {
  const isAuthenticated = useAuthStore((state) => state.isAuthenticated)

  return (
    <div className="min-h-screen overflow-x-clip bg-[#efefef] font-sans text-neutral-950">
      <header className="sticky top-0 z-30 border-b border-neutral-200/80 bg-white/90 backdrop-blur-md">
        <div className="mx-auto flex h-16 max-w-[1120px] items-center justify-between gap-4 px-5 sm:h-[4.5rem]">
          <Link to="/home" aria-label="VentourKids home" className="focus-visible:outline-none">
            <BrandLogo />
          </Link>

          <nav aria-label="Điều hướng công khai" className="flex items-center gap-1 sm:gap-2">
            <NavLink to="/tour-packages" className={navLinkClass}>
              Gói tour
            </NavLink>
            <NavLink to="/blog" className={navLinkClass}>
              Tin tức
            </NavLink>
            <NavLink to="/contact" className={navLinkClass}>
              Liên hệ
            </NavLink>
            {isAuthenticated ? (
              <Link
                to="/dashboard"
                className="ml-1 rounded-full bg-neutral-950 px-4 py-2.5 text-sm font-medium !text-white transition hover:bg-neutral-800"
              >
                Trang quản lý
              </Link>
            ) : (
              <Link
                to="/login"
                className="ml-1 rounded-full bg-neutral-950 px-4 py-2.5 text-sm font-medium !text-white transition hover:bg-neutral-800"
              >
                Đăng nhập
              </Link>
            )}
            <LanguageSwitcher className="ml-1 hidden sm:inline-flex" />
          </nav>
        </div>
      </header>

      {bare ? children : <main className="mx-auto max-w-[1120px] px-5 py-8 sm:py-10">{children}</main>}

      <footer className="border-t border-neutral-200/80 bg-white">
        <div className="mx-auto flex max-w-[1120px] flex-col items-center justify-between gap-3 px-5 py-8 text-sm text-neutral-500 sm:flex-row">
          <BrandLogo />
          <span>© 2026 VentourKids</span>
          <div className="flex items-center gap-5">
            <Link className="font-medium hover:!text-neutral-800" to="/home">
              Trang chủ
            </Link>
            <Link className="font-medium hover:!text-neutral-800" to="/contact">
              Liên hệ
            </Link>
            <Link className="font-medium hover:!text-neutral-800" to="/privacy-policy">
              Bảo mật
            </Link>
          </div>
        </div>
      </footer>
    </div>
  )
}

export default PublicShell
