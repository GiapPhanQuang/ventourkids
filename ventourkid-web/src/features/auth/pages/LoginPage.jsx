import { useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { ArrowUpRight, Compass, Eye, EyeOff, Lock, Smartphone, User } from 'lucide-react'
import { motion } from 'motion/react'
import { useForm } from 'react-hook-form'
import { Link as RouterLink, useLocation, useNavigate } from 'react-router-dom'
import { toast } from 'sonner'
import { z } from 'zod'

import { login, googleLogin, logout as revokeSession } from '../api/authApi'
import { useGoogleLogin } from '@react-oauth/google'
import { ROLE_LABELS, WEB_PORTAL_ROLES } from '../accessControl'
import { env } from '../../../core/config/env'
import { useAuthStore } from '../store/authStore'

const heroVideo = '/videos/home-banner.mp4'
const vietnamPhonePattern = /^(0[35789]\d{8}|\+84[35789]\d{8}|84[35789]\d{8}|0084[35789]\d{8})$/

const loginSchema = z.object({
  identifier: z.string().trim().min(1, 'Vui lòng nhập email hoặc số điện thoại.').superRefine((value, context) => {
    const validEmail = /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value)
    const normalized = value.replace(/[\s().-]/g, '')
    const validPhone = vietnamPhonePattern.test(normalized)
    if (!validEmail && !validPhone) {
      context.addIssue({ code: 'custom', message: 'Nhập email hợp lệ hoặc số điện thoại như 0912345678 hoặc +84912345678.' })
    }
  }),
  password: z.string().min(1, 'Vui lòng nhập mật khẩu.'),
  rememberMe: z.boolean(),
})

const containerMotion = {
  hidden: { opacity: 0 },
  show: {
    opacity: 1,
    transition: { duration: 0.5, ease: 'easeOut', staggerChildren: 0.1 },
  },
}

const fadeUpMotion = {
  hidden: { opacity: 0, y: 24 },
  show: { opacity: 1, y: 0, transition: { duration: 0.65, ease: 'easeOut' } },
}

const videoMotion = {
  hidden: { opacity: 0, scale: 1.04 },
  show: { opacity: 1, scale: 1, transition: { duration: 1.2, ease: 'easeOut' } },
}

function LoginPage() {
  const [showPassword, setShowPassword] = useState(false)
  const [serverError, setServerError] = useState('')
  const navigate = useNavigate()
  const location = useLocation()
  const setSession = useAuthStore((state) => state.setSession)
  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm({
    resolver: zodResolver(loginSchema),
    defaultValues: { identifier: '', password: '', rememberMe: false },
  })

  const googleAuth = useGoogleLogin({
    onSuccess: async (tokenResponse) => {
      setServerError('')
      try {
        const session = await googleLogin({ googleToken: tokenResponse.access_token })
        if (!WEB_PORTAL_ROLES.includes(session.user.role)) {
          try {
            await revokeSession()
          } catch {
            // ignore error
          }
          setServerError(`Tài khoản ${ROLE_LABELS[session.user.role] || ''} sử dụng ứng dụng VentourKids trên thiết bị di động.`)
          return
        }
        setSession({ ...session, rememberMe: true })
        toast.success('Đăng nhập thành công.')
        navigate(location.state?.from?.pathname || '/dashboard', { replace: true })
      } catch (error) {
        setServerError(error?.message || 'Đăng nhập Google thất bại.')
      }
    },
    onError: () => {
      setServerError('Không thể kết nối đến Google.')
    },
  })

  const onSubmit = async (values) => {
    setServerError('')
    try {
      const session = await login(values)
      if (!WEB_PORTAL_ROLES.includes(session.user.role)) {
        try {
          await revokeSession()
        } catch {
          // The local session is never accepted for roles outside the web portal.
        }
        setServerError(`Tài khoản ${ROLE_LABELS[session.user.role] || ''} sử dụng ứng dụng VentourKids trên thiết bị di động.`)
        return
      }
      setSession({ ...session, rememberMe: values.rememberMe })
      toast.success('Đăng nhập thành công.')
      navigate(location.state?.from?.pathname || '/dashboard', { replace: true })
    } catch (error) {
      const code = error?.details?.code
      const fallback =
        code === 'AUTH_ACCOUNT_INACTIVE'
          ? 'Tài khoản không hoạt động. Vui lòng liên hệ quản trị viên.'
          : code === 'AUTH_RATE_LIMITED'
            ? 'Có quá nhiều lần đăng nhập. Vui lòng thử lại sau.'
            : 'Email/số điện thoại hoặc mật khẩu không đúng.'
      setServerError(error?.message || fallback)
    }
  }

  return (
    <motion.div
      animate="show"
      className="relative flex min-h-screen items-center justify-center overflow-hidden bg-neutral-950"
      initial="hidden"
      variants={containerMotion}
    >
      {/* ── Video background ── */}
      <motion.video
        aria-label="VentourKids travel banner"
        autoPlay
        className="absolute inset-0 size-full object-cover object-center"
        loop
        muted
        playsInline
        preload="auto"
        variants={videoMotion}
      >
        <source src={heroVideo} type="video/mp4" />
      </motion.video>

      {/* ── Gradient overlays ── */}
      <motion.div
        className="absolute inset-0 bg-gradient-to-b from-black/30 via-black/20 to-black/50"
        variants={videoMotion}
      />
      <motion.div
        className="absolute inset-0 bg-[radial-gradient(circle_at_50%_0%,rgba(255,255,255,0.08),transparent_55%),radial-gradient(circle_at_80%_10%,rgba(255,137,75,0.18),transparent_40%)]"
        variants={videoMotion}
      />

      {/* ── Brand logo top-left ── */}
      <motion.a
        aria-label="VentourKids home"
        className="absolute left-6 top-6 z-20 flex items-center gap-3 text-white sm:left-8 sm:top-8"
        href="/"
        variants={fadeUpMotion}
        whileHover={{ y: -2 }}
      >
        <span className="grid size-11 place-items-center rounded-full border-2 border-white">
          <Compass size={24} strokeWidth={2.5} />
        </span>
        <span className="text-[22px] font-semibold leading-none">VentourKids</span>
      </motion.a>

      {/* ── Login card ── */}
      <motion.main
        className="relative z-10 mx-auto w-full max-w-[420px] rounded-[28px] border border-white/20 bg-white/10 p-8 shadow-[0_32px_80px_rgba(0,0,0,0.35)] backdrop-blur-xl sm:p-10"
        variants={fadeUpMotion}
      >
        {/* Header */}
        <motion.div className="mb-7 text-center" variants={fadeUpMotion}>
          <h1 className="text-2xl font-semibold text-white">Đăng nhập cổng quản lý</h1>
          <p className="mt-2 text-sm leading-6 text-white/70">
            Truy cập không gian làm việc theo vai trò và quyền được cấp.
          </p>
        </motion.div>

        <motion.form noValidate onSubmit={handleSubmit(onSubmit)} className="space-y-4" variants={fadeUpMotion}>
          {/* Server error */}
          {serverError ? (
            <div className="rounded-xl border border-red-400/30 bg-red-500/15 px-4 py-3 text-sm text-red-200 backdrop-blur-sm">
              {serverError}
            </div>
          ) : null}

          {/* Identifier field */}
          <div>
            <label className="mb-1.5 block text-xs font-medium text-white/70">
              Email hoặc số điện thoại
            </label>
            <div className="relative">
              <User
                className="pointer-events-none absolute left-4 top-1/2 -translate-y-1/2 text-white/40"
                size={17}
              />
              <input
                autoComplete="username"
                autoFocus
                className={`h-12 w-full rounded-xl border bg-white/10 pl-11 pr-4 text-sm text-white placeholder-white/35 outline-none backdrop-blur-sm transition focus:bg-white/15 focus:outline-none ${
                  errors.identifier
                    ? 'border-red-400/60 focus:border-red-400'
                    : 'border-white/20 focus:border-white/50'
                }`}
                placeholder="name@school.edu.vn hoặc 0912345678"
                {...register('identifier')}
              />
            </div>
            {errors.identifier ? (
              <p className="mt-1.5 text-xs text-red-300">{errors.identifier.message}</p>
            ) : null}
          </div>

          {/* Password field */}
          <div>
            <label className="mb-1.5 block text-xs font-medium text-white/70">Mật khẩu</label>
            <div className="relative">
              <Lock
                className="pointer-events-none absolute left-4 top-1/2 -translate-y-1/2 text-white/40"
                size={17}
              />
              <input
                autoComplete="current-password"
                className={`h-12 w-full rounded-xl border bg-white/10 pl-11 pr-12 text-sm text-white placeholder-white/35 outline-none backdrop-blur-sm transition focus:bg-white/15 ${
                  errors.password
                    ? 'border-red-400/60 focus:border-red-400'
                    : 'border-white/20 focus:border-white/50'
                }`}
                placeholder="••••••••"
                type={showPassword ? 'text' : 'password'}
                {...register('password')}
              />
              <button
                aria-label={showPassword ? 'Ẩn mật khẩu' : 'Hiện mật khẩu'}
                className="absolute right-4 top-1/2 -translate-y-1/2 text-white/40 transition hover:text-white/70"
                onClick={() => setShowPassword((v) => !v)}
                type="button"
              >
                {showPassword ? <EyeOff size={17} /> : <Eye size={17} />}
              </button>
            </div>
            {errors.password ? (
              <p className="mt-1.5 text-xs text-red-300">{errors.password.message}</p>
            ) : null}
          </div>

          {/* Remember me + Forgot password */}
          <div className="flex items-center justify-between">
            <label className="flex cursor-pointer items-center gap-2 text-sm text-white/70">
              <input
                className="h-4 w-4 rounded accent-white"
                type="checkbox"
                {...register('rememberMe')}
              />
              Ghi nhớ đăng nhập
            </label>
            <button
              className="text-sm text-white/60 underline-offset-2 transition hover:text-white hover:underline"
              onClick={() => toast.info('Vui lòng liên hệ quản trị viên để đặt lại mật khẩu.')}
              type="button"
            >
              Quên mật khẩu?
            </button>
          </div>

          {/* Submit button */}
          <motion.button
            className="flex h-12 w-full items-center justify-center gap-3 rounded-full border border-white/25 bg-white/15 text-sm font-semibold text-white shadow-[inset_0_1px_0_rgba(255,255,255,0.18)] backdrop-blur-sm transition disabled:opacity-50"
            disabled={isSubmitting}
            type="submit"
            whileHover={isSubmitting ? {} : { scale: 1.02 }}
            whileTap={isSubmitting ? {} : { scale: 0.98 }}
          >
            {isSubmitting ? (
              <span className="h-5 w-5 animate-spin rounded-full border-2 border-white/30 border-t-white" />
            ) : (
              <>
                Đăng nhập
                <span className="grid size-8 place-items-center rounded-full bg-white text-neutral-950">
                  <ArrowUpRight size={17} strokeWidth={2.2} />
                </span>
              </>
            )}
          </motion.button>

          {/* Divider */}
          <div className="relative my-1 flex items-center">
            <div className="h-px flex-1 bg-white/15" />
            <span className="mx-3 text-xs text-white/40">HOẶC</span>
            <div className="h-px flex-1 bg-white/15" />
          </div>

          {/* Google login */}
          <motion.button
            className={`flex h-12 w-full items-center justify-center gap-3 rounded-full border text-sm font-medium backdrop-blur-sm transition ${
              env.googleClientId
                ? 'border-white/20 bg-white/8 text-white hover:bg-white/15'
                : 'cursor-not-allowed border-white/10 bg-white/5 text-white/45'
            }`}
            disabled={!env.googleClientId}
            onClick={() => env.googleClientId && googleAuth()}
            type="button"
            whileHover={env.googleClientId ? { scale: 1.02 } : {}}
            whileTap={env.googleClientId ? { scale: 0.98 } : {}}
          >
            <img
              alt="Google"
              className="h-5 w-5"
              src="https://www.gstatic.com/firebasejs/ui/2.0.0/images/auth/google.svg"
            />
            Tiếp tục với Google
          </motion.button>
        </motion.form>

        {/* Footer links */}
        <motion.div className="mt-6 space-y-3 text-center" variants={fadeUpMotion}>
          <p className="text-sm text-white/60">
            Chưa có tài khoản?{' '}
            <RouterLink
              className="font-medium text-white underline underline-offset-2 transition hover:text-white/80"
              to="/register"
            >
              Đăng ký
            </RouterLink>
          </p>

          <div className="flex items-center justify-center gap-3 text-xs text-white/40">
            <RouterLink className="underline-offset-2 transition hover:text-white/60 hover:underline" to="/privacy-policy">
              Chính sách bảo mật
            </RouterLink>
            <span>•</span>
            <RouterLink className="underline-offset-2 transition hover:text-white/60 hover:underline" to="/terms-of-service">
              Điều khoản sử dụng
            </RouterLink>
          </div>

          <div className="flex items-center justify-center gap-2 rounded-xl border border-white/10 bg-white/5 px-4 py-2.5 backdrop-blur-sm">
            <Smartphone className="text-white/40" size={15} />
            <p className="text-xs text-white/50">
              Phụ huynh và Hướng dẫn viên sử dụng ứng dụng di động.
            </p>
          </div>
        </motion.div>
      </motion.main>
    </motion.div>
  )
}

export default LoginPage
