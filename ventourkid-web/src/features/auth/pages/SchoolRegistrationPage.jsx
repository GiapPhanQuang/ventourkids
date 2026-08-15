import {
  ArrowLeft,
  ArrowUpRight,
  Building2,
  CheckCircle2,
  Circle,
  Compass,
  Eye,
  EyeOff,
  FileText,
  MapPin,
  Smartphone,
  Upload,
  User,
} from 'lucide-react'
import { motion, AnimatePresence } from 'motion/react'
import { useEffect, useState } from 'react'
import { Link as RouterLink, useNavigate } from 'react-router-dom'
import { toast } from 'sonner'
import { Autocomplete, TextField } from '@mui/material'
import {
  autocompleteSchoolPlaces,
  extractSchoolDuplicate,
  getSchoolPlaceDetail,
  searchActiveSchools,
  submitSchoolRegistration,
  verifySchoolRegistrationPhone,
} from '../api/schoolRegistrationApi'

const heroVideo = '/videos/home-banner.mp4'
const SPECIAL_CHARACTERS = '-!@#$%^&*()+?'

const initialForm = {
  fullName: '',
  phone: '',
  email: '',
  password: '',
  agreeToTerms: false,
  existingSchoolId: null,
  schoolName: '',
  schoolAddressLine: '',
  schoolPhone: '',
  schoolEmail: '',
  schoolLatitude: null,
  schoolLongitude: null,
  otpCode: '',
}

const passwordRules = [
  {
    id: 'length',
    label: 'Từ 8 đến 30 ký tự',
    test: (value) => value.length >= 8 && value.length <= 30,
  },
  {
    id: 'case',
    label: 'Có chữ thường và chữ hoa',
    test: (value) => /[a-z]/.test(value) && /[A-Z]/.test(value),
  },
  {
    id: 'number',
    label: 'Có ít nhất 1 chữ số',
    test: (value) => /\d/.test(value),
  },
  {
    id: 'special',
    label: `Có ít nhất 1 ký tự đặc biệt ${SPECIAL_CHARACTERS}`,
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

function isEmail(value) {
  return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value.trim())
}

const steps = [
  { id: 'account', title: 'Thông tin', icon: User },
  { id: 'school', title: 'Trường học', icon: Building2 },
  { id: 'proof', title: 'Minh chứng', icon: FileText },
  { id: 'otp', title: 'OTP', icon: Smartphone },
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

const autocompleteSx = {
  '& .MuiOutlinedInput-root': {
    minHeight: 56,
    borderRadius: '0.75rem',
    backgroundColor: '#fafafa',
    fontSize: '1rem',
    '&:hover .MuiOutlinedInput-notchedOutline': { borderColor: '#d4d4d4' },
    '&.Mui-focused .MuiOutlinedInput-notchedOutline': {
      borderColor: '#f59e0b',
      borderWidth: 1,
    },
    '&.Mui-focused': {
      backgroundColor: '#fff',
      boxShadow: '0 0 0 2px rgba(245, 158, 11, 0.4)',
    },
  },
  '& .MuiOutlinedInput-notchedOutline': { borderColor: '#d4d4d4' },
  '& .MuiInputBase-input': { color: '#171717', padding: '14px 14px' },
  '& .MuiInputBase-input::placeholder': { color: '#a3a3a3', opacity: 1 },
  '& .MuiSvgIcon-root': { color: '#737373' },
}

function PrimaryButton({ children, disabled, type = 'button', onClick }) {
  return (
    <motion.button
      className="flex h-14 w-full cursor-pointer items-center justify-center gap-3 rounded-xl bg-neutral-900 text-base font-semibold text-white transition hover:bg-neutral-800 disabled:cursor-not-allowed disabled:opacity-50"
      disabled={disabled}
      onClick={onClick}
      type={type}
      whileHover={disabled ? {} : { scale: 1.01 }}
      whileTap={disabled ? {} : { scale: 0.99 }}
    >
      {children}
    </motion.button>
  )
}

function SchoolRegistrationPage() {
  const [form, setForm] = useState(initialForm)
  const [stepIndex, setStepIndex] = useState(0)
  const [isSubmitting, setIsSubmitting] = useState(false)
  const [showPassword, setShowPassword] = useState(false)
  const [requestId, setRequestId] = useState(null)
  const [schoolSource, setSchoolSource] = useState('db')
  const [selectedSchool, setSelectedSchool] = useState(null)
  const [selectedPlace, setSelectedPlace] = useState(null)
  const [schoolSearchInput, setSchoolSearchInput] = useState('')
  const [schoolOptions, setSchoolOptions] = useState([])
  const [placeOptions, setPlaceOptions] = useState([])
  const [schoolSearchLoading, setSchoolSearchLoading] = useState(false)
  const [proofFile, setProofFile] = useState(null)
  const [proofError, setProofError] = useState('')
  const navigate = useNavigate()

  const handleProofFileChange = (e) => {
    const file = e.target.files?.[0]
    if (!file) return
    if (file.type !== 'application/pdf' && !file.name.toLowerCase().endsWith('.pdf')) {
      setProofError('Chỉ chấp nhận định dạng file PDF (Only PDF accepted).')
      setProofFile(null)
      return
    }
    if (file.size > 10 * 1024 * 1024) {
      setProofError('Dung lượng file tối đa là 10MB.')
      setProofFile(null)
      return
    }
    setProofError('')
    setProofFile(file)
  }

  const step = steps[stepIndex].id

  const evaluatedPasswordRules = passwordRules.map((rule) => ({
    ...rule,
    isMet: rule.test(form.password),
  }))
  const isPasswordValid = evaluatedPasswordRules.every((rule) => rule.isMet)
  const isPhoneValid = isVietnamPhoneNumber(form.phone)
  const isEmailValid = isEmail(form.email)
  const shouldShowPhoneError = form.phone.trim().length > 0 && !isPhoneValid
  const shouldShowEmailError = form.email.trim().length > 0 && !isEmailValid
  const canContinueAccount =
    form.fullName.trim() &&
    isEmailValid &&
    isPhoneValid &&
    isPasswordValid &&
    form.agreeToTerms

  const updateField = (field) => (event) => setForm((v) => ({ ...v, [field]: event.target.value }))
  const updateCheckbox = (field) => (event) => setForm((v) => ({ ...v, [field]: event.target.checked }))

  useEffect(() => {
    if (step !== 'school' || schoolSource !== 'db') return undefined

    const timeout = window.setTimeout(async () => {
      setSchoolSearchLoading(true)
      try {
        const schools = await searchActiveSchools(schoolSearchInput)
        setSchoolOptions(schools)
      } catch {
        setSchoolOptions([])
      } finally {
        setSchoolSearchLoading(false)
      }
    }, 300)

    return () => window.clearTimeout(timeout)
  }, [schoolSearchInput, schoolSource, step])

  useEffect(() => {
    if (step !== 'school' || schoolSource !== 'map') return undefined
    if (!schoolSearchInput.trim() || schoolSearchInput.trim().length < 2) {
      setPlaceOptions([])
      return undefined
    }

    const controller = new AbortController()
    const timeout = window.setTimeout(async () => {
      setSchoolSearchLoading(true)
      try {
        const places = await autocompleteSchoolPlaces(schoolSearchInput, { signal: controller.signal })
        setPlaceOptions(places)
      } catch (error) {
        if (error?.name !== 'AbortError') setPlaceOptions([])
      } finally {
        setSchoolSearchLoading(false)
      }
    }, 350)

    return () => {
      controller.abort()
      window.clearTimeout(timeout)
    }
  }, [schoolSearchInput, schoolSource, step])

  const clearSchoolSelection = () => {
    setSelectedSchool(null)
    setSelectedPlace(null)
    setForm((current) => ({
      ...current,
      existingSchoolId: null,
      schoolName: '',
      schoolAddressLine: '',
      schoolPhone: '',
      schoolEmail: '',
      schoolLatitude: null,
      schoolLongitude: null,
    }))
  }

  const handleNextFromAccount = () => {
    if (!form.fullName || !form.email || !form.phone) {
      toast.error('Vui lòng điền đầy đủ thông tin bắt buộc.')
      return
    }
    if (!isEmailValid) return toast.error('Email không hợp lệ.')
    if (!isPhoneValid) return toast.error('Số điện thoại không hợp lệ.')
    if (!isPasswordValid) return toast.error('Mật khẩu chưa đủ điều kiện.')
    if (!form.agreeToTerms) return toast.error('Vui lòng đồng ý điều khoản.')
    setStepIndex(1)
  }

  const handleSelectDbSchool = (value) => {
    setSelectedSchool(value)
    setSelectedPlace(null)
    setForm((current) => ({
      ...current,
      existingSchoolId: value?.id || null,
      schoolName: '',
      schoolAddressLine: '',
      schoolPhone: '',
      schoolEmail: '',
      schoolLatitude: null,
      schoolLongitude: null,
    }))
  }

  const handleSelectMapPlace = async (prediction) => {
    if (!prediction?.place_id) {
      setSelectedPlace(null)
      return
    }
    setSchoolSearchLoading(true)
    try {
      const detail = await getSchoolPlaceDetail(prediction.place_id)
      const location = detail?.geometry?.location || {}
      const name = detail?.name || prediction.description || prediction.structured_formatting?.main_text || ''
      const address =
        detail?.formatted_address ||
        detail?.address ||
        prediction.description ||
        name

      if (!name || !address) {
        toast.error('Không lấy được thông tin địa điểm từ Map4D.')
        return
      }
      if (location.lat == null || location.lng == null) {
        toast.error('Địa điểm thiếu tọa độ. Vui lòng chọn địa điểm khác.')
        return
      }

      setSelectedPlace(prediction)
      setSelectedSchool(null)
      setForm((current) => ({
        ...current,
        existingSchoolId: null,
        schoolName: name,
        schoolAddressLine: address,
        schoolLatitude: Number(location.lat),
        schoolLongitude: Number(location.lng),
      }))
    } catch (error) {
      toast.error(error.message || 'Không thể lấy chi tiết địa điểm.')
    } finally {
      setSchoolSearchLoading(false)
    }
  }

  const handleNextFromSchool = () => {
    const hasDbSchool = schoolSource === 'db' && selectedSchool?.id
    const hasMapSchool =
      schoolSource === 'map' &&
      form.schoolName &&
      form.schoolAddressLine &&
      form.schoolLatitude != null &&
      form.schoolLongitude != null

    if (!hasDbSchool && !hasMapSchool) {
      toast.error(
        schoolSource === 'db'
          ? 'Vui lòng chọn trường trong danh sách, hoặc tìm trên bản đồ.'
          : 'Vui lòng chọn trường từ Map4D.',
      )
      return
    }

    if (hasMapSchool) {
      const schoolPhone = normalizePhoneNumber(form.schoolPhone)
      if (!schoolPhone || schoolPhone.length < 9) {
        toast.error('Vui lòng nhập số điện thoại cơ quan của trường.')
        return
      }
      if (form.schoolEmail && !isEmail(form.schoolEmail)) {
        toast.error('Email cơ quan không hợp lệ.')
        return
      }
    }

    setStepIndex(2)
  }

  const submitRegistration = async (e) => {
    e.preventDefault()

    const hasDbSchool = schoolSource === 'db' && selectedSchool?.id
    const hasMapSchool =
      schoolSource === 'map' &&
      form.schoolName &&
      form.schoolAddressLine &&
      form.schoolLatitude != null &&
      form.schoolLongitude != null

    if (!hasDbSchool && !hasMapSchool) {
      toast.error(
        schoolSource === 'db'
          ? 'Vui lòng chọn trường trong danh sách, hoặc tìm trên bản đồ.'
          : 'Vui lòng chọn trường từ Map4D.',
      )
      return
    }

    if (hasMapSchool) {
      const schoolPhone = normalizePhoneNumber(form.schoolPhone)
      if (!schoolPhone || schoolPhone.length < 9) {
        toast.error('Vui lòng nhập số điện thoại cơ quan của trường.')
        return
      }
      if (form.schoolEmail && !isEmail(form.schoolEmail)) {
        toast.error('Email cơ quan không hợp lệ.')
        return
      }
    }

    setIsSubmitting(true)
    try {
      const payload = {
        fullName: form.fullName.trim(),
        email: form.email.trim(),
        phone: normalizePhoneNumber(form.phone),
        password: form.password,
        agreeToTerms: form.agreeToTerms,
        ...(hasDbSchool
          ? { existingSchoolId: selectedSchool.id }
          : {
              schoolName: form.schoolName,
              schoolAddressLine: form.schoolAddressLine,
              schoolPhone: normalizePhoneNumber(form.schoolPhone),
              schoolEmail: form.schoolEmail.trim() || undefined,
              schoolLatitude: form.schoolLatitude,
              schoolLongitude: form.schoolLongitude,
            }),
      }

      const res = await submitSchoolRegistration(payload)
      setRequestId(res.requestId)
      toast.success('Đã gửi mã OTP tới số điện thoại của bạn.')
      setStepIndex(3)
    } catch (err) {
      const dup = extractSchoolDuplicate(err)
      if (dup) {
        setSchoolSource('db')
        setSchoolSearchInput(dup.name || '')
        setSelectedPlace(null)
        setForm((current) => ({
          ...current,
          existingSchoolId: null,
          schoolName: '',
          schoolAddressLine: '',
          schoolPhone: '',
          schoolEmail: '',
          schoolLatitude: null,
          schoolLongitude: null,
        }))
        try {
          const schools = await searchActiveSchools(dup.name || '')
          setSchoolOptions(schools)
          const matched = schools.find((s) => s.id === dup.schoolId)
          if (matched) {
            setSelectedSchool(matched)
            setForm((current) => ({ ...current, existingSchoolId: matched.id }))
          }
        } catch {
          /* ignore */
        }
        toast.error(err.message || `Trường "${dup.name}" đã tồn tại — hãy chọn từ danh sách.`)
      } else {
        toast.error(err.message || 'Không thể gửi đăng ký.')
      }
    } finally {
      setIsSubmitting(false)
    }
  }

  const submitOtp = async (e) => {
    e.preventDefault()
    if (!form.otpCode || form.otpCode.length < 6) {
      toast.error('Vui lòng nhập mã OTP 6 số.')
      return
    }
    setIsSubmitting(true)
    try {
      await verifySchoolRegistrationPhone(requestId, normalizePhoneNumber(form.phone), form.otpCode)
      toast.success('Đăng ký thành công! Bạn có thể đăng nhập.')
      navigate('/login', { replace: true })
    } catch (err) {
      toast.error(err.message || 'Xác minh OTP thất bại.')
    } finally {
      setIsSubmitting(false)
    }
  }

  const stepSubtitles = [
    'Tạo tài khoản đại diện — bước 1/3.',
    'Chọn trường có sẵn hoặc tìm trên bản đồ — bước 2/3.',
    `Nhập mã 6 số đã gửi tới ${form.phone || 'số điện thoại'} — bước 3/3.`,
  ]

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
        className="relative z-10 mx-auto w-full max-w-[520px] rounded-3xl border border-neutral-200 bg-white p-8 shadow-[0_24px_64px_rgba(0,0,0,0.35)] sm:p-10"
        variants={fadeUpMotion}
      >
        <motion.button
          className="mb-6 flex cursor-pointer items-center gap-2 text-base font-semibold text-neutral-600 transition hover:text-neutral-900"
          onClick={() => (stepIndex === 0 ? navigate('/login') : setStepIndex((v) => v - 1))}
          type="button"
          whileHover={{ x: -3 }}
        >
          <ArrowLeft size={18} />
          {stepIndex === 0 ? 'Quay lại đăng nhập' : 'Bước trước'}
        </motion.button>

        <div className="mb-7">
          <h1 className="text-3xl font-bold tracking-tight text-neutral-900">Đăng ký đại diện trường</h1>
          <p className="mt-3 text-base leading-7 text-neutral-600">{stepSubtitles[stepIndex]}</p>
        </div>

        <div className="mb-7">
          <div className="mb-3 flex items-center gap-2">
            {steps.map((s, i) => (
              <div
                key={s.id}
                className={`h-2 flex-1 rounded-full transition-all duration-500 ${
                  i < stepIndex ? 'bg-neutral-900' : i === stepIndex ? 'bg-amber-400' : 'bg-neutral-200'
                }`}
              />
            ))}
          </div>
          <div className="flex justify-between gap-2">
            {steps.map((s, i) => {
              const Icon = s.icon
              const active = i === stepIndex
              const done = i < stepIndex
              return (
                <div
                  key={s.id}
                  className={`flex flex-1 items-center gap-1.5 text-xs font-semibold sm:text-sm ${
                    active ? 'text-amber-700' : done ? 'text-neutral-800' : 'text-neutral-400'
                  }`}
                >
                  {done ? <CheckCircle2 size={14} className="shrink-0 text-emerald-600" /> : <Icon size={14} className="shrink-0" />}
                  <span className="truncate">{s.title}</span>
                </div>
              )
            })}
          </div>
        </div>

        <AnimatePresence mode="wait">
          {step === 'account' && (
            <motion.form
              key="step1"
              variants={stepSlide}
              initial="hidden"
              animate="show"
              exit="exit"
              className="space-y-5"
            >
              <div>
                <label className="mb-2 block text-sm font-semibold text-neutral-800" htmlFor="school-reg-fullName">
                  Họ và tên *
                </label>
                <input
                  className={`${fieldBase} border-neutral-300 focus:border-amber-500`}
                  id="school-reg-fullName"
                  onChange={updateField('fullName')}
                  placeholder="Nguyễn Văn A"
                  required
                  value={form.fullName}
                />
              </div>

              <div className="grid grid-cols-1 gap-5 sm:grid-cols-2">
                <div>
                  <label className="mb-2 block text-sm font-semibold text-neutral-800" htmlFor="school-reg-email">
                    Email *
                  </label>
                  <input
                    aria-invalid={shouldShowEmailError}
                    className={`${fieldBase} ${
                      shouldShowEmailError
                        ? 'border-red-400 focus:border-red-500 focus:ring-red-400/30'
                        : 'border-neutral-300 focus:border-amber-500'
                    }`}
                    id="school-reg-email"
                    onChange={updateField('email')}
                    placeholder="ban@truong.edu.vn"
                    required
                    type="email"
                    value={form.email}
                  />
                  {shouldShowEmailError ? (
                    <p className="mt-2 text-sm text-red-600">Email không hợp lệ.</p>
                  ) : null}
                </div>
                <div>
                  <label className="mb-2 block text-sm font-semibold text-neutral-800" htmlFor="school-reg-phone">
                    Số điện thoại *
                  </label>
                  <input
                    aria-invalid={shouldShowPhoneError}
                    className={`${fieldBase} ${
                      shouldShowPhoneError
                        ? 'border-red-400 focus:border-red-500 focus:ring-red-400/30'
                        : 'border-neutral-300 focus:border-amber-500'
                    }`}
                    id="school-reg-phone"
                    inputMode="tel"
                    onChange={updateField('phone')}
                    placeholder="0912345678"
                    required
                    type="tel"
                    value={form.phone}
                  />
                  {shouldShowPhoneError ? (
                    <p className="mt-2 text-sm text-red-600">Số điện thoại Việt Nam không hợp lệ.</p>
                  ) : null}
                </div>
              </div>

              <div>
                <label className="mb-2 block text-sm font-semibold text-neutral-800" htmlFor="school-reg-password">
                  Mật khẩu *
                </label>
                <div className="relative">
                  <input
                    className={`${fieldBase} border-neutral-300 pr-12 focus:border-amber-500`}
                    id="school-reg-password"
                    onChange={updateField('password')}
                    placeholder="Tạo mật khẩu mạnh"
                    required
                    type={showPassword ? 'text' : 'password'}
                    value={form.password}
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
              </div>

              <ul className="space-y-2 rounded-xl border border-neutral-200 bg-neutral-50 px-4 py-3.5">
                {evaluatedPasswordRules.map((rule) => (
                  <li className="flex items-center gap-2.5 text-sm leading-5" key={rule.id}>
                    {rule.isMet ? (
                      <CheckCircle2 className="shrink-0 text-emerald-600" size={18} />
                    ) : (
                      <Circle className="shrink-0 text-neutral-300" size={18} />
                    )}
                    <span className={rule.isMet ? 'font-medium text-neutral-800' : 'text-neutral-500'}>
                      {rule.label}
                    </span>
                  </li>
                ))}
              </ul>

              <label className="flex cursor-pointer items-start gap-3 rounded-xl border border-neutral-200 bg-neutral-50 p-4 text-base leading-6 text-neutral-700">
                <input
                  checked={form.agreeToTerms}
                  className="mt-1 h-5 w-5 shrink-0 accent-amber-500"
                  onChange={updateCheckbox('agreeToTerms')}
                  type="checkbox"
                />
                <span>
                  Tôi đồng ý với{' '}
                  <RouterLink
                    className="font-semibold text-amber-700 underline underline-offset-2 transition hover:text-amber-800"
                    to="/terms-of-service"
                    target="_blank"
                    rel="noreferrer"
                  >
                    điều khoản sử dụng
                  </RouterLink>{' '}
                  của VentourKids.
                </span>
              </label>

              <PrimaryButton disabled={!canContinueAccount} onClick={handleNextFromAccount} type="button">
                Tiếp tục
                <span className="grid size-9 place-items-center rounded-full bg-amber-400 text-neutral-950">
                  <ArrowUpRight size={18} strokeWidth={2.4} />
                </span>
              </PrimaryButton>
            </motion.form>
          )}

          {step === 'school' && (
            <motion.form
              key="step2"
              variants={stepSlide}
              initial="hidden"
              animate="show"
              exit="exit"
              className="space-y-5"
              onSubmit={submitRegistration}
            >
              <div>
                <label className="mb-2 block text-sm font-semibold text-neutral-800">Nguồn trường</label>
                <div className="grid grid-cols-2 gap-1 rounded-xl border border-neutral-300 bg-neutral-100 p-1">
                  <button
                    className={`h-11 cursor-pointer rounded-lg text-sm font-semibold transition sm:text-base ${
                      schoolSource === 'db'
                        ? 'bg-white text-neutral-900 shadow-sm'
                        : 'text-neutral-500 hover:text-neutral-800'
                    }`}
                    onClick={() => {
                      setSchoolSource('db')
                      setSchoolSearchInput('')
                      clearSchoolSelection()
                    }}
                    type="button"
                  >
                    Trường có sẵn
                  </button>
                  <button
                    className={`h-11 cursor-pointer rounded-lg text-sm font-semibold transition sm:text-base ${
                      schoolSource === 'map'
                        ? 'bg-white text-neutral-900 shadow-sm'
                        : 'text-neutral-500 hover:text-neutral-800'
                    }`}
                    onClick={() => {
                      setSchoolSource('map')
                      setSchoolSearchInput('')
                      clearSchoolSelection()
                    }}
                    type="button"
                  >
                    Tìm trên bản đồ
                  </button>
                </div>
              </div>

              {schoolSource === 'db' ? (
                <div>
                  <label className="mb-2 block text-sm font-semibold text-neutral-800">
                    Chọn trường trong hệ thống *
                  </label>
                  <Autocomplete
                    filterOptions={(options) => options}
                    getOptionLabel={(option) => option?.name || ''}
                    isOptionEqualToValue={(option, value) => option.id === value.id}
                    loading={schoolSearchLoading}
                    noOptionsText="Không tìm thấy trường. Thử tìm trên bản đồ."
                    onChange={(_, value) => handleSelectDbSchool(value)}
                    onInputChange={(_, value) => setSchoolSearchInput(value)}
                    options={schoolOptions}
                    renderInput={(params) => (
                      <TextField {...params} placeholder="Gõ tên trường..." variant="outlined" sx={autocompleteSx} />
                    )}
                    renderOption={(props, option) => (
                      <li {...props} key={option.id}>
                        <div>
                          <div className="font-medium text-neutral-900">{option.name}</div>
                          <div className="text-xs text-neutral-500">{option.addressLine}</div>
                        </div>
                      </li>
                    )}
                    value={selectedSchool}
                  />
                </div>
              ) : (
                <div>
                  <label className="mb-2 block text-sm font-semibold text-neutral-800">
                    Tìm trường trên Map4D *
                  </label>
                  <Autocomplete
                    filterOptions={(options) => options}
                    getOptionLabel={(option) =>
                      option?.description || option?.structured_formatting?.main_text || ''
                    }
                    isOptionEqualToValue={(option, value) => option.place_id === value.place_id}
                    loading={schoolSearchLoading}
                    noOptionsText="Không có kết quả Map4D"
                    onChange={(_, value) => handleSelectMapPlace(value)}
                    onInputChange={(_, value) => setSchoolSearchInput(value)}
                    options={placeOptions}
                    renderInput={(params) => (
                      <TextField
                        {...params}
                        placeholder="VD: THCS Nguyễn Du..."
                        variant="outlined"
                        sx={autocompleteSx}
                      />
                    )}
                    renderOption={(props, option) => (
                      <li {...props} key={option.place_id}>
                        <div className="flex items-start gap-2">
                          <MapPin size={14} className="mt-1 shrink-0 text-neutral-400" />
                          <div>
                            <div className="font-medium text-neutral-900">
                              {option.structured_formatting?.main_text || option.description}
                            </div>
                            <div className="text-xs text-neutral-500">
                              {option.structured_formatting?.secondary_text || option.description}
                            </div>
                          </div>
                        </div>
                      </li>
                    )}
                    value={selectedPlace}
                  />
                </div>
              )}

              {(selectedSchool || form.schoolName) && (
                <div className="rounded-xl border border-neutral-200 bg-neutral-50 p-4 text-sm leading-6 text-neutral-600">
                  <p className="font-semibold text-neutral-900">{selectedSchool?.name || form.schoolName}</p>
                  <p className="mt-1">{selectedSchool?.addressLine || form.schoolAddressLine}</p>
                  {form.schoolLatitude != null && form.schoolLongitude != null && (
                    <p className="mt-1 text-xs text-neutral-500">
                      Tọa độ: {form.schoolLatitude.toFixed(5)}, {form.schoolLongitude.toFixed(5)}
                    </p>
                  )}
                  {selectedSchool && (
                    <>
                      {selectedSchool.phone && <p className="mt-1">{selectedSchool.phone}</p>}
                      {selectedSchool.email && <p>{selectedSchool.email}</p>}
                    </>
                  )}
                </div>
              )}

              {schoolSource === 'map' && form.schoolName && (
                <div className="grid grid-cols-1 gap-5 sm:grid-cols-2">
                  <div>
                    <label className="mb-2 block text-sm font-semibold text-neutral-800" htmlFor="school-org-phone">
                      SĐT cơ quan *
                    </label>
                    <input
                      className={`${fieldBase} border-neutral-300 focus:border-amber-500`}
                      id="school-org-phone"
                      onChange={updateField('schoolPhone')}
                      placeholder="0241234567"
                      required
                      value={form.schoolPhone}
                    />
                  </div>
                  <div>
                    <label className="mb-2 block text-sm font-semibold text-neutral-800" htmlFor="school-org-email">
                      Email cơ quan
                    </label>
                    <input
                      className={`${fieldBase} border-neutral-300 focus:border-amber-500`}
                      id="school-org-email"
                      onChange={updateField('schoolEmail')}
                      placeholder="vanphong@truong.edu.vn"
                      type="email"
                      value={form.schoolEmail}
                    />
                  </div>
                </div>
              )}

              <PrimaryButton disabled={isSubmitting} onClick={handleNextFromSchool} type="button">
                Tiếp tục đến tải minh chứng
                <span className="grid size-9 place-items-center rounded-full bg-amber-400 text-neutral-950">
                  <ArrowUpRight size={18} strokeWidth={2.4} />
                </span>
              </PrimaryButton>
            </motion.form>
          )}

          {step === 'proof' && (
            <motion.form
              key="stepProof"
              variants={stepSlide}
              initial="hidden"
              animate="show"
              exit="exit"
              className="space-y-5"
              onSubmit={submitRegistration}
            >
              <div>
                <label className="mb-1.5 block text-sm font-semibold text-neutral-800">
                  Tải lên tài liệu minh chứng (Proof Document) *
                </label>
                <p className="mb-3 text-xs font-semibold text-amber-700 bg-amber-50 border border-amber-200 rounded-lg p-2.5">
                  ⚠️ Only PDF accepted (Chỉ chấp nhận file định dạng PDF, tối đa 10MB).
                </p>
                <div className="relative flex flex-col items-center justify-center rounded-2xl border-2 border-dashed border-neutral-300 bg-neutral-50 p-6 text-center transition hover:border-amber-500 hover:bg-amber-50/30">
                  <Upload className="mb-2 text-neutral-400" size={32} />
                  <p className="text-sm font-medium text-neutral-700">Kéo thả file PDF vào đây hoặc bấm để chọn file</p>
                  <p className="mt-1 text-xs text-neutral-400">File quyết định bổ nhiệm, giấy ủy quyền hoặc văn bản chứng minh đại diện trường (.pdf)</p>
                  <input
                    type="file"
                    accept="application/pdf"
                    onChange={handleProofFileChange}
                    className="absolute inset-0 cursor-pointer opacity-0"
                  />
                </div>
                {proofError && <p className="mt-2 text-xs font-semibold text-red-600">{proofError}</p>}

                {proofFile && (
                  <div className="mt-3 flex items-center justify-between rounded-xl border border-emerald-200 bg-emerald-50/80 p-3 text-sm">
                    <div className="flex items-center gap-3">
                      <div className="grid size-9 place-items-center rounded-lg bg-emerald-600 text-white font-bold text-xs">
                        PDF
                      </div>
                      <div>
                        <p className="font-semibold text-emerald-950">{proofFile.name}</p>
                        <p className="text-xs text-emerald-700 font-medium">
                          {(proofFile.size / (1024 * 1024)).toFixed(2)} MB · Đã chọn file hợp lệ
                        </p>
                      </div>
                    </div>
                    <button
                      type="button"
                      onClick={() => setProofFile(null)}
                      className="text-xs font-semibold text-red-600 hover:underline"
                    >
                      Xóa file
                    </button>
                  </div>
                )}
              </div>

              <PrimaryButton disabled={isSubmitting} type="submit">
                {isSubmitting ? (
                  <span className="h-5 w-5 animate-spin rounded-full border-2 border-white/30 border-t-white" />
                ) : (
                  <>
                    Gửi mã OTP xác nhận
                    <span className="grid size-9 place-items-center rounded-full bg-amber-400 text-neutral-950">
                      <ArrowUpRight size={18} strokeWidth={2.4} />
                    </span>
                  </>
                )}
              </PrimaryButton>
            </motion.form>
          )}

          {step === 'otp' && (
            <motion.form
              key="step3"
              variants={stepSlide}
              initial="hidden"
              animate="show"
              exit="exit"
              className="space-y-5"
              onSubmit={submitOtp}
            >
              <div>
                <label className="mb-2 block text-sm font-semibold text-neutral-800" htmlFor="school-reg-otp">
                  Mã xác minh
                </label>
                <input
                  className={`${fieldBase} border-neutral-300 text-center text-2xl tracking-[0.4em] focus:border-amber-500`}
                  id="school-reg-otp"
                  inputMode="numeric"
                  maxLength={6}
                  onChange={updateField('otpCode')}
                  placeholder="000000"
                  required
                  value={form.otpCode}
                />
              </div>

              <PrimaryButton disabled={isSubmitting || form.otpCode.length < 6} type="submit">
                {isSubmitting ? (
                  <span className="h-5 w-5 animate-spin rounded-full border-2 border-white/30 border-t-white" />
                ) : (
                  <>
                    Xác minh & hoàn tất
                    <span className="grid size-9 place-items-center rounded-full bg-amber-400 text-neutral-950">
                      <CheckCircle2 size={18} strokeWidth={2.4} />
                    </span>
                  </>
                )}
              </PrimaryButton>
            </motion.form>
          )}
        </AnimatePresence>

        <div className="mt-8 flex items-center justify-center gap-3 text-sm text-neutral-500">
          <RouterLink
            className="underline-offset-2 transition hover:text-neutral-800 hover:underline"
            to="/privacy-policy"
          >
            Chính sách bảo mật
          </RouterLink>
          <span>•</span>
          <RouterLink
            className="underline-offset-2 transition hover:text-neutral-800 hover:underline"
            to="/terms-of-service"
          >
            Điều khoản sử dụng
          </RouterLink>
        </div>
      </motion.main>
    </motion.div>
  )
}

export default SchoolRegistrationPage
