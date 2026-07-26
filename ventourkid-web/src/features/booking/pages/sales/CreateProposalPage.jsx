import { useCallback, useEffect, useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { ArrowDown, ArrowUp, Copy, MapPin, Plus, Trash2, X } from 'lucide-react'
import { useForm, useWatch } from 'react-hook-form'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import StatusPill from '../../../../shared/components/ui/StatusPill'
import BookingSummaryHeader from '../../components/BookingSummaryHeader'
import { createProposal, getBooking, getProposalTemplate, listProposalVersions } from '../../api/bookingApi'
import { createProposalSchema } from '../../schemas/bookingSchemas'
import { createActivity, listActivities } from '../../../activity/api/activityApi'
import { createDestination, listDestinations } from '../../../destination/api/destinationApi'

const inputClass = (hasError) =>
  `w-full rounded-xl border px-4 py-2.5 text-sm outline-none ${hasError ? 'border-red-400' : 'border-neutral-200'}`

// Nhãn tiếng Việt cho trạng thái phiên bản đề xuất.
const VERSION_STATUS_LABELS = { SENT: 'Đã gửi', ACCEPTED: 'Đã chấp nhận', VOID: 'Đã từ chối' }

// Chặn con lăn chuột làm đổi giá trị ô nhập số (blur khi lăn).
const noWheel = (e) => e.currentTarget.blur()
const pad = (n) => String(n).padStart(2, '0')
const toLocalInput = (d) =>
  `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`
const templateTimeOnTourDate = (instant, tourDate) => {
  if (!instant) return tourDate ? `${tourDate}T08:00` : ''
  const time = new Date(instant)
  const date = tourDate || toLocalInput(time).slice(0, 10)
  return `${date}T${pad(time.getHours())}:${pad(time.getMinutes())}`
}

function CreateProposalPage() {
  const { id: bookingId } = useParams()
  const navigate = useNavigate()

  const [booking, setBooking] = useState(null)
  const [packageTemplate, setPackageTemplate] = useState(null)
  const [versions, setVersions] = useState([]) // các đề xuất đã gửi (mới nhất trước) — để xem lại & dùng lại
  const [activities, setActivities] = useState([])
  const [destinations, setDestinations] = useState([])
  const [selected, setSelected] = useState([]) // [{activityId, activityName, destinationName, startDatetime, title, description}]
  const [expandedItemId, setExpandedItemId] = useState(null) // activityId đang mở ô "Chi tiết" (title/description)
  const [desiredDate, setDesiredDate] = useState('') // ngày chuyến tham quan dự kiến (YYYY-MM-DD) từ booking
  const [pickerId, setPickerId] = useState('')
  const [creatingActivity, setCreatingActivity] = useState(false)
  const [newActivity, setNewActivity] = useState({ name: '', destinationId: '' })
  const [creatingDestination, setCreatingDestination] = useState(false)
  const [newDestinationName, setNewDestinationName] = useState('')
  // Nhiều loại xe/chuyến (vd: 2 xe 45 chỗ cho HS + 1 xe 16 chỗ cho giáo viên). Mỗi dòng {vehicleType, quantity, note}.
  const [vehicles, setVehicles] = useState([])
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
      numberOfTourGuides: 0,
      numberOfTrackers: 0,
      pricePerStudent: '',
      depositPercent: 30,
      otherInfo: '',
    },
  })

  const addVehicle = () => setVehicles((prev) => [...prev, { vehicleType: '', quantity: 1, note: '' }])
  const setVehicleField = (index, field, value) =>
    setVehicles((prev) => prev.map((v, i) => (i === index ? { ...v, [field]: value } : v)))
  const removeVehicle = (index) => setVehicles((prev) => prev.filter((_, i) => i !== index))

  const applyPackageTemplate = useCallback((template, tourDate) => {
    if (!template?.tourPackageId) return
    setPackageTemplate(template)
    if (template.pricePerStudent != null) {
      reset((values) => ({ ...values, pricePerStudent: template.pricePerStudent }))
    }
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
  }, [reset])

  useEffect(() => {
    getBooking(bookingId)
      .then((b) => {
        setBooking(b)
        reset((prev) => ({ ...prev, numberOfStudents: b.expectedStudentCount }))
        setDesiredDate(b.desiredTourDate || '')
        // Giờ đón/trả mặc định: ngày đi 07:00 và 17:00 (chỉ set khi chưa có, tránh đè khi dùng lại đề xuất).
        if (b.desiredTourDate) {
          setPickupTime((prev) => prev || `${b.desiredTourDate}T07:00`)
          setDropoffTime((prev) => prev || `${b.desiredTourDate}T17:00`)
        }
        getProposalTemplate(bookingId)
          .then((template) => applyPackageTemplate(template, b.desiredTourDate || ''))
          .catch(() => setPackageTemplate(null))
      })
      .catch(() => {})
    listProposalVersions(bookingId).then(setVersions).catch(() => setVersions([]))
    listActivities({ status: 'ACTIVE' }).then(setActivities).catch(() => setActivities([]))
    listDestinations({ status: 'ACTIVE' }).then(setDestinations).catch(() => setDestinations([]))
  }, [applyPackageTemplate, bookingId, reset])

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

  const targetIndex = new Map(sortByTime(selected).map((s, i) => [s.activityId, i]))
  const commitSort = () => setSelected((prev) => sortByTime(prev))

  // Prefill giờ cho hoạt động mới thêm: lấy giờ muộn nhất hiện có +1 tiếng; nếu chưa có, dùng ngày tour dự
  // kiến của booking lúc 08:00. Sale không phải tự gõ ngày mỗi lần, chỉ chỉnh lại nếu cần.
  const nextDefaultTime = () => {
    const times = selected.map((s) => s.startDatetime).filter(Boolean).map((t) => new Date(t))
    if (times.length) {
      const latest = new Date(Math.max(...times))
      latest.setHours(latest.getHours() + 1)
      return toLocalInput(latest)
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

  const handleCreateDestination = async () => {
    if (!newDestinationName.trim()) {
      toast.error('Nhập tên điểm đến.')
      return
    }
    try {
      const created = await createDestination({ name: newDestinationName.trim() })
      setDestinations((prev) => [...prev, created])
      setNewActivity((p) => ({ ...p, destinationId: created.id }))
      setNewDestinationName('')
      setCreatingDestination(false)
      toast.success('Đã tạo điểm đến mới.')
    } catch (error) {
      toast.error(error?.message || 'Không thể tạo điểm đến.')
    }
  }

  const handleCreateActivity = async () => {
    if (!newActivity.name.trim() || !newActivity.destinationId) {
      toast.error('Nhập tên hoạt động và chọn (hoặc tạo) điểm đến.')
      return
    }
    try {
      const created = await createActivity({ name: newActivity.name.trim(), destinationId: newActivity.destinationId })
      setActivities((prev) => [...prev, created])
      setSelected((prev) => [
        ...prev,
        {
          activityId: created.id,
          activityName: created.name,
          destinationName: created.destinationName,
          startDatetime: nextDefaultTime(),
          title: created.name,
          description: '',
          activityDetail: created.detail || '',
        },
      ])
      setNewActivity({ name: '', destinationId: '' })
      setCreatingActivity(false)
      toast.success('Đã tạo hoạt động mới và thêm vào đề xuất.')
    } catch (error) {
      toast.error(error?.message || 'Không thể tạo hoạt động.')
    }
  }

  // Nạp lại toàn bộ thông tin từ một đề xuất cũ để chỉnh sửa nhanh cho bản mới (Task: dùng lại đề xuất cũ).
  const applyVersion = (v) => {
    reset({
      numberOfStudents: v.numberOfStudents ?? '',
      numberOfTourGuides: v.numberOfTourGuides ?? 0,
      numberOfTrackers: v.numberOfTrackers ?? 0,
      pricePerStudent: v.pricePerStudent ?? '',
      depositPercent: v.depositPercent ?? 30,
      otherInfo: v.otherInfo ?? '',
    })
    // Danh sách xe: ưu tiên v.vehicles (bản mới); nếu là bản cũ chỉ có vehicleType/numberOfVehicles thì quy về 1 dòng.
    if (Array.isArray(v.vehicles) && v.vehicles.length) {
      setVehicles(v.vehicles.map((x) => ({ vehicleType: x.vehicleType ?? '', quantity: x.quantity ?? 1, note: x.note ?? '' })))
    } else if (v.vehicleType) {
      setVehicles([{ vehicleType: v.vehicleType, quantity: v.numberOfVehicles || 1, note: '' }])
    } else {
      setVehicles([])
    }
    // Tách đón/trả khỏi hoạt động giữa; nạp lại giờ đón/trả từ bản cũ.
    const items = v.itineraryItems || []
    const pickup = items.find((it) => it.kind === 'PICKUP')
    const dropoff = items.find((it) => it.kind === 'DROPOFF')
    if (pickup?.startDatetime) setPickupTime(toLocalInput(new Date(pickup.startDatetime)))
    if (dropoff?.startDatetime) setDropoffTime(toLocalInput(new Date(dropoff.startDatetime)))
    setSelected(
      items
        .filter((it) => (it.kind || 'NORMAL') === 'NORMAL')
        .map((it) => ({
          activityId: it.activityId,
          activityName: it.activityName,
          destinationName: it.destinationName,
          startDatetime: it.startDatetime ? toLocalInput(new Date(it.startDatetime)) : '',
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
    try {
      const payload = {
        ...values,
        // Nhiều loại xe — chỉ gửi dòng hợp lệ (có loại + số lượng > 0).
        vehicles: vehicles
          .filter((v) => v.vehicleType?.trim() && Number(v.quantity) > 0)
          .map((v) => ({ vehicleType: v.vehicleType.trim(), quantity: Number(v.quantity), note: v.note?.trim() || undefined })),
        // Đón (đầu) + hoạt động giữa theo thứ tự thời gian + Trả (cuối). Đón/trả là slot hệ thống
        // của trường, không nằm trong destination/activity catalog.
        itineraryItems: [
          { kind: 'PICKUP', startDatetime: pickupTime ? new Date(pickupTime).toISOString() : undefined },
          ...sortByTime(selected).map((s) => ({
            kind: 'NORMAL',
            activityId: s.activityId,
            // datetime-local (giờ địa phương) → ISO UTC cho backend (Instant). Bỏ trống nếu chưa nhập.
            startDatetime: s.startDatetime ? new Date(s.startDatetime).toISOString() : undefined,
            title: s.title?.trim() || undefined,
            description: s.description?.trim() || undefined,
          })),
          { kind: 'DROPOFF', startDatetime: dropoffTime ? new Date(dropoffTime).toISOString() : undefined },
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
          { label: bookingId, to: `/sales/bookings/${bookingId}` },
          { label: 'Tạo đề xuất' },
        ]}
        title="Tạo Đề xuất / Báo giá"
      />

      <BookingSummaryHeader booking={booking} />

      <div className="grid items-start gap-6 lg:grid-cols-[minmax(0,1fr)_21rem]">
      <form noValidate onSubmit={handleSubmit(onSubmit)} className="space-y-6">
        {/* Hoạt động / lịch trình */}
        <Card>
          <p className="text-sm font-semibold text-neutral-900">Hoạt động trong chuyến đi</p>
          <p className="mt-1 text-xs text-neutral-400">
            Chọn hoạt động có sẵn hoặc tạo mới. Mốc thời gian được điền sẵn theo ngày chuyến tham quan dự kiến — chỉnh lại nếu
            cần. Số thứ tự là vị trí dự kiến sau khi sắp theo thời gian; mũi tên báo hoạt động sẽ{' '}
            <span className="text-emerald-600">lên trên ↑</span> / <span className="text-amber-600">xuống dưới ↓</span>.
            Danh sách chỉ đổi vị trí khi bạn rời ô hoặc nhấn Enter. Hoạt động{' '}
            <span className="font-medium text-neutral-500">đón</span> và{' '}
            <span className="font-medium text-neutral-500">trả</span> học sinh tại trường luôn có sẵn (khoá) — chỉ chỉnh giờ.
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

          {selected.length > 0 ? (
            <div className="mt-3 space-y-2">
              {selected.map((s, i) => {
                const ti = targetIndex.get(s.activityId) ?? i
                const dir = ti < i ? 'up' : ti > i ? 'down' : 'same'
                const expanded = expandedItemId === s.activityId
                return (
                  <div key={s.activityId} className="rounded-lg bg-neutral-50 px-3.5 py-2.5">
                  <div className="flex flex-wrap items-center gap-2">
                    <span
                      className={`flex size-6 shrink-0 items-center justify-center rounded-full text-xs font-semibold ${
                        dir === 'up'
                          ? 'bg-emerald-100 text-emerald-700'
                          : dir === 'down'
                            ? 'bg-amber-100 text-amber-700'
                            : 'bg-neutral-200 text-neutral-600'
                      }`}
                    >
                      {ti + 1}
                    </span>
                    {dir === 'up' ? (
                      <ArrowUp size={13} className="shrink-0 text-emerald-600" />
                    ) : dir === 'down' ? (
                      <ArrowDown size={13} className="shrink-0 text-amber-600" />
                    ) : null}
                    <div className="min-w-[140px] flex-1 text-sm">
                      <span className="font-medium text-neutral-900">{s.title || s.activityName}</span>
                      {s.destinationName ? <span className="text-neutral-400"> · {s.destinationName}</span> : null}
                    </div>
                    <button
                      type="button"
                      onClick={() => setExpandedItemId(expanded ? null : s.activityId)}
                      className="text-xs text-neutral-400 underline-offset-2 hover:text-neutral-700 hover:underline"
                    >
                      {expanded ? 'Ẩn chi tiết' : 'Chi tiết'}
                    </button>
                    <input
                      type="datetime-local"
                      required
                      value={s.startDatetime}
                      onChange={(e) => setItemTime(s.activityId, e.target.value)}
                      onBlur={commitSort}
                      onKeyDown={(e) => {
                        if (e.key === 'Enter') {
                          e.preventDefault()
                          commitSort()
                          e.currentTarget.blur()
                        }
                      }}
                      className="rounded-lg border border-neutral-200 px-2.5 py-1.5 text-xs outline-none"
                    />
                    <button
                      type="button"
                      onClick={() => setSelected((prev) => prev.filter((x) => x.activityId !== s.activityId))}
                      className="text-neutral-400 hover:text-red-500"
                    >
                      <Trash2 size={15} />
                    </button>
                  </div>
                  {expanded ? (
                    <div className="mt-2 space-y-2 border-t border-neutral-200 pt-2">
                      <label className="block">
                        <span className="mb-1 block text-xs font-medium text-neutral-500">Tên bước lịch trình (hiện trong hợp đồng)</span>
                        <input
                          value={s.title}
                          onChange={(e) => setItemField(s.activityId, 'title', e.target.value)}
                          placeholder={s.activityName}
                          className="w-full rounded-lg border border-neutral-200 px-2.5 py-1.5 text-sm outline-none"
                        />
                      </label>
                      {s.activityDetail ? (
                        <div className="rounded-lg bg-neutral-100 px-2.5 py-2">
                          <p className="text-xs font-medium text-neutral-500">Mô tả chung của hoạt động (từ danh mục)</p>
                          <p className="mt-0.5 text-xs text-neutral-600">{s.activityDetail}</p>
                        </div>
                      ) : null}
                      <label className="block">
                        <span className="mb-1 block text-xs font-medium text-neutral-500">Mô tả riêng cho bước này (tuỳ chọn)</span>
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
          ) : (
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
            <Button type="button" variant="ghost" size="sm" onClick={() => setCreatingActivity((v) => !v)}>
              {creatingActivity ? 'Đóng' : 'Tạo hoạt động mới'}
            </Button>
          </div>

          {creatingActivity ? (
            <div className="mt-3 space-y-2 rounded-xl border border-dashed border-neutral-200 p-3">
              <div className="flex items-center justify-between">
                <p className="text-xs font-medium text-neutral-600">Tạo hoạt động mới</p>
                <button type="button" onClick={() => setCreatingActivity(false)} className="text-neutral-400">
                  <X size={14} />
                </button>
              </div>
              <input
                placeholder="Tên hoạt động (vd: Tham quan bảo tàng)"
                value={newActivity.name}
                onChange={(e) => setNewActivity((p) => ({ ...p, name: e.target.value }))}
                className="w-full rounded-xl border border-neutral-200 px-3 py-2 text-sm outline-none"
              />
              <div className="flex flex-wrap items-center gap-2">
                <select
                  value={newActivity.destinationId}
                  onChange={(e) => setNewActivity((p) => ({ ...p, destinationId: e.target.value }))}
                  className="min-w-[200px] flex-1 rounded-xl border border-neutral-200 px-3 py-2 text-sm outline-none"
                >
                  <option value="">— Chọn điểm đến —</option>
                  {destinations.map((d) => (
                    <option key={d.id} value={d.id}>
                      {d.destinationName || d.name}
                    </option>
                  ))}
                </select>
                <Button
                  type="button"
                  variant="ghost"
                  size="sm"
                  onClick={() => setCreatingDestination((v) => !v)}
                >
                  {creatingDestination ? 'Đóng' : 'Tạo điểm đến mới'}
                </Button>
              </div>

              {creatingDestination ? (
                <div className="flex flex-wrap items-center gap-2 rounded-lg bg-neutral-50 p-2.5">
                  <input
                    placeholder="Tên điểm đến (vd: Lăng Bác)"
                    value={newDestinationName}
                    onChange={(e) => setNewDestinationName(e.target.value)}
                    className="min-w-[200px] flex-1 rounded-xl border border-neutral-200 px-3 py-2 text-sm outline-none"
                  />
                  <Button type="button" size="sm" onClick={handleCreateDestination}>
                    Tạo điểm đến
                  </Button>
                </div>
              ) : null}

              <Button type="button" size="sm" onClick={handleCreateActivity}>
                Tạo & thêm vào đề xuất
              </Button>
            </div>
          ) : null}
        </Card>

        {/* Số lượng & giá */}
        <Card>
          <div className="grid gap-4 sm:grid-cols-2">
            <label className="block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Số học sinh</span>
              <input type="number" onWheel={noWheel} className={inputClass(errors.numberOfStudents)} {...register('numberOfStudents')} />
              {errors.numberOfStudents && <p className="mt-1 text-xs text-red-500">{errors.numberOfStudents.message}</p>}
            </label>
            <label className="block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Số hướng dẫn viên</span>
              <input type="number" onWheel={noWheel} className={inputClass()} {...register('numberOfTourGuides')} />
            </label>
            <label className="block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Số thiết bị theo dõi (tracker)</span>
              <input type="number" onWheel={noWheel} className={inputClass()} {...register('numberOfTrackers')} />
            </label>
            <div className="sm:col-span-2">
              <div className="flex items-center justify-between">
                <span className="text-xs font-medium text-neutral-500">Phương tiện (nhiều loại xe)</span>
                <Button type="button" variant="ghost" size="sm" icon={<Plus size={13} />} onClick={addVehicle}>
                  Thêm loại xe
                </Button>
              </div>
              {vehicles.length === 0 ? (
                <p className="mt-1 text-xs text-neutral-400">Chưa có xe. Thêm từng loại xe với số lượng riêng (vd: 2 xe 45 chỗ + 1 xe 16 chỗ).</p>
              ) : (
                <div className="mt-2 space-y-2">
                  {vehicles.map((v, i) => (
                    <div key={i} className="flex flex-wrap items-center gap-2 rounded-lg bg-neutral-50 px-3 py-2">
                      <input
                        placeholder="Loại xe (vd: Xe 45 chỗ)"
                        value={v.vehicleType}
                        onChange={(e) => setVehicleField(i, 'vehicleType', e.target.value)}
                        className="min-w-[150px] flex-1 rounded-lg border border-neutral-200 px-2.5 py-1.5 text-sm outline-none"
                      />
                      <input
                        type="number"
                        min={1}
                        onWheel={noWheel}
                        value={v.quantity}
                        onChange={(e) => setVehicleField(i, 'quantity', e.target.value)}
                        className="w-16 rounded-lg border border-neutral-200 px-2.5 py-1.5 text-sm outline-none"
                      />
                      <span className="text-xs text-neutral-400">xe</span>
                      <input
                        placeholder="Ghi chú (tuỳ chọn, vd: cho giáo viên)"
                        value={v.note}
                        onChange={(e) => setVehicleField(i, 'note', e.target.value)}
                        className="min-w-[150px] flex-[2] rounded-lg border border-neutral-200 px-2.5 py-1.5 text-sm outline-none"
                      />
                      <button type="button" onClick={() => removeVehicle(i)} className="text-neutral-400 hover:text-red-500">
                        <Trash2 size={15} />
                      </button>
                    </div>
                  ))}
                </div>
              )}
            </div>
            <label className="block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Giá / học sinh (đ)</span>
              <input type="number" onWheel={noWheel} className={inputClass(errors.pricePerStudent)} {...register('pricePerStudent')} />
              {errors.pricePerStudent && <p className="mt-1 text-xs text-red-500">{errors.pricePerStudent.message}</p>}
            </label>
            <label className="block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Đặt cọc (%)</span>
              <input type="number" min="0.01" max="100" step="0.1" onWheel={noWheel} className={inputClass(errors.depositPercent)} {...register('depositPercent')} />
              {errors.depositPercent && <p className="mt-1 text-xs text-red-500">{errors.depositPercent.message}</p>}
            </label>
            <div className="sm:col-span-2 rounded-xl bg-neutral-50 px-4 py-3">
              <span className="text-xs text-neutral-500">Tiền đặt cọc (tự tính)</span>
              <p className="mt-0.5 text-lg font-semibold text-neutral-900">
                {depositAmount.toLocaleString('vi-VN')} đ
              </p>
              <p className="text-xs text-neutral-400">
                = {price.toLocaleString('vi-VN')}đ × {students} HS × {percent}%
              </p>
            </div>
            <label className="block sm:col-span-2">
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
              Gửi đề xuất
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
