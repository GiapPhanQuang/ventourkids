import { ArrowLeft, Compass, MonitorSmartphone, Sparkles } from 'lucide-react'
import { motion } from 'motion/react'
import { useEffect } from 'react'
import { Link as RouterLink, useLocation } from 'react-router-dom'

import AppDownloadShowcase from '../../../shared/landing/components/AppDownloadShowcase'
import { ROLE_LABELS, USER_ROLES, getDisplayName, getUserRole, isMobileOnlyRole } from '../accessControl'
import { useAuthStore } from '../store/authStore'

const heroVideo = '/videos/home-banner.mp4'

const ROLE_MESSAGES = {
  [USER_ROLES.PARENT]: {
    headline: 'Hành trình của con — luôn trong tầm tay bạn',
    body: 'VentourKids dành riêng cho phụ huynh trên ứng dụng di động. Cổng web phục vụ nhà trường và đội vận hành; để theo dõi điểm danh, thông báo an toàn và cập nhật tour của con, hãy mở app trên điện thoại Android.',
  },
  [USER_ROLES.TEACHER]: {
    headline: 'Đồng hành cùng lớp — ngay trên tour',
    body: 'Vai trò Giáo viên được thiết kế cho trải nghiệm di động trên chuyến đi. Điểm danh học sinh, phối hợp với HDV và cập nhật tình hình lớp — mọi thao tác quan trọng đều nằm gọn trong app VentourKids.',
  },
  [USER_ROLES.TOUR_GUIDE]: {
    headline: 'Vận hành tour chuyên nghiệp — trong tầm tay',
    body: 'Hướng dẫn viên điều phối chuyến đi trực tiếp trên app: quản lý điểm danh, theo dõi hành trình và xử lý sự cố ngay tại hiện trường. Cổng web không hỗ trợ vai trò này — vui lòng dùng ứng dụng mobile.',
  },
}

const DEFAULT_MESSAGE = {
  headline: 'Trải nghiệm VentourKids trọn vẹn trên mobile',
  body: 'Phụ huynh, giáo viên và hướng dẫn viên sử dụng ứng dụng VentourKids trên điện thoại Android. Cổng web dành cho nhà trường và đội vận hành tour.',
}

function firstName(displayName) {
  const trimmed = String(displayName || '').trim()
  if (!trimmed) return ''
  return trimmed.split(/\s+/).slice(-1)[0]
}

function MobileAppPortalPage() {
  const location = useLocation()
  const user = useAuthStore((state) => state.user)
  const logout = useAuthStore((state) => state.logout)
  const state = location.state || {}
  const role = state.role || getUserRole(user) || null
  const displayName = state.displayName || getDisplayName(user)
  const givenName = firstName(displayName)
  const roleLabel = role ? ROLE_LABELS[role] : null
  const copy = (role && ROLE_MESSAGES[role]) || DEFAULT_MESSAGE

  useEffect(() => {
    if (user && isMobileOnlyRole(getUserRole(user))) {
      void logout()
    }
  }, [logout, user])

  return (
    <div className="min-h-screen bg-[#f7f9fc] font-sans text-neutral-950">
      <div className="relative overflow-hidden bg-neutral-950 text-white">
        <video
          aria-hidden
          autoPlay
          className="absolute inset-0 size-full object-cover opacity-35"
          loop
          muted
          playsInline
          src={heroVideo}
        />
        <div className="absolute inset-0 bg-gradient-to-b from-neutral-950/80 via-neutral-950/70 to-neutral-950/90" />

        <div className="relative mx-auto max-w-[1100px] px-5 pb-12 pt-8 sm:pb-16 sm:pt-10">
          <div className="flex flex-wrap items-center justify-between gap-4">
            <RouterLink
              className="inline-flex items-center gap-2 text-sm font-medium text-white/80 transition hover:text-white"
              to="/home"
            >
              <ArrowLeft size={16} />
              Về trang chủ
            </RouterLink>
            <RouterLink
              className="inline-flex items-center gap-2 rounded-full border border-white/20 bg-white/10 px-4 py-2 text-sm font-medium backdrop-blur-md transition hover:bg-white/15"
              to="/login"
            >
              Đăng nhập cổng web
            </RouterLink>
          </div>

          <motion.div
            animate={{ opacity: 1, y: 0 }}
            className="mx-auto mt-10 max-w-[780px] text-center sm:mt-14"
            initial={{ opacity: 0, y: 20 }}
            transition={{ duration: 0.55, ease: [0.16, 1, 0.3, 1] }}
          >
            <div className="mb-6 inline-flex items-center gap-2 rounded-full border border-white/15 bg-white/10 px-4 py-2 text-sm backdrop-blur-md">
              <Compass size={16} className="text-sky-300" />
              <span>VentourKids Mobile</span>
            </div>

            {givenName ? (
              <p className="text-lg font-medium text-sky-200 sm:text-xl">
                Xin chào, {givenName}!
              </p>
            ) : null}

            <h1 className="mt-3 text-3xl font-semibold leading-tight tracking-tight sm:text-4xl md:text-5xl lg:text-[56px] lg:leading-[1.05]">
              {copy.headline}
            </h1>

            {roleLabel ? (
              <p className="mt-4 inline-flex items-center gap-2 rounded-full bg-white/10 px-4 py-1.5 text-sm text-white/90">
                <Sparkles size={14} />
                Tài khoản {roleLabel}
              </p>
            ) : null}

            <p className="mx-auto mt-6 max-w-[640px] text-base leading-7 text-white/75 sm:text-lg sm:leading-8">
              {copy.body}
            </p>

            <div className="mx-auto mt-8 flex max-w-[560px] flex-col gap-3 rounded-2xl border border-amber-300/25 bg-amber-400/10 px-5 py-4 text-left sm:flex-row sm:items-start sm:gap-4">
              <MonitorSmartphone className="mt-0.5 size-5 shrink-0 text-amber-200" />
              <p className="text-sm leading-6 text-amber-50/95 sm:text-[15px] sm:leading-7">
                <strong className="font-semibold text-white">Cổng web không hỗ trợ vai trò của bạn.</strong>
                {' '}
                VentourKids thiết kế trải nghiệm phụ huynh, giáo viên và hướng dẫn viên trên ứng dụng
                di động — nơi mọi tính năng theo dõi tour, điểm danh và an toàn được tối ưu cho
                sử dụng ngoài hiện trường.
              </p>
            </div>
          </motion.div>
        </div>
      </div>

      <section className="relative overflow-hidden py-14 sm:py-16 lg:py-20">
        <div
          aria-hidden
          className="pointer-events-none absolute inset-0 bg-[radial-gradient(circle_at_15%_0%,rgba(186,230,253,0.35),transparent_40%),radial-gradient(circle_at_85%_20%,rgba(254,215,170,0.28),transparent_38%)]"
        />
        <div className="relative mx-auto max-w-[1100px] px-5">
          <div className="mx-auto mb-10 max-w-[640px] text-center sm:mb-12">
            <h2 className="text-2xl font-semibold sm:text-3xl">Bắt đầu trên điện thoại</h2>
            <p className="mt-3 text-base leading-7 text-neutral-500">
              Tải app, đăng nhập bằng tài khoản vừa xác thực — hoặc mở link SMS từ nhà trường
              nếu bạn mới được mời tham gia chuyến tour.
            </p>
          </div>
          <AppDownloadShowcase activeRole={role} compact />
        </div>
      </section>
    </div>
  )
}

export default MobileAppPortalPage
