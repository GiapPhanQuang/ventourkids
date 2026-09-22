import { useCallback, useEffect, useMemo, useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { Copy, MapPin, Plus, Trash2 } from 'lucide-react'
import { useForm, useWatch } from 'react-hook-form'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import InlineSpinner from '../../../../shared/components/ui/InlineSpinner'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import StatusPill from '../../../../shared/components/ui/StatusPill'
import BookingSummaryHeader from '../../components/BookingSummaryHeader'
import { SALES_BOOKING_UI } from '../../components/salesBookingUi'
import { createProposal, getBooking, getProposalTemplate, listProposalVersions } from '../../api/bookingApi'
import { createProposalSchema } from '../../schemas/bookingSchemas'
import { listActivities } from '../../../activity/api/activityApi'

const inputClass = (hasError) =>
  `${SALES_BOOKING_UI.input} ${hasError ? 'border-red-400 focus:border-red-500 focus:ring-red-500/20' : ''}`

// Nhãn tiếng Việt cho trạng thái phiên bản đề xuất.
const VERSION_STATUS_LABELS = { SENT: 'Đã gửi', ACCEPTED: 'Đã chấp nhận', VOID: 'Đã từ chối' }

// Chặn con lăn chuột làm đổi giá trị ô nhập số (blur khi lăn).
const noWheel = (e) => e.currentTarget.blur()
const VN_TIME_ZONE = 'Asia/Ho_Chi_Minh'
const toVietnamInput = (value) => {
  const date = value instanceof Date ? value : new Date(value)
  const parts = Object.fromEntries(new Intl.DateTimeFormat('en-GB', {
    timeZone: VN_TIME_ZONE,
    year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hourCycle: 'h23',
  }).formatToParts(date).filter((part) => part.type !== 'literal').map((part) => [part.type, part.value]))
  return `${parts.year}-${parts.month}-${parts.day}T${parts.hour}:${parts.minute}`
}
// datetime-local is a wall-clock value. All tour schedules are Vietnam time, regardless of the browser timezone.
const vietnamInputToIso = (value) => value ? new Date(`${value}:00+07:00`).toISOString() : undefined
const templateTimeOnTourDate = (instant, tourDate) => {
  if (!instant) return tourDate ? `${tourDate}T08:00` : ''
  const vietnamTime = toVietnamInput(instant)
  const date = tourDate || vietnamTime.slice(0, 10)
  return `${date}T${vietnamTime.slice(11)}`
}

const nextClientKey = () => `added-${crypto.randomUUID?.() || `${Date.now()}-${Math.random()}`}`

function CreateProposalPage() {
  const { id: bookingId } = useParams()
  const navigate = useNavigate()

  const [booking, setBooking] = useState(null)
  const [packageTemplate, setPackageTemplate] = useState(null)
  const [versions, setVersions] = useState([]) // các đề xuất đã gửi (mới nhất trước) — để xem lại & dùng lại
  const [selected, setSelected] = useState([]) // package-seeded + optional added NORMAL items
  const [templateNormalCount, setTemplateNormalCount] = useState(0)
  const [activities, setActivities] = useState([])
  const [activityPickerId, setActivityPickerId] = useState('')
  // Đón/trả HS tại trường — 2 slot hệ thống luôn có, khoá, chỉ sửa giờ.
  const [pickupTime, setPickupTime] = useState('')
  const [dropoffTime, setDropoffTime] = useState('')

  const {
    register,
    handleSubmit,
    reset,
    control,
    formState: { errors, isSubmitting },
  } = useForm({
    resolver: zodResolver(createProposalSchema),
    defaultValues: {
      numberOfStudents: '',
      numberOfTeachers: '',
      numberOfParents: '',
      pricePerStudent: '',
      pricePerTeacher: 0,
      pricePerParent: 0,
      depositPercent: 30,
      otherInfo: '',
    },
  })

  const mapTemplateNormals = useCallback((template, tourDate) => (
    (template?.itineraryItems || [])
      .filter((item) => (item.kind || 'NORMAL') === 'NORMAL')
      .map((item) => ({
        clientKey: item.packageItineraryItemId || nextClientKey(),
        packageItineraryItemId: item.packageItineraryItemId,
        activityId: item.activityId || null,
        origin: 'PACKAGE',
        startDatetime: templateTimeOnTourDate(item.startDatetime, tourDate),
        title: item.title || item.activityName || '',
        description: item.description || '',
        destinationName: item.destinationName || '',
        activityName: item.activityName || '',
      }))
  ), [])

  // Chỉ nạp lịch trình mẫu — giá/% cọc được set một lần cùng booking để tránh reset đè nhau.
  const applyPackageItinerary = useCallback((template, tourDate) => {
    if (!template?.tourPackageId) {
      setPackageTemplate(null)
      setTemplateNormalCount(0)
      return
    }
    setPackageTemplate(template)
    const items = template.itineraryItems || []
    const pickup = items.find((item) => item.kind === 'PICKUP')
    const dropoff = items.find((item) => item.kind === 'DROPOFF')
    if (pickup) setPickupTime(templateTimeOnTourDate(pickup.startDatetime, tourDate))
    if (dropoff) setDropoffTime(templateTimeOnTourDate(dropoff.startDatetime, tourDate))
    const normals = mapTemplateNormals(template, tourDate)
    setTemplateNormalCount(normals.length)
    setSelected(normals)
  }, [mapTemplateNormals])

  useEffect(() => {
    let cancelled = false

    ;(async () => {
      try {
        const [b, template, vers] = await Promise.all([
          getBooking(bookingId),
          getProposalTemplate(bookingId).catch(() => null),
          listProposalVersions(bookingId).catch(() => []),
        ])
        if (cancelled) return

        setBooking(b)
        setVersions(Array.isArray(vers) ? vers : [])

        // Giờ đón/trả mặc định: ngày đi 07:00 và 17:00 (chỉ set khi chưa có, tránh đè khi dùng lại đề xuất).
        if (b.desiredTourDate) {
          setPickupTime((prev) => prev || `${b.desiredTourDate}T07:00`)
          setDropoffTime((prev) => prev || `${b.desiredTourDate}T17:00`)
        }

        // Prefill giá báo cáo: sĩ số từ booking, đơn giá từ gói tour, % cọc từ đề xuất gần nhất (hoặc 30).
        const latestDeposit = (Array.isArray(vers) ? vers : [])
          .find((v) => v?.depositPercent != null && v.depositPercent !== '')
          ?.depositPercent
        reset({
          numberOfStudents: b.expectedStudentCount ?? '',
          numberOfTeachers: b.expectedTeacherCount ?? '',
          numberOfParents: b.expectedParentCount ?? '',
          pricePerStudent: template?.pricePerStudent ?? '',
          pricePerTeacher: 0,
          pricePerParent: 0,
          depositPercent: latestDeposit ?? 30,
          otherInfo: '',
        })

        if (template?.tourPackageId) {
          applyPackageItinerary(template, b.desiredTourDate || '')
        } else {
          setPackageTemplate(null)
          setTemplateNormalCount(0)
        }
      } catch {
        // Booking/template lỗi — form giữ defaultValues.
      }
    })()

    return () => {
      cancelled = true
    }
  }, [applyPackageItinerary, bookingId, reset])

  useEffect(() => {
    if (!packageTemplate?.tourPackageId) {
      setActivities([])
      return undefined
    }
    let cancelled = false
    listActivities({ status: 'ACTIVE' })
      .then((items) => {
        if (!cancelled) setActivities(Array.isArray(items) ? items : [])
      })
      .catch(() => {
        if (!cancelled) setActivities([])
      })
    return () => {
      cancelled = true
    }
  }, [packageTemplate?.tourPackageId])

  // Tự tính lại tiền đặt cọc mỗi khi sale đổi số người / đơn giá / % cọc.
  const price = Number(useWatch({ control, name: 'pricePerStudent' })) || 0
  const priceTeacher = Number(useWatch({ control, name: 'pricePerTeacher' })) || 0
  const priceParent = Number(useWatch({ control, name: 'pricePerParent' })) || 0
  const students = Number(useWatch({ control, name: 'numberOfStudents' })) || 0
  const teachers = Number(useWatch({ control, name: 'numberOfTeachers' })) || 0
  const parents = Number(useWatch({ control, name: 'numberOfParents' })) || 0
  const percent = Number(useWatch({ control, name: 'depositPercent' })) || 0
  const expectedTotal = price * students + priceTeacher * teachers + priceParent * parents
  const depositAmount = Math.round((expectedTotal * percent) / 100)

  const modifiedFromPackage = useMemo(() => {
    if (!packageTemplate?.tourPackageId) return false
    if (selected.some((item) => item.origin === 'ADDED' || !item.packageItineraryItemId)) return true
    return selected.filter((item) => item.packageItineraryItemId).length !== templateNormalCount
  }, [packageTemplate?.tourPackageId, selected, templateNormalCount])

  const setItemField = (clientKey, field, value) => {
    setSelected((prev) => prev.map((item) => (
      item.clientKey === clientKey ? { ...item, [field]: value } : item
    )))
  }

  const removeItem = (clientKey) => {
    setSelected((prev) => prev.filter((item) => item.clientKey !== clientKey))
  }

  const addActivityStop = () => {
    const activity = activities.find((item) => String(item.id) === String(activityPickerId))
    if (!activity) {
      toast.error('Chọn một hoạt động đang cung cấp để thêm vào đề xuất.')
      return
    }
    const lastTime = selected.map((item) => item.startDatetime).filter(Boolean).sort().at(-1)
    let nextTime = booking?.desiredTourDate ? `${booking.desiredTourDate}T08:00` : ''
    if (lastTime) {
      const next = new Date(`${lastTime}:00+07:00`)
      next.setHours(next.getHours() + 1)
      nextTime = toVietnamInput(next)
    }
    setSelected((prev) => [
      ...prev,
      {
        clientKey: nextClientKey(),
        packageItineraryItemId: null,
        activityId: activity.id,
        origin: 'ADDED',
        startDatetime: nextTime,
        title: activity.name || '',
        description: '',
        destinationName: activity.destinationName || activity.destination?.name || '',
        activityName: activity.name || '',
      },
    ])
    setActivityPickerId('')
  }

  // Nạp lại toàn bộ thông tin từ một đề xuất cũ để chỉnh sửa nhanh cho bản mới (Task: dùng lại đề xuất cũ).
  const applyVersion = (v) => {
    reset({
      numberOfStudents: v.numberOfStudents ?? '',
      numberOfTeachers: v.numberOfTeachers ?? '',
      numberOfParents: v.numberOfParents ?? '',
      pricePerStudent: v.pricePerStudent ?? '',
      pricePerTeacher: v.pricePerTeacher ?? 0,
      pricePerParent: v.pricePerParent ?? 0,
      depositPercent: v.depositPercent ?? 30,
      otherInfo: v.otherInfo ?? '',
    })
    // Tách đón/trả khỏi hoạt động giữa; nạp lại giờ đón/trả từ bản cũ.
    const items = v.itineraryItems || []
    const pickup = items.find((it) => it.kind === 'PICKUP')
    const dropoff = items.find((it) => it.kind === 'DROPOFF')
    if (pickup?.startDatetime) setPickupTime(toVietnamInput(pickup.startDatetime))
    if (dropoff?.startDatetime) setDropoffTime(toVietnamInput(dropoff.startDatetime))
    if (packageTemplate?.tourPackageId) {
      const normals = items
        .filter((it) => (it.kind || 'NORMAL') === 'NORMAL')
        .map((it) => ({
          clientKey: it.packageItineraryItemId || nextClientKey(),
          packageItineraryItemId: it.packageItineraryItemId || null,
          activityId: it.activityId || null,
          origin: it.origin || (it.packageItineraryItemId ? 'PACKAGE' : 'ADDED'),
          startDatetime: it.startDatetime ? toVietnamInput(it.startDatetime) : '',
          title: it.title || it.activityName || '',
          description: it.description || '',
          destinationName: it.destinationName || '',
          activityName: it.activityName || '',
        }))
      setSelected(normals)
    } else {
      setSelected([])
    }
    toast.success(`Đã nạp lại thông tin từ phiên bản #${v.versionNo}. Điều chỉnh rồi gửi bản mới.`)
  }

  // Lịch trình không được phép thiếu giờ, kể cả ở giai đoạn đề xuất — pickupTime/dropoffTime/
  // startDatetime từng dòng nằm ngoài react-hook-form (quản lý bằng useState riêng, ô datetime-local
  // cho phép xoá trắng) nên form noValidate + zod không tự chặn được; phải kiểm tra tay trước khi gọi
  // API, nếu không backend sẽ nhận null (trước đây từng âm thầm điền Instant.now() — đã bỏ fallback đó).
  const findMissingTimeLabel = () => {
    if (!pickupTime) return 'Giờ đón học sinh'
    if (!dropoffTime) return 'Giờ trả học sinh'
    const missing = selected.find((item) => !item.startDatetime)
    if (missing) return `Giờ cho mốc lịch trình "${missing.title || 'chưa đặt tên'}"`
    return null
  }

  const onSubmit = async (values) => {
    const missingLabel = findMissingTimeLabel()
    if (missingLabel) {
      toast.error(`${missingLabel} chưa được nhập. Vui lòng nhập đầy đủ giờ cho toàn bộ lịch trình trước khi gửi.`)
      return
    }
    if (packageTemplate?.tourPackageId && selected.length < 1) {
      toast.error('Đề xuất theo gói cần ít nhất một mốc hoạt động giữa.')
      return
    }

    try {
      const normalItems = selected.map((item) => {
        const base = {
          kind: 'NORMAL',
          startDatetime: vietnamInputToIso(item.startDatetime),
          title: item.title.trim() || undefined,
          description: item.description.trim() || undefined,
        }
        if (item.packageItineraryItemId) {
          return { ...base, packageItineraryItemId: item.packageItineraryItemId }
        }
        return { ...base, activityId: item.activityId }
      })
      const payload = {
        ...values,
        itineraryItems: [
          { kind: 'PICKUP', startDatetime: vietnamInputToIso(pickupTime) },
          ...normalItems,
          { kind: 'DROPOFF', startDatetime: vietnamInputToIso(dropoffTime) },
        ],
      }
      await createProposal(bookingId, payload)
      toast.success('Đã gửi đề xuất.')
      navigate(`/sales/bookings/${bookingId}`)
    } catch (error) {
      toast.error(error?.message || 'Không thể tạo đề xuất.')
    }
  }

  return (
    <>
      <PageHeader
        crumbs={[
          { label: 'Danh sách booking', to: '/sales/bookings' },
          { label: bookingId.slice(0, 8), to: `/sales/bookings/${bookingId}` },
          { label: 'Tạo đề xuất' },
        ]}
        title="Tạo đề xuất / Báo giá"
        description="Điều chỉnh lịch trình trên nền gói tour, giá và điều khoản trước khi gửi cho nhà trường."
      />

      <BookingSummaryHeader booking={booking} />

      <div className="grid items-start gap-6 lg:grid-cols-[minmax(0,1fr)_21rem]">
      <form noValidate onSubmit={handleSubmit(onSubmit)} className="space-y-6">
        {/* Hoạt động / lịch trình */}
        <Card>
          <p className="text-sm font-semibold text-neutral-900">Hoạt động trong chuyến đi</p>
          <p className="mt-1 text-xs text-neutral-400">
            Lịch trình được nạp từ gói tour. Bạn có thể sửa giờ/tên/mô tả, xoá mốc không cần, hoặc thêm hoạt động từ danh mục.
          </p>

          {packageTemplate?.tourPackageId ? (
            <div className="mt-3 rounded-lg border border-sky-100 bg-sky-50 px-3.5 py-2.5 text-sm text-sky-900">
              Đã nạp lịch trình mẫu và giá <span className="font-semibold">{Number(packageTemplate.pricePerStudent || 0).toLocaleString('vi-VN')}đ/HS</span>{' '}
              từ gói tour <span className="font-semibold">{packageTemplate.tourPackageName}</span>.
              {modifiedFromPackage ? (
                <span className="ml-2 inline-flex rounded-full bg-amber-100 px-2 py-0.5 text-[11px] font-semibold text-amber-800">
                  Đã chỉnh so với gói
                </span>
              ) : null}
            </div>
          ) : null}

          {booking ? (
            <div className="mt-3 flex flex-wrap items-center gap-2 rounded-lg border border-emerald-100 bg-emerald-50/60 px-3.5 py-2.5">
              <span className="flex size-6 shrink-0 items-center justify-center rounded-full bg-emerald-100 text-xs font-semibold text-emerald-700">
                <MapPin size={13} />
              </span>
              <div className="min-w-[140px] flex-1 text-sm">
                <span className="font-medium text-neutral-900">{booking.pickupActivityName || 'Đón học sinh tại trường'}</span>
                {booking.schoolAddress ? <span className="text-neutral-400"> · {booking.schoolAddress}</span> : null}
                <span className="ml-1 rounded bg-emerald-100 px-1.5 py-0.5 text-[10px] font-medium text-emerald-700">Cố định · đầu</span>
              </div>
              <input
                type="datetime-local"
                required
                value={pickupTime}
                onChange={(e) => setPickupTime(e.target.value)}
                className="rounded-lg border border-neutral-200 px-2.5 py-1.5 text-xs outline-none"
              />
            </div>
          ) : null}

          {selected.length ? (
            <div className="mt-3 divide-y divide-neutral-100 overflow-hidden rounded-xl border border-neutral-200">
              {selected.map((item, index) => (
                <div key={item.clientKey} className="px-3.5 py-2.5">
                  <div className="flex items-center gap-3">
                    <span className="flex size-6 shrink-0 items-center justify-center rounded-full bg-sky-100 text-xs font-semibold text-sky-700">{index + 1}</span>
                    <div className="min-w-0 flex-1">
                      <div className="flex flex-wrap items-center gap-2">
                        <p className="truncate text-sm font-medium text-neutral-900">{item.title || item.activityName || 'Mốc lịch trình'}</p>
                        {item.origin === 'ADDED' ? (
                          <span className="rounded bg-violet-100 px-1.5 py-0.5 text-[10px] font-medium text-violet-700">Thêm mới</span>
                        ) : (
                          <span className="rounded bg-sky-100 px-1.5 py-0.5 text-[10px] font-medium text-sky-700">Theo gói</span>
                        )}
                      </div>
                      {item.destinationName ? <p className="truncate text-xs text-neutral-500">{item.destinationName}</p> : null}
                    </div>
                    <input
                      type="datetime-local"
                      required
                      value={item.startDatetime}
                      onChange={(e) => setItemField(item.clientKey, 'startDatetime', e.target.value)}
                      className="rounded-lg border border-neutral-200 px-2.5 py-1.5 text-xs outline-none"
                    />
                    <button
                      type="button"
                      onClick={() => removeItem(item.clientKey)}
                      className="rounded-lg border border-neutral-200 p-1.5 text-neutral-500 transition hover:border-rose-200 hover:bg-rose-50 hover:text-rose-600"
                      title="Xoá mốc này"
                    >
                      <Trash2 size={14} />
                    </button>
                  </div>
                  <div className="mt-2 grid gap-2 pl-9 sm:grid-cols-2">
                    <input
                      value={item.title}
                      onChange={(e) => setItemField(item.clientKey, 'title', e.target.value)}
                      placeholder="Tên mốc lịch trình"
                      className="rounded-lg border border-neutral-200 px-2.5 py-1.5 text-sm outline-none"
                    />
                    <input
                      value={item.description}
                      onChange={(e) => setItemField(item.clientKey, 'description', e.target.value)}
                      placeholder="Mô tả (tuỳ chọn)"
                      className="rounded-lg border border-neutral-200 px-2.5 py-1.5 text-sm outline-none"
                    />
                  </div>
                </div>
              ))}
            </div>
          ) : (
            <p className="mt-3 text-sm text-neutral-400">
              {packageTemplate?.tourPackageId
                ? 'Chưa có mốc hoạt động giữa — thêm từ danh mục hoặc giữ ít nhất một điểm của gói.'
                : 'Gói tour chưa có mốc hoạt động giữa.'}
            </p>
          )}

          {packageTemplate?.tourPackageId ? (
            <div className="mt-3 flex flex-col gap-2 rounded-xl border border-dashed border-neutral-200 bg-neutral-50/70 p-3 sm:flex-row sm:items-center">
              <select
                value={activityPickerId}
                onChange={(e) => setActivityPickerId(e.target.value)}
                className="min-w-0 flex-1 rounded-lg border border-neutral-200 bg-white px-3 py-2 text-sm outline-none"
              >
                <option value="">Chọn hoạt động để thêm…</option>
                {activities.map((activity) => (
                  <option key={activity.id} value={activity.id}>
                    {activity.name}
                    {activity.destinationName || activity.destination?.name
                      ? ` · ${activity.destinationName || activity.destination?.name}`
                      : ''}
                  </option>
                ))}
              </select>
              <Button type="button" variant="outline" size="sm" icon={<Plus size={14} />} onClick={addActivityStop}>
                Thêm hoạt động
              </Button>
            </div>
          ) : null}

          {booking ? (
            <div className="mt-2 flex flex-wrap items-center gap-2 rounded-lg border border-amber-100 bg-amber-50/60 px-3.5 py-2.5">
              <span className="flex size-6 shrink-0 items-center justify-center rounded-full bg-amber-100 text-xs font-semibold text-amber-700">
                <MapPin size={13} />
              </span>
              <div className="min-w-[140px] flex-1 text-sm">
                <span className="font-medium text-neutral-900">{booking.dropoffActivityName || 'Trả học sinh tại trường'}</span>
                {booking.schoolAddress ? <span className="text-neutral-400"> · {booking.schoolAddress}</span> : null}
                <span className="ml-1 rounded bg-amber-100 px-1.5 py-0.5 text-[10px] font-medium text-amber-700">Cố định · cuối</span>
              </div>
              <input
                type="datetime-local"
                required
                value={dropoffTime}
                onChange={(e) => setDropoffTime(e.target.value)}
                className="rounded-lg border border-neutral-200 px-2.5 py-1.5 text-xs outline-none"
              />
            </div>
          ) : null}

        </Card>

        {/* Số lượng & giá */}
        <Card>
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <label className="block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Số học sinh</span>
              <input type="number" min={0} onWheel={noWheel} className={inputClass(errors.numberOfStudents)} {...register('numberOfStudents')} />
              {errors.numberOfStudents && <p className="mt-1 text-xs text-red-500">{errors.numberOfStudents.message}</p>}
            </label>
            <label className="block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Số giáo viên</span>
              <input type="number" min={0} onWheel={noWheel} className={inputClass(errors.numberOfTeachers)} {...register('numberOfTeachers')} />
              {errors.numberOfTeachers && <p className="mt-1 text-xs text-red-500">{errors.numberOfTeachers.message}</p>}
            </label>
            <label className="block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Số phụ huynh</span>
              <input type="number" min={0} onWheel={noWheel} className={inputClass(errors.numberOfParents)} {...register('numberOfParents')} />
              {errors.numberOfParents && <p className="mt-1 text-xs text-red-500">{errors.numberOfParents.message}</p>}
            </label>
            <label className="block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Giá / học sinh (đ)</span>
              <input type="number" onWheel={noWheel} className={inputClass(errors.pricePerStudent)} {...register('pricePerStudent')} />
              {errors.pricePerStudent && <p className="mt-1 text-xs text-red-500">{errors.pricePerStudent.message}</p>}
            </label>
            <label className="block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Giá / giáo viên (đ)</span>
              <input type="number" min={0} onWheel={noWheel} className={inputClass(errors.pricePerTeacher)} {...register('pricePerTeacher')} />
              {errors.pricePerTeacher && <p className="mt-1 text-xs text-red-500">{errors.pricePerTeacher.message}</p>}
              <p className="mt-1 text-[11px] text-neutral-400">0 = miễn phí</p>
            </label>
            <label className="block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Giá / phụ huynh (đ)</span>
              <input type="number" min={0} onWheel={noWheel} className={inputClass(errors.pricePerParent)} {...register('pricePerParent')} />
              {errors.pricePerParent && <p className="mt-1 text-xs text-red-500">{errors.pricePerParent.message}</p>}
              <p className="mt-1 text-[11px] text-neutral-400">0 = miễn phí</p>
            </label>
            <label className="block sm:col-span-2 lg:col-span-2">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Đặt cọc (%)</span>
              <input type="number" min="0.01" max="100" step="0.1" onWheel={noWheel} className={inputClass(errors.depositPercent)} {...register('depositPercent')} />
              {errors.depositPercent && <p className="mt-1 text-xs text-red-500">{errors.depositPercent.message}</p>}
            </label>
            <div className="sm:col-span-2 lg:col-span-4 rounded-xl bg-neutral-50 px-4 py-3">
              <span className="text-xs text-neutral-500">Tổng giá trị dự kiến</span>
              <p className="mt-0.5 text-lg font-semibold text-neutral-900">
                {expectedTotal.toLocaleString('vi-VN')} đ
              </p>
              <p className="text-xs text-neutral-400">
                = {students} HS × {price.toLocaleString('vi-VN')}đ
                {teachers > 0 || priceTeacher > 0 ? ` + ${teachers} GV × ${priceTeacher.toLocaleString('vi-VN')}đ` : ''}
                {parents > 0 || priceParent > 0 ? ` + ${parents} PH × ${priceParent.toLocaleString('vi-VN')}đ` : ''}
              </p>
              <span className="mt-3 block text-xs text-neutral-500">Tiền đặt cọc (tự tính)</span>
              <p className="mt-0.5 text-lg font-semibold text-neutral-900">
                {depositAmount.toLocaleString('vi-VN')} đ
              </p>
              <p className="text-xs text-neutral-400">
                = tổng dự kiến × {percent > 0 ? `${percent}%` : '…'}
              </p>
            </div>
            <label className="block sm:col-span-2 lg:col-span-4">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Thông tin khác</span>
              <textarea
                rows={3}
                className={inputClass(errors.otherInfo)}
                placeholder="Vd: Giá bao gồm ăn trưa, nước uống. Không bao gồm bảo hiểm nâng cao, chi phí phát sinh cá nhân."
                {...register('otherInfo')}
              />
              {errors.otherInfo && <p className="mt-1 text-xs text-red-500">{errors.otherInfo.message}</p>}
            </label>
          </div>
          <div className="mt-5 flex gap-2">
            <Button type="submit" disabled={isSubmitting}>
              {isSubmitting ? (
                <>
                  <InlineSpinner size={12} className="border-t-white" />
                  Đang gửi…
                </>
              ) : (
                'Gửi đề xuất'
              )}
            </Button>
            <Button to={`/sales/bookings/${bookingId}`} variant="ghost">
              Huỷ
            </Button>
          </div>
        </Card>
      </form>

      {/* Bảng bên phải: ghi chú booking + các đề xuất đã gửi (mới nhất trước) để tham chiếu & dùng lại */}
      <aside className="space-y-4 lg:sticky lg:top-6">
        <Card>
          <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">Yêu cầu đặc biệt</p>
          <p className="mt-1 whitespace-pre-wrap text-sm text-neutral-700">
            {booking?.specialRequirements || 'Không có ghi chú.'}
          </p>
        </Card>

        {versions.length > 0 ? (
          <Card>
            <p className="text-sm font-semibold text-neutral-900">
              Đề xuất đã gửi <span className="font-normal text-neutral-400">({versions.length})</span>
            </p>
            <p className="mt-1 text-xs text-neutral-400">Dùng lại một bản cũ để chỉnh sửa nhanh cho bản mới.</p>
            <div className="mt-3 space-y-2">
              {versions.map((v) => (
                <div key={v.id} className="rounded-xl border border-neutral-200 p-3">
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-sm font-medium text-neutral-900">Phiên bản #{v.versionNo}</span>
                    <StatusPill status={v.status} label={VERSION_STATUS_LABELS[v.status]} />
                  </div>
                  <p className="mt-1 text-xs text-neutral-500">
                    {Number(v.pricePerStudent).toLocaleString('vi-VN')}đ/HS
                    {Number(v.pricePerTeacher) > 0 ? ` · ${Number(v.pricePerTeacher).toLocaleString('vi-VN')}đ/GV` : ''}
                    {Number(v.pricePerParent) > 0 ? ` · ${Number(v.pricePerParent).toLocaleString('vi-VN')}đ/PH` : ''}
                    {v.expectedTotalAmount != null ? ` · Tổng ${Number(v.expectedTotalAmount).toLocaleString('vi-VN')}đ` : ''}
                    {v.depositPercent ? ` · Đặt cọc ${v.depositPercent}%` : ''}
                  </p>
                  {v.modifiedFromPackage ? (
                    <p className="mt-1 text-[11px] font-medium text-amber-700">Đã chỉnh so với gói</p>
                  ) : null}
                  {v.otherInfo ? <p className="mt-1 line-clamp-2 text-xs text-neutral-400">{v.otherInfo}</p> : null}
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    icon={<Copy size={13} />}
                    className="mt-2"
                    onClick={() => applyVersion(v)}
                  >
                    Dùng lại
                  </Button>
                </div>
              ))}
            </div>
          </Card>
        ) : null}
      </aside>
      </div>
    </>
  )
}

export default CreateProposalPage
