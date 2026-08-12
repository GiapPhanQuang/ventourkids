import { Compass, Download, GraduationCap, Heart, MessageCircle, Smartphone } from 'lucide-react'
import { motion, useReducedMotion, useScroll, useSpring, useTransform } from 'motion/react'
import { useEffect, useRef, useState } from 'react'
import type { CSSProperties, RefObject } from 'react'
import type { LucideIcon } from 'lucide-react'

import appSignupImage from '../../../assets/landing/app-signup.jpg'
import appSplashImage from '../../../assets/landing/app-splash.jpg'
import { getPublicAppDistribution } from '../../../management/admin/api/adminManagementApi'
import { USER_ROLES } from '../../../features/auth/accessControl'

const imageSpring = {
  damping: 32,
  mass: 0.28,
  stiffness: 100,
}

type RoleCard = {
  icon: LucideIcon
  title: string
  description: string
  accent: string
  role: string
}

const roles: RoleCard[] = [
  {
    role: USER_ROLES.PARENT,
    icon: Heart,
    title: 'Phụ huynh',
    description: 'Theo dõi hành trình của con, xem điểm danh và nhận thông báo an toàn theo thời gian thực.',
    accent: 'from-rose-50 to-white border-rose-100',
  },
  {
    role: USER_ROLES.TEACHER,
    icon: GraduationCap,
    title: 'Giáo viên',
    description: 'Điểm danh học sinh, phối hợp với HDV và cập nhật tình hình lớp ngay trên tour.',
    accent: 'from-sky-50 to-white border-sky-100',
  },
  {
    role: USER_ROLES.TOUR_GUIDE,
    icon: Compass,
    title: 'Hướng dẫn viên',
    description: 'Vận hành chuyến đi, quản lý điểm danh và xử lý sự cố trực tiếp trên tour.',
    accent: 'from-amber-50 to-white border-amber-100',
  },
]

function PhoneMockup({
  alt,
  className = '',
  src,
  style,
}: {
  alt: string
  className?: string
  src: string
  style?: CSSProperties
}) {
  return (
    <motion.div
      className={`relative ${className}`}
      style={style}
      whileHover={{ y: -8, rotate: 0 }}
      transition={{ type: 'spring', stiffness: 260, damping: 22 }}
    >
      <div className="rounded-[2.4rem] border-[5px] border-neutral-900 bg-neutral-900 p-1 shadow-[0_32px_64px_rgba(15,23,42,0.18)] sm:rounded-[2.75rem] sm:border-[6px] sm:p-1.5">
        <div className="relative overflow-hidden rounded-[2rem] bg-white sm:rounded-[2.35rem]">
          <div className="absolute left-1/2 top-2.5 z-10 h-4 w-20 -translate-x-1/2 rounded-full bg-neutral-900/90 sm:top-3 sm:h-5 sm:w-24" />
          <img
            alt={alt}
            className="aspect-[9/19.5] w-[200px] object-cover object-top sm:w-[240px] lg:w-[260px]"
            loading="lazy"
            src={src}
          />
        </div>
      </div>
    </motion.div>
  )
}

type AppDownloadShowcaseProps = {
  /** When set, highlights the card matching this role and sorts it first. */
  activeRole?: string | null
  compact?: boolean
  scrollRef?: RefObject<HTMLElement | null>
}

function AppDownloadShowcase({ activeRole = null, compact = false, scrollRef }: AppDownloadShowcaseProps) {
  const internalRef = useRef<HTMLElement>(null)
  const sectionRef = scrollRef ?? internalRef
  const reduceMotion = useReducedMotion()
  const [apkUrl, setApkUrl] = useState('')
  const [apkLoading, setApkLoading] = useState(true)

  const { scrollYProgress } = useScroll({
    target: sectionRef,
    offset: ['start end', 'end start'],
  })
  const smoothProgress = useSpring(scrollYProgress, imageSpring)
  const backPhoneY = useTransform(smoothProgress, [0, 1], [24, -24])
  const frontPhoneY = useTransform(smoothProgress, [0, 1], [-18, 18])

  useEffect(() => {
    let cancelled = false
    getPublicAppDistribution()
      .then((config) => {
        if (!cancelled) setApkUrl(config?.apkDownloadUrl || '')
      })
      .catch(() => {
        if (!cancelled) setApkUrl('')
      })
      .finally(() => {
        if (!cancelled) setApkLoading(false)
      })
    return () => {
      cancelled = true
    }
  }, [])

  const orderedRoles = activeRole
    ? [...roles].sort((a, b) => {
        if (a.role === activeRole) return -1
        if (b.role === activeRole) return 1
        return 0
      })
    : roles

  return (
    <div className={`grid items-center gap-10 ${compact ? '' : 'lg:gap-12 lg:grid-cols-[1.05fr_.95fr]'}`}>
      <div className={`order-2 ${compact ? '' : 'lg:order-1'}`}>
        <div className="grid gap-4 sm:gap-5">
          {orderedRoles.map((role, index) => {
            const Icon = role.icon
            const isActive = activeRole === role.role
            return (
              <motion.div
                className={`flex gap-4 rounded-[18px] border bg-gradient-to-br p-4 sm:gap-5 sm:rounded-[20px] sm:p-5 ${role.accent} ${
                  isActive ? 'ring-2 ring-neutral-900/10 shadow-md' : ''
                }`}
                initial={{ opacity: 0, y: 18 }}
                key={role.role}
                transition={{ delay: index * 0.08, duration: 0.55, ease: [0.16, 1, 0.3, 1] }}
                viewport={{ once: true, amount: 0.4 }}
                whileHover={{ y: -4 }}
                whileInView={{ opacity: 1, y: 0 }}
              >
                <span className="grid size-11 shrink-0 place-items-center rounded-2xl bg-white text-neutral-900 shadow-sm sm:size-12">
                  <Icon size={20} />
                </span>
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <h3 className="text-lg font-semibold sm:text-xl">{role.title}</h3>
                    {isActive ? (
                      <span className="rounded-full bg-neutral-950 px-2.5 py-0.5 text-[11px] font-semibold uppercase tracking-wide text-white">
                        Vai trò của bạn
                      </span>
                    ) : null}
                  </div>
                  <p className="mt-1.5 text-sm leading-6 text-neutral-500 sm:text-base sm:leading-7">
                    {role.description}
                  </p>
                </div>
              </motion.div>
            )
          })}
        </div>

        <div className="mt-8 rounded-[22px] border border-neutral-200/80 bg-white/80 p-5 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-sm sm:p-6">
          <div className="flex items-start gap-3">
            <span className="grid size-10 shrink-0 place-items-center rounded-xl bg-neutral-950 text-white">
              <Smartphone size={18} />
            </span>
            <div>
              <p className="text-base font-semibold sm:text-lg">Tải VentourKids trên Android</p>
              <p className="mt-1 text-sm leading-6 text-neutral-500">
                Cài đặt APK để đăng nhập hoặc kích hoạt tài khoản qua link SMS từ nhà trường.
              </p>
            </div>
          </div>

          <div className="mt-5 flex flex-col gap-3 sm:flex-row sm:flex-wrap">
            {apkUrl ? (
              <motion.a
                className="inline-flex min-h-12 items-center justify-center gap-2 rounded-full bg-neutral-950 px-6 text-sm font-semibold !text-white shadow-lg transition hover:bg-neutral-800"
                href={apkUrl}
                rel="noopener noreferrer"
                target="_blank"
                whileHover={{ scale: 1.03 }}
                whileTap={{ scale: 0.98 }}
              >
                <Download size={18} />
                Tải APK VentourKids
              </motion.a>
            ) : !apkLoading ? (
              <p className="rounded-2xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm leading-6 text-amber-900">
                Link tải APK đang được cập nhật. Vui lòng liên hệ nhà trường hoặc đội vận hành
                để nhận file cài đặt.
              </p>
            ) : (
              <p className="text-sm text-neutral-400">Đang kiểm tra link tải app...</p>
            )}
          </div>

          <div className="mt-5 flex items-start gap-2.5 rounded-2xl bg-neutral-50 px-4 py-3.5">
            <MessageCircle className="mt-0.5 size-4 shrink-0 text-neutral-400" />
            <p className="text-sm leading-6 text-neutral-500">
              Đã nhận SMS mời từ nhà trường? Mở link trong tin nhắn trên điện thoại để cài app
              và kích hoạt tài khoản — không cần tìm trên CH Play.
            </p>
          </div>
        </div>
      </div>

      <div className={`order-1 flex justify-center ${compact ? '' : 'lg:order-2 lg:justify-end'}`}>
        <div className="relative flex min-h-[420px] w-full max-w-[520px] items-center justify-center sm:min-h-[480px]">
          <div
            aria-hidden
            className="absolute inset-x-8 top-8 bottom-8 rounded-[40px] bg-gradient-to-br from-sky-100/80 via-white to-orange-100/70 blur-sm"
          />
          <PhoneMockup
            alt="Màn hình mở app VentourKids"
            className="absolute left-0 top-6 z-10 -rotate-6 sm:left-2 sm:top-4"
            src={appSplashImage}
            style={reduceMotion ? undefined : { y: backPhoneY }}
          />
          <PhoneMockup
            alt="Màn hình đăng nhập VentourKids"
            className="absolute right-0 top-14 z-20 rotate-3 sm:right-2 sm:top-10"
            src={appSignupImage}
            style={reduceMotion ? undefined : { y: frontPhoneY }}
          />
          <motion.div
            animate={{ y: [0, -6, 0] }}
            className="absolute bottom-2 left-1/2 z-30 -translate-x-1/2 rounded-full border border-white/70 bg-white/90 px-4 py-2 text-xs font-medium text-neutral-600 shadow-lg backdrop-blur-md sm:text-sm"
            transition={{ duration: 4, ease: 'easeInOut', repeat: Infinity }}
          >
            An toàn trên mọi hành trình
          </motion.div>
        </div>
      </div>
    </div>
  )
}

export default AppDownloadShowcase
