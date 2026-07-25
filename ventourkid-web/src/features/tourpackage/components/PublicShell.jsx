import { Compass } from 'lucide-react'
import { Link, NavLink } from 'react-router-dom'

import { useAuthStore } from '../../auth/store/authStore'

const navLinkClass = ({ isActive }) =>
  `rounded-full px-3 py-2 text-sm font-medium transition ${
    isActive
      ? 'bg-neutral-950 !text-white'
      : 'text-neutral-700 hover:bg-neutral-100 hover:!text-neutral-950'
  }`

/**
 * Public chrome for guest discovery pages (BR-69).
 * Shares landing brand language (logo, pills, soft canvas) but stays a
 * compact app shell — not a marketing landing layout.
 */
function PublicShell({ children }) {
  const isAuthenticated = useAuthStore((state) => state.isAuthenticated)

  return (
    <div className="min-h-screen bg-[#efefef] font-sans text-neutral-950">
      <header className="sticky top-0 z-20 border-b border-black/5 bg-white/90 backdrop-blur-md">
        <div className="mx-auto flex h-16 max-w-[1120px] items-center justify-between gap-4 px-5 sm:h-[4.25rem]">
          <Link to="/home" className="flex items-center gap-2 !text-neutral-950" aria-label="VentourKids home">
            <span className="grid size-9 place-items-center rounded-full border-2 border-neutral-950">
              <Compass size={20} strokeWidth={2.5} />
            </span>
            <span className="text-lg font-semibold tracking-tight sm:text-[22px]">VentourKids</span>
          </Link>

          <nav className="flex items-center gap-1 sm:gap-2">
            <NavLink to="/tour-packages" className={navLinkClass}>
              Gói tour
            </NavLink>
            <NavLink to="/blog" className={navLinkClass}>
              Tin tức
            </NavLink>
            {isAuthenticated ? (
              <Link
                to="/dashboard"
                className="ml-1 rounded-full bg-neutral-950 px-4 py-2 text-sm font-medium !text-white hover:bg-neutral-800"
              >
                Trang quản lý
              </Link>
            ) : (
              <Link
                to="/login"
                className="ml-1 rounded-full bg-neutral-950 px-4 py-2 text-sm font-medium !text-white hover:bg-neutral-800"
              >
                Đăng nhập
              </Link>
            )}
          </nav>
        </div>
      </header>

      <main className="mx-auto max-w-[1120px] px-5 py-8 sm:py-10">{children}</main>

      <footer className="mt-6 border-t border-black/5 bg-white">
        <div className="mx-auto flex max-w-[1120px] flex-col items-center justify-between gap-3 px-5 py-6 text-xs text-neutral-500 sm:flex-row">
          <span>© 2026 VentourKids</span>
          <div className="flex items-center gap-4">
            <Link to="/home" className="hover:!text-neutral-800">Trang chủ</Link>
            <Link to="/privacy-policy" className="hover:!text-neutral-800">Bảo mật</Link>
            <Link to="/terms-of-service" className="hover:!text-neutral-800">Điều khoản</Link>
          </div>
        </div>
      </footer>
    </div>
  )
}

export default PublicShell
