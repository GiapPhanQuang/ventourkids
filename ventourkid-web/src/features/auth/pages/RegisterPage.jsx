import { ArrowLeft, ArrowUpRight, CheckCircle2, Circle, Compass, Eye, EyeOff, X } from 'lucide-react'
import { motion, AnimatePresence } from 'motion/react'
import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { toast } from 'sonner'

import { registerParent, sendRegisterOtp } from '../api/authApi'
import { USER_ROLES } from '../accessControl'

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
    title: '4. Đồng thuận khuôn mặt và điều khoản chuyến',
    body: 'Điểm danh bằng khuôn mặt cần đồng ý riêng của phụ huynh/người giám hộ và có thể rút lại. GPS xe, ảnh/video nội bộ (không quảng cáo) và livestream nội bộ là điều kiện tham gia chuyến đi, được thông báo trong điều khoản chuyến. Việc rút đồng ý khuôn mặt có thể làm điểm danh chuyển sang hình thức thủ công.',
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

const stepSlide = {
  hidden: { opacity: 0, x: 24 },
  show: { opacity: 1, x: 0, transition: { duration: 0.3, ease: 'easeOut' } },
  exit: { opacity: 0, x: -24, transition: { duration: 0.22, ease: 'easeIn' } },
}

const fieldBase =
  'h-14 w-full rounded-xl border bg-neutral-50 px-4 text-base text-neutral-900 placeholder-neutral-400 outline-none transition focus:bg-white focus:ring-2 focus:ring-amber-500/40'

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

  const [otpTimer, setOtpTimer] = useState(0)

  useEffect(() => {
    let interval = null
    if (otpTimer > 0) {
      interval = setInterval(() => setOtpTimer((t) => t - 1), 1000)
    }
    return () => {
      if (interval) clearInterval(interval)
    }
  }, [otpTimer])

  const startOtpTimer = () => {
    setOtpTimer(60)
  }

  const submitDetails = async (event) => {
    event.preventDefault()
    if (!form.termsAccepted) {
      toast.error('Vui lòng đọc và tích chọn đồng ý với Điều khoản & Điều kiện sử dụng.')
      return
    }
    if (!isIdentifierValid) {
      toast.error(registrationChannel === 'phone' ? VIETNAM_PHONE_MESSAGE : 'Vui lòng nhập địa chỉ email hợp lệ.')
      return
    }
    if (!isPasswordValid) {
      toast.error('Mật khẩu chưa đáp ứng đủ 5 yêu cầu an toàn.')
      return
    }
    setIsSubmitting(true)
    try {
      await sendRegisterOtp({ identifier })
      setStep('otp')
      startOtpTimer()
      toast.success(`Mã xác thực 6 chữ số đã được gửi tới ${registrationChannel === 'phone' ? 'số điện thoại' : 'email'} của bạn.`)
    } catch (error) {
      toast.error(error.message || 'Không thể gửi mã xác thực.')
    } finally {
      setIsSubmitting(false)
    }
  }

  const submitOtp = async (event) => {
    event.preventDefault()
    if (!form.otpCode || form.otpCode.length < 6) {
      toast.error('Vui lòng nhập đủ 6 chữ số mã OTP.')
      return
    }
    setIsSubmitting(true)
    try {
      await registerParent({ ...form, identifier })
      toast.success('Đăng ký tài khoản thành công! Vui lòng đăng nhập.')
      navigate(`/login?email=${encodeURIComponent(form.email || form.phoneNumber)}`, { replace: true })
    } catch (error) {
      toast.error(error.message || 'Đăng ký tài khoản thất bại.')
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

      <motion.div
        className="relative z-10 mx-auto w-full max-w-[480px] rounded-3xl border border-neutral-200 bg-white p-8 shadow-[0_24px_64px_rgba(0,0,0,0.35)] sm:p-10"
        variants={fadeUpMotion}
      >
        <motion.button
          className="mb-6 flex cursor-pointer items-center gap-2 text-base font-semibold text-neutral-600 transition hover:text-neutral-900"
          onClick={() => navigate('/login')}
          type="button"
          whileHover={{ x: -3 }}
        >
          <ArrowLeft size={18} />
          Back to login
        </motion.button>

        <div className="mb-7">
          <h1 className="text-3xl font-bold tracking-tight text-neutral-900">Create parent account</h1>
          <p className="mt-3 text-base leading-7 text-neutral-600">
            {step === 'details'
              ? 'Choose email or phone to receive your 6-digit code.'
              : `Enter the 6-digit code sent to your ${registrationChannel === 'phone' ? 'phone' : 'email'}.`}
          </p>
          {step === 'details' && (
            <p className="mt-3 text-sm leading-6 text-neutral-500">
              Đại diện trường học?{' '}
              <button
                type="button"
                onClick={() => navigate('/register/school')}
                className="cursor-pointer font-semibold text-amber-700 underline underline-offset-2 hover:text-amber-800"
              >
                Đăng ký tại đây
              </button>
            </p>
          )}
        </div>

        <div className="mb-7 flex items-center gap-2">
          <div className={`h-2 flex-1 rounded-full transition-all duration-500 ${step === 'details' ? 'bg-amber-400' : 'bg-neutral-900'}`} />
          <div className={`h-2 flex-1 rounded-full transition-all duration-500 ${step === 'otp' ? 'bg-amber-400' : 'bg-neutral-200'}`} />
        </div>

        <AnimatePresence mode="wait">
          {step === 'details' ? (
            <motion.form
              animate="show"
              className="space-y-5"
              exit="exit"
              initial="hidden"
              key="details"
              onSubmit={submitDetails}
              variants={stepSlide}
            >
              <div>
                <label className="mb-2 block text-sm font-semibold text-neutral-800" htmlFor="register-fullName">
                  Full name
                </label>
                <input
                  className={`${fieldBase} border-neutral-300 focus:border-amber-500`}
                  id="register-fullName"
                  onChange={updateField('fullName')}
                  placeholder="Full name"
                  required
                  value={form.fullName}
                />
              </div>

              <div>
                <label className="mb-2 block text-sm font-semibold text-neutral-800">Contact method</label>
                <div className="grid grid-cols-2 gap-1 rounded-xl border border-neutral-300 bg-neutral-100 p-1">
                  {['phone', 'email'].map((channel) => (
                    <button
                      className={`h-11 cursor-pointer rounded-lg text-base font-semibold transition ${
                        registrationChannel === channel
                          ? 'bg-white text-neutral-900 shadow-sm'
                          : 'text-neutral-500 hover:text-neutral-800'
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

              {registrationChannel === 'phone' ? (
                <div>
                  <label className="mb-2 block text-sm font-semibold text-neutral-800" htmlFor="register-phone">
                    Phone number
                  </label>
                  <input
                    aria-invalid={shouldShowPhoneError}
                    autoComplete="tel"
                    className={`${fieldBase} ${
                      shouldShowPhoneError
                        ? 'border-red-400 focus:border-red-500 focus:ring-red-400/30'
                        : 'border-neutral-300 focus:border-amber-500'
                    }`}
                    id="register-phone"
                    inputMode="tel"
                    onChange={updateField('phoneNumber')}
                    placeholder="Phone number"
                    required
                    value={form.phoneNumber}
                  />
                  {shouldShowPhoneError ? (
                    <p className="mt-2 text-sm text-red-600">{VIETNAM_PHONE_MESSAGE}</p>
                  ) : null}
                </div>
              ) : (
                <div>
                  <label className="mb-2 block text-sm font-semibold text-neutral-800" htmlFor="register-email">
                    Email
                  </label>
                  <input
                    aria-invalid={shouldShowEmailError}
                    className={`${fieldBase} ${
                      shouldShowEmailError
                        ? 'border-red-400 focus:border-red-500 focus:ring-red-400/30'
                        : 'border-neutral-300 focus:border-amber-500'
                    }`}
                    id="register-email"
                    onChange={updateField('email')}
                    placeholder="Email"
                    required
                    type="email"
                    value={form.email}
                  />
                  {shouldShowEmailError ? (
                    <p className="mt-2 text-sm text-red-600">Enter a valid email address.</p>
                  ) : null}
                </div>
              )}

              <div>
                <label className="mb-2 block text-sm font-semibold text-neutral-800" htmlFor="register-password">
                  Password
                </label>
                <div className="relative">
                  <input
                    className={`${fieldBase} border-neutral-300 pr-12 focus:border-amber-500`}
                    id="register-password"
                    onChange={updateField('password')}
                    placeholder="Password"
                    required
                    type={showPassword ? 'text' : 'password'}
                    value={form.password}
                  />
                  <button
                    aria-label={showPassword ? 'Hide password' : 'Show password'}
                    className="absolute right-3 top-1/2 grid size-10 -translate-y-1/2 place-items-center rounded-lg text-neutral-500 transition hover:bg-neutral-100 hover:text-neutral-800"
                    onClick={() => setShowPassword((v) => !v)}
                    type="button"
                  >
                    {showPassword ? <EyeOff size={20} /> : <Eye size={20} />}
                  </button>
                </div>
              </div>

              <ul className="space-y-2 rounded-xl border border-neutral-200 bg-neutral-50 px-4 py-3.5">
                {evaluatedPasswordRules.map((rule) => (
                  <li className="flex items-center gap-2.5 text-sm leading-5" key={rule.id}>
                    {rule.isMet ? (
                      <CheckCircle2 className="shrink-0 text-emerald-600" size={18} />
                    ) : (
                      <Circle className="shrink-0 text-neutral-300" size={18} />
                    )}
                    <span className={rule.isMet ? 'font-medium text-neutral-800' : 'text-neutral-500'}>{rule.label}</span>
                  </li>
                ))}
              </ul>

              <label className="flex cursor-pointer items-start gap-3 rounded-xl border border-neutral-200 bg-neutral-50 p-4 text-base leading-6 text-neutral-700">
                <input
                  checked={form.termsAccepted}
                  className="mt-1 h-5 w-5 shrink-0 accent-amber-500"
                  onChange={updateCheckbox('termsAccepted')}
                  required
                  type="checkbox"
                />
                <span>
                  Tôi đã đọc và đồng ý với{' '}
                  <button
                    className="cursor-pointer font-semibold text-amber-700 underline underline-offset-2 transition hover:text-amber-800"
                    onClick={() => setShowTerms(true)}
                    type="button"
                  >
                    Điều khoản &amp; Điều kiện sử dụng
                  </button>{' '}
                  của VentourKids.
                </span>
              </label>

              <motion.button
                className="flex h-14 w-full cursor-pointer items-center justify-center gap-3 rounded-xl bg-neutral-900 text-base font-semibold text-white transition hover:bg-neutral-800 disabled:cursor-not-allowed disabled:opacity-50"
                disabled={isSubmitting || !canSubmitDetails}
                type="submit"
                data-testid="send-otp"
                whileHover={isSubmitting || !canSubmitDetails ? {} : { scale: 1.01 }}
                whileTap={isSubmitting || !canSubmitDetails ? {} : { scale: 0.99 }}
              >
                {isSubmitting ? (
                  <span className="h-5 w-5 animate-spin rounded-full border-2 border-white/30 border-t-white" />
                ) : (
                  <>
                    Gửi mã OTP
                    <span className="grid size-9 place-items-center rounded-full bg-amber-400 text-neutral-950">
                      <ArrowUpRight size={18} strokeWidth={2.4} />
                    </span>
                  </>
                )}
              </motion.button>
            </motion.form>
          ) : (
            <motion.form
              animate="show"
              className="space-y-5"
              exit="exit"
              initial="hidden"
              key="otp"
              onSubmit={submitOtp}
              variants={stepSlide}
            >
              <div>
                <label className="mb-2 block text-sm font-semibold text-neutral-800" htmlFor="register-otp">
                  Mã xác thực OTP
                </label>
                <input
                  className={`${fieldBase} border-neutral-300 text-center text-2xl tracking-[0.4em] focus:border-amber-500`}
                  id="register-otp"
                  inputMode="numeric"
                  maxLength={6}
                  onChange={updateField('otpCode')}
                  placeholder="000000"
                  required
                  value={form.otpCode}
                />
              </div>

              <motion.button
                className="flex h-14 w-full cursor-pointer items-center justify-center gap-3 rounded-xl bg-neutral-900 text-base font-semibold text-white transition hover:bg-neutral-800 disabled:cursor-not-allowed disabled:opacity-50"
                disabled={isSubmitting || form.otpCode.length < 6}
                type="submit"
                data-testid="register-submit"
                whileHover={isSubmitting || form.otpCode.length < 6 ? {} : { scale: 1.01 }}
                whileTap={isSubmitting || form.otpCode.length < 6 ? {} : { scale: 0.99 }}
              >
                {isSubmitting ? (
                  <span className="h-5 w-5 animate-spin rounded-full border-2 border-white/30 border-t-white" />
                ) : (
                  <>
                    Tạo tài khoản
                    <span className="grid size-9 place-items-center rounded-full bg-amber-400 text-neutral-950">
                      <ArrowUpRight size={18} strokeWidth={2.4} />
                    </span>
                  </>
                )}
              </motion.button>

              <button
                className="flex h-14 w-full cursor-pointer items-center justify-center rounded-xl border border-neutral-300 bg-white text-base font-semibold text-neutral-700 transition hover:bg-neutral-50 disabled:cursor-not-allowed disabled:opacity-50"
                disabled={isSubmitting || otpTimer > 0}
                onClick={submitDetails}
                type="button"
                data-testid="verify-otp"
              >
                {otpTimer > 0 ? `Gửi lại mã (${otpTimer}s)` : 'Gửi lại mã'}
              </button>
            </motion.form>
          )}
        </AnimatePresence>
      </motion.div>

      <AnimatePresence>
        {showTerms ? (
          <motion.div
            animate={{ opacity: 1 }}
            className="fixed inset-0 z-50 flex items-end bg-neutral-950/70 px-4 py-6 sm:items-center sm:justify-center"
            exit={{ opacity: 0 }}
            initial={{ opacity: 0 }}
            transition={{ duration: 0.2 }}
          >
            <motion.section
              animate={{ opacity: 1, y: 0 }}
              className="max-h-[88vh] w-full max-w-[680px] overflow-hidden rounded-3xl border border-neutral-200 bg-white shadow-[0_24px_64px_rgba(0,0,0,0.4)]"
              exit={{ opacity: 0, y: 24 }}
              initial={{ opacity: 0, y: 24 }}
              transition={{ duration: 0.25, ease: 'easeOut' }}
            >
              <div className="flex items-start justify-between border-b border-neutral-200 px-6 py-5">
                <div>
                  <h2 className="text-xl font-bold text-neutral-900">Điều khoản &amp; Điều kiện sử dụng VentourKids</h2>
                  <p className="mt-1.5 text-sm text-neutral-500">Version {TERMS_VERSION}</p>
                </div>
                <button
                  aria-label="Close terms"
                  className="grid size-10 place-items-center rounded-lg text-neutral-500 transition hover:bg-neutral-100 hover:text-neutral-900"
                  onClick={() => setShowTerms(false)}
                  type="button"
                >
                  <X size={22} />
                </button>
              </div>

              <div className="max-h-[56vh] space-y-5 overflow-y-auto px-6 py-5 text-base leading-7 text-neutral-700">
                {termsSections.map((section) => (
                  <section key={section.title}>
                    <h3 className="text-lg font-semibold text-neutral-900">{section.title}</h3>
                    <p className="mt-1.5">{section.body}</p>
                  </section>
                ))}
              </div>

              <div className="border-t border-neutral-200 px-6 py-4">
                <motion.button
                  className="flex h-14 w-full cursor-pointer items-center justify-center gap-3 rounded-xl bg-neutral-900 text-base font-semibold text-white transition hover:bg-neutral-800"
                  onClick={() => {
                    setForm((value) => ({ ...value, termsAccepted: true }))
                    setShowTerms(false)
                  }}
                  type="button"
                  whileHover={{ scale: 1.01 }}
                  whileTap={{ scale: 0.99 }}
                >
                  Đồng ý
                  <span className="grid size-9 place-items-center rounded-full bg-amber-400 text-neutral-950">
                    <ArrowUpRight size={18} strokeWidth={2.4} />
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
