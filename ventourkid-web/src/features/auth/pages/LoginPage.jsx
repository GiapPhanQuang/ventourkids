import {
  ArrowLeft,
  ArrowRight,
  CheckCircle2,
  ChevronRight,
  Circle,
  Eye,
  EyeOff,
  Heart,
  X,
} from 'lucide-react'
import { motion } from 'motion/react'
import { useState } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { toast } from 'sonner'

import {
  login as loginRequest,
  registerParent,
  sendRegisterOtp,
} from '../api/authApi'
import {
  signInWithSupabaseOAuth,
} from '../api/supabaseAuth'
import { useAuthStore } from '../store/authStore'

const heroImage =
  'https://images.unsplash.com/photo-1506905925346-21bda4d32df4?auto=format&fit=crop&w=1400&q=90'

const SPECIAL_CHARACTERS = '-!@#$%^&*()+?'
const TERMS_VERSION = '2026-06-22-v1'
const VIETNAM_PHONE_MESSAGE = 'Enter a valid Vietnamese phone number, e.g. 0912345678 or +84912345678.'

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
    body:
      'VentourKids hỗ trợ phụ huynh, nhà trường và đội ngũ vận hành quản lý tour trẻ em, bao gồm đăng ký tour, hồ sơ, đồng ý, điểm danh, theo dõi GPS/LBS, sự cố, hình ảnh, livestream, thông báo và báo cáo sau tour.',
  },
  {
    title: '2. Tài khoản người dùng',
    body:
      'Bạn cam kết cung cấp thông tin đăng ký chính xác, bảo mật mật khẩu/OTP và không chia sẻ tài khoản cho người không được ủy quyền. Mọi hành động phát sinh từ tài khoản của bạn có thể được ghi nhận để đảm bảo an toàn và truy vết.',
  },
  {
    title: '3. Dữ liệu cá nhân và dữ liệu trẻ em',
    body:
      'Ứng dụng có thể xử lý họ tên, số điện thoại, email, liên kết phụ huynh-học sinh, hồ sơ, trạng thái đồng ý, điểm danh, vị trí thiết bị, hình ảnh/video, thông tin sự cố, thông báo và nhật ký hệ thống cho mục đích tổ chức tour, bảo vệ an toàn, hỗ trợ người dùng và lập báo cáo.',
  },
  {
    title: '4. Quản lý đồng ý riêng biệt',
    body:
      'Các phạm vi như điểm danh bằng khuôn mặt, tracker cá nhân cho trẻ được chọn, hình ảnh/livestream và tham gia chuyến đi được quản lý riêng. Phụ huynh/người giám hộ có thể cấp hoặc rút đồng ý theo quyền được cấp; khi pháp luật yêu cầu, hệ thống có thể cần xác nhận bổ sung từ trẻ hoặc người đại diện hợp pháp. Việc rút đồng ý có thể làm hạn chế một số tính năng liên quan.',
  },
  {
    title: '5. Hình ảnh, livestream và nội dung tải lên',
    body:
      'Người dùng chỉ được tải lên nội dung phù hợp, không xâm phạm quyền riêng tư, danh dự hoặc an toàn của trẻ em và bên thứ ba. VentourKids có thể ẩn, gỡ bỏ hoặc hạn chế nội dung vi phạm điều khoản, yêu cầu hợp lệ của nhà trường hoặc quy định pháp luật.',
  },
  {
    title: '6. Thông báo và liên lạc',
    body:
      'Bạn đồng ý nhận OTP, thông báo tài khoản, tài liệu, đồng ý, lịch trình, điểm danh, sự cố, cảnh báo và các thông tin vận hành cần thiết qua kênh ứng dụng, email, SMS hoặc kênh thông báo được cấu hình.',
  },
  {
    title: '7. An toàn và giới hạn dịch vụ',
    body:
      'VentourKids là công cụ hỗ trợ giám sát và vận hành, không thay thế trách nhiệm chăm sóc trực tiếp của nhà trường, đơn vị tổ chức tour, giáo viên hoặc hướng dẫn viên. Dữ liệu vị trí/thiết bị có thể chậm trễ, thiếu chính xác hoặc gián đoạn do mạng, pin, thiết bị hoặc điều kiện môi trường.',
  },
  {
    title: '8. Quyền của người dùng',
    body:
      'Bạn có thể cập nhật hồ sơ, yêu cầu hỗ trợ, rút đồng ý hoặc yêu cầu ẩn danh/xóa dữ liệu theo quy trình của hệ thống và quy định áp dụng. Một số dữ liệu có thể được lưu lại trong thời gian cần thiết cho bảo mật, kiểm toán, giải quyết tranh chấp hoặc nghĩa vụ vận hành.',
  },
  {
    title: '9. Tạm ngừng hoặc chấm dứt tài khoản',
    body:
      'Tài khoản có thể bị khóa, tạm ngừng hoặc hạn chế khi có dấu hiệu gian lận, truy cập trái phép, lạm dụng hệ thống, gây hại cho trẻ em, xâm phạm quyền riêng tư hoặc vi phạm điều khoản này.',
  },
  {
    title: '10. Cập nhật điều khoản',
    body:
      'VentourKids có thể cập nhật điều khoản để phù hợp với thay đổi sản phẩm, yêu cầu vận hành hoặc quy định pháp lý. Phiên bản điều khoản đang áp dụng cho đăng ký này là ' + TERMS_VERSION + '.',
  },
]

const socialProviders = [
  {
    id: 'google',
    name: 'Google',
    mark: 'G',
    markClassName: 'bg-white text-[#4285f4]',
  },
]

function LoginPage() {
  const [authMode, setAuthMode] = useState('login')
  const [signupStep, setSignupStep] = useState('details')
  const [loginForm, setLoginForm] = useState({
    identifier: '',
    password: '',
  })
  const [signupForm, setSignupForm] = useState({
    fullName: '',
    phoneNumber: '',
    email: '',
    password: '',
    otpCode: '',
    termsAccepted: false,
  })
  const [isLoginSubmitting, setIsLoginSubmitting] = useState(false)
  const [isSignupSubmitting, setIsSignupSubmitting] = useState(false)
  const [socialSubmittingProvider, setSocialSubmittingProvider] = useState(null)
  const [showTerms, setShowTerms] = useState(false)
  const [showLoginPassword, setShowLoginPassword] = useState(false)
  const [showSignupPassword, setShowSignupPassword] = useState(false)
  const navigate = useNavigate()
  const location = useLocation()
  const setSession = useAuthStore((state) => state.setSession)

  const evaluatedSignupPasswordRules = passwordRules.map((rule) => ({
    ...rule,
    isMet: rule.test(signupForm.password),
  }))
  const isSignupPasswordValid = evaluatedSignupPasswordRules.every((rule) => rule.isMet)
  const isSignupPhoneValid = isVietnamPhoneNumber(signupForm.phoneNumber)
  const shouldShowSignupPhoneError = signupForm.phoneNumber.trim().length > 0 && !isSignupPhoneValid
  const canSubmitSignup = isSignupPasswordValid && signupForm.termsAccepted && isSignupPhoneValid

  const handleSocialAuth = async (provider) => {
    const fromLocation = location.state?.from
    const returnTo = fromLocation
      ? `${fromLocation.pathname}${fromLocation.search || ''}`
      : '/dashboard'

    try {
      setSocialSubmittingProvider(provider.id)
      await signInWithSupabaseOAuth(provider.id, { returnTo })
    } catch (error) {
      toast.error(error.message || `Unable to continue with ${provider.name}.`)
    } finally {
      setSocialSubmittingProvider(null)
    }
  }

  const updateLoginField = (field) => (event) => {
    setLoginForm((value) => ({ ...value, [field]: event.target.value }))
  }

  const updateSignupField = (field) => (event) => {
    setSignupForm((value) => ({ ...value, [field]: event.target.value }))
  }

  const updateSignupCheckbox = (field) => (event) => {
    setSignupForm((value) => ({ ...value, [field]: event.target.checked }))
  }

  const submitLogin = async (event) => {
    event.preventDefault()
    setIsLoginSubmitting(true)

    try {
      const session = await loginRequest(loginForm)
      setSession(session)
      toast.success('Signed in successfully.')
      navigate(location.state?.from?.pathname || '/dashboard', { replace: true })
    } catch (error) {
      toast.error(error.message || 'Unable to sign in.')
    } finally {
      setIsLoginSubmitting(false)
    }
  }

  const submitSignup = async (event) => {
    event.preventDefault()
    if (signupStep === 'otp') {
      setIsSignupSubmitting(true)
      try {
        await registerParent(signupForm)
        toast.success('Account registered successfully. Please sign in.')
        setLoginForm((value) => ({
          ...value,
          identifier: signupForm.email || signupForm.phoneNumber,
        }))
        setAuthMode('login')
        setSignupStep('details')
      } catch (error) {
        toast.error(error.message || 'Unable to register account.')
      } finally {
        setIsSignupSubmitting(false)
      }
      return
    }

    if (!signupForm.fullName.trim() || !signupForm.email.trim() || !signupForm.phoneNumber.trim()) {
      toast.error('Enter your full name, phone number and email.')
      return
    }
    if (!isSignupPhoneValid) {
      toast.error(VIETNAM_PHONE_MESSAGE)
      return
    }
    if (!isSignupPasswordValid) {
      toast.error('Password does not meet all requirements.')
      return
    }
    if (!signupForm.termsAccepted) {
      toast.error('Please accept the Terms & Conditions.')
      return
    }
    setIsSignupSubmitting(true)

    try {
      await sendRegisterOtp({ email: signupForm.email })
      setSignupStep('otp')
      toast.success('Verification code sent to your email.')
    } catch (error) {
      toast.error(error.message || 'Unable to send verification code.')
    } finally {
      setIsSignupSubmitting(false)
    }
  }

  return (
    <main className="min-h-screen overflow-x-hidden bg-white font-sans text-black">
      <div className="grid min-h-screen lg:grid-cols-[51.8%_48.2%]">
        <motion.section
          className="flex min-h-screen items-center justify-center px-6 py-8"
          initial={{ opacity: 0, x: -24 }}
          animate={{ opacity: 1, x: 0 }}
          transition={{ duration: 0.65, ease: 'easeOut' }}
        >
          <div className="w-full max-w-[352px]">
            <div className="text-center">
              <h1 className="font-serif text-[34px] font-normal leading-none tracking-normal">
                VentourKids
              </h1>
              <p className="mt-3 text-[13px] tracking-[0.28em] text-neutral-700">
                Explore More. Experience Life.
              </p>
            </div>

            <div className="relative mt-8 grid h-11 grid-cols-2 rounded-md bg-neutral-100 p-1">
              <motion.span
                animate={{ x: authMode === 'login' ? '0%' : '100%' }}
                className="absolute bottom-1 left-1 top-1 w-[calc(50%-4px)] rounded-md bg-black shadow-sm"
                transition={{ duration: 0.28, ease: 'easeOut' }}
              />
              <button
                className={`relative z-10 rounded-md text-sm font-medium transition ${
                  authMode === 'login' ? 'text-white' : 'text-neutral-600'
                }`}
                onClick={() => setAuthMode('login')}
                type="button"
              >
                Log In
              </button>
              <button
                className={`relative z-10 rounded-md text-sm font-medium transition ${
                  authMode === 'signup' ? 'text-white' : 'text-neutral-600'
                }`}
                onClick={() => setAuthMode('signup')}
                type="button"
              >
                Sign Up
              </button>
            </div>

            <div className="mt-10 overflow-hidden">
              <motion.div
                animate={{ x: authMode === 'login' ? '0%' : '-50%' }}
                className="flex w-[200%]"
                transition={{ duration: 0.35, ease: 'easeOut' }}
              >
                <section className="w-1/2 pr-4">
                  <h2 className="text-[31px] font-semibold leading-tight">Journey Begins</h2>
                  <p className="mt-4 text-[13px] text-neutral-700">Enter your account details or continue with Google</p>

                  <form className="mt-7 grid gap-4" onSubmit={submitLogin}>
                    <label className="grid gap-2 text-xs font-medium text-neutral-600">
                      Phone or email
                      <input
                        autoComplete="username"
                        className="h-12 rounded-md border border-cyan-200 px-4 text-[15px] font-semibold text-black outline-none transition focus:border-cyan-300 focus:ring-4 focus:ring-cyan-50"
                        onChange={updateLoginField('identifier')}
                        required
                        value={loginForm.identifier}
                      />
                    </label>

                    <label className="grid gap-2 text-xs font-medium text-neutral-600">
                      Password
                      <span className="relative block">
                        <input
                          autoComplete="current-password"
                          className="h-12 w-full rounded-md border border-cyan-200 px-4 pr-12 text-[15px] font-semibold text-black outline-none transition focus:border-cyan-300 focus:ring-4 focus:ring-cyan-50"
                          onChange={updateLoginField('password')}
                          required
                          type={showLoginPassword ? 'text' : 'password'}
                          value={loginForm.password}
                        />
                        <button
                          aria-label={showLoginPassword ? 'Hide password' : 'Show password'}
                          className="absolute right-4 top-1/2 -translate-y-1/2 text-neutral-600"
                          onClick={() => setShowLoginPassword((value) => !value)}
                          type="button"
                        >
                          {showLoginPassword ? <EyeOff size={18} /> : <Eye size={18} />}
                        </button>
                      </span>
                    </label>

                    <motion.button
                      className="h-12 rounded-md bg-black text-sm font-semibold text-white disabled:cursor-not-allowed disabled:opacity-60"
                      disabled={isLoginSubmitting}
                      type="submit"
                      whileHover={{ scale: 1.02 }}
                      whileTap={{ scale: 0.98 }}
                    >
                      {isLoginSubmitting ? 'Signing in...' : 'Log In'}
                    </motion.button>
                  </form>

                  <div className="my-6 flex items-center gap-4">
                    <span className="h-px flex-1 bg-cyan-100" />
                    <span className="text-xs font-medium text-neutral-500">or</span>
                    <span className="h-px flex-1 bg-cyan-100" />
                  </div>

                  <div className="grid gap-3">
                    {socialProviders.map((provider) => (
                      <motion.button
                        aria-label={`Continue with ${provider.name}`}
                        className="flex h-[56px] w-full items-center gap-4 rounded-md border border-cyan-200 bg-white px-4 text-left text-[15px] font-semibold text-black transition hover:border-cyan-300 hover:bg-cyan-50 disabled:cursor-not-allowed disabled:opacity-60"
                        disabled={Boolean(socialSubmittingProvider)}
                        key={provider.name}
                        onClick={() => handleSocialAuth(provider)}
                        type="button"
                        whileHover={{ scale: 1.02 }}
                        whileTap={{ scale: 0.98 }}
                      >
                        <span
                          className={`grid size-8 place-items-center rounded-full text-xl font-bold ${provider.markClassName}`}
                        >
                          {provider.mark}
                        </span>
                        <span>
                          {socialSubmittingProvider === provider.id
                            ? `Connecting to ${provider.name}...`
                            : `Continue with ${provider.name}`}
                        </span>
                      </motion.button>
                    ))}
                  </div>
                </section>

                <section className="w-1/2 pl-4">
                  <h2 className="text-[31px] font-semibold leading-tight">Create Account</h2>
                  <p className="mt-4 text-[13px] text-neutral-700">
                    {signupStep === 'details'
                      ? 'Enter your details to receive a 6-digit email code.'
                      : 'Enter the 6-digit code sent to your email.'}
                  </p>

                  <form className="mt-7 grid gap-4" onSubmit={submitSignup}>
                    <label className="grid gap-2 text-xs font-medium text-neutral-600">
                      Full name
                      <input
                        autoComplete="name"
                        className="h-12 rounded-md border border-cyan-200 px-4 text-[15px] font-semibold text-black outline-none transition focus:border-cyan-300 focus:ring-4 focus:ring-cyan-50"
                        onChange={updateSignupField('fullName')}
                        required
                        value={signupForm.fullName}
                      />
                    </label>

                    <label className="grid gap-2 text-xs font-medium text-neutral-600">
                      Phone number
                      <input
                        autoComplete="tel"
                        aria-invalid={shouldShowSignupPhoneError}
                        className={`h-12 rounded-md border px-4 text-[15px] font-semibold text-black outline-none transition focus:border-cyan-300 focus:ring-4 focus:ring-cyan-50 ${
                          shouldShowSignupPhoneError ? 'border-red-400' : 'border-cyan-200'
                        }`}
                        inputMode="tel"
                        onChange={updateSignupField('phoneNumber')}
                        required
                        value={signupForm.phoneNumber}
                      />
                      {shouldShowSignupPhoneError ? (
                        <span className="text-[13px] font-normal text-red-600">{VIETNAM_PHONE_MESSAGE}</span>
                      ) : null}
                    </label>

                    <label className="grid gap-2 text-xs font-medium text-neutral-600">
                      Email
                      <input
                        autoComplete="email"
                        className="h-12 rounded-md border border-cyan-200 px-4 text-[15px] font-semibold text-black outline-none transition focus:border-cyan-300 focus:ring-4 focus:ring-cyan-50"
                        onChange={updateSignupField('email')}
                        required
                        type="email"
                        value={signupForm.email}
                      />
                    </label>

                    <label className="grid gap-2 text-xs font-medium text-neutral-600">
                      Password
                      <span className="relative block">
                        <input
                          autoComplete="new-password"
                          className="h-12 w-full rounded-md border border-cyan-200 px-4 pr-12 text-[15px] font-semibold text-black outline-none transition focus:border-cyan-300 focus:ring-4 focus:ring-cyan-50"
                          onChange={updateSignupField('password')}
                          required
                          type={showSignupPassword ? 'text' : 'password'}
                          value={signupForm.password}
                        />
                        <button
                          aria-label={showSignupPassword ? 'Hide password' : 'Show password'}
                          className="absolute right-4 top-1/2 -translate-y-1/2 text-neutral-600"
                          onClick={() => setShowSignupPassword((value) => !value)}
                          type="button"
                        >
                          {showSignupPassword ? <EyeOff size={18} /> : <Eye size={18} />}
                        </button>
                      </span>
                    </label>

                    <ul className="space-y-2 text-[13px] text-neutral-700">
                      {evaluatedSignupPasswordRules.map((rule) => (
                        <li className="flex items-center gap-2" key={rule.id}>
                          {rule.isMet ? (
                            <CheckCircle2 className="text-emerald-600" size={16} />
                          ) : (
                            <Circle className="text-neutral-400" size={16} />
                          )}
                          <span>{rule.label}</span>
                        </li>
                      ))}
                    </ul>

                    <label className="flex items-start gap-3 rounded-md border border-cyan-100 bg-white p-3 text-[13px] leading-5 text-neutral-700">
                      <input
                        checked={signupForm.termsAccepted}
                        className="mt-1 h-4 w-4 accent-black"
                        onChange={updateSignupCheckbox('termsAccepted')}
                        required
                        type="checkbox"
                      />
                      <span>
                        Tôi đã đọc và đồng ý với{' '}
                        <button
                          className="font-semibold text-black underline underline-offset-4"
                          onClick={() => setShowTerms(true)}
                          type="button"
                        >
                          Điều khoản & Điều kiện sử dụng
                        </button>{' '}
                        của VentourKids.
                      </span>
                    </label>

                    {signupStep === 'otp' ? (
                      <label className="grid gap-2 text-xs font-medium text-neutral-600">
                        Verification code
                        <input
                          className="h-12 rounded-md border border-cyan-200 px-4 text-center text-xl font-semibold tracking-[0.4em] text-black outline-none transition focus:border-cyan-300 focus:ring-4 focus:ring-cyan-50"
                          inputMode="numeric"
                          maxLength={6}
                          onChange={updateSignupField('otpCode')}
                          placeholder="000000"
                          required
                          value={signupForm.otpCode}
                        />
                      </label>
                    ) : null}

                    <motion.button
                      className="h-12 rounded-md bg-black text-sm font-semibold text-white disabled:cursor-not-allowed disabled:opacity-60"
                      disabled={
                        isSignupSubmitting ||
                        !canSubmitSignup ||
                        (signupStep === 'otp' && signupForm.otpCode.trim().length !== 6)
                      }
                      type="submit"
                      whileHover={{ scale: 1.02 }}
                      whileTap={{ scale: 0.98 }}
                    >
                      {isSignupSubmitting
                        ? signupStep === 'otp'
                          ? 'Creating account...'
                          : 'Signing up...'
                        : signupStep === 'otp'
                          ? 'Create Account'
                          : 'Sign Up'}
                    </motion.button>
                  </form>

                  <div className="my-6 flex items-center gap-4">
                    <span className="h-px flex-1 bg-cyan-100" />
                    <span className="text-xs font-medium text-neutral-500">or</span>
                    <span className="h-px flex-1 bg-cyan-100" />
                  </div>

                  <div className="grid gap-3">
                    {socialProviders.map((provider) => (
                      <motion.button
                        aria-label={`Sign up with ${provider.name}`}
                        className="flex h-[56px] w-full items-center gap-4 rounded-md border border-cyan-200 bg-white px-4 text-left text-[15px] font-semibold text-black transition hover:border-cyan-300 hover:bg-cyan-50 disabled:cursor-not-allowed disabled:opacity-60"
                        disabled={Boolean(socialSubmittingProvider)}
                        key={provider.name}
                        onClick={() => handleSocialAuth(provider)}
                        type="button"
                        whileHover={{ scale: 1.02 }}
                        whileTap={{ scale: 0.98 }}
                      >
                        <span
                          className={`grid size-8 place-items-center rounded-full text-xl font-bold ${provider.markClassName}`}
                        >
                          {provider.mark}
                        </span>
                        <span>
                          {socialSubmittingProvider === provider.id
                            ? `Connecting to ${provider.name}...`
                            : `Sign up with ${provider.name}`}
                        </span>
                      </motion.button>
                    ))}
                  </div>
                </section>
              </motion.div>
            </div>
          </div>
        </motion.section>

        <motion.section
          className="relative hidden min-h-screen overflow-hidden bg-white lg:block"
          initial={{ opacity: 0, x: 24 }}
          animate={{ opacity: 1, x: 0 }}
          transition={{ duration: 0.65, ease: 'easeOut', delay: 0.08 }}
        >
          <div
            className="absolute inset-0 overflow-hidden"
            style={{
              clipPath:
                'polygon(21% 0, 100% 0, 100% 96%, 94% 96%, 92% 100%, 0 100%, 0 8%, 8% 8%, 10% 4%, 19% 4%)',
            }}
          >
            <img
              alt="Mountain lake travel destination"
              className="size-full object-cover"
              src={heroImage}
            />
            <div className="absolute inset-0 bg-gradient-to-b from-black/5 via-black/0 to-black/45" />
          </div>

          <motion.article
            className="absolute right-[9%] top-[7%] w-[195px] rounded-2xl bg-white/95 p-4 pr-11 shadow-[0_16px_40px_rgba(0,0,0,0.18)] backdrop-blur-md"
            whileHover={{ y: -6 }}
          >
            <button className="absolute -right-3 top-3 grid size-9 place-items-center rounded-full bg-white text-red-500 shadow-md">
              <Heart size={16} fill="currentColor" />
            </button>
            <h3 className="text-[18px] font-semibold leading-tight">Wander, Explore, Experience.</h3>
            <p className="mt-2 text-[9px] leading-4 text-neutral-500">
              Discover new places, embrace adventures, & create unforgettable travel memories worldwide.
            </p>
            <button className="absolute bottom-5 right-3 grid size-6 place-items-center rounded-full bg-white shadow">
              <ChevronRight size={14} />
            </button>
          </motion.article>

          <div className="absolute bottom-[10%] right-[7%] text-right text-white">
            <h2 className="text-[27px] font-medium leading-tight drop-shadow-md">
              Escape the Ordinary,
              <br />
              Embrace the Journey!
            </h2>
            <div className="mt-3 rounded-full border border-white/70 bg-white/20 px-10 py-1.5 text-[11px] backdrop-blur-sm">
              Experience the world your way!
            </div>
          </div>

          <div className="absolute bottom-[8%] left-[9%] flex gap-5">
            <motion.button
              className="grid size-8 place-items-center rounded-full bg-white text-black"
              type="button"
              whileHover={{ scale: 1.08 }}
            >
              <ArrowLeft size={16} />
            </motion.button>
            <motion.button
              className="grid size-8 place-items-center rounded-full bg-white text-black"
              type="button"
              whileHover={{ scale: 1.08 }}
            >
              <ArrowRight size={16} />
            </motion.button>
          </div>
        </motion.section>
      </div>
      {showTerms ? (
        <div className="fixed inset-0 z-50 flex items-end bg-black/50 px-4 py-6 sm:items-center sm:justify-center">
          <section className="max-h-[86vh] w-full max-w-[680px] overflow-hidden rounded-lg bg-white shadow-2xl">
            <div className="flex items-start justify-between border-b border-neutral-200 px-5 py-4">
              <div>
                <h2 className="text-lg font-semibold">Điều khoản & Điều kiện sử dụng VentourKids</h2>
                <p className="mt-1 text-xs text-neutral-500">Version {TERMS_VERSION}</p>
              </div>
              <button
                aria-label="Close terms"
                className="rounded-full p-1 text-neutral-600 hover:bg-neutral-100"
                onClick={() => setShowTerms(false)}
                type="button"
              >
                <X size={20} />
              </button>
            </div>
            <div className="max-h-[62vh] space-y-4 overflow-y-auto px-5 py-5 text-sm leading-6 text-neutral-700">
              {termsSections.map((section) => (
                <section key={section.title}>
                  <h3 className="font-semibold text-black">{section.title}</h3>
                  <p className="mt-1">{section.body}</p>
                </section>
              ))}
            </div>
            <div className="border-t border-neutral-200 px-5 py-4">
              <button
                className="h-11 w-full rounded-md bg-black font-semibold text-white"
                onClick={() => {
                  setSignupForm((value) => ({ ...value, termsAccepted: true }))
                  setShowTerms(false)
                }}
                type="button"
              >
                Đồng ý
              </button>
            </div>
          </section>
        </div>
      ) : null}
    </main>
  )
}

export default LoginPage
