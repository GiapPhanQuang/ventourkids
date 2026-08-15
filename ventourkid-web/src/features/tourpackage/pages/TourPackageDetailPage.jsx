import { useCallback, useEffect, useMemo, useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { ArrowDown, ArrowUp, BookOpen, Calendar, Check, ChevronUp, Copy, DollarSign, ExternalLink, GraduationCap, ImagePlus, Layers, Pencil, Plus, Star, Tag, Trash2, Users, AlertTriangle } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import ConfirmDialog from '../../../shared/components/ConfirmDialog'
import Button from '../../../shared/components/ui/Button'
import PageHeader from '../../../shared/components/ui/PageHeader'
import StatusPill from '../../../shared/components/ui/StatusPill'
import Tabs from '../../../shared/components/ui/Tabs'
import { PERMISSIONS, hasAnyPermission } from '../../auth/accessControl'
import { useAuthStore } from '../../auth/store/authStore'
import { createActivity, listActivities } from '../../activity/api/activityApi'
import { listDestinations } from '../../destination/api/destinationApi'
import {
  addItineraryItem,
  addTourPackageImages,
  archiveTourPackage,
  attachTag,
  createTourPackageWithImages,
  deactivateTourPackage,
  deleteTourPackageImage,
  detachTag,
  getTourPackage,
  listItineraryItems,
  listTags,
  publishTourPackage,
  reactivateTourPackage,
  reorderTourPackageImages,
  removeItineraryItem,
  setTourPackageCoverImage,
  updateItineraryItem,
  updateTourPackage,
} from '../api/tourPackageApi'
import { TOUR_PACKAGE_STATUS_LABELS } from '../constants'
import { tourPackageSchema, toTourPackagePayload } from '../schemas/tourPackageSchema'

const TAB_INFO = 'Thông tin chung'
const TAB_ITINERARY = 'Lịch trình'
const TAB_TAGS = 'Thẻ'

const EMPTY_FORM = {
  name: '',
  targetGrade: '',
  description: '',
  durationDays: '',
  minCapacity: '',
  maxCapacity: '',
  basePrice: '',
}

function SectionTitle({ icon: Icon, children }) {
  return (
    <div className="mb-4 flex items-center gap-2.5">
      <div className="flex h-8 w-8 items-center justify-center rounded-lg bg-neutral-100">
        <Icon size={16} className="text-neutral-600" />
      </div>
      <span className="text-sm font-semibold text-neutral-800">{children}</span>
    </div>
  )
}

function Field({ label, error, errorCode, hint, children }) {
  const isDebug =
    localStorage.getItem('debug_mode') === 'true' ||
    window.location.search.includes('debug=true') ||
    Boolean(error?.code || errorCode)

  return (
    <label className="block">
      <span className="mb-1.5 block text-xs font-medium text-neutral-600">{label}</span>
      {children}
      {hint && !error && <p className="mt-1 text-xs text-neutral-400">{hint}</p>}
      {error && (
        <div className="mt-1 flex flex-wrap items-center gap-1.5">
          <p className="text-xs font-medium text-red-500">{error.message}</p>
          {isDebug && (
            <span className="rounded bg-red-100 px-1.5 py-0.5 font-mono text-[10px] font-semibold text-red-700">
              [{errorCode || error.code || 'PKG_VALIDATION_FAILED'}]
            </span>
          )}
        </div>
      )}
    </label>
  )
}

function InfoRow({ icon: Icon, label, value }) {
  if (!value && value !== 0) return null
  return (
    <div className="flex items-start gap-3 border-b border-neutral-100 py-2.5 last:border-0">
      <div className="mt-0.5 flex h-7 w-7 shrink-0 items-center justify-center rounded-lg bg-neutral-100">
        <Icon size={13} className="text-neutral-500" />
      </div>
      <div className="min-w-0">
        <p className="text-[10px] font-semibold uppercase tracking-wide text-neutral-400">{label}</p>
        <p className="mt-0.5 break-words text-sm text-neutral-700">{value}</p>
      </div>
    </div>
  )
}

const inputClasses =
  'w-full rounded-xl border border-neutral-200 bg-white px-3.5 py-2.5 text-sm text-neutral-900 outline-none transition-all placeholder:text-neutral-400 focus:border-blue-400 focus:ring-2 focus:ring-blue-100 disabled:cursor-not-allowed disabled:bg-neutral-50 disabled:text-neutral-400'

const MAX_PENDING_IMAGES = 10

// PICKUP always first, DROPOFF always last, NORMAL in the middle by schedule
// (mirrors TourPackageServiceImpl.findItineraryItems).
const KIND_RANK = { PICKUP: 0, NORMAL: 1, DROPOFF: 2 }
const DAY_HINT = 'Ngày thứ N trong gói (không phải ngày lịch).'

function defaultTimeForKind(kind) {
  if (kind === 'PICKUP') return '07:00'
  if (kind === 'DROPOFF') return '17:00'
  return '08:00'
}

function formatScheduleLabel(dayNo, timeOfDay) {
  return `Ngày ${dayNo ?? 1} · ${timeOfDay || '—'}`
}

function sortItinerary(items) {
  return [...items].sort((a, b) => {
    const rank = (KIND_RANK[a.kind] ?? 1) - (KIND_RANK[b.kind] ?? 1)
    if (rank !== 0) return rank
    const order = (a.sortOrder ?? 0) - (b.sortOrder ?? 0)
    if (order !== 0) return order
    const day = (a.dayNo ?? 1) - (b.dayNo ?? 1)
    if (day !== 0) return day
    return (a.timeOfDay ?? '').localeCompare(b.timeOfDay ?? '')
  })
}
const anchorLabel = (kind) =>
  kind === 'PICKUP' ? 'Đón học sinh tại trường' : 'Trả học sinh tại trường'

function DayTimeFields({ dayNo, timeOfDay, onDayNoChange, onTimeOfDayChange, disabled }) {
  return (
    <div className="grid gap-2 sm:grid-cols-[minmax(88px,110px)_minmax(120px,140px)]">
      <Field label="Ngày thứ" hint={DAY_HINT}>
        <input
          type="number"
          min="1"
          className={inputClasses}
          value={dayNo ?? 1}
          disabled={disabled}
          onChange={(event) => onDayNoChange(Math.max(1, Number(event.target.value) || 1))}
        />
      </Field>
      <Field label="Giờ">
        <input
          type="time"
          className={inputClasses}
          value={timeOfDay ?? ''}
          disabled={disabled}
          onChange={(event) => onTimeOfDayChange(event.target.value)}
        />
      </Field>
    </div>
  )
}

function ItineraryItemEditor({
  item,
  readOnly,
  isNew,
  saving,
  onSave,
  onLocalChange,
  // When collapsible=true the editor starts collapsed and shows a compact row.
  collapsible = false,
}) {
  const [title, setTitle] = useState(item.title ?? '')
  const [description, setDescription] = useState(item.description ?? '')
  const [dayNo, setDayNo] = useState(item.dayNo ?? 1)
  const [timeOfDay, setTimeOfDay] = useState(item.timeOfDay ?? '')
  const [expanded, setExpanded] = useState(!collapsible)

  useEffect(() => {
    setTitle(item.title ?? '')
    setDescription(item.description ?? '')
    setDayNo(item.dayNo ?? 1)
    setTimeOfDay(item.timeOfDay ?? '')
  }, [item.id, item.title, item.description, item.dayNo, item.timeOfDay])

  const applyLocal = (patch) => {
    if (patch.title !== undefined) setTitle(patch.title)
    if (patch.description !== undefined) setDescription(patch.description)
    if (patch.dayNo !== undefined) setDayNo(patch.dayNo)
    if (patch.timeOfDay !== undefined) setTimeOfDay(patch.timeOfDay)
    if (isNew) onLocalChange(item.id, patch)
  }

  if (readOnly) {
    return (
      <div className="min-w-0 flex-1">
        <p className="text-sm font-medium text-neutral-900">{item.title || item.activityName}</p>
        <p className="text-xs text-neutral-400">{formatScheduleLabel(item.dayNo, item.timeOfDay)}</p>
        {item.description ? <p className="mt-1 text-xs text-neutral-500">{item.description}</p> : null}
      </div>
    )
  }

  // Collapsed summary row (used inside the Lịch trình tree)
  if (collapsible && !expanded) {
    return (
      <div className="min-w-0 flex-1">
        <div className="flex items-center justify-between gap-2">
          <div className="min-w-0">
            <p className="truncate text-sm font-medium text-neutral-900">{title || item.activityName || '(chưa đặt tên)'}</p>
            <p className="text-xs text-neutral-400">{formatScheduleLabel(dayNo, timeOfDay)}</p>
            {description ? <p className="mt-0.5 truncate text-xs text-neutral-400">{description}</p> : null}
          </div>
          <button
            type="button"
            className="flex shrink-0 items-center gap-1 rounded-lg px-2 py-1 text-xs text-neutral-400 hover:bg-neutral-100 hover:text-neutral-700 transition-colors"
            onClick={() => setExpanded(true)}
            aria-label="Chỉnh sửa"
          >
            <Pencil size={11} />
            Sửa
          </button>
        </div>
      </div>
    )
  }

  return (
    <div className="min-w-0 flex-1 space-y-2">
      {collapsible ? (
        <div className="flex items-center justify-between">
          <p className="text-xs font-semibold text-neutral-500">Chỉnh sửa</p>
          <button
            type="button"
            className="flex items-center gap-1 rounded-lg px-2 py-1 text-xs text-neutral-400 hover:bg-neutral-100 transition-colors"
            onClick={() => setExpanded(false)}
          >
            <ChevronUp size={11} /> Thu gọn
          </button>
        </div>
      ) : null}
      {item.kind === 'NORMAL' ? (
        <input
          className={inputClasses}
          value={title}
          onChange={(event) => applyLocal({ title: event.target.value })}
          placeholder="Tên itinerary item"
        />
      ) : (
        <p className="text-sm font-medium text-neutral-900">{item.title || item.activityName}</p>
      )}
      <DayTimeFields
        dayNo={dayNo}
        timeOfDay={timeOfDay}
        onDayNoChange={(value) => applyLocal({ dayNo: value })}
        onTimeOfDayChange={(value) => applyLocal({ timeOfDay: value })}
      />
      <textarea
        className={inputClasses}
        rows={2}
        value={description}
        onChange={(event) => applyLocal({ description: event.target.value })}
        placeholder="Mô tả riêng cho bước lịch trình này..."
      />
      {!isNew ? (
        <div className="flex justify-end gap-2">
          {collapsible ? (
            <Button type="button" size="sm" variant="ghost" onClick={() => setExpanded(false)}>
              Huỷ
            </Button>
          ) : null}
          <Button
            type="button"
            size="sm"
            icon={<Check size={14} />}
            disabled={saving || !timeOfDay}
            onClick={() => {
              onSave(item.id, {
                ...(item.kind === 'NORMAL' ? { title: title.trim() } : {}),
                description: description.trim() || null,
                dayNo,
                timeOfDay,
              })
              if (collapsible) setExpanded(false)
            }}
          >
            {saving ? 'Đang lưu…' : 'Lưu'}
          </Button>
        </div>
      ) : null}
    </div>
  )
}

function StatusTimeline({ currentStatus, createdAt, updatedAt }) {
  const steps = [
    { key: 'DRAFT', label: 'Bản nháp (DRAFT)' },
    { key: 'PUBLISHED', label: 'Công bố (PUBLISHED)' },
    { key: 'DEACTIVATED', label: 'Tạm ngưng (DEACTIVATED)' },
    { key: 'RE_PUBLISHED', label: 'Tái công bố (PUBLISHED)' },
    { key: 'ARCHIVED', label: 'Lưu trữ (ARCHIVED)' },
  ]

  const getStepIndex = (st) => {
    switch (st) {
      case 'DRAFT': return 0
      case 'PUBLISHED': return 1
      case 'DEACTIVATED': return 2
      case 'ARCHIVED': return 4
      default: return 0
    }
  }

  const currentIdx = getStepIndex(currentStatus)
  const formattedCreated = createdAt ? new Date(createdAt).toLocaleString('vi-VN') : ''
  const formattedUpdated = updatedAt ? new Date(updatedAt).toLocaleString('vi-VN') : ''

  return (
    <div className="mb-6 rounded-2xl border border-neutral-200 bg-white p-5 shadow-sm">
      <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
        <p className="text-xs font-semibold uppercase tracking-wider text-neutral-500">Tiến trình trạng thái (Status Timeline)</p>
        <span className="font-mono text-xs text-neutral-400">
          {formattedUpdated ? `Cập nhật: ${formattedUpdated}` : ''}
        </span>
      </div>

      <div className="flex items-center justify-between gap-1 overflow-x-auto py-2">
        {steps.map((step, idx) => {
          const isPassed = idx < currentIdx
          const isCurrent = idx === currentIdx || (currentStatus === 'PUBLISHED' && (idx === 1 || idx === 3))

          return (
            <div key={step.key + idx} className="flex min-w-[130px] flex-1 items-center">
              <div className="flex flex-1 flex-col items-center">
                <div
                  className={`flex h-8 w-8 items-center justify-center rounded-full text-xs font-bold transition-all ${
                    isCurrent
                      ? 'bg-blue-600 text-white ring-4 ring-blue-100 shadow'
                      : isPassed
                      ? 'bg-emerald-500 text-white'
                      : 'bg-neutral-100 text-neutral-400 border border-neutral-200'
                  }`}
                >
                  {isPassed ? <Check size={14} /> : idx + 1}
                </div>
                <span
                  className={`mt-2 text-center text-xs font-semibold ${
                    isCurrent ? 'text-blue-600 font-bold' : isPassed ? 'text-emerald-700' : 'text-neutral-400'
                  }`}
                >
                  {step.label}
                </span>
                <span className="mt-0.5 text-[10px] text-neutral-400">
                  {idx === 0 && formattedCreated ? formattedCreated : isCurrent ? 'Hiện tại' : ''}
                </span>
              </div>
              {idx < steps.length - 1 && (
                <div
                  className={`mx-1 h-0.5 flex-1 ${
                    idx < currentIdx ? 'bg-emerald-500' : 'bg-neutral-200'
                  }`}
                />
              )}
            </div>
          )
        })}
      </div>
    </div>
  )
}

// KTBMS-TOURPACKAGE-EDS-002 §4.2 — 3-tab detail. Action buttons follow the
// ADR-09 state machine (ARCHIVED is terminal → read-only, no actions).
function TourPackageDetailPage() {
  const { id } = useParams()
  const isNew = id === undefined || id === 'new'
  const navigate = useNavigate()
  const user = useAuthStore((state) => state.user)
  const canManage = hasAnyPermission(user, [PERMISSIONS.TOURPACKAGE_MANAGE])

  const [tourPackage, setTourPackage] = useState(null)
  const [loading, setLoading] = useState(!isNew)
  const [saving, setSaving] = useState(false)
  const [activeTab, setActiveTab] = useState(TAB_INFO)
  const [confirm, setConfirm] = useState(null) // { action, title, description, confirmText }

  // Itinerary tab state
  const [itineraryItems, setItineraryItems] = useState([])
  const [destinations, setDestinations] = useState([])
  const [activities, setActivities] = useState([])
  const [itineraryDrafts, setItineraryDrafts] = useState({})
  const [activityDrafts, setActivityDrafts] = useState([])
  const [newItemDestinationId, setNewItemDestinationId] = useState('')
  const [newItemDayNo, setNewItemDayNo] = useState(1)
  const [newItemTimeOfDay, setNewItemTimeOfDay] = useState('07:00')
  const [newItemKind, setNewItemKind] = useState('NORMAL')
  const [itineraryError, setItineraryError] = useState(null)
  const [removingItemId, setRemovingItemId] = useState(null)
  const [savingItemId, setSavingItemId] = useState(null)
  const [committingDestination, setCommittingDestination] = useState(false)
  const [skipTimelineValidation, setSkipTimelineValidation] = useState(false)
  const [destinationSearch, setDestinationSearch] = useState('')

  // Tags tab state
  const [allTags, setAllTags] = useState([])

  // Catalog image state
  const [pendingImages, setPendingImages] = useState([])
  const [pendingCoverIndex, setPendingCoverIndex] = useState(0)
  const [uploadingImages, setUploadingImages] = useState(false)

  const {
    register,
    handleSubmit,
    reset,
    getValues,
    formState: { errors },
  } = useForm({ resolver: zodResolver(tourPackageSchema), defaultValues: EMPTY_FORM })

  const applyPackage = useCallback(
    (data) => {
      setTourPackage(data)
      reset({
        name: data.name ?? '',
        targetGrade: data.targetGrade ?? '',
        description: data.description ?? '',
        durationDays: data.durationDays ?? '',
        minCapacity: data.minCapacity ?? '',
        maxCapacity: data.maxCapacity ?? '',
        basePrice: data.basePrice ?? '',
      })
    },
    [reset],
  )

  useEffect(() => {
    if (isNew) return
    getTourPackage(id)
      .then(applyPackage)
      .catch((error) => {
        toast.error(error?.message || 'Không tải được gói tour.')
        navigate('/management/tour-packages')
      })
      .finally(() => setLoading(false))
  }, [id, isNew, navigate, applyPackage])

  // Lazy-load tab data on first visit of each tab.
  useEffect(() => {
    if (activeTab !== TAB_ITINERARY) return
    if (isNew) {
      listDestinations({ status: 'ACTIVE' })
        .then(setDestinations)
        .catch((error) => toast.error(error?.message || 'Không tải được điểm đến.'))
      return
    }
    Promise.all([listItineraryItems(id), listDestinations({ status: 'ACTIVE' })])
      .then(([items, activeDestinations]) => {
        setItineraryItems(items)
        setDestinations(activeDestinations)
      })
      .catch((error) => toast.error(error?.message || 'Không tải được lịch trình.'))
  }, [isNew, activeTab, id])

  useEffect(() => {
    let cancelled = false

    async function loadActivitiesForDestination() {
      await Promise.resolve()
      if (cancelled) return

      if (activeTab !== TAB_ITINERARY || newItemKind !== 'NORMAL' || !newItemDestinationId) {
        if (!isNew) setActivities([])
        return
      }

      try {
        const loadedActivities = await listActivities({
          status: 'ACTIVE',
          destinationId: newItemDestinationId,
        })
        if (cancelled) return
        setActivities((current) => {
          if (!isNew) return loadedActivities
          const inlineActivities = current.filter((activity) => activity.clientKey)
          return [
            ...loadedActivities,
            ...inlineActivities,
          ]
        })
      } catch (error) {
        if (!cancelled && !isNew) setActivities([])
        if (!cancelled) toast.error(error?.message || 'Không tải được hoạt động của điểm đến.')
      }
    }

    void loadActivitiesForDestination()
    return () => {
      cancelled = true
    }
  }, [activeTab, newItemKind, newItemDestinationId, isNew])

  useEffect(() => {
    if (isNew || activeTab !== TAB_TAGS) return
    listTags()
      .then(setAllTags)
      .catch((error) => toast.error(error?.message || 'Không tải được danh sách thẻ.'))
  }, [isNew, activeTab, id])

  const clearPendingImages = useCallback(() => {
    pendingImages.forEach((image) => URL.revokeObjectURL(image.previewUrl))
    setPendingImages([])
    setPendingCoverIndex(0)
  }, [pendingImages])

  const onSelectImages = (event) => {
    const files = Array.from(event.target.files ?? [])
    event.target.value = ''
    if (files.length === 0) return
    setPendingImages((current) => {
      const remainingSlots = MAX_PENDING_IMAGES - current.length
      if (remainingSlots <= 0) {
        toast.error('Mỗi lần chỉ được chọn tối đa 10 ảnh.')
        return current
      }
      const selected = files.slice(0, remainingSlots).map((file) => ({
        id: crypto.randomUUID(),
        file,
        previewUrl: URL.createObjectURL(file),
        caption: '',
      }))
      if (files.length > remainingSlots) {
        toast.error('Chỉ lấy 10 ảnh đầu tiên cho một lần upload.')
      }
      return [...current, ...selected]
    })
  }

  const onRemovePendingImage = (imageId) => {
    setPendingImages((current) => {
      const index = current.findIndex((image) => image.id === imageId)
      const image = current[index]
      if (image) URL.revokeObjectURL(image.previewUrl)
      const next = current.filter((item) => item.id !== imageId)
      setPendingCoverIndex((cover) => {
        if (next.length === 0) return 0
        if (cover === index) return 0
        if (cover > index) return cover - 1
        return Math.min(cover, next.length - 1)
      })
      return next
    })
  }

  const onPendingCaptionChange = (imageId, caption) => {
    setPendingImages((current) => current.map((image) => (
      image.id === imageId ? { ...image, caption } : image
    )))
  }

  const onUploadImages = async () => {
    if (isNew || pendingImages.length === 0) return
    setUploadingImages(true)
    try {
      const updatedImages = await addTourPackageImages(id, {
        images: pendingImages.map((image) => image.file),
        coverIndex: pendingCoverIndex,
        captions: pendingImages.map((image) => image.caption),
      })
      setTourPackage((current) => ({ ...current, images: updatedImages }))
      clearPendingImages()
      toast.success('Đã upload ảnh gói tour.')
    } catch (error) {
      toast.error(error?.message || 'Upload ảnh không thành công.')
    } finally {
      setUploadingImages(false)
    }
  }

  const onSetCoverImage = async (imageId) => {
    try {
      await setTourPackageCoverImage(id, imageId)
      const updated = await getTourPackage(id)
      applyPackage(updated)
      toast.success('Đã đặt ảnh bìa.')
    } catch (error) {
      toast.error(error?.message || 'Không đặt được ảnh bìa.')
    }
  }

  const onDeleteImage = async (imageId) => {
    try {
      await deleteTourPackageImage(id, imageId)
      const updated = await getTourPackage(id)
      applyPackage(updated)
      toast.success('Đã xoá ảnh.')
    } catch (error) {
      toast.error(error?.message || 'Không xoá được ảnh.')
    }
  }

  const onMoveImage = async (imageId, direction) => {
    const images = [...(tourPackage?.images ?? [])]
    const index = images.findIndex((image) => image.id === imageId)
    const targetIndex = index + direction
    if (index < 0 || targetIndex < 0 || targetIndex >= images.length) return
    const [image] = images.splice(index, 1)
    images.splice(targetIndex, 0, image)
    const reordered = images.map((item, sortOrder) => ({ id: item.id, sortOrder }))
    try {
      const updatedImages = await reorderTourPackageImages(id, reordered)
      setTourPackage((current) => ({ ...current, images: updatedImages }))
    } catch (error) {
      toast.error(error?.message || 'Không sắp xếp được ảnh.')
    }
  }

  const onSubmit = async (values) => {
    setSaving(true)
    try {
      if (isNew) {
        // Itinerary is captured inline and submitted together (like the booking proposal flow).
        const payload = {
          ...toTourPackagePayload(values),
          activities: activities
            .filter((activity) => activity.clientKey)
            .map((activity) => ({
              clientKey: activity.clientKey,
              name: activity.name,
              detail: activity.detail ?? null,
              destinationId: activity.destinationId,
            })),
          itinerary: sortItinerary(itineraryItems).map((it) => ({
            kind: it.kind,
            dayNo: it.dayNo ?? 1,
            timeOfDay: it.timeOfDay,
            title: it.title ?? null,
            description: it.description ?? null,
            sortOrder: it.sortOrder ?? 0,
            activityId: it.kind === 'NORMAL' ? it.activityId : null,
            activityClientKey: it.kind === 'NORMAL' ? it.activityClientKey ?? null : null,
          })),
        }
        const created = await createTourPackageWithImages({
          payload,
          images: pendingImages.map((image) => image.file),
          coverIndex: pendingImages.length > 0 ? pendingCoverIndex : undefined,
          captions: pendingImages.map((image) => image.caption),
        })
        clearPendingImages()
        toast.success('Đã tạo gói tour (bản nháp).')
        navigate(`/management/tour-packages/${created.id}`)
      } else {
        const updated = await updateTourPackage(id, toTourPackagePayload(values))
        applyPackage(updated)
        toast.success('Đã lưu thay đổi.')
      }
    } catch (error) {
      toast.error(error?.message || 'Lưu không thành công.')
    } finally {
      setSaving(false)
    }
  }

  const runLifecycle = async (action) => {
    const handlers = {
      publish: publishTourPackage,
      deactivate: deactivateTourPackage,
      reactivate: reactivateTourPackage,
      archive: archiveTourPackage,
    }
    try {
      const updated = await handlers[action](id)
      applyPackage(updated)
      toast.success('Đã cập nhật trạng thái gói tour.')
    } catch (error) {
      toast.error(error?.message || 'Thao tác không thành công.')
    }
  }

  const requestPublish = () => {
    const values = getValues()
    const missing = []
    if (!values.durationDays) missing.push('thời lượng')
    if (!values.basePrice) missing.push('giá')
    if (missing.length > 0) {
      // Soft warning only — ADR-09 explicitly allows publishing without these.
      setConfirm({
        action: 'publish',
        title: 'Publish gói tour?',
        description: `Gói tour chưa có ${missing.join(' và ')} — Guest sẽ khó đánh giá khi xem công khai. Vẫn muốn publish?`,
        confirmText: 'Vẫn publish',
      })
    } else {
      setConfirm({
        action: 'publish',
        title: 'Publish gói tour?',
        description: 'Gói tour sẽ hiển thị công khai cho Guest và trường học.',
        confirmText: 'Publish',
      })
    }
  }

  const addActivityDraft = () => {
    setItineraryError(null)
    if (!newItemDestinationId) {
      setItineraryError('Vui lòng chọn điểm đến.')
      return
    }
    setActivityDrafts((drafts) => [
      ...drafts,
      {
        id: `draft-act-${crypto.randomUUID()}`,
        destinationId: newItemDestinationId,
        name: '',
        detail: '',
      },
    ])
  }

  const updateActivityDraft = (draftId, patch) => {
    setActivityDrafts((drafts) => drafts.map((draft) => (
      draft.id === draftId ? { ...draft, ...patch } : draft
    )))
  }

  const removeActivityDraft = (draftId) => {
    setActivityDrafts((drafts) => drafts.filter((draft) => draft.id !== draftId))
  }

  const addItineraryDraft = (activityId) => {
    setItineraryDrafts((drafts) => ({
      ...drafts,
      [activityId]: [
        ...(drafts[activityId] ?? []),
        {
          id: `draft-item-${crypto.randomUUID()}`,
          title: '',
          description: '',
          dayNo: 1,
          timeOfDay: defaultTimeForKind('NORMAL'),
        },
      ],
    }))
  }

  const updateItineraryDraft = (activityId, draftId, patch) => {
    setItineraryDrafts((drafts) => ({
      ...drafts,
      [activityId]: (drafts[activityId] ?? []).map((draft) => (
        draft.id === draftId ? { ...draft, ...patch } : draft
      )),
    }))
  }

  const removeItineraryDraft = (activityId, draftId) => {
    setItineraryDrafts((drafts) => ({
      ...drafts,
      [activityId]: (drafts[activityId] ?? []).filter((draft) => draft.id !== draftId),
    }))
  }

  const onCreateActivityTemplate = async (draftId) => {
    setItineraryError(null)
    const draft = activityDrafts.find((item) => item.id === draftId)
    if (!draft?.destinationId) {
      setItineraryError('Vui lòng chọn điểm đến.')
      return
    }
    if (!draft.name.trim()) {
      setItineraryError('Vui lòng nhập tên activity.')
      return
    }
    if (isNew) {
      const destination = destinations.find((item) => item.id === draft.destinationId)
      const clientKey = `tmp-act-${crypto.randomUUID()}`
      setActivities((items) => [
        ...items,
        {
          id: clientKey,
          clientKey,
          name: draft.name.trim(),
          detail: draft.detail.trim() || null,
          destinationId: draft.destinationId,
          destinationName: destination?.name ?? null,
        },
      ])
      removeActivityDraft(draftId)
      toast.success('Đã thêm activity vào bản nháp.')
      return
    }
    try {
      const created = await createActivity({
        name: draft.name.trim(),
        detail: draft.detail.trim() || null,
        destinationId: draft.destinationId,
      })
      setActivities((items) => [...items, created])
      removeActivityDraft(draftId)
      toast.success('Đã thêm activity vào điểm đến.')
    } catch (error) {
      setItineraryError(error?.message || 'Tạo activity không thành công.')
    }
  }

  const updateLocalItineraryItem = (itemId, patch) => {
    setItineraryItems((items) => items.map((item) => (
      item.id === itemId ? { ...item, ...patch } : item
    )))
  }

  const onSaveItineraryItem = async (itemId, payload) => {
    setItineraryError(null)
    setSavingItemId(itemId)
    try {
      await updateItineraryItem(id, itemId, payload)
      const items = await listItineraryItems(id)
      setItineraryItems(items)
      toast.success('Đã lưu điểm dừng.')
    } catch (error) {
      setItineraryError(error?.message || 'Lưu điểm dừng không thành công.')
    } finally {
      setSavingItemId(null)
    }
  }

  const resetDestinationForm = () => {
    setNewItemDestinationId('')
    setActivityDrafts([])
    setItineraryDrafts({})
    setItineraryError(null)
  }

  const countItemsForActivity = (activity, items = itineraryItems) => items.filter((item) => (
    item.kind === 'NORMAL'
    && (
      (activity.clientKey && item.activityClientKey === activity.clientKey)
      || (!activity.clientKey && item.activityId === activity.id)
    )
  )).length

  const onCommitDestinationToItinerary = async () => {
    setItineraryError(null)
    if (!newItemDestinationId) {
      setItineraryError('Vui lòng chọn điểm đến.')
      return
    }
    const destActivities = activities.filter((activity) => activity.destinationId === newItemDestinationId)
    const unfinishedActivityDrafts = activityDrafts.filter((draft) => draft.destinationId === newItemDestinationId)
    if (unfinishedActivityDrafts.length > 0) {
      setItineraryError('Hãy hoàn tất hoặc huỷ các activity đang nhập trước khi thêm vào lịch trình.')
      return
    }
    if (destActivities.length === 0) {
      setItineraryError('Thêm ít nhất một activity trước khi thêm vào lịch trình.')
      return
    }

    const pending = []
    for (const activity of destActivities) {
      const drafts = itineraryDrafts[activity.id] ?? []
      if (drafts.length > 0) {
        for (const draft of drafts) {
          if (!draft.title?.trim()) {
            setItineraryError('Vui lòng nhập tên cho mọi itinerary item còn trống.')
            return
          }
          if (!draft.timeOfDay) {
            setItineraryError('Vui lòng chọn giờ cho mọi itinerary item.')
            return
          }
          pending.push({ activity, draft })
        }
      } else if (countItemsForActivity(activity) === 0) {
        // Activity đã thiết kế nhưng chưa có item → tạo 1 bước lịch trình mặc định.
        pending.push({
          activity,
          draft: {
            title: activity.name,
            description: activity.detail ?? '',
            dayNo: 1,
            timeOfDay: defaultTimeForKind('NORMAL'),
          },
        })
      }
    }

    if (pending.length === 0) {
      toast.message('Các hoạt động của điểm đến này đã có trong lịch trình.')
      resetDestinationForm()
      return
    }

    if (isNew) {
      const selectedDestinationName = destinations.find((item) => item.id === newItemDestinationId)?.name ?? null
      setItineraryItems((items) => {
        const next = [...items]
        for (const { activity, draft } of pending) {
          next.push({
            id: `tmp-${crypto.randomUUID()}`,
            kind: 'NORMAL',
            dayNo: draft.dayNo ?? 1,
            timeOfDay: draft.timeOfDay,
            title: draft.title.trim(),
            description: draft.description?.trim() || null,
            sortOrder: next.length,
            activityId: activity?.clientKey ? null : activity?.id ?? null,
            activityClientKey: activity?.clientKey ?? null,
            activityName: activity.name,
            destinationName: activity.destinationName ?? selectedDestinationName,
          })
        }
        return next
      })
      resetDestinationForm()
      toast.success('Đã thêm điểm đến vào lịch trình. Có thể chọn điểm đến khác.')
      return
    }

    setCommittingDestination(true)
    try {
      let sortBase = itineraryItems.length
      for (const { activity, draft } of pending) {
        await addItineraryItem(id, {
          dayNo: draft.dayNo ?? 1,
          timeOfDay: draft.timeOfDay,
          kind: 'NORMAL',
          activityId: activity.id,
          title: draft.title.trim(),
          description: draft.description?.trim() || null,
          sortOrder: sortBase,
        })
        sortBase += 1
      }
      const items = await listItineraryItems(id)
      setItineraryItems(items)
      resetDestinationForm()
      toast.success('Đã thêm điểm đến vào lịch trình. Có thể chọn điểm đến khác.')
    } catch (error) {
      setItineraryError(error?.message || 'Thêm vào lịch trình không thành công.')
    } finally {
      setCommittingDestination(false)
    }
  }

  const onAddItineraryItem = async (activity = null, draftId = null) => {
    setItineraryError(null)
    const draft = activity
      ? (itineraryDrafts[activity.id] ?? []).find((item) => item.id === draftId) ?? {}
      : {}
    const dayNo = activity ? (draft.dayNo ?? 1) : newItemDayNo
    const timeOfDay = activity ? draft.timeOfDay : newItemTimeOfDay
    const title = activity ? draft.title : ''
    const description = activity ? draft.description : ''
    // When adding an item under an activity, we always create NORMAL itinerary items,
    // regardless of the current `newItemKind` selection in the "Add stop" form.
    const kind = activity ? 'NORMAL' : newItemKind
    if (kind === 'NORMAL' && !activity) {
      setItineraryError('Vui lòng chọn activity để thêm itinerary item.')
      return
    }
    if (!timeOfDay) {
      setItineraryError('Vui lòng chọn giờ.')
      return
    }
    if (activity && !title?.trim()) {
      setItineraryError('Vui lòng nhập tên itinerary item.')
      return
    }
    // At most one PICKUP and one DROPOFF per package (matches the backend guard).
    if (kind !== 'NORMAL' && itineraryItems.some((it) => it.kind === kind)) {
      setItineraryError('Gói tour đã có điểm đón/trả loại này.')
      return
    }

    // Create mode: accumulate locally and submit the whole itinerary with the package.
    if (isNew) {
      setItineraryItems((items) => [
        ...items,
        {
          id: `tmp-${crypto.randomUUID()}`,
          kind,
          dayNo,
          timeOfDay,
          title: activity ? title.trim() : null,
          description: description?.trim() || null,
          sortOrder: items.length,
          activityId: activity?.clientKey ? null : activity?.id ?? null,
          activityClientKey: activity?.clientKey ?? null,
          activityName: activity ? activity.name : anchorLabel(kind),
          destinationName: activity ? activity.destinationName : null,
        },
      ])
      if (activity) {
        removeItineraryDraft(activity.id, draftId)
      } else {
        setNewItemDayNo(1)
        setNewItemTimeOfDay(defaultTimeForKind(kind))
      }
      return
    }

    // Edit mode: persist immediately against the existing package.
    try {
      await addItineraryItem(id, {
        dayNo,
        timeOfDay,
        kind,
        // Anchor slots (PICKUP/DROPOFF) are generic — no activity; the real
        // school activity is resolved by kind when a booking is created.
        activityId: activity?.id ?? null,
        title: activity ? title.trim() : null,
        description: description?.trim() || null,
        sortOrder: itineraryItems.length,
      })
      const items = await listItineraryItems(id)
      setItineraryItems(items)
      if (activity) {
        removeItineraryDraft(activity.id, draftId)
      } else {
        setNewItemDayNo(1)
        setNewItemTimeOfDay(defaultTimeForKind(kind))
      }
      toast.success('Đã thêm điểm dừng.')
    } catch (error) {
      // PKG_ACTIVITY_NOT_USABLE attaches under the activity select (EDS-002 §4.2).
      setItineraryError(error?.message || 'Thêm điểm dừng không thành công.')
    }
  }

  const onRemoveItineraryItem = async () => {
    const itemId = removingItemId
    setRemovingItemId(null)
    try {
      await removeItineraryItem(id, itemId)
      setItineraryItems((items) => items.filter((item) => item.id !== itemId))
      toast.success('Đã xoá điểm dừng.')
    } catch (error) {
      toast.error(error?.message || 'Xoá không thành công.')
    }
  }

  const attachedTagNames = useMemo(() => new Set(tourPackage?.tagNames ?? []), [tourPackage])

  const onToggleTag = async (tag) => {
    try {
      if (attachedTagNames.has(tag.name)) {
        await detachTag(id, tag.id)
      } else {
        await attachTag(id, tag.id)
      }
      const updated = await getTourPackage(id)
      applyPackage(updated)
    } catch (error) {
      toast.error(error?.message || 'Cập nhật thẻ không thành công.')
    }
  }

  if (loading) {
    return (
      <div className="animate-pulse space-y-6">
        <div className="h-10 w-72 rounded-xl bg-neutral-100" />
        <div className="h-8 w-48 rounded-lg bg-neutral-100" />
        <div className="grid gap-6 lg:grid-cols-[1fr_300px]">
          <div className="space-y-5">
            <div className="h-64 rounded-2xl bg-neutral-100" />
            <div className="h-32 rounded-2xl bg-neutral-100" />
            <div className="h-32 rounded-2xl bg-neutral-100" />
          </div>
          <div className="h-64 rounded-2xl bg-neutral-100" />
        </div>
      </div>
    )
  }

  const status = tourPackage?.status
  const readOnly = !canManage || status === 'ARCHIVED'
  const visibleActivities = newItemDestinationId
    ? activities.filter((activity) => activity.destinationId === newItemDestinationId)
    : []
  const visibleActivityDrafts = newItemDestinationId
    ? activityDrafts.filter((draft) => draft.destinationId === newItemDestinationId)
    : []
  const visibleItineraryItems = sortItinerary(itineraryItems)
  const pickupItineraryItems = visibleItineraryItems.filter((it) => it.kind === 'PICKUP')
  const dropoffItineraryItems = visibleItineraryItems.filter((it) => it.kind === 'DROPOFF')
  const normalItineraryItems = visibleItineraryItems.filter((it) => it.kind === 'NORMAL')

  const normalItineraryTree = (() => {
    const destinationMap = new Map()
    normalItineraryItems.forEach((item, idx) => {
      const destinationName = item.destinationName ?? '—'
      const destinationKey = destinationName
      let dest = destinationMap.get(destinationKey)
      if (!dest) {
        dest = { destinationName, firstIdx: idx, activities: new Map() }
        destinationMap.set(destinationKey, dest)
      }

      const activityIdOrClientKey = item.activityId ?? item.activityClientKey
      const activityClientKey = item.activityClientKey ?? null
      const activityName = item.activityName ?? 'Activity'
      const activityKey = item.activityClientKey ?? item.activityId ?? item.activityName ?? item.id

      let act = dest.activities.get(activityKey)
      if (!act) {
        act = {
          id: activityIdOrClientKey ?? activityKey,
          clientKey: activityClientKey,
          name: activityName,
          firstIdx: idx,
          items: [],
        }
        dest.activities.set(activityKey, act)
      }
      act.items.push(item)
    })

    return Array.from(destinationMap.values())
      .sort((a, b) => a.firstIdx - b.firstIdx)
      .map((dest) => ({
        destinationName: dest.destinationName,
        activities: Array.from(dest.activities.values()).sort((a, b) => a.firstIdx - b.firstIdx),
      }))
  })()

  const itemsForActivity = (activity) => sortItinerary(itineraryItems.filter((item) => (
    item.kind === 'NORMAL'
    && (
      (activity.clientKey && item.activityClientKey === activity.clientKey)
      || (!activity.clientKey && item.activityId === activity.id)
    )
  )))
  const packageImages = tourPackage?.images ?? []
  const tabs = isNew ? [TAB_INFO, TAB_ITINERARY] : [TAB_INFO, TAB_ITINERARY, TAB_TAGS]

  const copyPublicLink = () => {
    const url = `${window.location.origin}/tour-packages/${id}`
    navigator.clipboard.writeText(url)
    toast.success('Đã sao chép link công khai!')
  }

  const previewAsGuest = () => {
    window.open(`/tour-packages/${id}`, '_blank')
  }

  const lifecycleButtons = useMemo(() => {
    if (isNew || !tourPackage || !canManage) return []

    return [
      {
        key: 'publish',
        label: 'Publish',
        variant: 'dark',
        disabled: status !== 'DRAFT',
        tooltip:
          status === 'PUBLISHED'
            ? 'Gói tour đã công bố'
            : status === 'DEACTIVATED'
            ? 'Gói tour đang ngưng, hãy dùng Kích hoạt lại'
            : status === 'ARCHIVED'
            ? 'Archived package cannot be published'
            : null,
        onClick: requestPublish,
      },
      {
        key: 'deactivate',
        label: 'Ngừng cung cấp',
        variant: 'outline',
        disabled: status !== 'PUBLISHED',
        tooltip:
          status === 'DRAFT'
            ? 'Bản nháp chưa được công bố'
            : status === 'DEACTIVATED'
            ? 'Gói tour đã ở trạng thái ngừng cung cấp'
            : status === 'ARCHIVED'
            ? 'Gói tour đã lưu trữ vĩnh viễn'
            : null,
        onClick: () =>
          setConfirm({
            action: 'deactivate',
            title: 'Ngừng cung cấp gói tour?',
            description: 'Gói tour sẽ bị ẩn khỏi danh sách công khai. Có thể kích hoạt lại sau.',
            confirmText: 'Ngừng cung cấp',
          }),
      },
      {
        key: 'reactivate',
        label: 'Kích hoạt lại',
        variant: 'dark',
        disabled: status !== 'DEACTIVATED',
        tooltip:
          status === 'DRAFT'
            ? 'Bản nháp chưa được công bố'
            : status === 'PUBLISHED'
            ? 'Gói tour đang ở trạng thái công bố'
            : status === 'ARCHIVED'
            ? 'Gói tour đã lưu trữ vĩnh viễn'
            : null,
        onClick: () =>
          setConfirm({
            action: 'reactivate',
            title: 'Kích hoạt lại gói tour?',
            description: 'Gói tour sẽ hiển thị công khai trở lại.',
            confirmText: 'Kích hoạt lại',
          }),
      },
      {
        key: 'archive',
        label: 'Lưu trữ',
        variant: 'outline',
        disabled: status === 'ARCHIVED',
        tooltip: status === 'ARCHIVED' ? 'Gói tour đã ở trạng thái lưu trữ' : null,
        onClick: () =>
          setConfirm({
            action: 'archive',
            title: 'Lưu trữ gói tour?',
            description: 'Trạng thái lưu trữ là vĩnh viễn — không thể khôi phục.',
            confirmText: 'Lưu trữ',
          }),
      },
    ]
  }, [isNew, tourPackage, canManage, status])

  return (
    <>
      <PageHeader
        eyebrow="Quản lý danh mục"
        title={isNew ? 'Thêm gói tour' : tourPackage?.name || 'Gói tour'}
        description={isNew ? 'Tạo mới gói tour ở trạng thái bản nháp.' : undefined}
        actions={
          !isNew && tourPackage ? (
            <div className="flex flex-wrap items-center gap-2">
              <StatusPill status={status} label={TOUR_PACKAGE_STATUS_LABELS[status]} />
              {lifecycleButtons.map((btn) => (
                <div key={btn.key} className="relative group">
                  <Button
                    variant={btn.variant}
                    size="sm"
                    disabled={btn.disabled}
                    onClick={btn.onClick}
                    data-testid={btn.key}
                  >
                    {btn.label}
                  </Button>
                  {btn.disabled && btn.tooltip && (
                    <div className="pointer-events-none absolute bottom-full left-1/2 mb-2 hidden -translate-x-1/2 whitespace-nowrap rounded-lg bg-neutral-900 px-2.5 py-1.5 text-xs text-white shadow-lg group-hover:block z-50">
                      {btn.tooltip}
                    </div>
                  )}
                </div>
              ))}
              <Button data-testid="copy-public-link" variant="outline" size="sm" icon={<Copy size={13} />} onClick={copyPublicLink}>
                Copy public link
              </Button>
              <Button data-testid="preview-as-guest" variant="outline" size="sm" icon={<ExternalLink size={13} />} onClick={previewAsGuest}>
                Preview as Guest
              </Button>
            </div>
          ) : undefined
        }
      />

      {!isNew && tourPackage && (
        <StatusTimeline
          currentStatus={status}
          createdAt={tourPackage.createdAt}
          updatedAt={tourPackage.updatedAt}
        />
      )}

      {tabs.length > 1 ? (
        <div className="mb-5">
          <Tabs tabs={tabs} active={activeTab} onChange={setActiveTab} />
        </div>
      ) : null}

      {activeTab === TAB_INFO ? (
        <div className="grid gap-6 lg:grid-cols-[1fr_300px]">
          {/* ── LEFT: Form ── */}
          <form onSubmit={handleSubmit(onSubmit)} className="space-y-5">

            <div className="rounded-2xl border border-neutral-200 bg-white p-5 shadow-sm">
              <SectionTitle icon={BookOpen}>Thông tin cơ bản</SectionTitle>
              <div className="space-y-4">
                <Field label="Tên gói tour *" error={errors.name}>
                  <input className={inputClasses} placeholder="VD: Tour Hội An 2 ngày" disabled={readOnly} {...register('name')} />
                </Field>
                <Field label="Khối lớp mục tiêu" error={errors.targetGrade}>
                  <input className={inputClasses} placeholder="VD: Khối 4 - 5" disabled={readOnly} {...register('targetGrade')} />
                </Field>
                <Field label="Mô tả" error={errors.description}>
                  <textarea className={inputClasses} rows={4} placeholder="Mô tả nội dung gói tour..." disabled={readOnly} {...register('description')} />
                </Field>
              </div>
            </div>

            <div className="rounded-2xl border border-neutral-200 bg-white p-5 shadow-sm">
              <SectionTitle icon={DollarSign}>Giá &amp; Thời lượng</SectionTitle>
              <div className="grid gap-4 sm:grid-cols-2">
                <Field label="Thời lượng (ngày)" error={errors.durationDays}>
                  <input type="number" min="1" className={inputClasses} placeholder="VD: 2" disabled={readOnly} {...register('durationDays')} />
                </Field>
                <Field label="Giá cơ bản / học sinh (VNĐ)" error={errors.basePrice}>
                  <input type="number" min="0" className={inputClasses} placeholder="VD: 500000" disabled={readOnly} {...register('basePrice')} />
                </Field>
              </div>
            </div>

            <div className="rounded-2xl border border-neutral-200 bg-white p-5 shadow-sm">
              <SectionTitle icon={Users}>Sức chứa</SectionTitle>
              <div className="grid gap-4 sm:grid-cols-2">
                <Field label="Sức chứa tối thiểu" error={errors.minCapacity}>
                  <input type="number" min="1" className={inputClasses} placeholder="VD: 10" disabled={readOnly} {...register('minCapacity')} />
                </Field>
                <Field label="Sức chứa tối đa" error={errors.maxCapacity}>
                  <input type="number" min="1" className={inputClasses} placeholder="VD: 50" disabled={readOnly} {...register('maxCapacity')} />
                </Field>
              </div>
            </div>

            <div className="rounded-2xl border border-neutral-200 bg-white p-5 shadow-sm">
              <div className="mb-1 flex flex-wrap items-start justify-between gap-3">
                <SectionTitle icon={ImagePlus}>Ảnh gói tour</SectionTitle>
                {!readOnly ? (
                  <label className="inline-flex cursor-pointer items-center gap-2 rounded-lg border border-neutral-200 px-3 py-2 text-xs font-medium text-neutral-700 transition-colors hover:border-blue-400 hover:text-blue-600">
                    <ImagePlus size={14} />
                    Chọn ảnh
                    <input type="file" accept="image/jpeg,image/png,image/webp" multiple className="sr-only" onChange={onSelectImages} />
                  </label>
                ) : null}
              </div>
              <p className="mb-4 text-xs text-neutral-400">JPEG, PNG, WebP · tối đa 10 ảnh · ảnh bìa hiển thị trên trang công khai.</p>

              {!isNew && packageImages.length > 0 ? (
                <div className="grid gap-3 sm:grid-cols-2">
                  {packageImages.map((image, index) => (
                    <div key={image.id} className="overflow-hidden rounded-xl border border-neutral-200 shadow-sm">
                      <div className="relative">
                        <img src={image.url} alt={image.caption || tourPackage?.name || 'Ảnh gói tour'} className="h-36 w-full object-cover" />
                        {image.isCover && (
                          <span className="absolute left-2 top-2 inline-flex items-center gap-1 rounded-full bg-amber-400 px-2 py-0.5 text-[10px] font-bold text-white shadow">
                            <Star size={10} /> Bìa
                          </span>
                        )}
                      </div>
                      <div className="flex items-center justify-between gap-2 px-3 py-2">
                        <p className="truncate text-xs text-neutral-500">{image.caption || `Ảnh ${index + 1}`}</p>
                        {!readOnly ? (
                          <div className="flex shrink-0 items-center gap-1">
                            <button type="button" className="rounded-full p-1.5 text-neutral-400 hover:bg-neutral-100 disabled:opacity-40" disabled={index === 0} onClick={() => onMoveImage(image.id, -1)} aria-label="Đưa ảnh lên trước"><ArrowUp size={13} /></button>
                            <button type="button" className="rounded-full p-1.5 text-neutral-400 hover:bg-neutral-100 disabled:opacity-40" disabled={index === packageImages.length - 1} onClick={() => onMoveImage(image.id, 1)} aria-label="Đưa ảnh xuống sau"><ArrowDown size={13} /></button>
                            <button type="button" className={`rounded-full p-1.5 ${image.isCover ? 'bg-amber-50 text-amber-500' : 'text-neutral-400 hover:bg-amber-50 hover:text-amber-500'}`} onClick={() => onSetCoverImage(image.id)} aria-label="Đặt ảnh bìa"><Star size={13} /></button>
                            <button type="button" className="rounded-full p-1.5 text-neutral-400 hover:bg-red-50 hover:text-red-500" onClick={() => onDeleteImage(image.id)} aria-label="Xoá ảnh"><Trash2 size={13} /></button>
                          </div>
                        ) : null}
                      </div>
                    </div>
                  ))}
                </div>
              ) : null}

              {pendingImages.length > 0 ? (
                <div className={!isNew && packageImages.length > 0 ? 'mt-4' : ''}>
                  <p className="mb-2 text-xs font-medium text-neutral-500">
                    {isNew ? 'Ảnh sẽ upload khi tạo gói tour' : 'Ảnh chờ upload'}
                  </p>
                  <div className="grid gap-3 sm:grid-cols-2">
                    {pendingImages.map((image, index) => (
                      <div key={image.id} className="overflow-hidden rounded-xl border border-dashed border-neutral-300 bg-neutral-50">
                        <img src={image.previewUrl} alt={image.file.name} className="h-32 w-full object-cover" />
                        <div className="space-y-2 p-3">
                          <input
                            className="w-full rounded-lg border border-neutral-200 bg-white px-3 py-2 text-xs outline-none focus:border-blue-400"
                            value={image.caption}
                            onChange={(event) => onPendingCaptionChange(image.id, event.target.value)}
                            placeholder="Chú thích ảnh"
                          />
                          <div className="flex items-center justify-between">
                            <button
                              type="button"
                              className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-xs font-medium ${pendingCoverIndex === index ? 'bg-amber-50 text-amber-600' : 'bg-neutral-100 text-neutral-500 hover:bg-amber-50 hover:text-amber-600'}`}
                              onClick={() => setPendingCoverIndex(index)}
                            >
                              <Star size={12} />
                              {pendingCoverIndex === index ? 'Ảnh bìa' : 'Đặt bìa'}
                            </button>
                            <button type="button" className="text-xs font-medium text-red-500 hover:underline" onClick={() => onRemovePendingImage(image.id)}>Xoá</button>
                          </div>
                        </div>
                      </div>
                    ))}
                  </div>
                  {!isNew ? (
                    <div className="mt-3 flex justify-end">
                      <Button type="button" size="sm" disabled={uploadingImages} onClick={onUploadImages}>
                        {uploadingImages ? 'Đang upload…' : 'Upload ảnh'}
                      </Button>
                    </div>
                  ) : null}
                </div>
              ) : null}

              {!isNew && packageImages.length === 0 && pendingImages.length === 0 ? (
                <div className="flex flex-col items-center gap-2 py-6 text-center">
                  <div className="flex h-12 w-12 items-center justify-center rounded-xl bg-neutral-100">
                    <ImagePlus size={22} className="text-neutral-400" />
                  </div>
                  <p className="text-sm text-neutral-500">Chưa có ảnh nào cho gói tour.</p>
                </div>
              ) : null}
            </div>

            <div className="flex items-center gap-3 pt-1">
              {!readOnly ? (
                <Button type="submit" disabled={saving}>
                  {isNew ? 'Lưu bản nháp' : saving ? 'Đang lưu...' : 'Lưu thay đổi'}
                </Button>
              ) : null}
              <Button type="button" variant="ghost" onClick={() => navigate('/management/tour-packages')}>
                {readOnly ? 'Quay lại' : 'Huỷ'}
              </Button>
            </div>
          </form>

          {/* ── RIGHT: Sidebar ── */}
          {!isNew && tourPackage ? (
            <aside className="space-y-5">
              <div className="rounded-2xl border border-neutral-200 bg-white p-5 shadow-sm">
                <p className="mb-3 text-xs font-semibold uppercase tracking-wide text-neutral-400">Tổng quan</p>
                <div className="mb-4 flex items-center gap-3">
                  <div
                    className="flex h-12 w-12 shrink-0 items-center justify-center rounded-xl text-sm font-bold text-white"
                    style={{ background: `hsl(${(tourPackage.name?.charCodeAt(0) ?? 0) % 360} 55% 48%)` }}
                  >
                    {tourPackage.name?.split(' ').slice(-2).map((w) => w[0]).join('').toUpperCase() || '?'}
                  </div>
                  <div className="min-w-0">
                    <p className="truncate font-semibold text-neutral-900">{tourPackage.name}</p>
                    <StatusPill status={status} label={TOUR_PACKAGE_STATUS_LABELS[status]} />
                  </div>
                </div>
                <div className="divide-y divide-neutral-100">
                  <InfoRow icon={GraduationCap} label="Khối lớp" value={tourPackage.targetGrade} />
                  <InfoRow icon={Calendar} label="Thời lượng" value={tourPackage.durationDays ? `${tourPackage.durationDays} ngày` : null} />
                  <InfoRow icon={DollarSign} label="Giá cơ bản" value={tourPackage.basePrice != null ? new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND', maximumFractionDigits: 0 }).format(tourPackage.basePrice) : null} />
                  <InfoRow icon={Users} label="Sức chứa" value={(tourPackage.minCapacity || tourPackage.maxCapacity) ? `${tourPackage.minCapacity ?? '?'} – ${tourPackage.maxCapacity ?? '?'} học sinh` : null} />
                  <InfoRow icon={Layers} label="Điểm dừng" value={tourPackage.itineraryItemCount != null ? `${tourPackage.itineraryItemCount} điểm` : null} />
                </div>
              </div>
              {packageImages.length > 0 && (
                <div className="rounded-2xl border border-neutral-200 bg-white p-5 shadow-sm">
                  <p className="mb-3 text-xs font-semibold uppercase tracking-wide text-neutral-400">Ảnh gói tour</p>
                  <div className="grid grid-cols-3 gap-2">
                    {packageImages.slice(0, 6).map((img) => (
                      <div key={img.id} className="relative overflow-hidden rounded-lg">
                        <img src={img.url} alt={img.caption || ''} className="h-16 w-full object-cover" />
                        {img.isCover && (
                          <span className="absolute bottom-1 left-1 rounded-full bg-amber-400 p-0.5">
                            <Star size={8} className="text-white" />
                          </span>
                        )}
                      </div>
                    ))}
                  </div>
                  {packageImages.length > 6 && <p className="mt-2 text-xs text-neutral-400">+{packageImages.length - 6} ảnh khác</p>}
                </div>
              )}
              {readOnly && (
                <div className="rounded-2xl border border-amber-100 bg-amber-50 p-4">
                  <p className="text-xs text-amber-700">
                    {status === 'ARCHIVED' ? 'Gói tour đã lưu trữ — không thể phục hồi.' : 'Chế độ chỉ đọc. Liên hệ quản trị viên để chỉnh sửa.'}
                  </p>
                </div>
              )}
            </aside>
          ) : null}
        </div>
      ) : null}

      {activeTab === TAB_ITINERARY ? (
        <div className="grid gap-5">

          {/* ── Add stop form ── */}
          {!readOnly ? (
            <div className="rounded-2xl border border-neutral-200 bg-white p-5 shadow-sm">
              <div className="flex flex-wrap items-center justify-between gap-3 border-b border-neutral-100 pb-3 mb-4">
                <SectionTitle icon={Plus}>Thêm điểm dừng</SectionTitle>
                <label className="inline-flex cursor-pointer items-center gap-2 rounded-xl border border-amber-200 bg-amber-50 px-3.5 py-1.5 text-xs font-semibold text-amber-900 shadow-sm transition hover:bg-amber-100">
                  <input
                    type="checkbox"
                    checked={skipTimelineValidation}
                    onChange={(e) => setSkipTimelineValidation(e.target.checked)}
                    className="h-4 w-4 rounded border-amber-300 text-amber-600 focus:ring-amber-500"
                  />
                  <span>Tạo lịch trình chưa validate timeline (Bỏ qua ràng buộc giờ)</span>
                </label>
              </div>

              <div className="space-y-4">
                <div className="grid gap-3 sm:grid-cols-[minmax(190px,230px)_1fr]">
                  <select
                    className={inputClasses}
                    value={newItemKind}
                    onChange={(event) => {
                      const kind = event.target.value
                      setNewItemKind(kind)
                      setNewItemTimeOfDay(defaultTimeForKind(kind))
                      if (kind !== 'NORMAL') {
                        setNewItemDestinationId('')
                        setActivities((items) => (isNew ? items.filter((activity) => activity.clientKey) : []))
                        setActivityDrafts([])
                        setItineraryDrafts({})
                      }
                      setItineraryError(null)
                    }}
                  >
                    <option value="NORMAL">Điểm tham quan</option>
                    <option value="PICKUP">Đón học sinh (đầu lịch trình)</option>
                    <option value="DROPOFF">Trả học sinh (cuối lịch trình)</option>
                  </select>
                  {newItemKind === 'NORMAL' ? (
                    <div className="space-y-2">
                      <div className="flex items-center gap-2">
                        <input
                          type="text"
                          placeholder="Tra cứu / lọc điểm đến..."
                          value={destinationSearch}
                          onChange={(e) => setDestinationSearch(e.target.value)}
                          className={`${inputClasses} !py-1.5 !text-xs max-w-xs`}
                        />
                      </div>
                      <select
                        className={inputClasses}
                        value={newItemDestinationId}
                        aria-invalid={Boolean(itineraryError)}
                        onChange={(event) => {
                          setNewItemDestinationId(event.target.value)
                          setActivities((items) => (isNew ? items.filter((activity) => activity.clientKey) : []))
                          setActivityDrafts((drafts) => drafts.filter((draft) => draft.destinationId === event.target.value))
                          setItineraryDrafts({})
                          setItineraryError(null)
                        }}
                      >
                        <option value="">— Chọn điểm đến —</option>
                        {destinations
                          .filter((d) => !destinationSearch.trim() || d.name?.toLowerCase().includes(destinationSearch.trim().toLowerCase()))
                          .map((destination) => {
                            const isInactive = destination.status === 'INACTIVE'
                            return (
                              <option key={destination.id} value={destination.id} disabled={isInactive}>
                                [{destination.status || 'ACTIVE'}] {destination.name} {isInactive ? '(NGỪNG HỢP TÁC - BLOCKED)' : ''}
                              </option>
                            )
                          })}
                      </select>
                    </div>
                  ) : (
                    <DayTimeFields
                      dayNo={newItemDayNo}
                      timeOfDay={newItemTimeOfDay}
                      onDayNoChange={setNewItemDayNo}
                      onTimeOfDayChange={setNewItemTimeOfDay}
                    />
                  )}
                </div>

                {newItemKind === 'NORMAL' ? (
                  <div className="space-y-3">
                    <div className="flex items-center justify-between gap-3">
                      <div className="flex items-center gap-2">
                        <p className="text-[11px] font-semibold uppercase tracking-wide text-neutral-400">
                          Activity templates tại điểm đến
                        </p>
                        {newItemDestinationId && (
                          <StatusPill
                            status={destinations.find((d) => d.id === newItemDestinationId)?.status || 'ACTIVE'}
                            label={destinations.find((d) => d.id === newItemDestinationId)?.status === 'INACTIVE' ? 'DESTINATION INACTIVE' : 'DESTINATION ACTIVE'}
                          />
                        )}
                      </div>
                      <Button type="button" size="sm" icon={<Plus size={14} />} disabled={!newItemDestinationId} onClick={addActivityDraft}>
                        Activity
                      </Button>
                    </div>

                    {newItemDestinationId && visibleActivities.length === 0 && visibleActivityDrafts.length === 0 ? (
                      <div className="flex items-start gap-2 rounded-xl border border-amber-200 bg-amber-50 px-4 py-3">
                        <p className="text-xs text-amber-700">
                          Điểm đến này chưa có activity template. Hãy thêm activity trước.
                        </p>
                      </div>
                    ) : null}

                    {/* Activity cards */}
                    {visibleActivities.map((activity) => {
                      const activityItems = itemsForActivity(activity)
                      const drafts = itineraryDrafts[activity.id] ?? []
                      const isActivityInactive = activity.status === 'INACTIVE'
                      return (
                        <div key={activity.id} className="rounded-xl border border-neutral-200 bg-white p-4 shadow-sm">
                          <div className="mb-3 flex items-start justify-between gap-3">
                            <div className="flex min-w-0 items-start gap-2">
                              <div className="flex h-7 w-7 shrink-0 items-center justify-center rounded-lg bg-blue-50 text-blue-500">
                                <Layers size={14} />
                              </div>
                              <div className="min-w-0">
                                <div className="flex flex-wrap items-center gap-2">
                                  <p className="text-sm font-semibold text-neutral-900">{activity.name}</p>
                                  <StatusPill
                                    status={activity.status || 'ACTIVE'}
                                    label={activity.status === 'INACTIVE' ? 'INACTIVE' : 'ACTIVE'}
                                  />
                                  {activity.clientKey ? (
                                    <span className="rounded-full bg-emerald-50 px-2 py-0.5 text-[11px] font-semibold text-emerald-600">
                                      Mới trong bản nháp
                                    </span>
                                  ) : null}
                                </div>
                                {activity.detail ? <p className="mt-0.5 text-xs text-neutral-500">{activity.detail}</p> : null}
                                {isActivityInactive && (
                                  <p className="mt-1 text-xs font-semibold text-red-500">
                                    Hoạt động đang ở trạng thái INACTIVE — không thể tạo điểm dừng.
                                  </p>
                                )}
                              </div>
                            </div>
                            <Button
                              type="button"
                              size="sm"
                              variant="ghost"
                              icon={<Plus size={14} />}
                              disabled={isActivityInactive}
                              onClick={() => addItineraryDraft(activity.id)}
                            >
                              Item
                            </Button>
                          </div>
                          <div className="grid gap-2 border-l border-neutral-200 pl-3">
                            {activityItems.length === 0 && drafts.length === 0 ? (
                              <p className="text-xs text-neutral-400">Chưa có itinerary item cho activity này.</p>
                            ) : null}
                            {activityItems.map((item) => (
                              <div key={item.id} className="flex items-start justify-between gap-3 rounded-lg bg-neutral-50 px-3 py-2">
                                <ItineraryItemEditor
                                  item={item}
                                  readOnly={readOnly}
                                  isNew={isNew}
                                  saving={savingItemId === item.id}
                                  onSave={onSaveItineraryItem}
                                  onLocalChange={updateLocalItineraryItem}
                                />
                                {!readOnly ? (
                                  <button
                                    type="button"
                                    className="flex size-8 shrink-0 items-center justify-center rounded-full text-neutral-400 transition-colors hover:bg-red-50 hover:text-red-500"
                                    onClick={() =>
                                      isNew
                                        ? setItineraryItems((items) => items.filter((it) => it.id !== item.id))
                                        : setRemovingItemId(item.id)
                                    }
                                    aria-label="Xoá itinerary item"
                                  >
                                    <Trash2 size={14} />
                                  </button>
                                ) : null}
                              </div>
                            ))}
                            {drafts.map((draft) => (
                              <div key={draft.id} className="grid gap-2 rounded-lg border border-dashed border-neutral-300 bg-white p-3">
                                <input
                                  className={inputClasses}
                                  value={draft.title ?? ''}
                                  onChange={(event) => updateItineraryDraft(activity.id, draft.id, { title: event.target.value })}
                                  placeholder="Tên itinerary item"
                                />
                                <DayTimeFields
                                  dayNo={draft.dayNo ?? 1}
                                  timeOfDay={draft.timeOfDay ?? defaultTimeForKind('NORMAL')}
                                  onDayNoChange={(value) => updateItineraryDraft(activity.id, draft.id, { dayNo: value })}
                                  onTimeOfDayChange={(value) => updateItineraryDraft(activity.id, draft.id, { timeOfDay: value })}
                                />
                                <textarea
                                  className={inputClasses}
                                  rows={2}
                                  value={draft.description ?? ''}
                                  onChange={(event) => updateItineraryDraft(activity.id, draft.id, { description: event.target.value })}
                                  placeholder="Mô tả riêng cho bước lịch trình này..."
                                />
                                <div className="flex justify-end gap-2">
                                  <Button type="button" size="sm" icon={<Plus size={14} />} onClick={() => onAddItineraryItem(activity, draft.id)}>
                                    Thêm
                                  </Button>
                                  <button
                                    type="button"
                                    className="flex size-10 items-center justify-center rounded-full text-neutral-400 transition-colors hover:bg-red-50 hover:text-red-500"
                                    onClick={() => removeItineraryDraft(activity.id, draft.id)}
                                    aria-label="Huỷ itinerary item"
                                  >
                                    <Trash2 size={14} />
                                  </button>
                                </div>
                              </div>
                            ))}
                          </div>
                        </div>
                      )
                    })}
                    {visibleActivityDrafts.map((draft) => (
                      <div key={draft.id} className="rounded-xl border border-dashed border-neutral-300 bg-neutral-50 p-4">
                        <div className="grid gap-2 sm:grid-cols-[1fr_auto_auto]">
                          <input
                            className={inputClasses}
                            value={draft.name}
                            aria-invalid={Boolean(itineraryError)}
                            onChange={(event) => updateActivityDraft(draft.id, { name: event.target.value })}
                            placeholder="Tên activity"
                          />
                          <Button type="button" size="sm" icon={<Plus size={14} />} onClick={() => onCreateActivityTemplate(draft.id)}>
                            Thêm
                          </Button>
                          <button
                            type="button"
                            className="flex size-10 items-center justify-center rounded-full text-neutral-400 transition-colors hover:bg-red-50 hover:text-red-500"
                            onClick={() => removeActivityDraft(draft.id)}
                            aria-label="Huỷ activity"
                          >
                            <Trash2 size={14} />
                          </button>
                        </div>
                        <textarea
                          className={`${inputClasses} mt-2`}
                          rows={2}
                          value={draft.detail}
                          onChange={(event) => updateActivityDraft(draft.id, { detail: event.target.value })}
                          placeholder="Mô tả activity dùng lại cho các package khác..."
                        />
                      </div>
                    ))}

                    <div className="flex flex-col gap-2 border-t border-neutral-100 pt-4 sm:flex-row sm:items-center sm:justify-between">
                      <p className="text-xs text-neutral-400">
                        Thêm điểm đến vào lịch trình bên dưới, rồi chọn điểm đến khác để tiếp tục.
                      </p>
                      <Button
                        type="button"
                        icon={<Plus size={14} />}
                        disabled={!newItemDestinationId || visibleActivities.length === 0 || committingDestination}
                        onClick={onCommitDestinationToItinerary}
                      >
                        {committingDestination ? 'Đang thêm...' : 'Thêm vào lịch trình'}
                      </Button>
                    </div>
                  </div>
                ) : (
                  <div className="space-y-3">
                    <div className="flex items-start gap-2 rounded-xl border border-sky-100 bg-sky-50 px-4 py-3">
                      <p className="text-xs text-sky-700">
                        Điểm đón/trả là mốc chung của gói (chỉ cần giờ). Hoạt động đón/trả thật sẽ tự gắn theo địa chỉ từng trường khi tạo booking.
                      </p>
                    </div>
                    <div className="flex justify-end">
                      <Button type="button" icon={<Plus size={14} />} onClick={() => onAddItineraryItem()}>
                        Thêm điểm đón/trả
                      </Button>
                    </div>
                  </div>
                )}
              </div>
              {itineraryError ? (
                <p className="mt-3 text-xs font-medium text-red-500">{itineraryError}</p>
              ) : null}
            </div>
          ) : null}

          {/* ── Timeline ── */}
          <div className="overflow-hidden rounded-2xl border border-neutral-200 bg-white shadow-sm">
            <div className="border-b border-neutral-100 px-5 py-4">
              <SectionTitle icon={Calendar}>Lịch trình</SectionTitle>
              {!readOnly && !isNew ? (
                <p className="mt-1 text-xs text-neutral-400">
                  Nhấn <strong className="font-semibold">Sửa</strong> trên từng item để chỉnh sửa inline.
                </p>
              ) : null}
            </div>
            {visibleItineraryItems.length > 0 ? (
              <div className="divide-y divide-neutral-100">
                {/* Pickup */}
                {pickupItineraryItems.map((item) => (
                  <div key={item.id} className="flex items-center gap-3 px-4 py-3">
                    <div className="flex h-7 w-7 shrink-0 items-center justify-center rounded-lg bg-emerald-50 text-sm text-emerald-600">▲</div>
                    <div className="min-w-0 flex-1">
                      <ItineraryItemEditor
                        item={item}
                        readOnly={readOnly}
                        isNew={isNew}
                        collapsible={!isNew && !readOnly}
                        saving={savingItemId === item.id}
                        onSave={onSaveItineraryItem}
                        onLocalChange={updateLocalItineraryItem}
                      />
                    </div>
                    {!readOnly ? (
                      <button
                        className="flex size-7 shrink-0 items-center justify-center rounded-full text-neutral-300 hover:bg-red-50 hover:text-red-400 transition-colors"
                        onClick={() => isNew ? setItineraryItems((items) => items.filter((it) => it.id !== item.id)) : setRemovingItemId(item.id)}
                        aria-label="Xoá"
                      >
                        <Trash2 size={13} />
                      </button>
                    ) : null}
                  </div>
                ))}

                {/* Destination -> Activity -> Item */}
                {normalItineraryTree.map((dest) => (
                  <div key={dest.destinationName}>
                    <p className="bg-neutral-50 px-4 py-1.5 text-[11px] font-semibold uppercase tracking-wider text-neutral-400">
                      {dest.destinationName}
                    </p>
                    {dest.activities.map((activity) => {
                      const drafts = itineraryDrafts[activity.id] ?? []
                      return (
                        <div key={activity.id} className="border-t border-neutral-100">
                          {/* Activity header */}
                          <div className="flex items-center gap-2 px-4 py-2">
                            <div className="flex h-6 w-6 shrink-0 items-center justify-center rounded-md bg-blue-50 text-blue-500">
                              <Layers size={12} />
                            </div>
                            <p className="flex-1 text-xs font-semibold text-neutral-700">{activity.name}</p>
                            {!readOnly ? (
                              <button
                                type="button"
                                className="flex items-center gap-1 rounded-lg px-2 py-1 text-xs text-neutral-400 hover:bg-neutral-100 hover:text-neutral-600 transition-colors"
                                onClick={() => addItineraryDraft(activity.id)}
                              >
                                <Plus size={11} /> Item
                              </button>
                            ) : null}
                          </div>

                          {/* Items */}
                          <div className="space-y-px border-l-2 border-neutral-100 ml-6 mr-4 mb-2">
                            {activity.items.length === 0 && drafts.length === 0 ? (
                              <p className="px-3 py-2 text-xs text-neutral-400">Chưa có itinerary item.</p>
                            ) : null}

                            {activity.items.map((item) => (
                              <div key={item.id} className="flex items-center gap-2 rounded-lg px-3 py-2 hover:bg-neutral-50 transition-colors">
                                <div className="min-w-0 flex-1">
                                  <ItineraryItemEditor
                                    item={item}
                                    readOnly={readOnly}
                                    isNew={isNew}
                                    collapsible={!isNew && !readOnly}
                                    saving={savingItemId === item.id}
                                    onSave={onSaveItineraryItem}
                                    onLocalChange={updateLocalItineraryItem}
                                  />
                                </div>
                                {!readOnly ? (
                                  <button
                                    type="button"
                                    className="flex size-7 shrink-0 items-center justify-center rounded-full text-neutral-300 transition-colors hover:bg-red-50 hover:text-red-400"
                                    onClick={() => isNew ? setItineraryItems((items) => items.filter((it) => it.id !== item.id)) : setRemovingItemId(item.id)}
                                    aria-label="Xoá"
                                  >
                                    <Trash2 size={13} />
                                  </button>
                                ) : null}
                              </div>
                            ))}

                            {drafts.map((draft) => {
                              const activityPseudo = {
                                id: activity.id,
                                clientKey: activity.clientKey ?? null,
                                name: activity.name,
                                destinationName: dest.destinationName,
                              }
                              return (
                                <div key={draft.id} className="grid gap-2 rounded-lg border border-dashed border-neutral-300 bg-white p-3 mx-1 my-1">
                                  <input
                                    className={inputClasses}
                                    value={draft.title ?? ''}
                                    onChange={(event) => updateItineraryDraft(activity.id, draft.id, { title: event.target.value })}
                                    placeholder="Tên itinerary item"
                                  />
                                  <DayTimeFields
                                    dayNo={draft.dayNo ?? 1}
                                    timeOfDay={draft.timeOfDay ?? defaultTimeForKind('NORMAL')}
                                    onDayNoChange={(value) => updateItineraryDraft(activity.id, draft.id, { dayNo: value })}
                                    onTimeOfDayChange={(value) => updateItineraryDraft(activity.id, draft.id, { timeOfDay: value })}
                                  />
                                  <textarea
                                    className={inputClasses}
                                    rows={2}
                                    value={draft.description ?? ''}
                                    onChange={(event) => updateItineraryDraft(activity.id, draft.id, { description: event.target.value })}
                                    placeholder="Mô tả..."
                                  />
                                  <div className="flex justify-end gap-2">
                                    <Button type="button" size="sm" icon={<Plus size={14} />} onClick={() => onAddItineraryItem(activityPseudo, draft.id)}>
                                      Thêm
                                    </Button>
                                    <button
                                      type="button"
                                      className="flex size-8 items-center justify-center rounded-full text-neutral-400 hover:bg-red-50 hover:text-red-500 transition-colors"
                                      onClick={() => removeItineraryDraft(activity.id, draft.id)}
                                      aria-label="Huỷ"
                                    >
                                      <Trash2 size={13} />
                                    </button>
                                  </div>
                                </div>
                              )
                            })}
                          </div>
                        </div>
                      )
                    })}
                  </div>
                ))}

                {/* Dropoff */}
                {dropoffItineraryItems.map((item) => (
                  <div key={item.id} className="flex items-center gap-3 px-4 py-3">
                    <div className="flex h-7 w-7 shrink-0 items-center justify-center rounded-lg bg-red-50 text-sm text-red-500">▼</div>
                    <div className="min-w-0 flex-1">
                      <ItineraryItemEditor
                        item={item}
                        readOnly={readOnly}
                        isNew={isNew}
                        collapsible={!isNew && !readOnly}
                        saving={savingItemId === item.id}
                        onSave={onSaveItineraryItem}
                        onLocalChange={updateLocalItineraryItem}
                      />
                    </div>
                    {!readOnly ? (
                      <button
                        className="flex size-7 shrink-0 items-center justify-center rounded-full text-neutral-300 hover:bg-red-50 hover:text-red-400 transition-colors"
                        onClick={() =>
                          isNew
                            ? setItineraryItems((items) => items.filter((it) => it.id !== item.id))
                            : setRemovingItemId(item.id)
                        }
                        aria-label="Xoá"
                      >
                        <Trash2 size={13} />
                      </button>
                    ) : null}
                  </div>
                ))}
              </div>
            ) : (
              <div className="flex flex-col items-center gap-3 py-12 text-center">
                <div className="flex h-14 w-14 items-center justify-center rounded-2xl bg-neutral-100">
                  <Calendar size={26} className="text-neutral-400" />
                </div>
                <div>
                  <p className="text-sm font-medium text-neutral-700">Chưa có điểm dừng nào</p>
                  <p className="mt-1 text-xs text-neutral-400">Thiết kế điểm dừng phía trên rồi bấm &quot;Thêm vào lịch trình&quot;.</p>
                </div>
              </div>
            )}
          </div>

          {/* ── Save button (new package) ── */}
          {isNew ? (
            <div className="flex items-center justify-end gap-2">
              <Button type="button" variant="ghost" onClick={() => navigate('/management/tour-packages')}>
                Huỷ
              </Button>
              <Button
                type="button"
                disabled={saving}
                onClick={handleSubmit(onSubmit, () => {
                  setActiveTab(TAB_INFO)
                  toast.error('Vui lòng điền thông tin bắt buộc ở tab Thông tin chung.')
                })}
              >
                {saving ? 'Đang tạo…' : 'Tạo gói tour (bản nháp)'}
              </Button>
            </div>
          ) : null}
        </div>
      ) : null}

      {activeTab === TAB_TAGS ? (
        <div className="max-w-2xl rounded-2xl border border-neutral-200 bg-white p-5 shadow-sm">
          <SectionTitle icon={Tag}>Thẻ chủ đề</SectionTitle>
          <p className="-mt-2 mb-5 text-xs text-neutral-400">
            Gắn/gỡ thẻ có hiệu lực ngay — dùng cho bộ lọc &quot;chủ đề&quot; trên trang công khai.
          </p>
          {allTags.length > 0 ? (
            <div className="flex flex-wrap gap-2">
              {allTags.map((tag) => {
                const attached = attachedTagNames.has(tag.name)
                return (
                  <button
                    key={tag.id}
                    type="button"
                    disabled={readOnly}
                    onClick={() => onToggleTag(tag)}
                    className={`inline-flex items-center gap-1.5 rounded-full border px-3.5 py-1.5 text-xs font-medium transition-all disabled:opacity-50 ${
                      attached
                        ? 'border-neutral-950 bg-neutral-950 text-white shadow-sm'
                        : 'border-neutral-200 bg-white text-neutral-600 hover:border-neutral-400 hover:bg-neutral-50'
                    }`}
                  >
                    {attached && <Star size={11} className="shrink-0" />}
                    {tag.name}
                  </button>
                )
              })}
            </div>
          ) : (
            <div className="flex flex-col items-center gap-3 py-8 text-center">
              <div className="flex h-12 w-12 items-center justify-center rounded-xl bg-neutral-100">
                <Tag size={22} className="text-neutral-400" />
              </div>
              <p className="text-sm text-neutral-500">
                Chưa có thẻ nào trong hệ thống.
              </p>
              <p className="text-xs text-neutral-400">Thẻ được seed thủ công — xem KTBMS-TOURPACKAGE-EDS-000 §Scope.</p>
            </div>
          )}
        </div>
      ) : null}


      <ConfirmDialog
        open={confirm !== null}
        title={confirm?.title}
        description={confirm?.description}
        confirmText={confirm?.confirmText}
        cancelText="Huỷ"
        onClose={() => setConfirm(null)}
        onConfirm={() => {
          const action = confirm.action
          setConfirm(null)
          runLifecycle(action)
        }}
      />

      <ConfirmDialog
        open={removingItemId !== null}
        title="Xoá điểm dừng?"
        description="Điểm dừng sẽ bị xoá khỏi lịch trình gói tour."
        confirmText="Xoá"
        cancelText="Huỷ"
        onClose={() => setRemovingItemId(null)}
        onConfirm={onRemoveItineraryItem}
      />
    </>
  )
}

export default TourPackageDetailPage
