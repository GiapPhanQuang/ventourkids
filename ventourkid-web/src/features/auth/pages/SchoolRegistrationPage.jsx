import { ArrowLeft, ArrowRight, Building2, CheckCircle2, Circle, Eye, EyeOff, MapPin, Smartphone, User } from 'lucide-react'
import { motion, AnimatePresence } from 'motion/react'
import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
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
  { id: 'length', label: 'Contain 8 to 30 characters', test: (value) => value.length >= 8 && value.length <= 30 },
  { id: 'case', label: 'Contain both lower and uppercase letters', test: (value) => /[a-z]/.test(value) && /[A-Z]/.test(value) },
  { id: 'number', label: 'Contain 1 number', test: (value) => /\d/.test(value) },
  { id: 'special', label: `Contain 1 special character ${SPECIAL_CHARACTERS}`, test: (value) => /[-!@#$%^&*()+?]/.test(value) },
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
  { id: 'account', title: 'Your Info', icon: User },
  { id: 'school', title: 'School', icon: Building2 },
  { id: 'otp', title: 'OTP', icon: Smartphone },
]

const containerMotion = {
  hidden: { opacity: 0 },
  show: { opacity: 1, transition: { duration: 0.5, ease: 'easeOut', staggerChildren: 0.1 } },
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

const autocompleteSx = {
  '& .MuiOutlinedInput-root': {
    borderRadius: '0.75rem',
    backgroundColor: 'rgba(255,255,255,0.10)',
    color: 'white',
  },
  '& .MuiOutlinedInput-notchedOutline': { borderColor: 'rgba(255,255,255,0.20)' },
  '& .MuiInputBase-input': { color: 'white' },
}

function SchoolRegistrationPage() {
  const [form, setForm] = useState(initialForm)
  const [stepIndex, setStepIndex] = useState(0)
  const [isSubmitting, setIsSubmitting] = useState(false)
  const [showPassword, setShowPassword] = useState(false)
  const [requestId, setRequestId] = useState(null)
  const [schoolSource, setSchoolSource] = useState('db') // 'db' | 'map'
  const [selectedSchool, setSelectedSchool] = useState(null)
  const [selectedPlace, setSelectedPlace] = useState(null)
  const [schoolSearchInput, setSchoolSearchInput] = useState('')
  const [schoolOptions, setSchoolOptions] = useState([])
  const [placeOptions, setPlaceOptions] = useState([])
  const [schoolSearchLoading, setSchoolSearchLoading] = useState(false)
  const navigate = useNavigate()

  const step = steps[stepIndex].id

  const evaluatedPasswordRules = passwordRules.map((rule) => ({
    ...rule,
    isMet: rule.test(form.password),
  }))
  const isPasswordValid = evaluatedPasswordRules.every((rule) => rule.isMet)
  const isPhoneValid = isVietnamPhoneNumber(form.phone)
  const isEmailValid = isEmail(form.email)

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
      setStepIndex(2)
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

  return (
    <motion.div
      animate="show"
      className="relative flex min-h-screen items-center justify-center overflow-hidden bg-neutral-950 px-4 py-10"
      initial="hidden"
      variants={containerMotion}
    >
      <motion.video
        autoPlay
        className="absolute inset-0 size-full object-cover object-center"
        loop
        muted
        playsInline
        variants={videoMotion}
      >
        <source src={heroVideo} type="video/mp4" />
      </motion.video>
      <motion.div className="absolute inset-0 bg-gradient-to-b from-black/40 via-black/30 to-black/60" variants={videoMotion} />

      <motion.a
        aria-label="Home"
        className="absolute left-6 top-6 z-20 flex items-center gap-3 text-white sm:left-8 sm:top-8"
        href="/"
        variants={fadeUpMotion}
        whileHover={{ y: -2 }}
      >
        <span className="grid size-11 place-items-center rounded-full border-2 border-white">
          <Building2 size={20} strokeWidth={2.5} />
        </span>
        <span className="text-[22px] font-semibold leading-none">VentourKids</span>
      </motion.a>

      <motion.div
        className="relative z-10 mx-auto w-full max-w-[500px] rounded-[28px] border border-white/20 bg-white/10 p-8 shadow-[0_32px_80px_rgba(0,0,0,0.38)] backdrop-blur-xl sm:p-10"
        variants={fadeUpMotion}
      >
        <motion.button
          className="mb-6 flex items-center gap-2 text-sm font-medium text-white/60 transition hover:text-white"
          onClick={() => (stepIndex === 0 ? navigate('/login') : setStepIndex((v) => v - 1))}
          type="button"
        >
          <ArrowLeft size={16} />
          {stepIndex === 0 ? 'Back to login' : 'Previous step'}
        </motion.button>

        <div className="mb-6">
          <h1 className="text-2xl font-semibold text-white">Đăng ký đại diện trường</h1>
          <p className="mt-2 text-sm leading-6 text-white/65">
            Tạo tài khoản, chọn trường, xác minh OTP — sẵn sàng đăng nhập ngay.
          </p>
        </div>

        <div className="mb-8 flex items-center justify-between gap-2">
          {steps.map((s, i) => (
            <div key={s.id} className="flex flex-1 flex-col items-center gap-2">
              <div
                className={`flex h-8 w-8 items-center justify-center rounded-full transition-all duration-300 ${
                  i === stepIndex
                    ? 'bg-white text-neutral-900 ring-4 ring-white/20'
                    : i < stepIndex
                      ? 'bg-white/40 text-white'
                      : 'bg-white/10 text-white/40'
                }`}
              >
                {i < stepIndex ? <CheckCircle2 size={16} /> : <s.icon size={14} strokeWidth={2.5} />}
              </div>
            </div>
          ))}
        </div>

        <AnimatePresence mode="wait">
          {step === 'account' && (
            <motion.form key="step1" variants={stepSlide} initial="hidden" animate="show" exit="exit" className="space-y-4">
              <div>
                <label className="mb-1.5 block text-xs font-medium text-white/70">Họ và tên *</label>
                <input className="input-field" onChange={updateField('fullName')} value={form.fullName} placeholder="Nguyễn Văn A" required />
              </div>

              <div className="grid grid-cols-2 gap-4">
                <div>
                  <label className="mb-1.5 block text-xs font-medium text-white/70">Email *</label>
                  <input className="input-field" type="email" onChange={updateField('email')} value={form.email} placeholder="ban@truong.edu.vn" required />
                </div>
                <div>
                  <label className="mb-1.5 block text-xs font-medium text-white/70">Số điện thoại *</label>
                  <input className="input-field" type="tel" onChange={updateField('phone')} value={form.phone} placeholder="0912345678" required />
                </div>
              </div>

              <div>
                <label className="mb-1.5 block text-xs font-medium text-white/70">Mật khẩu *</label>
                <div className="relative">
                  <input
                    className="input-field pr-12"
                    onChange={updateField('password')}
                    placeholder="Tạo mật khẩu mạnh"
                    required
                    type={showPassword ? 'text' : 'password'}
                    value={form.password}
                  />
                  <button
                    className="absolute right-4 top-1/2 -translate-y-1/2 text-white/40 hover:text-white/70"
                    onClick={() => setShowPassword(!showPassword)}
                    type="button"
                  >
                    {showPassword ? <EyeOff size={17} /> : <Eye size={17} />}
                  </button>
                </div>
                <ul className="mt-3 space-y-1">
                  {evaluatedPasswordRules.map((rule) => (
                    <li className="flex items-center gap-2 text-[11px]" key={rule.id}>
                      {rule.isMet ? <CheckCircle2 className="text-emerald-400" size={13} /> : <Circle className="text-white/30" size={13} />}
                      <span className={rule.isMet ? 'text-white/70' : 'text-white/40'}>{rule.label}</span>
                    </li>
                  ))}
                </ul>
              </div>

              <label className="mt-4 flex cursor-pointer items-start gap-3 rounded-xl border border-white/15 bg-white/5 p-4 text-sm text-white/70">
                <input checked={form.agreeToTerms} className="mt-0.5 h-4 w-4 accent-white" onChange={updateCheckbox('agreeToTerms')} type="checkbox" />
                <span>Tôi đồng ý với điều khoản sử dụng của VentourKids.</span>
              </label>

              <button className="btn-primary mt-2" type="button" onClick={handleNextFromAccount}>
                Tiếp tục <ArrowRight size={16} />
              </button>
            </motion.form>
          )}

          {step === 'school' && (
            <motion.form key="step2" variants={stepSlide} initial="hidden" animate="show" exit="exit" className="space-y-4" onSubmit={submitRegistration}>
              <div className="flex gap-2 rounded-xl border border-white/15 bg-white/5 p-1">
                <button
                  className={`flex-1 rounded-lg px-3 py-2 text-sm font-medium transition ${
                    schoolSource === 'db' ? 'bg-white/20 text-white' : 'text-white/55 hover:text-white'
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
                  className={`flex-1 rounded-lg px-3 py-2 text-sm font-medium transition ${
                    schoolSource === 'map' ? 'bg-white/20 text-white' : 'text-white/55 hover:text-white'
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

              {schoolSource === 'db' ? (
                <div>
                  <label className="mb-1.5 block text-xs font-medium text-white/70">Chọn trường trong hệ thống *</label>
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
                          <div className="font-medium">{option.name}</div>
                          <div className="text-xs text-neutral-500">{option.addressLine}</div>
                        </div>
                      </li>
                    )}
                    value={selectedSchool}
                  />
                </div>
              ) : (
                <div>
                  <label className="mb-1.5 block text-xs font-medium text-white/70">Tìm trường trên Map4D *</label>
                  <Autocomplete
                    filterOptions={(options) => options}
                    getOptionLabel={(option) => option?.description || option?.structured_formatting?.main_text || ''}
                    isOptionEqualToValue={(option, value) => option.place_id === value.place_id}
                    loading={schoolSearchLoading}
                    noOptionsText="Không có kết quả Map4D"
                    onChange={(_, value) => handleSelectMapPlace(value)}
                    onInputChange={(_, value) => setSchoolSearchInput(value)}
                    options={placeOptions}
                    renderInput={(params) => (
                      <TextField {...params} placeholder="VD: THCS Nguyễn Du..." variant="outlined" sx={autocompleteSx} />
                    )}
                    renderOption={(props, option) => (
                      <li {...props} key={option.place_id}>
                        <div className="flex items-start gap-2">
                          <MapPin size={14} className="mt-1 shrink-0 text-neutral-400" />
                          <div>
                            <div className="font-medium">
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
                <div className="rounded-2xl border border-white/15 bg-white/5 p-4 text-sm text-white/70">
                  <p className="font-semibold text-white">{selectedSchool?.name || form.schoolName}</p>
                  <p>{selectedSchool?.addressLine || form.schoolAddressLine}</p>
                  {form.schoolLatitude != null && form.schoolLongitude != null && (
                    <p className="mt-1 text-xs text-white/50">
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
                <div className="grid grid-cols-2 gap-4">
                  <div>
                    <label className="mb-1.5 block text-xs font-medium text-white/70">SĐT cơ quan *</label>
                    <input
                      className="input-field"
                      onChange={updateField('schoolPhone')}
                      value={form.schoolPhone}
                      placeholder="0241234567"
                      required
                    />
                  </div>
                  <div>
                    <label className="mb-1.5 block text-xs font-medium text-white/70">Email cơ quan</label>
                    <input
                      className="input-field"
                      type="email"
                      onChange={updateField('schoolEmail')}
                      value={form.schoolEmail}
                      placeholder="vanphong@truong.edu.vn"
                    />
                  </div>
                </div>
              )}

              <button className="btn-primary mt-2" disabled={isSubmitting} type="submit">
                {isSubmitting ? <span className="spinner" /> : <>Gửi mã OTP <ArrowRight size={16} /></>}
              </button>
            </motion.form>
          )}

          {step === 'otp' && (
            <motion.form key="step3" variants={stepSlide} initial="hidden" animate="show" exit="exit" className="space-y-4" onSubmit={submitOtp}>
              <div>
                <label className="mb-1.5 block text-center text-sm font-medium text-white/80">
                  Nhập mã 6 số đã gửi tới {form.phone}
                </label>
                <input
                  className="mt-4 h-14 w-full rounded-xl border border-white/20 bg-white/10 px-4 text-center text-3xl tracking-[0.45em] text-white placeholder-white/25 outline-none backdrop-blur-sm transition focus:border-white/50 focus:bg-white/15"
                  inputMode="numeric"
                  maxLength={6}
                  onChange={updateField('otpCode')}
                  placeholder="000000"
                  required
                  value={form.otpCode}
                />
              </div>

              <button className="btn-primary mt-4" disabled={isSubmitting || form.otpCode.length < 6} type="submit">
                {isSubmitting ? <span className="spinner" /> : <>Xác minh & hoàn tất <CheckCircle2 size={17} /></>}
              </button>
            </motion.form>
          )}
        </AnimatePresence>
      </motion.div>

      <style>{`
        .input-field {
          @apply h-12 w-full rounded-xl border border-white/20 bg-white/10 px-4 text-sm text-white placeholder-white/35 outline-none backdrop-blur-sm transition focus:border-white/50 focus:bg-white/15;
        }
        .btn-primary {
          @apply flex h-12 w-full items-center justify-center gap-3 rounded-full border border-white/25 bg-white/15 text-sm font-semibold text-white shadow-[inset_0_1px_0_rgba(255,255,255,0.18)] backdrop-blur-sm transition hover:bg-white/20 disabled:opacity-50;
        }
        .spinner {
          @apply h-5 w-5 animate-spin rounded-full border-2 border-white/30 border-t-white;
        }
      `}</style>
    </motion.div>
  )
}

export default SchoolRegistrationPage
