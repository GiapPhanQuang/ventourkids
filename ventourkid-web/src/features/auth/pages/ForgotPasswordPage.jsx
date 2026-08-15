import { useMemo, useState } from 'react'
import { ArrowLeft, ArrowRight, CheckCircle2, Compass, Eye, EyeOff, KeyRound, Lock, Mail, ShieldCheck } from 'lucide-react'
import { motion } from 'motion/react'
import { Link as RouterLink, useNavigate } from 'react-router-dom'
import { toast } from 'sonner'
import { z } from 'zod'

import { resetPassword, sendPasswordResetOtp } from '../api/authApi'

const heroVideo = '/videos/home-banner.mp4'

const passwordRules = [
  { label: 'Ít nhất 8 ký tự', test: (value) => value.length >= 8 },
  { label: 'Có chữ cái', test: (value) => /[A-Za-zÀ-ỹ]/.test(value) },
  { label: 'Có chữ số', test: (value) => /\d/.test(value) },
  { label: 'Có ký tự đặc biệt', test: (value) => /[!@#$%^&*(),.?":{}|<>_\-+=/\\[\];`~]/.test(value) },
]

const emailSchema = z.object({
  email: z.string().trim().min(1, 'Vui lòng nhập email.').email('Email không hợp lệ.'),
})

const resetSchema = z.object({
  email: z.string().trim().min(1, 'Vui lòng nhập email.').email('Email không hợp lệ.'),
  otpCode: z.string().trim().regex(/^\d{6}$/, 'Mã xác nhận gồm 6 chữ số.'),
  newPassword: z.string().superRefine((value, context) => {
    if (!passwordRules.every((rule) => rule.test(value))) {
      context.addIssue({
        code: 'custom',
        message: 'Mật khẩu cần đủ 8 ký tự, có chữ cái, chữ số và ký tự đặc biệt.',
      })
    }
  }),
  confirmPassword: z.string().min(1, 'Vui lòng nhập lại mật khẩu mới.'),
}).refine((data) => data.newPassword === data.confirmPassword, {
  path: ['confirmPassword'],
  message: 'Mật khẩu xác nhận không khớp.',
})

const containerMotion = {
  hidden: { opacity: 0 },
  show: {
    opacity: 1,
    transition: { duration: 0.5, ease: 'easeOut', staggerChildren: 0.08 },
  },
}

const fadeUpMotion = {
  hidden: { opacity: 0, y: 24 },
  show: { opacity: 1, y: 0, transition: { duration: 0.6, ease: 'easeOut' } },
}

const videoMotion = {
  hidden: { opacity: 0, scale: 1.04 },
  show: { opacity: 1, scale: 1, transition: { duration: 1.1, ease: 'easeOut' } },
}

function firstError(errors, field) {
  return errors[field]?.[0] || ''
}

function mapResetError(error, fallback) {
  const code = error?.details?.code
  const messages = {
    AUTH_OTP_INVALID: 'Mã xác nhận không đúng.',
    AUTH_OTP_EXPIRED: 'Mã xác nhận đã hết hạn. Vui lòng gửi lại mã mới.',
    AUTH_OTP_LOCKED: 'Bạn đã nhập sai mã quá số lần cho phép. Vui lòng gửi lại mã mới.',
    AUTH_OTP_RESEND_TOO_SOON: 'Vui lòng chờ trước khi gửi lại mã.',
    AUTH_RATE_LIMITED: 'Bạn thao tác quá nhanh. Vui lòng thử lại sau.',
    AUTH_PASSWORD_CONFIRM_MISMATCH: 'Mật khẩu xác nhận không khớp.',
  }
  return messages[code] || error?.message || fallback
}

function ForgotPasswordPage() {
  const navigate = useNavigate()
  const [step, setStep] = useState('email')
  const [email, setEmail] = useState('')
  const [otpCode, setOtpCode] = useState('')
  const [newPassword, setNewPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [showPassword, setShowPassword] = useState(false)
  const [showConfirmPassword, setShowConfirmPassword] = useState(false)
  const [fieldErrors, setFieldErrors] = useState({})
  const [serverError, setServerError] = useState('')
  const [sendingOtp, setSendingOtp] = useState(false)
  const [resetting, setResetting] = useState(false)

  const evaluatedRules = useMemo(() => passwordRules.map((rule) => ({
    ...rule,
    isMet: rule.test(newPassword),
  })), [newPassword])

  const handleSendOtp = async (event) => {
    event.preventDefault()
    setServerError('')
    const parsed = emailSchema.safeParse({ email })
    if (!parsed.success) {
      setFieldErrors(parsed.error.flatten().fieldErrors)
      return
    }
    setFieldErrors({})
    setSendingOtp(true)
    try {
      await sendPasswordResetOtp({ email: parsed.data.email })
      setEmail(parsed.data.email)
      setStep('reset')
      toast.success('Nếu email tồn tại, mã xác nhận đã được gửi.')
    } catch (error) {
      setServerError(mapResetError(error, 'Không thể gửi mã xác nhận. Vui lòng thử lại.'))
    } finally {
      setSendingOtp(false)
    }
  }

  const handleResetPassword = async (event) => {
    event.preventDefault()
    setServerError('')
    if (confirmPassword && newPassword !== confirmPassword) {
      setFieldErrors({ confirmPassword: ['Mật khẩu xác nhận không khớp.'] })
      return
    }
    const parsed = resetSchema.safeParse({
      email,
      otpCode,
      newPassword,
      confirmPassword,
    })
    if (!parsed.success) {
      setFieldErrors(parsed.error.flatten().fieldErrors)
      return
    }
    setFieldErrors({})
    setResetting(true)
    try {
      await resetPassword(parsed.data)
      toast.success('Cập nhật mật khẩu thành công.')
      setStep('success')
    } catch (error) {
      setServerError(mapResetError(error, 'Không thể cập nhật mật khẩu. Vui lòng thử lại.'))
    } finally {
      setResetting(false)
    }
  }

  const resendOtp = async () => {
    setServerError('')
    setFieldErrors({})
    setSendingOtp(true)
    try {
      await sendPasswordResetOtp({ email })
      toast.success('Mã xác nhận mới đã được gửi.')
    } catch (error) {
      setServerError(mapResetError(error, 'Không thể gửi lại mã xác nhận.'))
    } finally {
      setSendingOtp(false)
    }
  }

  return (
    <motion.div
      animate="show"
      className="relative flex min-h-screen items-center justify-center overflow-hidden bg-neutral-950 px-4 py-8"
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

      <motion.div className="absolute inset-0 bg-gradient-to-b from-black/30 via-black/25 to-black/55" variants={videoMotion} />
      <motion.div
        className="absolute inset-0 bg-[radial-gradient(circle_at_50%_0%,rgba(255,255,255,0.08),transparent_55%),radial-gradient(circle_at_78%_16%,rgba(255,137,75,0.16),transparent_40%)]"
        variants={videoMotion}
      />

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

      <motion.main
        className="relative z-10 mx-auto w-full max-w-[440px] rounded-[28px] border border-white/20 bg-white/10 p-8 shadow-[0_32px_80px_rgba(0,0,0,0.35)] backdrop-blur-xl sm:p-10"
        variants={fadeUpMotion}
      >
        <motion.div className="mb-7 text-center" variants={fadeUpMotion}>
          <div className="mx-auto mb-4 grid size-12 place-items-center rounded-full border border-white/20 bg-white/10 text-white">
            {step === 'email' ? <Mail size={25} /> : <ShieldCheck size={25} />}
          </div>
          <h1 className="text-2xl font-semibold text-white">Quên mật khẩu</h1>
          <p className="mt-2 text-sm leading-6 text-white/70">
            {step === 'email'
              ? 'Nhập email tài khoản để nhận mã xác nhận.'
              : 'Nhập mã trong email và mật khẩu mới để hoàn tất.'}
          </p>
        </motion.div>

        {serverError ? (
          <motion.div
            className="mb-4 rounded-xl border border-red-400/30 bg-red-500/15 px-4 py-3 text-sm text-red-200 backdrop-blur-sm"
            variants={fadeUpMotion}
          >
            {serverError}
          </motion.div>
        ) : null}

        {step === 'email' ? (
          <motion.form className="space-y-4" noValidate onSubmit={handleSendOtp} variants={fadeUpMotion}>
            <div>
              <label className="mb-1.5 block text-xs font-medium text-white/70">Email tài khoản</label>
              <div className="relative">
                <Mail className="pointer-events-none absolute left-4 top-1/2 -translate-y-1/2 text-white/40" size={17} />
                <input
                  autoComplete="email"
                  autoFocus
                  className={`h-12 w-full rounded-xl border bg-white/10 pl-11 pr-4 text-sm text-white placeholder-white/35 outline-none backdrop-blur-sm transition focus:bg-white/15 ${
                    firstError(fieldErrors, 'email')
                      ? 'border-red-400/60 focus:border-red-400'
                      : 'border-white/20 focus:border-white/50'
                  }`}
                  onChange={(event) => setEmail(event.target.value)}
                  placeholder="name@school.edu.vn"
                  type="email"
                  value={email}
                />
              </div>
              {firstError(fieldErrors, 'email') ? (
                <p className="mt-1.5 text-xs text-red-300">{firstError(fieldErrors, 'email')}</p>
              ) : null}
            </div>

            <motion.button
              className="flex h-12 w-full items-center justify-center gap-3 rounded-full border border-white/25 bg-white/15 text-sm font-semibold text-white shadow-[inset_0_1px_0_rgba(255,255,255,0.18)] backdrop-blur-sm transition disabled:opacity-50"
              disabled={sendingOtp}
              type="submit"
              whileHover={sendingOtp ? {} : { scale: 1.02 }}
              whileTap={sendingOtp ? {} : { scale: 0.98 }}
            >
              {sendingOtp ? (
                <span className="h-5 w-5 animate-spin rounded-full border-2 border-white/30 border-t-white" />
              ) : (
                <>
                  Gửi mã xác nhận
                  <span className="grid size-8 place-items-center rounded-full bg-white text-neutral-950">
                    <ArrowRight size={17} strokeWidth={2.2} />
                  </span>
                </>
              )}
            </motion.button>
          </motion.form>
        ) : step === 'reset' ? (
          <motion.form className="space-y-4" noValidate onSubmit={handleResetPassword} variants={fadeUpMotion}>
            <div className="rounded-xl border border-white/10 bg-white/5 px-4 py-3 text-sm text-white/70">
              Mã xác nhận đã được gửi tới <span className="font-medium text-white">{email}</span>.
            </div>

            <div>
              <label className="mb-1.5 block text-xs font-medium text-white/70">Mã xác nhận</label>
              <div className="relative">
                <KeyRound className="pointer-events-none absolute left-4 top-1/2 -translate-y-1/2 text-white/40" size={17} />
                <input
                  autoComplete="one-time-code"
                  className={`h-12 w-full rounded-xl border bg-white/10 pl-11 pr-4 text-sm tracking-[0.28em] text-white placeholder-white/35 outline-none backdrop-blur-sm transition focus:bg-white/15 ${
                    firstError(fieldErrors, 'otpCode')
                      ? 'border-red-400/60 focus:border-red-400'
                      : 'border-white/20 focus:border-white/50'
                  }`}
                  inputMode="numeric"
                  maxLength={6}
                  onChange={(event) => setOtpCode(event.target.value.replace(/\D/g, '').slice(0, 6))}
                  placeholder="000000"
                  value={otpCode}
                />
              </div>
              {firstError(fieldErrors, 'otpCode') ? (
                <p className="mt-1.5 text-xs text-red-300">{firstError(fieldErrors, 'otpCode')}</p>
              ) : null}
            </div>

            <div>
              <label className="mb-1.5 block text-xs font-medium text-white/70">Mật khẩu mới</label>
              <div className="relative">
                <Lock className="pointer-events-none absolute left-4 top-1/2 -translate-y-1/2 text-white/40" size={17} />
                <input
                  autoComplete="new-password"
                  className={`h-12 w-full rounded-xl border bg-white/10 pl-11 pr-12 text-sm text-white placeholder-white/35 outline-none backdrop-blur-sm transition focus:bg-white/15 ${
                    firstError(fieldErrors, 'newPassword')
                      ? 'border-red-400/60 focus:border-red-400'
                      : 'border-white/20 focus:border-white/50'
                  }`}
                  onChange={(event) => setNewPassword(event.target.value)}
                  placeholder="••••••••"
                  type={showPassword ? 'text' : 'password'}
                  value={newPassword}
                />
                <button
                  aria-label={showPassword ? 'Ẩn mật khẩu' : 'Hiện mật khẩu'}
                  className="absolute right-4 top-1/2 -translate-y-1/2 text-white/40 transition hover:text-white/70"
                  onClick={() => setShowPassword((value) => !value)}
                  type="button"
                >
                  {showPassword ? <EyeOff size={17} /> : <Eye size={17} />}
                </button>
              </div>
              {firstError(fieldErrors, 'newPassword') ? (
                <p className="mt-1.5 text-xs text-red-300">{firstError(fieldErrors, 'newPassword')}</p>
              ) : null}
            </div>

            <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
              {evaluatedRules.map((rule) => (
                <div
                  className={`flex min-h-9 items-center gap-2 rounded-lg border px-3 text-xs ${
                    rule.isMet
                      ? 'border-emerald-300/30 bg-emerald-400/10 text-emerald-100'
                      : 'border-white/10 bg-white/5 text-white/45'
                  }`}
                  key={rule.label}
                >
                  <CheckCircle2 size={14} />
                  <span>{rule.label}</span>
                </div>
              ))}
            </div>

            <div>
              <label className="mb-1.5 block text-xs font-medium text-white/70">Nhập lại mật khẩu mới</label>
              <div className="relative">
                <Lock className="pointer-events-none absolute left-4 top-1/2 -translate-y-1/2 text-white/40" size={17} />
                <input
                  autoComplete="new-password"
                  className={`h-12 w-full rounded-xl border bg-white/10 pl-11 pr-12 text-sm text-white placeholder-white/35 outline-none backdrop-blur-sm transition focus:bg-white/15 ${
                    (confirmPassword && newPassword !== confirmPassword) || firstError(fieldErrors, 'confirmPassword')
                      ? 'border-red-400/60 focus:border-red-400'
                      : 'border-white/20 focus:border-white/50'
                  }`}
                  onChange={(event) => setConfirmPassword(event.target.value)}
                  placeholder="••••••••"
                  type={showConfirmPassword ? 'text' : 'password'}
                  value={confirmPassword}
                />
                <button
                  aria-label={showConfirmPassword ? 'Ẩn mật khẩu xác nhận' : 'Hiện mật khẩu xác nhận'}
                  className="absolute right-4 top-1/2 -translate-y-1/2 text-white/40 transition hover:text-white/70"
                  onClick={() => setShowConfirmPassword((value) => !value)}
                  type="button"
                >
                  {showConfirmPassword ? <EyeOff size={17} /> : <Eye size={17} />}
                </button>
              </div>
              {confirmPassword && newPassword !== confirmPassword ? (
                <p className="mt-1.5 text-xs font-semibold text-red-300">Mật khẩu xác nhận không khớp.</p>
              ) : firstError(fieldErrors, 'confirmPassword') ? (
                <p className="mt-1.5 text-xs text-red-300">{firstError(fieldErrors, 'confirmPassword')}</p>
              ) : null}
            </div>

            <div className="flex items-center justify-between gap-3">
              <button
                className="text-sm text-white/60 underline-offset-2 transition hover:text-white hover:underline disabled:opacity-50"
                disabled={sendingOtp}
                onClick={resendOtp}
                type="button"
              >
                Gửi lại mã
              </button>
              <button
                className="text-sm text-white/60 underline-offset-2 transition hover:text-white hover:underline"
                onClick={() => setStep('email')}
                type="button"
              >
                Đổi email
              </button>
            </div>

            <motion.button
              className="flex h-12 w-full items-center justify-center gap-3 rounded-full border border-white/25 bg-white/15 text-sm font-semibold text-white shadow-[inset_0_1px_0_rgba(255,255,255,0.18)] backdrop-blur-sm transition disabled:opacity-50"
              disabled={resetting || (Boolean(confirmPassword) && newPassword !== confirmPassword)}
              type="submit"
              whileHover={resetting ? {} : { scale: 1.02 }}
              whileTap={resetting ? {} : { scale: 0.98 }}
            >
              {resetting ? (
                <span className="h-5 w-5 animate-spin rounded-full border-2 border-white/30 border-t-white" />
              ) : (
                <>
                  Cập nhật mật khẩu
                  <span className="grid size-8 place-items-center rounded-full bg-white text-neutral-950">
                    <ArrowRight size={17} strokeWidth={2.2} />
                  </span>
                </>
              )}
            </motion.button>
          </motion.form>
        ) : (
          <div className="space-y-5 text-center">
            <div className="mx-auto grid size-16 place-items-center rounded-full bg-emerald-500/20 text-emerald-300 border border-emerald-400/30">
              <CheckCircle2 size={32} />
            </div>
            <div>
              <h2 className="text-xl font-bold text-white">Đổi mật khẩu thành công!</h2>
              <p className="mt-2 text-sm text-white/70">
                Mật khẩu của bạn đã được cập nhật thành công. Vui lòng đăng nhập lại bằng mật khẩu mới.
              </p>
            </div>
            <motion.button
              className="flex h-12 w-full items-center justify-center gap-2 rounded-full bg-white text-sm font-bold text-neutral-950 shadow-lg transition hover:bg-neutral-100"
              onClick={() => navigate('/login', { replace: true })}
              type="button"
              whileHover={{ scale: 1.02 }}
              whileTap={{ scale: 0.98 }}
            >
              Back to login / Đăng nhập ngay
              <ArrowRight size={18} />
            </motion.button>
          </div>
        )}

        <motion.div className="mt-6 text-center" variants={fadeUpMotion}>
          <RouterLink
            className="inline-flex items-center gap-2 text-sm font-medium text-white/70 underline-offset-2 transition hover:text-white hover:underline"
            to="/login"
          >
            <ArrowLeft size={16} />
            Quay lại đăng nhập
          </RouterLink>
        </motion.div>
      </motion.main>
    </motion.div>
  )
}

export default ForgotPasswordPage
