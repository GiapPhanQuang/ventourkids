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
import { ROLE_LABELS, WEB_PORTAL_ROLES, getDisplayName, getUserRole, isMobileOnlyRole } from '../accessControl'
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
    transition: { duration: 0.35, ease: 'easeOut', staggerChildren: 0.08 },
  },
}

const fadeUpMotion = {
  hidden: { opacity: 0, y: 16 },
  show: { opacity: 1, y: 0, transition: { duration: 0.4, ease: 'easeOut' } },
}

const videoMotion = {
  hidden: { opacity: 0 },
  show: { opacity: 1, transition: { duration: 0.6, ease: 'easeOut' } },
}

const fieldBase =
  'h-14 w-full rounded-xl border bg-neutral-50 pl-12 pr-4 text-base text-neutral-900 placeholder-neutral-400 outline-none transition focus:bg-white focus:ring-2 focus:ring-amber-500/40'

function redirectMobilePortal(navigate, session) {
  const role = getUserRole(session.user)
  navigate('/mobile-app', {
    replace: true,
    state: {
      displayName: getDisplayName(session.user),
      role,
      fromLogin: true,
    },
  })
}

function LoginPage() {
  const [showPassword, setShowPassword] = useState(false)
  const [serverError, setServerError] = useState('')
  const [serverErrorCode, setServerErrorCode] = useState('')
  const navigate = useNavigate()
  const location = useLocation()
  const setSession = useAuthStore((state) => state.session ? state.setSession : (s) => useAuthStore.setState({ user: s.user }))

  const searchParams = new URLSearchParams(location.search)
  const prefilledEmail = searchParams.get('email') || searchParams.get('identifier') || ''

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm({
    resolver: zodResolver(loginSchema),
    defaultValues: { identifier: prefilledEmail, password: '', rememberMe: false },
  })

  const googleAuth = useGoogleLogin({
    onSuccess: async (tokenResponse) => {
      setServerError('')
      setServerErrorCode('')
      try {
        const session = await googleLogin({ googleToken: tokenResponse.access_token })
        if (isMobileOnlyRole(getUserRole(session.user))) {
          try {
            await revokeSession()
          } catch {
            // ignore
          }
          redirectMobilePortal(navigate, session)
          return
        }
        if (!WEB_PORTAL_ROLES.includes(session.user.role)) {
          try {
            await revokeSession()
          } catch {
            // ignore error
          }
          setServerError(`Tài khoản ${ROLE_LABELS[session.user.role] || ''} sử dụng ứng dụng VentourKids trên thiết bị di động.`)
          return
        }
        useAuthStore.getState().setSession({ ...session, rememberMe: true })
        toast.success('Đăng nhập thành công.')
        navigate(location.state?.from?.pathname || '/dashboard', { replace: true })
      } catch (error) {
        setServerError(error?.message || 'Đăng nhập Google thất bại.')
        setServerErrorCode(error?.code || error?.details?.code || '')
      }
    },
    onError: () => {
      setServerError('Không thể kết nối đến Google.')
    },
  })

  const onSubmit = async (values) => {
    setServerError('')
    setServerErrorCode('')
    try {
      const session = await login(values)
      if (isMobileOnlyRole(getUserRole(session.user))) {
        try {
          await revokeSession()
        } catch {
          // The local session is never accepted for mobile-only roles.
        }
        redirectMobilePortal(navigate, session)
        return
      }
      if (!WEB_PORTAL_ROLES.includes(session.user.role)) {
        try {
          await revokeSession()
        } catch {
          // The local session is never accepted for roles outside the web portal.
        }
        setServerError(`Tài khoản ${ROLE_LABELS[session.user.role] || ''} sử dụng ứng dụng VentourKids trên thiết bị di động.`)
        return
      }
      useAuthStore.getState().setSession({ ...session, rememberMe: values.rememberMe })
      toast.success('Đăng nhập thành công.')
      navigate(location.state?.from?.pathname || '/dashboard', { replace: true })
    } catch (error) {
      const code = error?.code || error?.details?.code
      setServerErrorCode(code || '')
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
      className="relative flex min-h-screen items-center justify-center overflow-hidden bg-neutral-950 px-4 py-10"
      initial="hidden"
      variants={containerMotion}
    >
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

      <div className="absolute inset-0 bg-neutral-950/55" />

      <motion.a
        aria-label="VentourKids home"
        className="absolute left-6 top-6 z-20 flex items-center gap-3 text-white sm:left-8 sm:top-8"
        href="/"
        variants={fadeUpMotion}
        whileHover={{ y: -2 }}
      >
        <span className="grid size-12 place-items-center rounded-full border-2 border-white bg-neutral-950">
          <Compass size={26} strokeWidth={2.5} />
        </span>
        <span className="text-[26px] font-bold leading-none tracking-tight">VentourKids</span>
      </motion.a>

      <motion.main
        className="relative z-10 mx-auto w-full max-w-[460px] rounded-3xl border border-neutral-200 bg-white p-8 shadow-[0_24px_64px_rgba(0,0,0,0.35)] sm:p-10"
        variants={fadeUpMotion}
      >
        <motion.div className="mb-8 text-center" variants={fadeUpMotion}>
          <h1 className="text-3xl font-bold tracking-tight text-neutral-900">Đăng nhập</h1>
          <p className="mt-3 text-base leading-7 text-neutral-600">
            Truy cập cổng quản lý theo vai trò và quyền được cấp.
          </p>
        </motion.div>

        <motion.form noValidate onSubmit={handleSubmit(onSubmit)} className="space-y-5" variants={fadeUpMotion}>
          {serverError ? (
            <div className="rounded-xl border border-red-200 bg-red-50 px-4 py-3.5 text-base leading-6 text-red-800 flex flex-col gap-1">
              <span>{serverError}</span>
              {serverErrorCode && (
                <span className="inline-flex items-center w-fit rounded bg-red-100 px-2 py-0.5 text-xs font-mono font-semibold text-red-700">
                  [{serverErrorCode}]
                </span>
              )}
            </div>
          ) : null}

          <div>
            <label className="mb-2 block text-sm font-semibold text-neutral-800" htmlFor="login-identifier">
              Email hoặc số điện thoại
            </label>
            <div className="relative">
              <User
                className="pointer-events-none absolute left-4 top-1/2 -translate-y-1/2 text-neutral-400"
                size={20}
              />
              <input
                autoComplete="username"
                autoFocus
                className={`${fieldBase} ${
                  errors.identifier
                    ? 'border-red-400 focus:border-red-500 focus:ring-red-400/30'
                    : 'border-neutral-300 focus:border-amber-500'
                }`}
                id="login-identifier"
                placeholder="name@school.edu.vn hoặc 0912345678"
                {...register('identifier')}
              />
            </div>
            {errors.identifier ? (
              <p className="mt-2 text-sm text-red-600">{errors.identifier.message}</p>
            ) : null}
          </div>

          <div>
            <label className="mb-2 block text-sm font-semibold text-neutral-800" htmlFor="login-password">
              Mật khẩu
            </label>
            <div className="relative">
              <Lock
                className="pointer-events-none absolute left-4 top-1/2 -translate-y-1/2 text-neutral-400"
                size={20}
              />
              <input
                autoComplete="current-password"
                className={`${fieldBase} pr-12 ${
                  errors.password
                    ? 'border-red-400 focus:border-red-500 focus:ring-red-400/30'
                    : 'border-neutral-300 focus:border-amber-500'
                }`}
                id="login-password"
                placeholder="••••••••"
                type={showPassword ? 'text' : 'password'}
                {...register('password')}
              />
              <button
                aria-label={showPassword ? 'Ẩn mật khẩu' : 'Hiện mật khẩu'}
                className="absolute right-3 top-1/2 grid size-10 -translate-y-1/2 place-items-center rounded-lg text-neutral-500 transition hover:bg-neutral-100 hover:text-neutral-800"
                onClick={() => setShowPassword((v) => !v)}
                type="button"
              >
                {showPassword ? <EyeOff size={20} /> : <Eye size={20} />}
              </button>
            </div>
            {errors.password ? (
              <p className="mt-2 text-sm text-red-600">{errors.password.message}</p>
            ) : null}
          </div>

          <div className="flex items-center justify-between gap-3">
            <label className="flex cursor-pointer items-center gap-2.5 text-base text-neutral-700">
              <input
                className="h-5 w-5 rounded border-neutral-300 accent-amber-500"
                type="checkbox"
                {...register('rememberMe')}
              />
              Ghi nhớ đăng nhập
            </label>
            <RouterLink
              className="text-base font-medium text-amber-700 underline-offset-2 transition hover:text-amber-800 hover:underline"
              to="/reset-password"
            >
              Quên mật khẩu?
            </RouterLink>
          </div>

          <motion.button
            className="flex h-14 w-full cursor-pointer items-center justify-center gap-3 rounded-xl bg-neutral-900 text-base font-semibold text-white transition hover:bg-neutral-800 disabled:cursor-not-allowed disabled:opacity-50"
            disabled={isSubmitting}
            type="submit"
            data-testid="login-submit"
            whileHover={isSubmitting ? {} : { scale: 1.01 }}
            whileTap={isSubmitting ? {} : { scale: 0.99 }}
          >
            {isSubmitting ? (
              <span className="h-5 w-5 animate-spin rounded-full border-2 border-white/30 border-t-white" />
            ) : (
              <>
                Đăng nhập
                <span className="grid size-9 place-items-center rounded-full bg-amber-400 text-neutral-950">
                  <ArrowUpRight size={18} strokeWidth={2.4} />
                </span>
              </>
            )}
          </motion.button>

          <div className="relative my-1 flex items-center">
            <div className="h-px flex-1 bg-neutral-200" />
            <span className="mx-3 text-sm font-medium text-neutral-500">HOẶC</span>
            <div className="h-px flex-1 bg-neutral-200" />
          </div>

          <motion.button
            className={`flex h-14 w-full items-center justify-center gap-3 rounded-xl border text-base font-semibold transition ${
              env.googleClientId
                ? 'cursor-pointer border-neutral-300 bg-white text-neutral-800 hover:bg-neutral-50'
                : 'cursor-not-allowed border-neutral-200 bg-neutral-100 text-neutral-400'
            }`}
            disabled={!env.googleClientId}
            onClick={() => env.googleClientId && googleAuth()}
            type="button"
            whileHover={env.googleClientId ? { scale: 1.01 } : {}}
            whileTap={env.googleClientId ? { scale: 0.99 } : {}}
          >
            <img
              alt="Google"
              className="h-5 w-5"
              src="https://www.gstatic.com/firebasejs/ui/2.0.0/images/auth/google.svg"
            />
            Tiếp tục với Google
          </motion.button>
        </motion.form>

        <motion.div className="mt-8 space-y-4 text-center" variants={fadeUpMotion}>
          <p className="text-base text-neutral-600">
            Chưa có tài khoản?{' '}
            <RouterLink
              className="font-semibold text-amber-700 underline underline-offset-2 transition hover:text-amber-800"
              to="/register"
            >
              Đăng ký
            </RouterLink>
          </p>

          <div className="flex items-center justify-center gap-3 text-sm text-neutral-500">
            <RouterLink className="underline-offset-2 transition hover:text-neutral-800 hover:underline" to="/privacy-policy">
              Chính sách bảo mật
            </RouterLink>
            <span>•</span>
            <RouterLink className="underline-offset-2 transition hover:text-neutral-800 hover:underline" to="/terms-of-service">
              Điều khoản sử dụng
            </RouterLink>
          </div>

          <div className="flex items-center justify-center gap-2.5 rounded-xl border border-neutral-200 bg-neutral-50 px-4 py-3">
            <Smartphone className="shrink-0 text-neutral-500" size={18} />
            <p className="text-sm leading-5 text-neutral-600">
              Phụ huynh, giáo viên và hướng dẫn viên vui lòng dùng ứng dụng VentourKids trên điện thoại.
            </p>
          </div>
        </motion.div>
      </motion.main>
    </motion.div>
  )
}

export default LoginPage
