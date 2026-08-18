import { useCallback, useEffect, useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { ArrowDown, ArrowUp, ChevronDown, ChevronRight, Copy, MapPin, Plus, Trash2 } from 'lucide-react'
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

function CreateProposalPage() {
  const { id: bookingId } = useParams()
  const navigate = useNavigate()

  const [booking, setBooking] = useState(null)
  const [packageTemplate, setPackageTemplate] = useState(null)
  const [versions, setVersions] = useState([]) // các đề xuất đã gửi (mới nhất trước) — để xem lại & dùng lại
  const [activities, setActivities] = useState([])
  const [selected, setSelected] = useState([]) // [{activityId, activityName, destinationName, startDatetime, title, description}]
  const [expandedItemId, setExpandedItemId] = useState(null) // activityId đang mở ô "Chi tiết" (title/description)
  const [desiredDate, setDesiredDate] = useState('') // ngày chuyến tham quan dự kiến (YYYY-MM-DD) từ booking
  const [pickerId, setPickerId] = useState('')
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
      numberOfTourGuides: '',
      pricePerStudent: '',
      depositPercent: 30,
      otherInfo: '',
    },
  })

  // Chỉ nạp lịch trình mẫu — giá/% cọc được set một lần cùng booking để tránh reset đè nhau.
  const applyPackageItinerary = useCallback((template, tourDate) => {
    if (!template?.tourPackageId) {
      setPackageTemplate(null)
      return
    }
    setPackageTemplate(template)
    const items = template.itineraryItems || []
    const pickup = items.find((item) => item.kind === 'PICKUP')
    const dropoff = items.find((item) => item.kind === 'DROPOFF')
    if (pickup) setPickupTime(templateTimeOnTourDate(pickup.startDatetime, tourDate))
    if (dropoff) setDropoffTime(templateTimeOnTourDate(dropoff.startDatetime, tourDate))
    setSelected(items
      .filter((item) => (item.kind || 'NORMAL') === 'NORMAL' && item.activityId)
      .map((item) => ({
        activityId: item.activityId,
        activityName: item.activityName,
        destinationName: item.destinationName,
        startDatetime: templateTimeOnTourDate(item.startDatetime, tourDate),
        title: item.title || item.activityName || '',
        description: item.description || '',
        activityDetail: item.activityDetail || '',
      })))
  }, [])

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
        setDesiredDate(b.desiredTourDate || '')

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
          numberOfTourGuides: b.expectedTourGuideCount ?? '',
          pricePerStudent: template?.pricePerStudent ?? '',
          depositPercent: latestDeposit ?? 30,
          otherInfo: '',
        })

        if (template?.tourPackageId) {
          applyPackageItinerary(template, b.desiredTourDate || '')
        } else {
          setPackageTemplate(null)
        }
      } catch {
        // Booking/template lỗi — form giữ defaultValues.
      }
    })()

    listActivities({ status: 'ACTIVE' })
      .then((list) => {
        if (!cancelled) setActivities(list)
      })
      .catch(() => {
        if (!cancelled) setActivities([])
      })

    return () => {
      cancelled = true
    }
  }, [applyPackageItinerary, bookingId, reset])

  // Tự tính lại tiền đặt cọc mỗi khi sale đổi số HS / giá / % cọc.
  const price = Number(useWatch({ control, name: 'pricePerStudent' })) || 0
  const students = Number(useWatch({ control, name: 'numberOfStudents' })) || 0
  const percent = Number(useWatch({ control, name: 'depositPercent' })) || 0
  const depositAmount = Math.round((price * students * percent) / 100)

  const availableActivities = activities.filter((a) => !selected.some((s) => s.activityId === a.id))

  // Thứ tự chuẩn theo thời gian (hoạt động chưa đặt giờ xếp cuối) — dùng để hiển thị số thứ tự dự kiến và
  // để sắp xếp lại khi người dùng rời ô/nhấn Enter. KHÔNG sắp xếp lại danh sách hiển thị ngay lúc gõ để tránh
  // các dòng nhảy loạn xạ; chỉ badge số + mũi tên cập nhật để báo trước hoạt động sẽ lên trên/xuống dưới.
  const sortByTime = (items) =>
    [...items].sort((a, b) => {
      if (!a.startDatetime) return 1
      if (!b.startDatetime) return -1
      return new Date(a.startDatetime) - new Date(b.startDatetime)
    })

  const commitSort = () => setSelected((prev) => sortByTime(prev))

  // Prefill giờ cho hoạt động mới thêm: lấy giờ muộn nhất hiện có +1 tiếng; nếu chưa có, dùng ngày tour dự
  // kiến của booking lúc 08:00. Sale không phải tự gõ ngày mỗi lần, chỉ chỉnh lại nếu cần.
  const nextDefaultTime = () => {
    const times = selected.map((s) => s.startDatetime).filter(Boolean).map((t) => new Date(t))
    if (times.length) {
      const latest = new Date(Math.max(...times))
      latest.setHours(latest.getHours() + 1)
      return toVietnamInput(latest)
    }
    return desiredDate ? `${desiredDate}T08:00` : ''
  }

  const addActivity = () => {
    const found = activities.find((a) => a.id === pickerId)
    if (!found) return
    setSelected((prev) => [
      ...prev,
      {
        activityId: found.id,
        activityName: found.name,
        destinationName: found.destinationName,
        startDatetime: nextDefaultTime(),
        title: found.name,
        description: '',
        activityDetail: found.detail || '',
      },
    ])
    setPickerId('')
  }

  const setItemTime = (activityId, value) => {
    setSelected((prev) => prev.map((s) => (s.activityId === activityId ? { ...s, startDatetime: value } : s)))
  }

  const setItemField = (activityId, field, value) => {
    setSelected((prev) => prev.map((s) => (s.activityId === activityId ? { ...s, [field]: value } : s)))
  }

  // Nạp lại toàn bộ thông tin từ một đề xuất cũ để chỉnh sửa nhanh cho bản mới (Task: dùng lại đề xuất cũ).
  const applyVersion = (v) => {
    reset({
      numberOfStudents: v.numberOfStudents ?? '',
      numberOfTeachers: v.numberOfTeachers ?? '',
      numberOfParents: v.numberOfParents ?? '',
      numberOfTourGuides: v.numberOfTourGuides ?? '',
      pricePerStudent: v.pricePerStudent ?? '',
      depositPercent: v.depositPercent ?? 30,
      otherInfo: v.otherInfo ?? '',
    })
    // Tách đón/trả khỏi hoạt động giữa; nạp lại giờ đón/trả từ bản cũ.
    const items = v.itineraryItems || []
    const pickup = items.find((it) => it.kind === 'PICKUP')
    const dropoff = items.find((it) => it.kind === 'DROPOFF')
    if (pickup?.startDatetime) setPickupTime(toVietnamInput(pickup.startDatetime))
    if (dropoff?.startDatetime) setDropoffTime(toVietnamInput(dropoff.startDatetime))
    setSelected(
      items
        .filter((it) => (it.kind || 'NORMAL') === 'NORMAL')
        .map((it) => ({
          activityId: it.activityId,
          activityName: it.activityName,
          destinationName: it.destinationName,
          startDatetime: it.startDatetime ? toVietnamInput(it.startDatetime) : '',
          title: it.title || it.activityName || '',
          description: it.description || '',
          activityDetail: it.activityDetail || '',
        })),
    )
    toast.success(`Đã nạp lại thông tin từ phiên bản #${v.versionNo}. Điều chỉnh rồi gửi bản mới.`)
  }

  // Lịch trình không được phép thiếu giờ, kể cả ở giai đoạn đề xuất — pickupTime/dropoffTime/
  // startDatetime từng dòng nằm ngoài react-hook-form (quản lý bằng useState riêng, ô datetime-local
  // cho phép xoá trắng) nên form noValidate + zod không tự chặn được; phải kiểm tra tay trước khi gọi
  // API, nếu không backend sẽ nhận null (trước đây từng âm thầm điền Instant.now() — đã bỏ fallback đó).
  const findMissingTimeLabel = () => {
    if (!pickupTime) return 'Giờ đón học sinh'
    if (!dropoffTime) return 'Giờ trả học sinh'
    const missing = selected.find((s) => !s.startDatetime)
    return missing ? `Giờ cho hoạt động "${missing.activityName}"` : null
  }

  const onSubmit = async (values) => {
    const missingLabel = findMissingTimeLabel()
    if (missingLabel) {
      toast.error(`${missingLabel} chưa được nhập. Vui lòng nhập đầy đủ giờ cho toàn bộ lịch trình trước khi gửi.`)
      return
    }

    const templateNormals = (packageTemplate?.itineraryItems || [])
      .filter((item) => (item.kind || 'NORMAL') === 'NORMAL' && item.activityId)
      .map((item) => ({
        activityId: item.activityId,
        startDatetime: templateTimeOnTourDate(item.startDatetime, desiredDate || booking?.desiredTourDate || ''),
        title: item.title || item.activityName || '',
        description: item.description || '',
      }))

    const normalItems = (selected.length > 0 ? sortByTime(selected) : templateNormals).map((s) => ({
      kind: 'NORMAL',
      activityId: s.activityId,
      startDatetime: vietnamInputToIso(s.startDatetime),
      title: s.title?.trim() || undefined,
      description: s.description?.trim() || undefined,
    }))

    if (normalItems.length === 0) {
      toast.error('Cần ít nhất một hoạt động trong lịch trình (chọn từ gói tour hoặc thêm thủ công).')
      return
    }

    try {
      const payload = {
        ...values,
        // Đón (đầu) + hoạt động giữa theo thứ tự thời gian + Trả (cuối). Đón/trả là slot hệ thống
        // của trường, không nằm trong destination/activity catalog.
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
        description="Điều chỉnh lịch trình, giá và điều khoản trước khi gửi cho nhà trường."
      />

      <BookingSummaryHeader booking={booking} />

      <div className="grid items-start gap-6 lg:grid-cols-[minmax(0,1fr)_21rem]">
      <form noValidate onSubmit={handleSubmit(onSubmit)} className="space-y-6">
        {/* Hoạt động / lịch trình */}
        <Card>
          <p className="text-sm font-semibold text-neutral-900">Hoạt động trong chuyến đi</p>
          <p className="mt-1 text-xs text-neutral-400">
            Chọn hoạt động có sẵn từ danh mục. Mốc thời gian được điền sẵn theo ngày chuyến tham quan dự kiến — chỉnh lại nếu
            cần. Số thứ tự là vị trí dự kiến sau khi sắp theo thời gian; mũi tên báo hoạt động sẽ{' '}
            <span className="text-emerald-600">lên trên ↑</span> / <span className="text-amber-600">xuống dưới ↓</span>.
            Danh sách chỉ đổi vị trí khi bạn rời ô hoặc nhấn Enter. Hoạt động{' '}
            <span className="font-medium text-neutral-500">đón</span> và{' '}
            <span className="font-medium text-neutral-500">trả</span> học sinh tại trường luôn có sẵn (khoá) — chỉ chỉnh giờ.
            Muốn thêm activity/điểm đến mới vào danh mục, liên hệ Tour Manager.
          </p>

          {packageTemplate?.tourPackageId ? (
            <div className="mt-3 rounded-lg border border-sky-100 bg-sky-50 px-3.5 py-2.5 text-sm text-sky-900">
              Đã nạp lịch trình mẫu và giá <span className="font-semibold">{Number(packageTemplate.pricePerStudent || 0).toLocaleString('vi-VN')}đ/HS</span>{' '}
              từ gói tour <span className="font-semibold">{packageTemplate.tourPackageName}</span>. Sales có thể điều chỉnh trước khi gửi.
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

          {selected.length > 0 ? (() => {
            // Group only consecutive items with the same destination. A destination may reappear
            // later in the day; merging it would visually move an item ahead of an intervening stop.
            const destinationGroups = []
            sortByTime(selected).forEach((s, ti) => {
              const destKey = s.destinationName || '(Chưa có điểm đến)'
              const last = destinationGroups[destinationGroups.length - 1]
              if (!last || last.destName !== destKey) destinationGroups.push({ destName: destKey, items: [] })
              destinationGroups[destinationGroups.length - 1].items.push({ ...s, ti })
            })
            return (
              <div className="mt-3 divide-y divide-neutral-100 rounded-xl border border-neutral-200 overflow-hidden">
                {destinationGroups.map(({ destName, items }, groupIndex) => (
                  <div key={`${destName}-${groupIndex}`}>
                    {/* Destination header */}
                    <div className="flex items-center gap-2 bg-neutral-50 px-3.5 py-2">
                      <MapPin size={12} className="shrink-0 text-neutral-400" />
                      <p className="flex-1 text-xs font-semibold uppercase tracking-wide text-neutral-500">{destName}</p>
                    </div>
                    {/* Activity rows */}
                    <div className="divide-y divide-neutral-100">
                      {items.map((s) => {
                        const i = selected.findIndex((x) => x.activityId === s.activityId)
                        const dir = s.ti < i ? 'up' : s.ti > i ? 'down' : 'same'
                        const expanded = expandedItemId === s.activityId
                        return (
                          <div key={s.activityId} className="px-3.5 py-2.5">
                            <div className="flex flex-wrap items-center gap-2">
                              {/* Order badge */}
                              <span className={`flex size-6 shrink-0 items-center justify-center rounded-full text-xs font-semibold ${
                                dir === 'up' ? 'bg-emerald-100 text-emerald-700'
                                : dir === 'down' ? 'bg-amber-100 text-amber-700'
                                : 'bg-neutral-100 text-neutral-600'
                              }`}>
                                {s.ti + 1}
                              </span>
                              {dir === 'up' ? <ArrowUp size={12} className="shrink-0 text-emerald-500" />
                                : dir === 'down' ? <ArrowDown size={12} className="shrink-0 text-amber-500" /> : null}
                              {/* Title */}
                              <span className="flex-1 text-sm font-medium text-neutral-900">{s.title || s.activityName}</span>
                              {/* Expand toggle */}
                              <button
                                type="button"
                                onClick={() => setExpandedItemId(expanded ? null : s.activityId)}
                                className="flex items-center gap-0.5 text-xs text-neutral-400 hover:text-neutral-700 transition-colors"
                              >
                                {expanded ? <ChevronDown size={13} /> : <ChevronRight size={13} />}
                                Chi tiết
                              </button>
                              {/* Datetime */}
                              <input
                                type="datetime-local"
                                required
                                value={s.startDatetime}
                                onChange={(e) => setItemTime(s.activityId, e.target.value)}
                                onBlur={commitSort}
                                onKeyDown={(e) => { if (e.key === 'Enter') { e.preventDefault(); commitSort(); e.currentTarget.blur() } }}
                                className="rounded-lg border border-neutral-200 px-2.5 py-1.5 text-xs outline-none"
                              />
                              {/* Remove */}
                              <button
                                type="button"
                                onClick={() => setSelected((prev) => prev.filter((x) => x.activityId !== s.activityId))}
                                className="text-neutral-300 hover:text-red-500 transition-colors"
                              >
                                <Trash2 size={14} />
                              </button>
                            </div>
                            {/* Expand panel */}
                            {expanded ? (
                              <div className="mt-2 space-y-2 border-t border-neutral-100 pt-2 pl-8">
                                <label className="block">
                                  <span className="mb-1 block text-xs font-medium text-neutral-500">Tên bước (hiện trong hợp đồng)</span>
                                  <input
                                    value={s.title}
                                    onChange={(e) => setItemField(s.activityId, 'title', e.target.value)}
                                    placeholder={s.activityName}
                                    className="w-full rounded-lg border border-neutral-200 px-2.5 py-1.5 text-sm outline-none"
                                  />
                                </label>
                                {s.activityDetail ? (
                                  <div className="rounded-lg bg-neutral-50 px-2.5 py-2">
                                    <p className="text-xs font-medium text-neutral-400">Mô tả từ danh mục</p>
                                    <p className="mt-0.5 text-xs text-neutral-600">{s.activityDetail}</p>
                                  </div>
                                ) : null}
                                <label className="block">
                                  <span className="mb-1 block text-xs font-medium text-neutral-500">Mô tả riêng (tuỳ chọn)</span>
                                  <textarea
                                    rows={2}
                                    value={s.description}
                                    onChange={(e) => setItemField(s.activityId, 'description', e.target.value)}
                                    placeholder="Vd: Tham quan khu trưng bày, xem phim tư liệu 20 phút..."
                                    className="w-full rounded-lg border border-neutral-200 px-2.5 py-1.5 text-sm outline-none"
                                  />
                                </label>
                              </div>
                            ) : null}
                          </div>
                        )
                      })}
                    </div>
                  </div>
                ))}
              </div>
            )
          })() : (
            <p className="mt-3 text-sm text-neutral-400">Chưa có hoạt động giữa. Đón/trả đã có sẵn ở trên/dưới.</p>
          )}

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

          <div className="mt-3 flex flex-wrap items-center gap-2">
            <select
              value={pickerId}
              onChange={(e) => setPickerId(e.target.value)}
              className="min-w-[220px] flex-1 rounded-xl border border-neutral-200 px-3 py-2 text-sm outline-none"
            >
              <option value="">— Chọn hoạt động có sẵn —</option>
              {availableActivities.map((a) => (
                <option key={a.id} value={a.id}>
                  {a.name}
                  {a.destinationName ? ` (${a.destinationName})` : ''}
                </option>
              ))}
            </select>
            <Button type="button" variant="outline" size="sm" icon={<Plus size={14} />} onClick={addActivity}>
              Thêm
            </Button>
          </div>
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
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Số HDV</span>
              <input type="number" min={0} onWheel={noWheel} className={inputClass(errors.numberOfTourGuides)} {...register('numberOfTourGuides')} />
              {errors.numberOfTourGuides && <p className="mt-1 text-xs text-red-500">{errors.numberOfTourGuides.message}</p>}
            </label>
            <label className="block sm:col-span-2 lg:col-span-2">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Giá / học sinh (đ)</span>
              <input type="number" onWheel={noWheel} className={inputClass(errors.pricePerStudent)} {...register('pricePerStudent')} />
              {errors.pricePerStudent && <p className="mt-1 text-xs text-red-500">{errors.pricePerStudent.message}</p>}
            </label>
            <label className="block sm:col-span-2 lg:col-span-2">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Đặt cọc (%)</span>
              <input type="number" min="0.01" max="100" step="0.1" onWheel={noWheel} className={inputClass(errors.depositPercent)} {...register('depositPercent')} />
              {errors.depositPercent && <p className="mt-1 text-xs text-red-500">{errors.depositPercent.message}</p>}
            </label>
            <div className="sm:col-span-2 lg:col-span-4 rounded-xl bg-neutral-50 px-4 py-3">
              <span className="text-xs text-neutral-500">Tiền đặt cọc (tự tính)</span>
              <p className="mt-0.5 text-lg font-semibold text-neutral-900">
                {depositAmount.toLocaleString('vi-VN')} đ
              </p>
              <p className="text-xs text-neutral-400">
                = {price > 0 ? `${price.toLocaleString('vi-VN')}đ` : '…'} × {students > 0 ? `${students} HS` : '…'} × {percent > 0 ? `${percent}%` : '…'}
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
                    {v.depositPercent ? ` · Đặt cọc ${v.depositPercent}%` : ''}
                  </p>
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
