import { ArrowLeft, ArrowRight, ArrowUpRight, CheckCircle2, Circle, Eye, EyeOff, UploadCloud, X, Building2, User, FileText, Smartphone } from 'lucide-react'
import { motion, AnimatePresence } from 'motion/react'
import { useState, useRef } from 'react'
import { useNavigate } from 'react-router-dom'
import { toast } from 'sonner'
import { submitSchoolRegistration, verifySchoolRegistrationPhone } from '../api/schoolRegistrationApi'

const heroVideo = '/videos/home-banner.mp4'
const SPECIAL_CHARACTERS = '-!@#$%^&*()+?'
const TERMS_VERSION = '2026-06-22-v1'

const initialForm = {
  // Representative
  fullName: '',
  positionTitle: '',
  department: '',
  phone: '',
  email: '',
  password: '',
  reason: '',
  agreeToTerms: false,
  // School
  schoolName: '',
  schoolAddressLine: '',
  schoolPhone: '',
  schoolEmail: '',
  schoolWebsiteUrl: '',
  // File
  proofDocument: null,
  // OTP
  otpCode: ''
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
  { id: 'representative', title: 'Your Info', icon: User },
  { id: 'school', title: 'School Info', icon: Building2 },
  { id: 'document', title: 'Proof Document', icon: FileText },
  { id: 'otp', title: 'Verification', icon: Smartphone }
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

function SchoolRegistrationPage() {
  const [form, setForm] = useState(initialForm)
  const [stepIndex, setStepIndex] = useState(0)
  const [isSubmitting, setIsSubmitting] = useState(false)
  const [showPassword, setShowPassword] = useState(false)
  const [showTerms, setShowTerms] = useState(false)
  const [requestId, setRequestId] = useState(null)
  
  const fileInputRef = useRef(null)
  const navigate = useNavigate()

  const step = steps[stepIndex].id

  const evaluatedPasswordRules = passwordRules.map((rule) => ({
    ...rule,
    isMet: rule.test(form.password),
  }))
  const isPasswordValid = evaluatedPasswordRules.every((rule) => rule.isMet)
  const isPhoneValid = isVietnamPhoneNumber(form.phone)
  const isEmailValid = isEmail(form.email)
  const isSchoolPhoneValid = isVietnamPhoneNumber(form.schoolPhone) || form.schoolPhone.length >= 9

  const updateField = (field) => (event) => setForm((v) => ({ ...v, [field]: event.target.value }))
  const updateCheckbox = (field) => (event) => setForm((v) => ({ ...v, [field]: event.target.checked }))

  const handleNextStep = () => {
    if (step === 'representative') {
      if (!form.fullName || !form.positionTitle || !form.email || !form.phone) {
        toast.error('Please fill in all required fields.')
        return
      }
      if (!isEmailValid) return toast.error('Invalid email address.')
      if (!isPhoneValid) return toast.error('Invalid phone number.')
      if (!isPasswordValid) return toast.error('Password does not meet requirements.')
      if (!form.agreeToTerms) return toast.error('Please accept the Terms & Conditions.')
    }
    if (step === 'school') {
      if (!form.schoolName || !form.schoolAddressLine || !form.schoolPhone) {
        toast.error('Please fill in all required fields.')
        return
      }
      if (!isSchoolPhoneValid) return toast.error('Invalid school phone number.')
      if (form.schoolEmail && !isEmail(form.schoolEmail)) return toast.error('Invalid school email.')
    }
    setStepIndex(v => v + 1)
  }

  const handlePrevStep = () => setStepIndex(v => v - 1)

  const handleFileChange = (e) => {
    if (e.target.files && e.target.files[0]) {
      const file = e.target.files[0]
      if (file.size > 10 * 1024 * 1024) {
        toast.error('File is too large. Maximum size is 10MB.')
        return
      }
      setForm(v => ({ ...v, proofDocument: file }))
    }
  }

  const submitRegistration = async (e) => {
    e.preventDefault()
    if (!form.proofDocument) {
      toast.error('Please upload a proof document.')
      return
    }
    
    setIsSubmitting(true)
    try {
      const payload = {
        fullName: form.fullName,
        email: form.email,
        phone: normalizePhoneNumber(form.phone),
        password: form.password,
        schoolName: form.schoolName,
        schoolAddressLine: form.schoolAddressLine,
        schoolPhone: normalizePhoneNumber(form.schoolPhone),
        schoolEmail: form.schoolEmail || undefined,
        schoolWebsiteUrl: form.schoolWebsiteUrl || undefined,
        positionTitle: form.positionTitle,
        department: form.department || undefined,
        reason: form.reason || undefined,
        agreeToTerms: form.agreeToTerms
      }
      
      const res = await submitSchoolRegistration(payload, form.proofDocument)
      setRequestId(res.requestId)
      toast.success('Registration submitted! OTP sent to your phone.')
      setStepIndex(3) // move to OTP step
    } catch (err) {
      toast.error(err.message || 'Failed to submit registration')
    } finally {
      setIsSubmitting(false)
    }
  }

  const submitOtp = async (e) => {
    e.preventDefault()
    if (!form.otpCode || form.otpCode.length < 6) {
      toast.error('Please enter a valid 6-digit OTP code.')
      return
    }
    setIsSubmitting(true)
    try {
      await verifySchoolRegistrationPhone(requestId, normalizePhoneNumber(form.phone), form.otpCode)
      toast.success('Registration verified! Pending admin approval.')
      navigate('/login', { replace: true })
    } catch (err) {
      toast.error(err.message || 'Failed to verify OTP')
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
      {/* ── Background ── */}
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
      
      {/* ── Brand logo ── */}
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

      {/* ── Card ── */}
      <motion.div
        className="relative z-10 mx-auto w-full max-w-[500px] rounded-[28px] border border-white/20 bg-white/10 p-8 shadow-[0_32px_80px_rgba(0,0,0,0.38)] backdrop-blur-xl sm:p-10"
        variants={fadeUpMotion}
      >
        {/* Back link */}
        <motion.button
          className="mb-6 flex items-center gap-2 text-sm font-medium text-white/60 transition hover:text-white"
          onClick={() => stepIndex === 0 ? navigate('/login') : handlePrevStep()}
          type="button"
        >
          <ArrowLeft size={16} />
          {stepIndex === 0 ? 'Back to login' : 'Previous step'}
        </motion.button>

        {/* Header */}
        <div className="mb-6">
          <h1 className="text-2xl font-semibold text-white">School Registration</h1>
          <p className="mt-2 text-sm leading-6 text-white/65">
            Partner with VentourKids to manage and monitor school tours efficiently.
          </p>
        </div>

        {/* Progress Stepper */}
        <div className="mb-8 flex items-center justify-between gap-2">
          {steps.map((s, i) => (
            <div key={s.id} className="flex flex-1 flex-col items-center gap-2">
              <div 
                className={`flex h-8 w-8 items-center justify-center rounded-full transition-all duration-300 ${
                  i === stepIndex ? 'bg-white text-neutral-900 ring-4 ring-white/20' : 
                  i < stepIndex ? 'bg-white/40 text-white' : 'bg-white/10 text-white/40'
                }`}
              >
                {i < stepIndex ? <CheckCircle2 size={16} /> : <s.icon size={14} strokeWidth={2.5} />}
              </div>
            </div>
          ))}
        </div>

        <AnimatePresence mode="wait">
          {/* STEP 1: Representative */}
          {step === 'representative' && (
            <motion.form key="step1" variants={stepSlide} initial="hidden" animate="show" exit="exit" className="space-y-4">
              <div className="grid grid-cols-2 gap-4">
                <div>
                  <label className="mb-1.5 block text-xs font-medium text-white/70">Full Name *</label>
                  <input className="input-field" onChange={updateField('fullName')} value={form.fullName} placeholder="Nguyen Van A" required />
                </div>
                <div>
                  <label className="mb-1.5 block text-xs font-medium text-white/70">Job Title *</label>
                  <input className="input-field" onChange={updateField('positionTitle')} value={form.positionTitle} placeholder="Vice Principal" required />
                </div>
              </div>
              
              <div className="grid grid-cols-2 gap-4">
                <div>
                  <label className="mb-1.5 block text-xs font-medium text-white/70">Email *</label>
                  <input className="input-field" type="email" onChange={updateField('email')} value={form.email} placeholder="contact@school.edu.vn" required />
                </div>
                <div>
                  <label className="mb-1.5 block text-xs font-medium text-white/70">Phone *</label>
                  <input className="input-field" type="tel" onChange={updateField('phone')} value={form.phone} placeholder="0912345678" required />
                </div>
              </div>

              <div>
                <label className="mb-1.5 block text-xs font-medium text-white/70">Department (Optional)</label>
                <input className="input-field" onChange={updateField('department')} value={form.department} placeholder="Administration" />
              </div>

              <div>
                <label className="mb-1.5 block text-xs font-medium text-white/70">Password *</label>
                <div className="relative">
                  <input
                    className="input-field pr-12"
                    onChange={updateField('password')}
                    placeholder="Create a strong password"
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
                  {evaluatedPasswordRules.map(rule => (
                    <li className="flex items-center gap-2 text-[11px]" key={rule.id}>
                      {rule.isMet ? <CheckCircle2 className="text-emerald-400" size={13} /> : <Circle className="text-white/30" size={13} />}
                      <span className={rule.isMet ? 'text-white/70' : 'text-white/40'}>{rule.label}</span>
                    </li>
                  ))}
                </ul>
              </div>

              <label className="mt-4 flex cursor-pointer items-start gap-3 rounded-xl border border-white/15 bg-white/5 p-4 text-sm text-white/70">
                <input checked={form.agreeToTerms} className="mt-0.5 h-4 w-4 accent-white" onChange={updateCheckbox('agreeToTerms')} type="checkbox" />
                <span>I agree to the <button className="font-semibold text-white underline" onClick={() => setShowTerms(true)} type="button">Terms & Conditions</button>.</span>
              </label>

              <button className="btn-primary mt-2" type="button" onClick={handleNextStep}>
                Next Step <ArrowRight size={16} />
              </button>
            </motion.form>
          )}

          {/* STEP 2: School */}
          {step === 'school' && (
            <motion.form key="step2" variants={stepSlide} initial="hidden" animate="show" exit="exit" className="space-y-4">
              <div>
                <label className="mb-1.5 block text-xs font-medium text-white/70">School Name *</label>
                <input className="input-field" onChange={updateField('schoolName')} value={form.schoolName} placeholder="E.g. Greenfield High School" required />
              </div>
              
              <div>
                <label className="mb-1.5 block text-xs font-medium text-white/70">School Address *</label>
                <input className="input-field" onChange={updateField('schoolAddressLine')} value={form.schoolAddressLine} placeholder="123 Main St, City" required />
              </div>

              <div className="grid grid-cols-2 gap-4">
                <div>
                  <label className="mb-1.5 block text-xs font-medium text-white/70">School Phone *</label>
                  <input className="input-field" onChange={updateField('schoolPhone')} value={form.schoolPhone} placeholder="0241234567" required />
                </div>
                <div>
                  <label className="mb-1.5 block text-xs font-medium text-white/70">School Email</label>
                  <input className="input-field" type="email" onChange={updateField('schoolEmail')} value={form.schoolEmail} placeholder="info@school.edu.vn" />
                </div>
              </div>

              <div>
                <label className="mb-1.5 block text-xs font-medium text-white/70">Website URL (Optional)</label>
                <input className="input-field" onChange={updateField('schoolWebsiteUrl')} value={form.schoolWebsiteUrl} placeholder="https://school.edu.vn" />
              </div>

              <div>
                <label className="mb-1.5 block text-xs font-medium text-white/70">Reason for registering</label>
                <textarea className="input-field h-20 resize-none py-3" onChange={updateField('reason')} value={form.reason} placeholder="To organize and monitor summer tours..." />
              </div>

              <button className="btn-primary mt-2" type="button" onClick={handleNextStep}>
                Next Step <ArrowRight size={16} />
              </button>
            </motion.form>
          )}

          {/* STEP 3: Document */}
          {step === 'document' && (
            <motion.form key="step3" variants={stepSlide} initial="hidden" animate="show" exit="exit" className="space-y-4" onSubmit={submitRegistration}>
              <div className="rounded-2xl border-2 border-dashed border-white/20 bg-white/5 p-8 text-center transition hover:bg-white/10">
                <input type="file" ref={fileInputRef} className="hidden" accept=".pdf,.png,.jpg,.jpeg" onChange={handleFileChange} />
                <div className="mx-auto mb-4 flex h-16 w-16 items-center justify-center rounded-full bg-white/10 text-white">
                  <UploadCloud size={28} />
                </div>
                <h3 className="mb-1 text-base font-medium text-white">Upload Proof Document</h3>
                <p className="mb-4 text-xs text-white/60">Letter of Authorization, School ID, or Official Request Letter (PDF, JPG, PNG up to 10MB)</p>
                <button type="button" onClick={() => fileInputRef.current?.click()} className="rounded-full bg-white/20 px-6 py-2.5 text-sm font-medium text-white transition hover:bg-white/30">
                  {form.proofDocument ? 'Change File' : 'Select File'}
                </button>
                {form.proofDocument && (
                  <div className="mt-4 flex items-center justify-center gap-2 text-sm text-emerald-400">
                    <CheckCircle2 size={16} />
                    <span className="truncate max-w-[200px]">{form.proofDocument.name}</span>
                  </div>
                )}
              </div>

              <button className="btn-primary" disabled={isSubmitting || !form.proofDocument} type="submit">
                {isSubmitting ? <span className="spinner" /> : <>Submit Registration <ArrowUpRight size={17} /></>}
              </button>
            </motion.form>
          )}

          {/* STEP 4: OTP */}
          {step === 'otp' && (
            <motion.form key="step4" variants={stepSlide} initial="hidden" animate="show" exit="exit" className="space-y-4" onSubmit={submitOtp}>
              <div>
                <label className="mb-1.5 block text-center text-sm font-medium text-white/80">Enter the 6-digit code sent to {form.phone}</label>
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
                {isSubmitting ? <span className="spinner" /> : <>Verify & Complete <CheckCircle2 size={17} /></>}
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
