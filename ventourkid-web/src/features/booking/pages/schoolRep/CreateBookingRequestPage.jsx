import { useEffect, useState } from 'react'
import {
  CalendarDays,
  Check,
  ClipboardList,
  LoaderCircle,
  PackageSearch,
  Users,
} from 'lucide-react'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import InlineSpinner from '../../../../shared/components/ui/InlineSpinner'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import { getPublicTourPackage, listPublicTourPackages } from '../../../tourpackage/api/publicTourPackageApi'
import { createBooking } from '../../api/bookingApi'

const fieldClass =
  'h-12 w-full rounded-xl border border-slate-200 bg-slate-50 px-4 text-base text-slate-900 outline-none transition duration-200 placeholder:text-slate-400 focus:border-sky-700 focus:bg-white focus:ring-2 focus:ring-sky-700/20 disabled:cursor-not-allowed disabled:opacity-60'

const labelClass = 'mb-2 block text-sm font-semibold text-slate-800'
const FUTURE_DATE_MESSAGE = 'Ngày tham quan phải sau ngày hôm nay.'

function isAfterToday(isoDate) {
  const today = new Date()
  const month = String(today.getMonth() + 1).padStart(2, '0')
  const day = String(today.getDate()).padStart(2, '0')
  return isoDate > `${today.getFullYear()}-${month}-${day}`
}

function formatPackageLabel(tourPackage) {
  if (!tourPackage?.name) return ''
  return tourPackage.basePrice != null
    ? `${tourPackage.name} · giá: ${Number(tourPackage.basePrice).toLocaleString('vi-VN')} đ`
    : tourPackage.name
}

function CreateBookingRequestPage() {
  const { packageId } = useParams()
  const navigate = useNavigate()
  const lockedPackageId = packageId || ''

  const [form, setForm] = useState({
    tourPackageId: lockedPackageId,
    expectedStudentCount: '',
    expectedTeacherCount: 0,
    expectedParentCount: 0,
    targetGrade: '',
    desiredTourDate: '',
    specialRequirements: '',
  })
  const [fieldErrors, setFieldErrors] = useState({})
  const [submitting, setSubmitting] = useState(false)

  const [packages, setPackages] = useState([])
  const [lockedPackage, setLockedPackage] = useState(null)
  const [packagesLoading, setPackagesLoading] = useState(true)
  const [packagesError, setPackagesError] = useState(null)

  useEffect(() => {
    let cancelled = false
    setPackagesLoading(true)
    setPackagesError(null)

    const load = lockedPackageId
      ? getPublicTourPackage(lockedPackageId).then((tourPackage) => {
          if (cancelled) return
          setLockedPackage(tourPackage)
          setPackages(tourPackage ? [tourPackage] : [])
        })
      : listPublicTourPackages().then((data) => {
          if (!cancelled) setPackages(Array.isArray(data) ? data : [])
        })

    load
      .catch((error) => {
        if (cancelled) return
        setPackages([])
        setLockedPackage(null)
        setPackagesError(error?.message || 'Không tải được danh sách gói chuyến tham quan.')
        toast.error(error?.message || 'Không tải được danh sách gói chuyến tham quan.')
      })
      .finally(() => {
        if (!cancelled) setPackagesLoading(false)
      })

    return () => {
      cancelled = true
    }
  }, [lockedPackageId])

  const selectedPackage =
    lockedPackage || packages.find((pkg) => String(pkg.id) === String(form.tourPackageId)) || null

  const step1Done =
    form.expectedStudentCount !== '' &&
    form.expectedStudentCount != null &&
    Number(form.expectedStudentCount) >= 0 &&
    Boolean(form.targetGrade.trim()) &&
    Boolean(form.desiredTourDate)

  const validateForm = () => {
    const next = {}
    if (
      form.expectedStudentCount === '' ||
      form.expectedStudentCount == null ||
      Number(form.expectedStudentCount) < 0
    ) {
      next.expectedStudentCount = 'Số học sinh không được âm.'
    }
    if (!form.targetGrade.trim()) next.targetGrade = 'Nhập khối lớp mục tiêu.'
    if (!form.desiredTourDate) next.desiredTourDate = 'Chọn ngày tham quan dự kiến.'
    else if (!isAfterToday(form.desiredTourDate)) {
      next.desiredTourDate = FUTURE_DATE_MESSAGE
    }
    setFieldErrors(next)
    return Object.keys(next).length === 0
  }

  const setF = (key) => (e) => {
    setForm((p) => ({ ...p, [key]: e.target.value }))
    setFieldErrors((p) => ({ ...p, [key]: undefined }))
  }

  const handleSubmit = async (e) => {
    e.preventDefault()
    if (!validateForm()) {
      toast.error(
        form.desiredTourDate && !isAfterToday(form.desiredTourDate)
          ? FUTURE_DATE_MESSAGE
          : 'Vui lòng điền đủ số học sinh, khối lớp và ngày tham quan dự kiến.',
      )
      return
    }
    setSubmitting(true)
    try {
      const booking = await createBooking({
        tourPackageId: form.tourPackageId || undefined,
        expectedStudentCount: Number(form.expectedStudentCount),
        expectedTeacherCount: Number(form.expectedTeacherCount) || 0,
        expectedParentCount: Number(form.expectedParentCount) || 0,
        targetGrade: form.targetGrade.trim(),
        desiredTourDate: form.desiredTourDate,
        specialRequirements: form.specialRequirements.trim() || undefined,
      })
      toast.success('Đã gửi yêu cầu đặt chuyến tham quan.')
      navigate(`/school-rep/bookings/${booking.id}`)
    } catch (error) {
      toast.error(error?.message || 'Không thể tạo yêu cầu đặt chuyến tham quan.')
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <>
      <PageHeader
        crumbs={[{ label: 'Danh sách booking', to: '/school-rep/bookings' }, { label: 'Tạo yêu cầu' }]}
        eyebrow="Nhà trường"
        title="Tạo yêu cầu đặt chuyến tham quan"
        description={
          lockedPackageId
            ? lockedPackage?.name
              ? `Gửi yêu cầu đặt chuyến tham quan cho ${lockedPackage.name}. Điền số học sinh, khối lớp và ngày dự kiến để hoàn tất.`
              : 'Gửi yêu cầu đặt chuyến tham quan cho gói đã chọn. Điền số học sinh, khối lớp và ngày dự kiến để hoàn tất.'
            : 'Gửi yêu cầu mới tới đội ngũ kinh doanh VentourKids. Chúng tôi sẽ tư vấn và lên đề xuất phù hợp.'
        }
      />

      <nav aria-label="Tiến trình tạo yêu cầu" className="mb-6">
        <ol className="grid gap-3 sm:grid-cols-2">
          <li
            className={`flex items-center gap-3 rounded-2xl border px-4 py-3 ${
              form.tourPackageId ? 'border-sky-200 bg-sky-50' : 'border-slate-200 bg-white'
            }`}
          >
            <span
              className={`grid size-9 place-items-center rounded-full text-sm font-bold ${
                form.tourPackageId ? 'bg-sky-600 text-white' : 'bg-slate-900 text-white'
              }`}
            >
              {form.tourPackageId ? <Check size={16} strokeWidth={2.5} /> : '1'}
            </span>
            <div>
              <p className="text-sm font-bold text-slate-900">Gói chuyến tham quan</p>
              <p className="text-xs text-slate-500">
                {form.tourPackageId
                  ? selectedPackage?.name || 'Đã chọn gói tour'
                  : 'Tuỳ chọn — có thể để trống để được tư vấn'}
              </p>
            </div>
          </li>
          <li
            className={`flex items-center gap-3 rounded-2xl border px-4 py-3 ${
              step1Done ? 'border-sky-200 bg-sky-50' : 'border-slate-200 bg-white'
            }`}
          >
            <span
              className={`grid size-9 place-items-center rounded-full text-sm font-bold ${
                step1Done ? 'bg-sky-600 text-white' : 'bg-slate-900 text-white'
              }`}
            >
              {step1Done ? <Check size={16} strokeWidth={2.5} /> : '2'}
            </span>
            <div>
              <p className="text-sm font-bold text-slate-900">Thông tin yêu cầu</p>
              <p className="text-xs text-slate-500">Số HS, khối lớp, ngày tour</p>
            </div>
          </li>
        </ol>
      </nav>

      <form noValidate className="w-full space-y-6" onSubmit={handleSubmit}>
        <Card className="!p-6">
          <div className="flex items-start gap-3">
            <span className="grid size-10 shrink-0 place-items-center rounded-xl bg-sky-50 text-sky-700">
              <PackageSearch size={20} />
            </span>
            <div>
              <h2 className="text-lg font-bold text-slate-900">Gói chuyến tham quan</h2>
              <p className="mt-1 text-sm leading-6 text-slate-600">
                {lockedPackageId
                  ? 'Gói đã chọn từ trang chi tiết. Không thể đổi trên form này.'
                  : 'Chọn gói tour có sẵn để chúng tôi lên đề xuất phù hợp hơn. Có thể để trống nếu muốn được tư vấn tự do.'}
              </p>
            </div>
          </div>

          <div className="mt-5">
            <label className={labelClass} htmlFor="tour-package">
              Gói chuyến tham quan{lockedPackageId ? '' : ' (tuỳ chọn)'}
            </label>
            {packagesLoading ? (
              <div
                className="flex h-12 items-center gap-2 rounded-xl border border-slate-200 bg-slate-50 px-4 text-sm text-slate-600"
                role="status"
              >
                <LoaderCircle className="animate-spin text-sky-600" size={18} />
                Đang tải gói chuyến tham quan...
              </div>
            ) : lockedPackageId ? (
              <input
                id="tour-package"
                disabled
                value={formatPackageLabel(lockedPackage) || 'Gói chuyến tham quan đã chọn'}
                className={fieldClass}
              />
            ) : (
              <select
                id="tour-package"
                value={form.tourPackageId}
                onChange={setF('tourPackageId')}
                className={fieldClass}
              >
                <option value="">— Chưa chọn gói / để được tư vấn —</option>
                {packages.map((pkg) => (
                  <option key={pkg.id} value={pkg.id}>
                    {formatPackageLabel(pkg)}
                  </option>
                ))}
              </select>
            )}
            {packagesError ? (
              <p className="mt-1.5 text-sm text-amber-700">{packagesError}</p>
            ) : lockedPackageId ? null : (
              <p className="mt-1.5 text-sm text-slate-500">
                Chọn để đội kinh doanh có thể soạn đề xuất sát với nhu cầu trường hơn. Vẫn có thể thay đổi sau.
              </p>
            )}
          </div>
        </Card>

        <Card className="!p-6">
          <div className="flex items-start gap-3">
            <span className="grid size-10 shrink-0 place-items-center rounded-xl bg-amber-50 text-amber-700">
              <ClipboardList size={20} />
            </span>
            <div>
              <h2 className="text-lg font-bold text-slate-900">Thông tin yêu cầu</h2>
              <p className="mt-1 text-sm leading-6 text-slate-600">
                Điền số lượng học sinh, khối lớp và ngày dự kiến để chúng tôi sắp xếp chuyến phù hợp.
              </p>
            </div>
          </div>

          <fieldset disabled={submitting} className="mt-5 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            <div>
              <label className={labelClass} htmlFor="expected-students">
                <span className="inline-flex items-center gap-1.5">
                  <Users size={14} className="text-slate-400" />
                  Số học sinh dự kiến *
                </span>
              </label>
              <input
                id="expected-students"
                type="number"
                min={0}
                placeholder="Ví dụ: 84"
                aria-invalid={Boolean(fieldErrors.expectedStudentCount)}
                onWheel={(e) => e.currentTarget.blur()}
                value={form.expectedStudentCount}
                onChange={setF('expectedStudentCount')}
                className={fieldClass}
              />
              {fieldErrors.expectedStudentCount ? (
                <p className="mt-1.5 text-sm text-red-600">{fieldErrors.expectedStudentCount}</p>
              ) : null}
            </div>

            <div>
              <label className={labelClass} htmlFor="expected-teachers">
                Số giáo viên dự kiến
              </label>
              <input
                id="expected-teachers"
                type="number"
                min={0}
                placeholder="Ví dụ: 4"
                onWheel={(e) => e.currentTarget.blur()}
                value={form.expectedTeacherCount}
                onChange={setF('expectedTeacherCount')}
                className={fieldClass}
              />
            </div>

            <div>
              <label className={labelClass} htmlFor="expected-parents">
                Số phụ huynh dự kiến
              </label>
              <input
                id="expected-parents"
                type="number"
                min={0}
                placeholder="Ví dụ: 10"
                onWheel={(e) => e.currentTarget.blur()}
                value={form.expectedParentCount}
                onChange={setF('expectedParentCount')}
                className={fieldClass}
              />
            </div>

            <div>
              <label className={labelClass} htmlFor="target-grade">
                Khối lớp mục tiêu *
              </label>
              <input
                id="target-grade"
                placeholder="Ví dụ: Khối 3, Lớp 4A, Khối 6-7..."
                aria-invalid={Boolean(fieldErrors.targetGrade)}
                value={form.targetGrade}
                onChange={setF('targetGrade')}
                className={fieldClass}
              />
              {fieldErrors.targetGrade ? (
                <p className="mt-1.5 text-sm text-red-600">{fieldErrors.targetGrade}</p>
              ) : null}
            </div>

            <div>
              <label className={labelClass} htmlFor="desired-date">
                <span className="inline-flex items-center gap-1.5">
                  <CalendarDays size={14} className="text-slate-400" />
                  Ngày tham quan dự kiến *
                </span>
              </label>
              <input
                id="desired-date"
                type="date"
                aria-invalid={Boolean(fieldErrors.desiredTourDate)}
                value={form.desiredTourDate}
                onChange={setF('desiredTourDate')}
                className={fieldClass}
              />
              {fieldErrors.desiredTourDate ? (
                <p className="mt-1.5 text-sm text-red-600">{fieldErrors.desiredTourDate}</p>
              ) : null}
            </div>

            <div className="sm:col-span-2 lg:col-span-3">
              <label className={labelClass} htmlFor="special-requirements">
                Yêu cầu đặc biệt / ghi chú
              </label>
              <textarea
                id="special-requirements"
                rows={4}
                placeholder="Ví dụ: có 3 học sinh dị ứng hải sản, cần bố trí xe có điều hòa tốt..."
                value={form.specialRequirements}
                onChange={setF('specialRequirements')}
                className={`${fieldClass} h-auto min-h-[112px] py-3`}
              />
            </div>
          </fieldset>

          <div className="mt-6 flex flex-wrap items-center gap-3 border-t border-slate-100 pt-5">
            <Button type="submit" disabled={submitting}>
              {submitting ? (
                <>
                  <InlineSpinner size={14} className="border-t-white" />
                  Đang gửi yêu cầu...
                </>
              ) : (
                'Gửi yêu cầu'
              )}
            </Button>
            <Button to="/school-rep/bookings" variant="ghost" disabled={submitting}>
              Huỷ
            </Button>
            {submitting ? (
              <span className="text-sm text-slate-500" role="status">
                Vui lòng không đóng trang trong lúc xử lý.
              </span>
            ) : null}
          </div>
        </Card>
      </form>
    </>
  )
}

export default CreateBookingRequestPage
