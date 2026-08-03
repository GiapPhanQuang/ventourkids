import { Compass } from 'lucide-react'
import { Link, NavLink } from 'react-router-dom'

import { useAuthStore } from '../../auth/store/authStore'
import LanguageSwitcher from '../../../shared/i18n/LanguageSwitcher'

const navLinkClass = ({ isActive }) =>
  `rounded-full px-3.5 py-2.5 text-sm font-semibold transition focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-orange-500 focus-visible:ring-offset-2 ${
    isActive
      ? 'bg-neutral-900 !text-white'
      : 'text-neutral-700 hover:bg-neutral-100 hover:!text-neutral-950'
  }`

/**
 * Public chrome for guest discovery pages (BR-69).
 * Soft UI Evolution shell: solid surfaces, clear contrast, readable type.
 */
function PublicShell({ children }) {
  const isAuthenticated = useAuthStore((state) => state.isAuthenticated)

  return (
    <div className="min-h-screen bg-[#F7F8FA] font-sans text-neutral-950">
      <header className="sticky top-0 z-20 border-b border-neutral-200 bg-white/95 backdrop-blur-md">
        <div className="mx-auto flex h-16 max-w-[1120px] items-center justify-between gap-4 px-5 sm:h-[4.5rem]">
          <Link
            to="/home"
            className="flex items-center gap-2.5 !text-neutral-950 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-orange-500 focus-visible:ring-offset-2"
            aria-label="VentourKids home"
          >
            <span className="grid size-10 place-items-center rounded-full border-2 border-neutral-900">
              <Compass size={22} strokeWidth={2.5} />
            </span>
            <span className="text-xl font-bold tracking-tight sm:text-[22px]">VentourKids</span>
          </Link>

          <nav aria-label="Điều hướng công khai" className="flex items-center gap-1 sm:gap-2">
            <NavLink to="/tour-packages" className={navLinkClass}>
              Gói tour
            </NavLink>
            <NavLink to="/blog" className={navLinkClass}>
              Tin tức
            </NavLink>
            {isAuthenticated ? (
              <Link
                to="/dashboard"
                className="ml-1 rounded-full bg-neutral-900 px-4 py-2.5 text-sm font-semibold !text-white transition hover:bg-neutral-800 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-orange-500 focus-visible:ring-offset-2"
              >
                Trang quản lý
              </Link>
            ) : (
              <Link
                to="/login"
                className="ml-1 rounded-full bg-neutral-900 px-4 py-2.5 text-sm font-semibold !text-white transition hover:bg-neutral-800 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-orange-500 focus-visible:ring-offset-2"
              >
                Đăng nhập
              </Link>
            )}
            <LanguageSwitcher className="ml-1 hidden sm:inline-flex" />
          </nav>
        </div>
      </header>

      <main className="mx-auto max-w-[1120px] px-5 py-8 sm:py-10">{children}</main>

      <footer className="mt-8 border-t border-neutral-200 bg-white">
        <div className="mx-auto flex max-w-[1120px] flex-col items-center justify-between gap-3 px-5 py-7 text-sm text-neutral-500 sm:flex-row">
          <span>© 2026 VentourKids</span>
          <div className="flex items-center gap-5">
            <Link className="font-medium hover:!text-neutral-800" to="/home">Trang chủ</Link>
            <Link className="font-medium hover:!text-neutral-800" to="/privacy-policy">Bảo mật</Link>
            <Link className="font-medium hover:!text-neutral-800" to="/terms-of-service">Điều khoản</Link>
          </div>
        </div>
      </footer>
    </div>
  )
}

export default PublicShell
