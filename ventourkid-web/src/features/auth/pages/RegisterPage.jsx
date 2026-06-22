import { ArrowLeft, CheckCircle2, Circle, Eye, EyeOff, X } from 'lucide-react'
import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { toast } from 'sonner'

import { registerParent, sendRegisterOtp } from '../api/authApi'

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
    <main className="min-h-screen bg-white px-6 py-8 text-black">
      <div className="mx-auto flex min-h-[calc(100vh-4rem)] w-full max-w-[420px] flex-col justify-center">
        <button
          className="mb-8 flex w-fit items-center gap-2 text-sm font-medium text-neutral-700"
          onClick={() => navigate('/login')}
          type="button"
        >
          <ArrowLeft size={17} />
          Back to login
        </button>

        <h1 className="text-[34px] font-semibold leading-tight">Create parent account</h1>
        <p className="mt-3 text-sm text-neutral-600">
          {step === 'details'
            ? 'Choose email or phone to receive your 6-digit code.'
            : `Enter the 6-digit code sent to your ${registrationChannel === 'phone' ? 'phone' : 'email'}.`}
        </p>

        {step === 'details' ? (
          <form className="mt-8 space-y-5" onSubmit={submitDetails}>
            <input
              className="h-12 w-full rounded-md border border-neutral-300 px-4 outline-none focus:border-black"
              onChange={updateField('fullName')}
              placeholder="Full name"
              required
              value={form.fullName}
            />
            <div className="grid grid-cols-2 rounded-md border border-neutral-300 p-1">
              {['phone', 'email'].map((channel) => (
                <button
                  className={`h-10 rounded ${registrationChannel === channel ? 'bg-black text-white' : 'text-neutral-700'}`}
                  key={channel}
                  onClick={() => setRegistrationChannel(channel)}
                  type="button"
                >
                  {channel === 'phone' ? 'Phone / SMS' : 'Email'}
                </button>
              ))}
            </div>
            {registrationChannel === 'phone' ? (
              <>
                <input
                  aria-invalid={shouldShowPhoneError}
                  autoComplete="tel"
                  className={`h-12 w-full rounded-md border px-4 outline-none focus:border-black ${
                    shouldShowPhoneError ? 'border-red-400' : 'border-neutral-300'
                  }`}
                  inputMode="tel"
                  onChange={updateField('phoneNumber')}
                  placeholder="Phone number"
                  required
                  value={form.phoneNumber}
                />
                {shouldShowPhoneError ? <p className="-mt-3 text-sm text-red-600">{VIETNAM_PHONE_MESSAGE}</p> : null}
              </>
            ) : (
              <>
                <input
                  aria-invalid={shouldShowEmailError}
                  className={`h-12 w-full rounded-md border px-4 outline-none focus:border-black ${
                    shouldShowEmailError ? 'border-red-400' : 'border-neutral-300'
                  }`}
                  onChange={updateField('email')}
                  placeholder="Email"
                  required
                  type="email"
                  value={form.email}
                />
                {shouldShowEmailError ? <p className="-mt-3 text-sm text-red-600">Enter a valid email address.</p> : null}
              </>
            )}
            <label className="relative block">
              <input
                className="h-12 w-full rounded-md border border-neutral-300 px-4 pr-12 outline-none focus:border-black"
                onChange={updateField('password')}
                placeholder="Password"
                required
                type={showPassword ? 'text' : 'password'}
                value={form.password}
              />
              <button
                className="absolute right-4 top-1/2 -translate-y-1/2"
                onClick={() => setShowPassword((value) => !value)}
                type="button"
              >
                {showPassword ? <EyeOff size={18} /> : <Eye size={18} />}
              </button>
            </label>
            <ul className="space-y-2 text-sm text-neutral-700">
              {evaluatedPasswordRules.map((rule) => (
                <li className="flex items-center gap-2" key={rule.id}>
                  {rule.isMet ? (
                    <CheckCircle2 className="text-emerald-600" size={17} />
                  ) : (
                    <Circle className="text-neutral-400" size={17} />
                  )}
                  <span>{rule.label}</span>
                </li>
              ))}
            </ul>
            <label className="flex items-start gap-3 rounded-md border border-neutral-200 p-4 text-sm text-neutral-700">
              <input
                checked={form.termsAccepted}
                className="mt-1 h-4 w-4 accent-black"
                onChange={updateCheckbox('termsAccepted')}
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
            <button
              className="h-12 w-full rounded-md bg-black font-semibold text-white disabled:opacity-60"
              disabled={isSubmitting || !canSubmitDetails}
              type="submit"
            >
              {isSubmitting ? 'Signing up...' : 'Sign Up'}
            </button>
          </form>
        ) : (
          <form className="mt-8 space-y-5" onSubmit={submitOtp}>
            <input
              className="h-12 w-full rounded-md border border-neutral-300 px-4 text-center text-xl tracking-[0.4em] outline-none focus:border-black"
              inputMode="numeric"
              maxLength={6}
              onChange={updateField('otpCode')}
              placeholder="000000"
              required
              value={form.otpCode}
            />
            <button
              className="h-12 w-full rounded-md bg-black font-semibold text-white disabled:opacity-60"
              disabled={isSubmitting || !canSubmitDetails}
              type="submit"
            >
              {isSubmitting ? 'Creating account...' : 'Create account'}
            </button>
            <button
              className="h-12 w-full rounded-md border border-black font-semibold"
              disabled={isSubmitting}
              onClick={submitDetails}
              type="button"
            >
              Resend code
            </button>
          </form>
        )}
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
                  setForm((value) => ({ ...value, termsAccepted: true }))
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

export default RegisterPage
