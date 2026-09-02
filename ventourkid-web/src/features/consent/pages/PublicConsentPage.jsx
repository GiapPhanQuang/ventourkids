import { useEffect, useState } from 'react'
import { useParams } from 'react-router-dom'
import { CheckCircle2, LoaderCircle, ShieldCheck } from 'lucide-react'

import { getPublicConsent, submitPublicConsent } from '../api/consentApi'
import FaceConsentLegalNotice from '../components/FaceConsentLegalNotice'
import {
  DEFAULT_MANDATORY_TOUR_TERMS,
  FACE_CONSENT_NOTICE,
  shouldRenderStructuredFaceNotice,
} from '../faceConsentNotice'

export default function PublicConsentPage() {
  const { token } = useParams()
  const [data, setData] = useState(null)
  const [faceAuthorized, setFaceAuthorized] = useState(false)
  const [acceptedTerms, setAcceptedTerms] = useState(false)
  const [attestedGuardian, setAttestedGuardian] = useState(false)
  const [attestedRead, setAttestedRead] = useState(false)
  const [attestedChild, setAttestedChild] = useState(false)
  const [busy, setBusy] = useState(true)
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState('')
  const [done, setDone] = useState(false)

  useEffect(() => {
    getPublicConsent(token).then(setData).catch((e) => setError(e?.message || 'Link không hợp lệ hoặc đã hết hạn.')).finally(() => setBusy(false))
  }, [token])

  const faceAttested = attestedGuardian && attestedRead && attestedChild
  const canSubmit = acceptedTerms && (!faceAuthorized || faceAttested)

  const chooseFace = (value) => {
    setFaceAuthorized(value)
    if (!value) {
      setAttestedGuardian(false)
      setAttestedRead(false)
      setAttestedChild(false)
    }
  }

  const submit = async () => {
    if (!acceptedTerms) {
      setError('Bạn cần chấp nhận điều khoản vận hành bắt buộc của chuyến đi.')
      return
    }
    if (faceAuthorized && !faceAttested) {
      setError('Khi đồng ý khuôn mặt, bạn cần xác nhận đủ các cam kết của phụ huynh.')
      return
    }
    setSubmitting(true); setError('')
    try {
      await submitPublicConsent(token, {
        scopes: { FACE_ATTENDANCE: faceAuthorized },
        acceptedMandatoryTerms: true,
        attestedLegalGuardian: faceAuthorized ? attestedGuardian : false,
        attestedReadFaceNotice: faceAuthorized ? attestedRead : false,
        attestedChildAssentIfAge7Plus: faceAuthorized ? attestedChild : false,
      })
      setDone(true)
    } catch (e) { setError(e?.message || 'Không ghi nhận được phản hồi. Vui lòng thử lại.') } finally { setSubmitting(false) }
  }

  if (busy) return <main className="grid min-h-screen place-items-center bg-slate-50"><div role="status" className="text-center"><LoaderCircle className="mx-auto animate-spin text-teal-700" /><p className="mt-3 text-sm text-slate-600">Đang tải gói đồng thuận…</p></div></main>
  if (done) return <main className="grid min-h-screen place-items-center bg-slate-50 p-4"><section className="w-full max-w-lg rounded-2xl bg-white p-8 text-center shadow-xl"><CheckCircle2 size={52} className="mx-auto text-emerald-600"/><h1 className="mt-4 text-2xl font-bold text-slate-900">Đã ghi nhận phản hồi</h1><p className="mt-2 text-slate-600">Cảm ơn bạn. Điều khoản chuyến đã được xác nhận{faceAuthorized ? ' và đồng ý điểm danh khuôn mặt.' : '. Điểm danh khuôn mặt chưa được đồng ý — giáo viên sẽ điểm danh thủ công.'}</p></section></main>
  if (!data) return <main className="grid min-h-screen place-items-center bg-slate-50 p-4"><p className="rounded-xl bg-white p-6 text-red-700 shadow">{error}</p></main>

  const faceDescription = data.scopeDescriptions?.FACE_ATTENDANCE
  const mandatoryTerms = data.mandatoryTourTerms || DEFAULT_MANDATORY_TOUR_TERMS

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
          <FaceConsentLegalNotice
            snapshotText={faceDescription}
            useStructured={shouldRenderStructuredFaceNotice(faceDescription)}
          />
          <div className="mt-3 grid grid-cols-2 gap-2">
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
                  onChange={() => chooseFace(value)}
                />
                {value ? 'Đồng ý' : 'Không đồng ý'}
              </label>
            ))}
          </div>
          {faceAuthorized ? (
            <div className="mt-4 space-y-2 rounded-lg border border-teal-100 bg-teal-50/60 p-3">
              <h3 className="text-sm font-semibold text-slate-900">6. Cam kết và xác nhận từ phụ huynh</h3>
              {FACE_CONSENT_NOTICE.attestations.map((item) => {
                const checked = item.id === 'guardian' ? attestedGuardian : item.id === 'read' ? attestedRead : attestedChild
                const setter = item.id === 'guardian' ? setAttestedGuardian : item.id === 'read' ? setAttestedRead : setAttestedChild
                return (
                  <label key={item.id} className="flex cursor-pointer items-start gap-3 rounded-lg bg-white px-3 py-2 text-sm text-slate-800">
                    <input type="checkbox" className="mt-0.5 h-4 w-4 accent-teal-700" checked={checked} onChange={(e) => setter(e.target.checked)} />
                    <span>{item.label}</span>
                  </label>
                )
              })}
            </div>
          ) : null}
        </fieldset>
      </section>

      <section className="mt-5 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
        {error && <p role="alert" className="mb-3 text-sm text-red-700">{error}</p>}
        <button type="button" onClick={submit} disabled={submitting || !canSubmit} className="w-full rounded-lg bg-teal-700 px-4 py-3 font-bold text-white disabled:opacity-50">{submitting ? 'Đang xác nhận…' : 'Xác nhận phản hồi'}</button>
      </section>
    </div>
  </main>
}
