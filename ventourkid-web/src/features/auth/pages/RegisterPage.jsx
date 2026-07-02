import { ArrowLeft, ArrowUpRight, CheckCircle2, Circle, Compass, Eye, EyeOff, X } from 'lucide-react'
import { motion, AnimatePresence } from 'motion/react'
import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { toast } from 'sonner'

import { registerParent, sendRegisterOtp } from '../api/authApi'

const heroVideo = '/videos/home-banner.mp4'

const SPECIAL_CHARACTERS = '-!@#$%^&*()+?'
const TERMS_VERSION = '2026-06-22-v1'
const VIETNAM_PHONE_MESSAGE = 'Enter a valid Vietnamese phone number, e.g. 0912345678 or +84912345678.'

const initialForm = {
  phoneNumber: '',
  fullName: '',
  email: '',
  password: '',
  otpCode: '',
  termsAccepted: false,
}

const passwordRules = [
  {
    id: 'length',
    label: 'Contain 8 to 30 characters',
    test: (value) => value.length >= 8 && value.length <= 30,
  },
  {
    id: 'case',
    label: 'Contain both lower and uppercase letters',
    test: (value) => /[a-z]/.test(value) && /[A-Z]/.test(value),
  },
  {
    id: 'number',
    label: 'Contain 1 number',
    test: (value) => /\d/.test(value),
  },
  {
    id: 'special',
    label: `Contain 1 special character ${SPECIAL_CHARACTERS}`,
    test: (value) => /[-!@#$%^&*()+?]/.test(value),
  },
]

function normalizePhoneNumber(value) {
  return value.trim().replace(/[\s().-]/g, '')
}

function isVietnamPhoneNumber(value) {
  const normalized = normalizePhoneNumber(value)
  return /^(0[35789]\d{8}|\+84[35789]\d{8}|84[35789]\d{8}|0084[35789]\d{8})$/.test(normalized)
}

const termsSections = [
  {
    title: '1. Phạm vi dịch vụ',
    body: 'VentourKids hỗ trợ phụ huynh, nhà trường và đội ngũ vận hành quản lý tour trẻ em, bao gồm đăng ký tour, hồ sơ, đồng ý, điểm danh, theo dõi GPS/LBS, sự cố, hình ảnh, livestream, thông báo và báo cáo sau tour.',
  },
  {
    title: '2. Tài khoản người dùng',
    body: 'Bạn cam kết cung cấp thông tin đăng ký chính xác, bảo mật mật khẩu/OTP và không chia sẻ tài khoản cho người không được ủy quyền. Mọi hành động phát sinh từ tài khoản của bạn có thể được ghi nhận để đảm bảo an toàn và truy vết.',
  },
  {
    title: '3. Dữ liệu cá nhân và dữ liệu trẻ em',
    body: 'Ứng dụng có thể xử lý họ tên, số điện thoại, email, liên kết phụ huynh-học sinh, hồ sơ, trạng thái đồng ý, điểm danh, vị trí thiết bị, hình ảnh/video, thông tin sự cố, thông báo và nhật ký hệ thống cho mục đích tổ chức tour, bảo vệ an toàn, hỗ trợ người dùng và lập báo cáo.',
  },
  {
    title: '4. Quản lý đồng ý riêng biệt',
    body: 'Các phạm vi như điểm danh bằng khuôn mặt, tracker cá nhân cho trẻ được chọn, hình ảnh/livestream và tham gia chuyến đi được quản lý riêng. Phụ huynh/người giám hộ có thể cấp hoặc rút đồng ý theo quyền được cấp; khi pháp luật yêu cầu, hệ thống có thể cần xác nhận bổ sung từ trẻ hoặc người đại diện hợp pháp. Việc rút đồng ý có thể làm hạn chế một số tính năng liên quan.',
  },
  {
    title: '5. Hình ảnh, livestream và nội dung tải lên',
    body: 'Người dùng chỉ được tải lên nội dung phù hợp, không xâm phạm quyền riêng tư, danh dự hoặc an toàn của trẻ em và bên thứ ba. VentourKids có thể ẩn, gỡ bỏ hoặc hạn chế nội dung vi phạm điều khoản, yêu cầu hợp lệ của nhà trường hoặc quy định pháp luật.',
  },
  {
    title: '6. Thông báo và liên lạc',
    body: 'Bạn đồng ý nhận OTP, thông báo tài khoản, tài liệu, đồng ý, lịch trình, điểm danh, sự cố, cảnh báo và các thông tin vận hành cần thiết qua kênh ứng dụng, email, SMS hoặc kênh thông báo được cấu hình.',
  },
  {
    title: '7. An toàn và giới hạn dịch vụ',
    body: 'VentourKids là công cụ hỗ trợ giám sát và vận hành, không thay thế trách nhiệm chăm sóc trực tiếp của nhà trường, đơn vị tổ chức tour, giáo viên hoặc hướng dẫn viên. Dữ liệu vị trí/thiết bị có thể chậm trễ, thiếu chính xác hoặc gián đoạn do mạng, pin, thiết bị hoặc điều kiện môi trường.',
  },
  {
    title: '8. Quyền của người dùng',
    body: 'Bạn có thể cập nhật hồ sơ, yêu cầu hỗ trợ, rút đồng ý hoặc yêu cầu ẩn danh/xóa dữ liệu theo quy trình của hệ thống và quy định áp dụng. Một số dữ liệu có thể được lưu lại trong thời gian cần thiết cho bảo mật, kiểm toán, giải quyết tranh chấp hoặc nghĩa vụ vận hành.',
  },
  {
    title: '9. Tạm ngừng hoặc chấm dứt tài khoản',
    body: 'Tài khoản có thể bị khóa, tạm ngừng hoặc hạn chế khi có dấu hiệu gian lận, truy cập trái phép, lạm dụng hệ thống, gây hại cho trẻ em, xâm phạm quyền riêng tư hoặc vi phạm điều khoản này.',
  },
  {
    title: '10. Cập nhật điều khoản',
    body: 'VentourKids có thể cập nhật điều khoản để phù hợp với thay đổi sản phẩm, yêu cầu vận hành hoặc quy định pháp lý. Phiên bản điều khoản đang áp dụng cho đăng ký này là ' + TERMS_VERSION + '.',
  },
]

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

const stepSlide = {
  hidden: { opacity: 0, x: 32 },
  show: { opacity: 1, x: 0, transition: { duration: 0.42, ease: 'easeOut' } },
  exit: { opacity: 0, x: -32, transition: { duration: 0.28, ease: 'easeIn' } },
}

function RegisterPage() {
  const [form, setForm] = useState(initialForm)
  const [registrationChannel, setRegistrationChannel] = useState('phone')
  const [step, setStep] = useState('details')
  const [isSubmitting, setIsSubmitting] = useState(false)
  const [showPassword, setShowPassword] = useState(false)
  const [showTerms, setShowTerms] = useState(false)
  const navigate = useNavigate()

  const evaluatedPasswordRules = passwordRules.map((rule) => ({
    ...rule,
    isMet: rule.test(form.password),
  }))
  const isPasswordValid = evaluatedPasswordRules.every((rule) => rule.isMet)
  const isPhoneValid = isVietnamPhoneNumber(form.phoneNumber)
  const isEmailValid = /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email.trim())
  const identifier = registrationChannel === 'phone' ? form.phoneNumber : form.email
  const isIdentifierValid = registrationChannel === 'phone' ? isPhoneValid : isEmailValid
  const shouldShowPhoneError = registrationChannel === 'phone' && form.phoneNumber.trim().length > 0 && !isPhoneValid
  const shouldShowEmailError = registrationChannel === 'email' && form.email.trim().length > 0 && !isEmailValid
  const canSubmitDetails = isPasswordValid && form.termsAccepted && isIdentifierValid

  const updateField = (field) => (event) => {
    setForm((value) => ({ ...value, [field]: event.target.value }))
  }

  const updateCheckbox = (field) => (event) => {
    setForm((value) => ({ ...value, [field]: event.target.checked }))
  }

  const submitDetails = async (event) => {
    event.preventDefault()
    if (!isIdentifierValid) {
      toast.error(registrationChannel === 'phone' ? VIETNAM_PHONE_MESSAGE : 'Enter a valid email address.')
      return
    }
    if (!isPasswordValid) {
      toast.error('Password does not meet all requirements.')
      return
    }
    if (!form.termsAccepted) {
      toast.error('Please accept the Terms & Conditions.')
      return
    }
    setIsSubmitting(true)
    try {
      await sendRegisterOtp({ identifier })
      setStep('otp')
      toast.success(`Verification code sent to your ${registrationChannel === 'phone' ? 'phone' : 'email'}.`)
    } catch (error) {
      toast.error(error.message || 'Unable to send verification code.')
    } finally {
      setIsSubmitting(false)
    }
  }

  const submitOtp = async (event) => {
    event.preventDefault()
    if (!canSubmitDetails) {
      toast.error('Please complete password requirements and accept the Terms & Conditions.')
      return
    }
    setIsSubmitting(true)
    try {
      await registerParent({ ...form, identifier })
      toast.success('Account registered successfully.')
      navigate('/login', { replace: true })
    } catch (error) {
      toast.error(error.message || 'Unable to register account.')
    } finally {
      setIsSubmitting(false)
    }
  }

  return (
    <motion.div
      animate="show"
      className="relative flex min-h-screen items-center justify-center overflow-hidden bg-neutral-950 px-4 py-10"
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
        className="absolute inset-0 bg-gradient-to-b from-black/35 via-black/22 to-black/55"
        variants={videoMotion}
      />
      <motion.div
        className="absolute inset-0 bg-[radial-gradient(circle_at_30%_0%,rgba(255,137,75,0.14),transparent_45%)]"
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

      {/* ── Register card ── */}
      <motion.div
        className="relative z-10 mx-auto w-full max-w-[440px] rounded-[28px] border border-white/20 bg-white/10 p-8 shadow-[0_32px_80px_rgba(0,0,0,0.38)] backdrop-blur-xl sm:p-10"
        variants={fadeUpMotion}
      >
        {/* Back to login */}
        <motion.button
          className="mb-6 flex items-center gap-2 text-sm font-medium text-white/60 transition hover:text-white"
          onClick={() => navigate('/login')}
          type="button"
          whileHover={{ x: -3 }}
        >
          <ArrowLeft size={16} />
          Back to login
        </motion.button>

        {/* Header */}
        <div className="mb-6">
          <h1 className="text-2xl font-semibold text-white">Create parent account</h1>
          <p className="mt-2 text-sm leading-6 text-white/65">
            {step === 'details'
              ? 'Choose email or phone to receive your 6-digit code.'
              : `Enter the 6-digit code sent to your ${registrationChannel === 'phone' ? 'phone' : 'email'}.`}
          </p>
          {step === 'details' && (
            <p className="mt-2 text-xs text-white/50">
              Đại diện trường học?{' '}
              <button 
                type="button" 
                onClick={() => navigate('/register/school')}
                className="font-medium text-white underline hover:text-white/80"
              >
                Đăng ký tại đây
              </button>
            </p>
          )}
        </div>

        {/* Step indicator */}
        <div className="mb-6 flex items-center gap-2">
          <div className={`h-1.5 flex-1 rounded-full transition-all duration-500 ${step === 'details' ? 'bg-white/60' : 'bg-white'}`} />
          <div className={`h-1.5 flex-1 rounded-full transition-all duration-500 ${step === 'otp' ? 'bg-white' : 'bg-white/20'}`} />
        </div>

        <AnimatePresence mode="wait">
          {step === 'details' ? (
            <motion.form
              animate="show"
              className="space-y-4"
              exit="exit"
              initial="hidden"
              key="details"
              onSubmit={submitDetails}
              variants={stepSlide}
            >
              {/* Full name */}
              <div>
                <label className="mb-1.5 block text-xs font-medium text-white/70">Full name</label>
                <input
                  className="h-12 w-full rounded-xl border border-white/20 bg-white/10 px-4 text-sm text-white placeholder-white/35 outline-none backdrop-blur-sm transition focus:border-white/50 focus:bg-white/15"
                  onChange={updateField('fullName')}
                  placeholder="Full name"
                  required
                  value={form.fullName}
                />
              </div>

              {/* Channel toggle */}
              <div>
                <label className="mb-1.5 block text-xs font-medium text-white/70">Contact method</label>
                <div className="grid grid-cols-2 gap-1 rounded-xl border border-white/20 bg-white/8 p-1">
                  {['phone', 'email'].map((channel) => (
                    <button
                      className={`h-10 rounded-lg text-sm font-medium transition ${
                        registrationChannel === channel
                          ? 'bg-white text-neutral-950 shadow-sm'
                          : 'text-white/60 hover:text-white'
                      }`}
                      key={channel}
                      onClick={() => setRegistrationChannel(channel)}
                      type="button"
                    >
                      {channel === 'phone' ? 'Phone / SMS' : 'Email'}
                    </button>
                  ))}
                </div>
              </div>

              {/* Phone or Email */}
              {registrationChannel === 'phone' ? (
                <div>
                  <label className="mb-1.5 block text-xs font-medium text-white/70">Phone number</label>
                  <input
                    aria-invalid={shouldShowPhoneError}
                    autoComplete="tel"
                    className={`h-12 w-full rounded-xl border bg-white/10 px-4 text-sm text-white placeholder-white/35 outline-none backdrop-blur-sm transition focus:bg-white/15 ${
                      shouldShowPhoneError ? 'border-red-400/60 focus:border-red-400' : 'border-white/20 focus:border-white/50'
                    }`}
                    inputMode="tel"
                    onChange={updateField('phoneNumber')}
                    placeholder="Phone number"
                    required
                    value={form.phoneNumber}
                  />
                  {shouldShowPhoneError ? (
                    <p className="mt-1.5 text-xs text-red-300">{VIETNAM_PHONE_MESSAGE}</p>
                  ) : null}
                </div>
              ) : (
                <div>
                  <label className="mb-1.5 block text-xs font-medium text-white/70">Email</label>
                  <input
                    aria-invalid={shouldShowEmailError}
                    className={`h-12 w-full rounded-xl border bg-white/10 px-4 text-sm text-white placeholder-white/35 outline-none backdrop-blur-sm transition focus:bg-white/15 ${
                      shouldShowEmailError ? 'border-red-400/60 focus:border-red-400' : 'border-white/20 focus:border-white/50'
                    }`}
                    onChange={updateField('email')}
                    placeholder="Email"
                    required
                    type="email"
                    value={form.email}
                  />
                  {shouldShowEmailError ? (
                    <p className="mt-1.5 text-xs text-red-300">Enter a valid email address.</p>
                  ) : null}
                </div>
              )}

              {/* Password */}
              <div>
                <label className="mb-1.5 block text-xs font-medium text-white/70">Password</label>
                <div className="relative">
                  <input
                    className="h-12 w-full rounded-xl border border-white/20 bg-white/10 px-4 pr-12 text-sm text-white placeholder-white/35 outline-none backdrop-blur-sm transition focus:border-white/50 focus:bg-white/15"
                    onChange={updateField('password')}
                    placeholder="Password"
                    required
                    type={showPassword ? 'text' : 'password'}
                    value={form.password}
                  />
                  <button
                    className="absolute right-4 top-1/2 -translate-y-1/2 text-white/40 transition hover:text-white/70"
                    onClick={() => setShowPassword((v) => !v)}
                    type="button"
                  >
                    {showPassword ? <EyeOff size={17} /> : <Eye size={17} />}
                  </button>
                </div>
              </div>

              {/* Password rules */}
              <ul className="space-y-1.5">
                {evaluatedPasswordRules.map((rule) => (
                  <li className="flex items-center gap-2 text-xs" key={rule.id}>
                    {rule.isMet ? (
                      <CheckCircle2 className="shrink-0 text-emerald-400" size={15} />
                    ) : (
                      <Circle className="shrink-0 text-white/30" size={15} />
                    )}
                    <span className={rule.isMet ? 'text-white/70' : 'text-white/40'}>{rule.label}</span>
                  </li>
                ))}
              </ul>

              {/* Terms */}
              <label className="flex cursor-pointer items-start gap-3 rounded-xl border border-white/15 bg-white/5 p-4 text-sm text-white/70 backdrop-blur-sm">
                <input
                  checked={form.termsAccepted}
                  className="mt-0.5 h-4 w-4 shrink-0 accent-white"
                  onChange={updateCheckbox('termsAccepted')}
                  required
                  type="checkbox"
                />
                <span>
                  Tôi đã đọc và đồng ý với{' '}
                  <button
                    className="font-semibold text-white underline underline-offset-4 transition hover:text-white/80"
                    onClick={() => setShowTerms(true)}
                    type="button"
                  >
                    Điều khoản &amp; Điều kiện sử dụng
                  </button>{' '}
                  của VentourKids.
                </span>
              </label>

              {/* Submit */}
              <motion.button
                className="flex h-12 w-full items-center justify-center gap-3 rounded-full border border-white/25 bg-white/15 text-sm font-semibold text-white shadow-[inset_0_1px_0_rgba(255,255,255,0.18)] backdrop-blur-sm transition disabled:opacity-50"
                disabled={isSubmitting || !canSubmitDetails}
                type="submit"
                whileHover={isSubmitting || !canSubmitDetails ? {} : { scale: 1.02 }}
                whileTap={isSubmitting || !canSubmitDetails ? {} : { scale: 0.98 }}
              >
                {isSubmitting ? (
                  <span className="h-5 w-5 animate-spin rounded-full border-2 border-white/30 border-t-white" />
                ) : (
                  <>
                    Sign Up
                    <span className="grid size-8 place-items-center rounded-full bg-white text-neutral-950">
                      <ArrowUpRight size={17} strokeWidth={2.2} />
                    </span>
                  </>
                )}
              </motion.button>
            </motion.form>
          ) : (
            <motion.form
              animate="show"
              className="space-y-4"
              exit="exit"
              initial="hidden"
              key="otp"
              onSubmit={submitOtp}
              variants={stepSlide}
            >
              <div>
                <label className="mb-1.5 block text-xs font-medium text-white/70">Verification code</label>
                <input
                  className="h-14 w-full rounded-xl border border-white/20 bg-white/10 px-4 text-center text-2xl tracking-[0.45em] text-white placeholder-white/25 outline-none backdrop-blur-sm transition focus:border-white/50 focus:bg-white/15"
                  inputMode="numeric"
                  maxLength={6}
                  onChange={updateField('otpCode')}
                  placeholder="000000"
                  required
                  value={form.otpCode}
                />
              </div>

              <motion.button
                className="flex h-12 w-full items-center justify-center gap-3 rounded-full border border-white/25 bg-white/15 text-sm font-semibold text-white shadow-[inset_0_1px_0_rgba(255,255,255,0.18)] backdrop-blur-sm transition disabled:opacity-50"
                disabled={isSubmitting || !canSubmitDetails}
                type="submit"
                whileHover={isSubmitting || !canSubmitDetails ? {} : { scale: 1.02 }}
                whileTap={isSubmitting || !canSubmitDetails ? {} : { scale: 0.98 }}
              >
                {isSubmitting ? (
                  <span className="h-5 w-5 animate-spin rounded-full border-2 border-white/30 border-t-white" />
                ) : (
                  <>
                    Create account
                    <span className="grid size-8 place-items-center rounded-full bg-white text-neutral-950">
                      <ArrowUpRight size={17} strokeWidth={2.2} />
                    </span>
                  </>
                )}
              </motion.button>

              <button
                className="flex h-12 w-full items-center justify-center rounded-full border border-white/20 text-sm font-medium text-white/70 backdrop-blur-sm transition hover:border-white/40 hover:text-white disabled:opacity-50"
                disabled={isSubmitting}
                onClick={submitDetails}
                type="button"
              >
                Resend code
              </button>
            </motion.form>
          )}
        </AnimatePresence>
      </motion.div>

      {/* ── Terms modal ── */}
      <AnimatePresence>
        {showTerms ? (
          <motion.div
            animate={{ opacity: 1 }}
            className="fixed inset-0 z-50 flex items-end bg-black/60 px-4 py-6 backdrop-blur-sm sm:items-center sm:justify-center"
            exit={{ opacity: 0 }}
            initial={{ opacity: 0 }}
            transition={{ duration: 0.22 }}
          >
            <motion.section
              animate={{ opacity: 1, y: 0 }}
              className="max-h-[88vh] w-full max-w-[680px] overflow-hidden rounded-[24px] border border-white/15 bg-white/10 shadow-[0_32px_80px_rgba(0,0,0,0.55)] backdrop-blur-xl"
              exit={{ opacity: 0, y: 32 }}
              initial={{ opacity: 0, y: 32 }}
              transition={{ duration: 0.3, ease: 'easeOut' }}
            >
              <div className="flex items-start justify-between border-b border-white/15 px-6 py-5">
                <div>
                  <h2 className="text-lg font-semibold text-white">Điều khoản &amp; Điều kiện sử dụng VentourKids</h2>
                  <p className="mt-1 text-xs text-white/45">Version {TERMS_VERSION}</p>
                </div>
                <button
                  aria-label="Close terms"
                  className="rounded-full p-2 text-white/50 transition hover:bg-white/10 hover:text-white"
                  onClick={() => setShowTerms(false)}
                  type="button"
                >
                  <X size={20} />
                </button>
              </div>

              <div className="max-h-[56vh] space-y-4 overflow-y-auto px-6 py-5 text-sm leading-7 text-white/70">
                {termsSections.map((section) => (
                  <section key={section.title}>
                    <h3 className="font-semibold text-white">{section.title}</h3>
                    <p className="mt-1">{section.body}</p>
                  </section>
                ))}
              </div>

              <div className="border-t border-white/15 px-6 py-4">
                <motion.button
                  className="flex h-12 w-full items-center justify-center gap-3 rounded-full border border-white/25 bg-white/15 text-sm font-semibold text-white shadow-[inset_0_1px_0_rgba(255,255,255,0.18)] backdrop-blur-sm transition"
                  onClick={() => {
                    setForm((value) => ({ ...value, termsAccepted: true }))
                    setShowTerms(false)
                  }}
                  type="button"
                  whileHover={{ scale: 1.02 }}
                  whileTap={{ scale: 0.98 }}
                >
                  Đồng ý
                  <span className="grid size-8 place-items-center rounded-full bg-white text-neutral-950">
                    <ArrowUpRight size={17} strokeWidth={2.2} />
                  </span>
                </motion.button>
              </div>
            </motion.section>
          </motion.div>
        ) : null}
      </AnimatePresence>
    </motion.div>
  )
}

export default RegisterPage
