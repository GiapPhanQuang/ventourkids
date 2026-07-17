import { Link } from 'react-router-dom'

import { useAuthStore } from '../../auth/store/authStore'

// Lightweight public chrome for public discovery pages (BR-69: NO auth
// required). Deliberately NOT DashboardLayout — guests browse here before ever
// logging in (KTBMS-TOURPACKAGE-EDS-003 §1). Mirrors the sticky-header/dark-
// footer idiom of PublicLegalLayout with the tailwind styling of shared/ui.
function PublicShell({ children }) {
  const isAuthenticated = useAuthStore((state) => state.isAuthenticated)

  return (
    <div className="min-h-screen bg-neutral-50 text-neutral-900">
      <header className="sticky top-0 z-20 border-b border-neutral-200 bg-white">
        <div className="mx-auto flex h-16 max-w-6xl items-center justify-between px-4 sm:px-6">
          <Link to="/home" className="text-lg font-extrabold tracking-tight text-neutral-950">
            VentourKids
          </Link>
          <nav className="flex items-center gap-2 sm:gap-4">
            <Link
              to="/tour-packages"
              className="text-sm font-semibold text-neutral-900 underline-offset-4 hover:underline"
            >
              Gói tour
            </Link>
            <Link
              to="/blog"
              className="text-sm font-semibold text-neutral-900 underline-offset-4 hover:underline"
            >
              Tin tức
            </Link>
            {isAuthenticated ? (
              <Link
                to="/dashboard"
                className="rounded-full bg-neutral-950 px-4 py-2 text-sm font-medium text-white hover:bg-neutral-800"
              >
                Vào trang quản lý
              </Link>
            ) : (
              <Link
                to="/login"
                className="rounded-full bg-neutral-950 px-4 py-2 text-sm font-medium text-white hover:bg-neutral-800"
              >
                Đăng nhập
              </Link>
            )}
          </nav>
        </div>
      </header>

      <main className="mx-auto max-w-6xl px-4 py-8 sm:px-6">{children}</main>

      <footer className="mt-8 border-t border-neutral-200 bg-white py-6">
        <div className="mx-auto flex max-w-6xl flex-col items-center justify-between gap-3 px-4 text-xs text-neutral-400 sm:flex-row sm:px-6">
          <span>© 2026 VentourKids. All rights reserved.</span>
          <div className="flex items-center gap-4">
            <Link to="/privacy-policy" className="hover:text-neutral-700">Chính sách bảo mật</Link>
            <Link to="/terms-of-service" className="hover:text-neutral-700">Điều khoản sử dụng</Link>
          </div>
        </div>
      </footer>
    </div>
  )
}

export default PublicShell
