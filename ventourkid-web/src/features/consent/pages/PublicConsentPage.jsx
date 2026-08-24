import { useEffect, useState } from 'react'
import { useParams } from 'react-router-dom'
import { CheckCircle2, LoaderCircle, LockKeyhole, ShieldCheck } from 'lucide-react'

import { getPublicConsent, sendPublicConsentOtp, submitPublicConsent } from '../api/consentApi'

const DEFAULT_MANDATORY_TERMS =
  'Tham gia chuyến đi đồng nghĩa với việc chấp nhận xử lý các dữ liệu vận hành bắt buộc sau:\n'
  + '1) Định vị GPS từ điện thoại hướng dẫn viên đang cầm máy. Đây không phải vị trí xe hay từng học sinh; tín hiệu có thể mất khi hết pin, mất mạng, hoặc HDV rời xe.\n'
  + '2) Chụp, lưu ảnh và video nội bộ phục vụ phụ huynh, nhà trường và đội vận hành — không dùng cho quảng cáo công khai.\n'
  + 'Đây là điều kiện tham gia dịch vụ, không phải lựa chọn riêng.'

export default function PublicConsentPage() {
  const { token } = useParams()
  const [data, setData] = useState(null)
  const [faceAuthorized, setFaceAuthorized] = useState(false)
  const [acceptedTerms, setAcceptedTerms] = useState(false)
  const [otp, setOtp] = useState('')
  const [busy, setBusy] = useState(true)
  const [sending, setSending] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [sentTo, setSentTo] = useState('')
  const [error, setError] = useState('')
  const [done, setDone] = useState(false)

  useEffect(() => {
    getPublicConsent(token).then(setData).catch((e) => setError(e?.message || 'Link không hợp lệ hoặc đã hết hạn.')).finally(() => setBusy(false))
  }, [token])

  const sendOtp = async () => {
    setSending(true); setError('')
    try { const result = await sendPublicConsentOtp(token); setSentTo(result.phoneMasked || data?.phoneMasked || '') }
    catch (e) { setError(e?.message || 'Không gửi được OTP.') } finally { setSending(false) }
  }
  const submit = async () => {
    if (!acceptedTerms) {
      setError('Bạn cần chấp nhận điều khoản vận hành bắt buộc của chuyến đi.')
      return
    }
    setSubmitting(true); setError('')
    try {
      await submitPublicConsent(token, {
        otpCode: otp,
        scopes: { FACE_ATTENDANCE: faceAuthorized },
        acceptedMandatoryTerms: true,
      })
      setDone(true)
    } catch (e) { setError(e?.message || 'OTP không đúng hoặc đã hết hạn.') } finally { setSubmitting(false) }
  }

  if (busy) return <main className="grid min-h-screen place-items-center bg-slate-50"><div role="status" className="text-center"><LoaderCircle className="mx-auto animate-spin text-teal-700" /><p className="mt-3 text-sm text-slate-600">Đang tải gói đồng thuận…</p></div></main>
  if (done) return <main className="grid min-h-screen place-items-center bg-slate-50 p-4"><section className="w-full max-w-lg rounded-2xl bg-white p-8 text-center shadow-xl"><CheckCircle2 size={52} className="mx-auto text-emerald-600"/><h1 className="mt-4 text-2xl font-bold text-slate-900">Đã ghi nhận phản hồi</h1><p className="mt-2 text-slate-600">Cảm ơn bạn. Điều khoản chuyến đã được xác nhận{faceAuthorized ? ' và đồng ý điểm danh khuôn mặt.' : '. Điểm danh khuôn mặt chưa được đồng ý — giáo viên sẽ điểm danh thủ công.'}</p></section></main>
  if (!data) return <main className="grid min-h-screen place-items-center bg-slate-50 p-4"><p className="rounded-xl bg-white p-6 text-red-700 shadow">{error}</p></main>

  const faceDescription = data.scopeDescriptions?.FACE_ATTENDANCE
    || 'Dùng dữ liệu khuôn mặt để hỗ trợ điểm danh trong chuyến đi. Từ chối thì giáo viên điểm danh thủ công.'
  const mandatoryTerms = data.mandatoryTourTerms || DEFAULT_MANDATORY_TERMS

  return <main className="min-h-screen bg-gradient-to-b from-teal-50 to-slate-50 px-4 py-8">
    <div className="mx-auto max-w-2xl">
      <header className="mb-5 flex items-center gap-3"><ShieldCheck className="text-teal-700"/><div><p className="text-xs font-bold uppercase tracking-widest text-teal-700">VentourKids</p><h1 className="text-2xl font-bold text-slate-900">{data.title || 'Đồng thuận dữ liệu chuyến đi'}</h1></div></header>
      <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
        <p className="font-semibold text-slate-900">{data.studentName} · {data.tourName}</p>
        <p className="mt-3 whitespace-pre-line text-sm leading-6 text-slate-600">{data.noticeText}</p>
        <p className="mt-2 text-xs text-slate-500">Phiên bản thông báo: {data.version}</p>
      </section>

      <section className="mt-5 rounded-xl border border-amber-200 bg-amber-50 p-4 shadow-sm" aria-label="Điều khoản vận hành bắt buộc">
        <h2 className="font-semibold text-amber-950">Điều khoản vận hành bắt buộc</h2>
        <p className="mt-2 whitespace-pre-line text-sm leading-6 text-amber-900/90">{mandatoryTerms}</p>
        <label className="mt-4 flex cursor-pointer items-start gap-3 rounded-lg border border-amber-200 bg-white px-3 py-3 text-sm text-slate-800">
          <input type="checkbox" className="mt-0.5 h-4 w-4 accent-teal-700" checked={acceptedTerms} onChange={(e) => setAcceptedTerms(e.target.checked)} />
          <span>Tôi đã đọc và <strong>chấp nhận</strong> các điều khoản vận hành bắt buộc ở trên (GPS điện thoại HDV, media nội bộ).</span>
        </label>
      </section>

      <section className="mt-5" aria-label="Đồng thuận khuôn mặt">
        <fieldset className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
          <legend className="px-1 font-semibold text-slate-900">Điểm danh khuôn mặt (tùy chọn)</legend>
          <p className="mb-3 text-sm text-slate-600">{faceDescription}</p>
          <div className="grid grid-cols-2 gap-2">
            {[true, false].map((value) => (
              <label
                key={String(value)}
                className={`cursor-pointer rounded-lg border px-3 py-2 text-center text-sm font-medium ${
                  faceAuthorized === value
                    ? value ? 'border-emerald-500 bg-emerald-50 text-emerald-800' : 'border-rose-400 bg-rose-50 text-rose-800'
                    : 'border-slate-200 text-slate-600'
                }`}
              >
                <input
                  type="radio"
                  className="sr-only"
                  name="FACE_ATTENDANCE"
                  checked={faceAuthorized === value}
                  onChange={() => setFaceAuthorized(value)}
                />
                {value ? 'Đồng ý' : 'Không đồng ý'}
              </label>
            ))}
          </div>
        </fieldset>
      </section>

      <section className="mt-5 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
        <div className="flex items-center gap-2 font-semibold text-slate-900"><LockKeyhole size={18}/>Xác nhận cuối bằng OTP</div>
        <button type="button" onClick={sendOtp} disabled={sending} className="mt-4 rounded-lg border border-teal-700 px-4 py-2 text-sm font-semibold text-teal-800 disabled:opacity-50">{sending ? 'Đang gửi…' : sentTo ? 'Gửi lại OTP' : 'Gửi OTP'}</button>
        {sentTo && <p className="mt-2 text-xs text-slate-500">Mã đã gửi tới {sentTo}</p>}
        <input aria-label="Mã OTP" value={otp} onChange={(e) => setOtp(e.target.value.replace(/\D/g, '').slice(0, 6))} inputMode="numeric" maxLength={6} placeholder="Nhập 6 chữ số" className="mt-4 w-full rounded-lg border border-slate-300 px-4 py-3 text-center text-xl tracking-[.4em] outline-none focus:border-teal-600 focus:ring-2 focus:ring-teal-100"/>
        {error && <p role="alert" className="mt-3 text-sm text-red-700">{error}</p>}
        <button type="button" onClick={submit} disabled={submitting || otp.length !== 6 || !sentTo || !acceptedTerms} className="mt-4 w-full rounded-lg bg-teal-700 px-4 py-3 font-bold text-white disabled:opacity-50">{submitting ? 'Đang xác nhận…' : 'Xác nhận phản hồi'}</button>
      </section>
    </div>
  </main>
}
