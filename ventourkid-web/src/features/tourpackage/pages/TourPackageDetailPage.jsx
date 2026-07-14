import { useCallback, useEffect, useMemo, useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { ArrowDown, ArrowUp, ImagePlus, Plus, Star, Trash2 } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import ConfirmDialog from '../../../shared/components/ConfirmDialog'
import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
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

function Field({ label, error, children }) {
  return (
    <label className="block">
      <span className="mb-1.5 block text-xs font-medium text-neutral-500">{label}</span>
      {children}
      {error ? <span className="mt-1 block text-xs text-red-500">{error.message}</span> : null}
    </label>
  )
}

const inputClasses =
  'w-full rounded-xl border border-neutral-200 px-4 py-2.5 text-sm outline-none focus:border-neutral-400 disabled:bg-neutral-50 disabled:text-neutral-400'

const MAX_PENDING_IMAGES = 10

// PICKUP always first, DROPOFF always last, NORMAL in the middle by time
// (mirrors TourPackageServiceImpl.findItineraryItems).
const KIND_RANK = { PICKUP: 0, NORMAL: 1, DROPOFF: 2 }
function sortItinerary(items) {
  return [...items].sort((a, b) => {
    const rank = (KIND_RANK[a.kind] ?? 1) - (KIND_RANK[b.kind] ?? 1)
    if (rank !== 0) return rank
    const order = (a.sortOrder ?? 0) - (b.sortOrder ?? 0)
    return order !== 0 ? order : new Date(a.startTime) - new Date(b.startTime)
  })
}
const anchorLabel = (kind) =>
  kind === 'PICKUP' ? 'Đón học sinh tại trường' : 'Trả học sinh tại trường'

// KTBMS-TOURPACKAGE-EDS-002 §4.2 — 3-tab detail. Action buttons follow the
// ADR-09 state machine (ARCHIVED is terminal → read-only, no actions).
// Publish shows a soft warning (never a hard block) when duration/price are
// missing — ADR-09 forbids inventing publish preconditions.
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
  const [newItemDestinationId, setNewItemDestinationId] = useState('')
  const [newActivityName, setNewActivityName] = useState('')
  const [newActivityDetail, setNewActivityDetail] = useState('')
  const [newItemStartTime, setNewItemStartTime] = useState('')
  const [newItemKind, setNewItemKind] = useState('NORMAL')
  const [itineraryError, setItineraryError] = useState(null)
  const [removingItemId, setRemovingItemId] = useState(null)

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
    if (activeTab !== TAB_ITINERARY || newItemKind !== 'NORMAL' || !newItemDestinationId) {
      if (!isNew) setActivities([])
      return
    }
    listActivities({ status: 'ACTIVE', destinationId: newItemDestinationId })
      .then((loadedActivities) => {
        setActivities((current) => {
          if (!isNew) return loadedActivities
          const inlineActivities = current.filter((activity) => activity.clientKey)
          return [
            ...loadedActivities,
            ...inlineActivities,
          ]
        })
      })
      .catch((error) => {
        if (!isNew) setActivities([])
        toast.error(error?.message || 'Không tải được hoạt động của điểm đến.')
      })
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
        const inlineActivityKeys = new Set(
          itineraryItems
            .filter((item) => item.kind === 'NORMAL' && item.activityClientKey)
            .map((item) => item.activityClientKey),
        )
        // Itinerary is captured inline and submitted together (like the booking proposal flow).
        const payload = {
          ...toTourPackagePayload(values),
          activities: activities
            .filter((activity) => activity.clientKey && inlineActivityKeys.has(activity.clientKey))
            .map((activity) => ({
              clientKey: activity.clientKey,
              name: activity.name,
              detail: activity.detail ?? null,
              destinationId: activity.destinationId,
            })),
          itinerary: sortItinerary(itineraryItems).map((it) => ({
            kind: it.kind,
            startTime: it.startTime,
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

  const updateItineraryDraft = (activityId, patch) => {
    setItineraryDrafts((drafts) => ({
      ...drafts,
      [activityId]: {
        title: '',
        description: '',
        startTime: '',
        ...(drafts[activityId] ?? {}),
        ...patch,
      },
    }))
  }

  const clearItineraryDraft = (activityId) => {
    setItineraryDrafts((drafts) => ({
      ...drafts,
      [activityId]: { title: '', description: '', startTime: '' },
    }))
  }

  const onCreateActivityTemplate = async () => {
    setItineraryError(null)
    if (!newItemDestinationId) {
      setItineraryError('Vui lòng chọn điểm đến.')
      return
    }
    if (!newActivityName.trim()) {
      setItineraryError('Vui lòng nhập tên activity.')
      return
    }
    if (isNew) {
      const destination = destinations.find((item) => item.id === newItemDestinationId)
      const clientKey = `tmp-act-${crypto.randomUUID()}`
      setActivities((items) => [
        ...items,
        {
          id: clientKey,
          clientKey,
          name: newActivityName.trim(),
          detail: newActivityDetail.trim() || null,
          destinationId: newItemDestinationId,
          destinationName: destination?.name ?? null,
        },
      ])
      setNewActivityName('')
      setNewActivityDetail('')
      toast.success('Đã thêm activity vào bản nháp.')
      return
    }
    try {
      const created = await createActivity({
        name: newActivityName.trim(),
        detail: newActivityDetail.trim() || null,
        destinationId: newItemDestinationId,
      })
      setActivities((items) => [...items, created])
      setNewActivityName('')
      setNewActivityDetail('')
      toast.success('Đã thêm activity vào điểm đến.')
    } catch (error) {
      setItineraryError(error?.message || 'Tạo activity không thành công.')
    }
  }

  const onAddItineraryItem = async (activity = null) => {
    setItineraryError(null)
    const draft = activity ? (itineraryDrafts[activity.id] ?? {}) : {}
    const startTime = activity ? draft.startTime : newItemStartTime
    const title = activity ? draft.title : ''
    const description = activity ? draft.description : ''
    if (newItemKind === 'NORMAL' && !activity) {
      setItineraryError('Vui lòng chọn activity để thêm itinerary item.')
      return
    }
    if (!startTime) {
      setItineraryError('Vui lòng chọn thời điểm.')
      return
    }
    if (activity && !title?.trim()) {
      setItineraryError('Vui lòng nhập tên itinerary item.')
      return
    }
    // At most one PICKUP and one DROPOFF per package (matches the backend guard).
    if (newItemKind !== 'NORMAL' && itineraryItems.some((it) => it.kind === newItemKind)) {
      setItineraryError('Gói tour đã có điểm đón/trả loại này.')
      return
    }
    const startIso = new Date(startTime).toISOString()

    // Create mode: accumulate locally and submit the whole itinerary with the package.
    if (isNew) {
      setItineraryItems((items) => [
        ...items,
        {
          id: `tmp-${crypto.randomUUID()}`,
          kind: newItemKind,
          startTime: startIso,
          title: activity ? title.trim() : null,
          description: description?.trim() || null,
          sortOrder: items.length,
          activityId: activity?.clientKey ? null : activity?.id ?? null,
          activityClientKey: activity?.clientKey ?? null,
          activityName: activity ? activity.name : anchorLabel(newItemKind),
          destinationName: activity ? activity.destinationName : null,
        },
      ])
      setNewItemStartTime('')
      if (activity) clearItineraryDraft(activity.id)
      return
    }

    // Edit mode: persist immediately against the existing package.
    try {
      await addItineraryItem(id, {
        startTime: startIso,
        kind: newItemKind,
        // Anchor slots (PICKUP/DROPOFF) are generic — no activity; the real
        // school activity is resolved by kind when a booking is created.
        activityId: activity?.id ?? null,
        title: activity ? title.trim() : null,
        description: description?.trim() || null,
        sortOrder: itineraryItems.length,
      })
      const items = await listItineraryItems(id)
      setItineraryItems(items)
      setNewItemStartTime('')
      if (activity) clearItineraryDraft(activity.id)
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

  if (loading) return null

  const status = tourPackage?.status
  const readOnly = !canManage || status === 'ARCHIVED'
  const visibleActivities = newItemDestinationId
    ? activities.filter((activity) => activity.destinationId === newItemDestinationId)
    : []
  const packageImages = tourPackage?.images ?? []
  // Itinerary is now part of creation; tags stay edit-only (attach after the package exists).
  const tabs = isNew ? [TAB_INFO, TAB_ITINERARY] : [TAB_INFO, TAB_ITINERARY, TAB_TAGS]

  // Action buttons per state (KTBMS-TOURPACKAGE-EDS-002 §4.2 state table).
  const lifecycleActions = []
  if (canManage && !isNew) {
    if (status === 'DRAFT') {
      lifecycleActions.push({ label: 'Publish', onClick: requestPublish, variant: 'dark' })
      lifecycleActions.push({
        label: 'Huỷ bản nháp',
        variant: 'outline',
        onClick: () => setConfirm({
          action: 'archive',
          title: 'Huỷ bản nháp (lưu trữ)?',
          description: 'Gói tour sẽ chuyển sang trạng thái lưu trữ vĩnh viễn — không thể khôi phục.',
          confirmText: 'Lưu trữ',
        }),
      })
    }
    if (status === 'PUBLISHED') {
      lifecycleActions.push({
        label: 'Ngừng cung cấp',
        variant: 'outline',
        onClick: () => setConfirm({
          action: 'deactivate',
          title: 'Ngừng cung cấp gói tour?',
          description: 'Gói tour sẽ bị ẩn khỏi danh sách công khai. Có thể kích hoạt lại sau.',
          confirmText: 'Ngừng cung cấp',
        }),
      })
      lifecycleActions.push({
        label: 'Lưu trữ',
        variant: 'outline',
        onClick: () => setConfirm({
          action: 'archive',
          title: 'Lưu trữ gói tour?',
          description: 'Trạng thái lưu trữ là vĩnh viễn — không thể khôi phục.',
          confirmText: 'Lưu trữ',
        }),
      })
    }
    if (status === 'DEACTIVATED') {
      lifecycleActions.push({
        label: 'Kích hoạt lại',
        variant: 'dark',
        onClick: () => setConfirm({
          action: 'reactivate',
          title: 'Kích hoạt lại gói tour?',
          description: 'Gói tour sẽ hiển thị công khai trở lại.',
          confirmText: 'Kích hoạt lại',
        }),
      })
      lifecycleActions.push({
        label: 'Lưu trữ',
        variant: 'outline',
        onClick: () => setConfirm({
          action: 'archive',
          title: 'Lưu trữ gói tour?',
          description: 'Trạng thái lưu trữ là vĩnh viễn — không thể khôi phục.',
          confirmText: 'Lưu trữ',
        }),
      })
    }
    // ARCHIVED: terminal — deliberately no actions.
  }

  return (
    <>
      <PageHeader
        eyebrow="Quản lý danh mục"
        title={isNew ? 'Thêm gói tour' : tourPackage?.name || 'Gói tour'}
        description={isNew ? 'Tạo mới gói tour ở trạng thái bản nháp.' : undefined}
        actions={
          !isNew && tourPackage ? (
            <div className="flex items-center gap-2">
              <StatusPill status={status} label={TOUR_PACKAGE_STATUS_LABELS[status]} />
              {lifecycleActions.map((action) => (
                <Button key={action.label} variant={action.variant} size="sm" onClick={action.onClick}>
                  {action.label}
                </Button>
              ))}
            </div>
          ) : undefined
        }
      />

      {tabs.length > 1 ? (
        <div className="mb-5">
          <Tabs tabs={tabs} active={activeTab} onChange={setActiveTab} />
        </div>
      ) : null}

      {activeTab === TAB_INFO ? (
        <Card className="max-w-2xl">
          <p className="text-sm font-semibold text-neutral-900">Thông tin gói tour</p>
          <form className="mt-4 grid gap-4" onSubmit={handleSubmit(onSubmit)}>
            <Field label="Tên gói tour" error={errors.name}>
              <input className={inputClasses} disabled={readOnly} {...register('name')} />
            </Field>
            <Field label="Khối lớp" error={errors.targetGrade}>
              <input className={inputClasses} placeholder="VD: Khối 4 - 5" disabled={readOnly} {...register('targetGrade')} />
            </Field>
            <Field label="Mô tả" error={errors.description}>
              <textarea className={inputClasses} rows={4} disabled={readOnly} {...register('description')} />
            </Field>
            <div className="grid gap-4 sm:grid-cols-2">
              <Field label="Thời lượng (ngày)" error={errors.durationDays}>
                <input type="number" className={inputClasses} disabled={readOnly} {...register('durationDays')} />
              </Field>
              <Field label="Giá cơ bản / học sinh (VNĐ)" error={errors.basePrice}>
                <input type="number" className={inputClasses} disabled={readOnly} {...register('basePrice')} />
              </Field>
            </div>
            <div className="grid gap-4 sm:grid-cols-2">
              <Field label="Sức chứa tối thiểu" error={errors.minCapacity}>
                <input type="number" className={inputClasses} disabled={readOnly} {...register('minCapacity')} />
              </Field>
              <Field label="Sức chứa tối đa" error={errors.maxCapacity}>
                <input type="number" className={inputClasses} disabled={readOnly} {...register('maxCapacity')} />
              </Field>
            </div>
            <div className="rounded-xl border border-neutral-200 p-4">
              <div className="flex flex-wrap items-center justify-between gap-3">
                <div>
                  <p className="text-sm font-semibold text-neutral-900">Ảnh gói tour</p>
                  <p className="mt-1 text-xs text-neutral-400">
                    Chọn nhiều ảnh JPEG, PNG hoặc WebP; ảnh bìa sẽ hiển thị trên trang công khai.
                  </p>
                </div>
                {!readOnly ? (
                  <label className="inline-flex cursor-pointer items-center gap-2 rounded-lg border border-neutral-200 px-3 py-2 text-xs font-medium text-neutral-700 transition-colors hover:border-neutral-400">
                    <ImagePlus size={14} />
                    Chọn ảnh
                    <input
                      type="file"
                      accept="image/jpeg,image/png,image/webp"
                      multiple
                      className="sr-only"
                      onChange={onSelectImages}
                    />
                  </label>
                ) : null}
              </div>

              {!isNew && packageImages.length > 0 ? (
                <div className="mt-4 grid gap-3 sm:grid-cols-2">
                  {packageImages.map((image, index) => (
                    <div key={image.id} className="overflow-hidden rounded-lg border border-neutral-200">
                      <img src={image.url} alt={image.caption || tourPackage?.name || 'Ảnh gói tour'} className="h-32 w-full object-cover" />
                      <div className="flex items-center justify-between gap-2 px-3 py-2">
                        <div>
                          <p className="text-xs font-medium text-neutral-700">{image.isCover ? 'Ảnh bìa' : `Ảnh ${index + 1}`}</p>
                          {image.caption ? <p className="text-xs text-neutral-400">{image.caption}</p> : null}
                        </div>
                        {!readOnly ? (
                          <div className="flex items-center gap-1">
                            <button type="button" className="rounded-full p-1.5 text-neutral-400 hover:bg-neutral-100" disabled={index === 0} onClick={() => onMoveImage(image.id, -1)} aria-label="Đưa ảnh lên trước">
                              <ArrowUp size={14} />
                            </button>
                            <button type="button" className="rounded-full p-1.5 text-neutral-400 hover:bg-neutral-100" disabled={index === packageImages.length - 1} onClick={() => onMoveImage(image.id, 1)} aria-label="Đưa ảnh xuống sau">
                              <ArrowDown size={14} />
                            </button>
                            <button type="button" className={`rounded-full p-1.5 ${image.isCover ? 'bg-amber-50 text-amber-500' : 'text-neutral-400 hover:bg-neutral-100'}`} onClick={() => onSetCoverImage(image.id)} aria-label="Đặt ảnh bìa">
                              <Star size={14} />
                            </button>
                            <button type="button" className="rounded-full p-1.5 text-neutral-400 hover:bg-red-50 hover:text-red-500" onClick={() => onDeleteImage(image.id)} aria-label="Xoá ảnh">
                              <Trash2 size={14} />
                            </button>
                          </div>
                        ) : null}
                      </div>
                    </div>
                  ))}
                </div>
              ) : null}

              {pendingImages.length > 0 ? (
                <div className="mt-4">
                  <p className="mb-2 text-xs font-medium text-neutral-500">
                    {isNew ? 'Ảnh sẽ upload khi tạo gói tour' : 'Ảnh chờ upload'}
                  </p>
                  <div className="grid gap-3 sm:grid-cols-2">
                    {pendingImages.map((image, index) => (
                      <div key={image.id} className="overflow-hidden rounded-lg border border-neutral-200">
                        <img src={image.previewUrl} alt={image.file.name} className="h-32 w-full object-cover" />
                        <div className="space-y-2 p-3">
                          <input
                            className="w-full rounded-lg border border-neutral-200 px-3 py-2 text-xs outline-none focus:border-neutral-400"
                            value={image.caption}
                            onChange={(event) => onPendingCaptionChange(image.id, event.target.value)}
                            placeholder="Chú thích ảnh"
                          />
                          <div className="flex items-center justify-between">
                            <button
                              type="button"
                              className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-xs font-medium ${
                                pendingCoverIndex === index
                                  ? 'bg-amber-50 text-amber-600'
                                  : 'bg-neutral-100 text-neutral-500'
                              }`}
                              onClick={() => setPendingCoverIndex(index)}
                            >
                              <Star size={12} />
                              {pendingCoverIndex === index ? 'Ảnh bìa' : 'Đặt bìa'}
                            </button>
                            <button type="button" className="text-xs font-medium text-red-500" onClick={() => onRemovePendingImage(image.id)}>
                              Xoá
                            </button>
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
                <p className="mt-4 text-sm text-neutral-500">Chưa có ảnh nào cho gói tour.</p>
              ) : null}
            </div>
            <div className="mt-1 flex gap-2">
              {!readOnly ? (
                <Button type="submit" disabled={saving}>
                  {isNew ? 'Lưu bản nháp' : 'Lưu thay đổi'}
                </Button>
              ) : null}
              <Button type="button" variant="ghost" onClick={() => navigate('/management/tour-packages')}>
                {readOnly ? 'Quay lại' : 'Huỷ'}
              </Button>
            </div>
          </form>
        </Card>
      ) : null}

      {activeTab === TAB_ITINERARY ? (
        <div className="grid max-w-3xl gap-4">
          {!readOnly ? (
            <Card>
              <p className="text-sm font-semibold text-neutral-900">Thêm điểm dừng</p>
              <div className="mt-3 grid gap-3">
                <div className="grid gap-3 sm:grid-cols-[minmax(190px,230px)_1fr]">
                  <select
                    className={inputClasses}
                    value={newItemKind}
                    onChange={(event) => {
                      setNewItemKind(event.target.value)
                      if (event.target.value !== 'NORMAL') {
                        setNewItemDestinationId('')
                        setNewActivityName('')
                        setNewActivityDetail('')
                        setActivities((items) => (isNew ? items.filter((activity) => activity.clientKey) : []))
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
                    <select
                      className={inputClasses}
                      value={newItemDestinationId}
                      aria-invalid={Boolean(itineraryError)}
                      onChange={(event) => {
                        setNewItemDestinationId(event.target.value)
                        setActivities((items) => (isNew ? items.filter((activity) => activity.clientKey) : []))
                        setItineraryDrafts({})
                        setItineraryError(null)
                      }}
                    >
                      <option value="">— Chọn điểm đến —</option>
                      {destinations.map((destination) => (
                        <option key={destination.id} value={destination.id}>
                          {destination.name}
                        </option>
                      ))}
                    </select>
                  ) : (
                    <input
                      type="datetime-local"
                      className={inputClasses}
                      value={newItemStartTime}
                      onChange={(event) => setNewItemStartTime(event.target.value)}
                    />
                  )}
                </div>
                {newItemKind === 'NORMAL' ? (
                  <div className="grid gap-3">
                    <div className="rounded-xl border border-neutral-200 p-3">
                      <p className="mb-2 text-xs font-semibold uppercase text-neutral-400">Activity templates tại điểm đến</p>
                      <div className="grid gap-2 sm:grid-cols-[1fr_auto]">
                        <input
                          className={inputClasses}
                          value={newActivityName}
                          aria-invalid={Boolean(itineraryError)}
                          disabled={!newItemDestinationId}
                          onChange={(event) => setNewActivityName(event.target.value)}
                          placeholder={newItemDestinationId ? 'Viết tên activity rồi ấn +' : 'Chọn điểm đến trước'}
                        />
                        <Button type="button" size="sm" icon={<Plus size={14} />} disabled={!newItemDestinationId} onClick={onCreateActivityTemplate}>
                          Activity
                        </Button>
                      </div>
                      <textarea
                        className={`${inputClasses} mt-2`}
                        rows={2}
                        value={newActivityDetail}
                        disabled={!newItemDestinationId}
                        onChange={(event) => setNewActivityDetail(event.target.value)}
                        placeholder="Mô tả activity dùng lại cho các package khác..."
                      />
                    </div>

                    {newItemDestinationId && visibleActivities.length === 0 ? (
                      <p className="rounded-lg bg-amber-50 px-3 py-2 text-xs text-amber-700">
                        Điểm đến này chưa có activity template. Hãy thêm activity trước.
                      </p>
                    ) : null}

                    {visibleActivities.map((activity) => {
                      const draft = itineraryDrafts[activity.id] ?? {}
                      return (
                        <div key={activity.id} className="rounded-xl border border-neutral-200 p-3">
                          <div>
                            <p className="text-sm font-semibold text-neutral-900">{activity.name}</p>
                            {activity.detail ? <p className="mt-1 text-xs text-neutral-500">{activity.detail}</p> : null}
                          </div>
                          <div className="mt-3 grid gap-2">
                            <div className="grid gap-2 sm:grid-cols-[1fr_190px_auto]">
                              <input
                                className={inputClasses}
                                value={draft.title ?? ''}
                                onChange={(event) => updateItineraryDraft(activity.id, { title: event.target.value })}
                                placeholder="Viết tên itinerary item rồi ấn +"
                              />
                              <input
                                type="datetime-local"
                                className={inputClasses}
                                value={draft.startTime ?? ''}
                                onChange={(event) => updateItineraryDraft(activity.id, { startTime: event.target.value })}
                              />
                              <Button type="button" size="sm" icon={<Plus size={14} />} onClick={() => onAddItineraryItem(activity)}>
                                Item
                              </Button>
                            </div>
                            <textarea
                              className={inputClasses}
                              rows={2}
                              value={draft.description ?? ''}
                              onChange={(event) => updateItineraryDraft(activity.id, { description: event.target.value })}
                              placeholder="Mô tả riêng cho bước lịch trình này trong package..."
                            />
                          </div>
                        </div>
                      )
                    })}
                  </div>
                ) : (
                  <div className="grid gap-3">
                    <p className="rounded-lg bg-neutral-50 px-3 py-2 text-xs text-neutral-500">
                      Điểm đón/trả là mốc chung của gói (chỉ cần giờ). Hoạt động đón/trả thật sẽ tự gắn
                      theo địa chỉ của từng trường khi tạo booking từ gói này.
                    </p>
                    <div className="flex justify-end">
                      <Button type="button" icon={<Plus size={14} />} onClick={() => onAddItineraryItem()}>
                        Thêm điểm đón/trả
                      </Button>
                    </div>
                  </div>
                )}
              </div>
              {itineraryError ? <p className="mt-2 text-xs text-red-500">{itineraryError}</p> : null}
            </Card>
          ) : null}

          <Card padded={false}>
            {itineraryItems.length > 0 ? (
              <ul className="divide-y divide-neutral-100">
                {sortItinerary(itineraryItems).map((item) => (
                  <li key={item.id} className="flex items-center justify-between gap-3 px-5 py-3.5">
                    <div>
                      <p className="flex items-center gap-2 text-sm font-medium text-neutral-900">
                        {item.kind !== 'NORMAL' ? (
                          <span className="rounded-full bg-sky-50 px-2 py-0.5 text-[11px] font-semibold text-sky-600">
                            {item.kind === 'PICKUP' ? 'Đón' : 'Trả'}
                          </span>
                        ) : null}
                        {item.title || item.activityName}
                      </p>
                      <p className="text-xs text-neutral-400">
                        {new Date(item.startTime).toLocaleString('vi-VN')}
                        {item.kind === 'NORMAL' && item.activityName ? ` · ${item.activityName}` : ''}
                        {item.destinationName ? ` · ${item.destinationName}` : ''}
                      </p>
                      {item.description ? (
                        <p className="mt-1 text-xs text-neutral-500">{item.description}</p>
                      ) : null}
                    </div>
                    {!readOnly ? (
                      <button
                        className="flex size-8 items-center justify-center rounded-full text-neutral-400 hover:bg-red-50 hover:text-red-500"
                        onClick={() =>
                          isNew
                            ? setItineraryItems((items) => items.filter((it) => it.id !== item.id))
                            : setRemovingItemId(item.id)
                        }
                        aria-label="Xoá điểm dừng"
                      >
                        <Trash2 size={14} />
                      </button>
                    ) : null}
                  </li>
                ))}
              </ul>
            ) : (
              <p className="px-5 py-6 text-sm text-neutral-500">Chưa có điểm dừng nào trong lịch trình.</p>
            )}
          </Card>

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
        <Card className="max-w-2xl">
          <p className="text-sm font-semibold text-neutral-900">Thẻ chủ đề</p>
          <p className="mt-1 text-xs text-neutral-400">
            Gắn/gỡ thẻ có hiệu lực ngay khi bấm — dùng cho bộ lọc "chủ đề" trên trang công khai.
          </p>
          {allTags.length > 0 ? (
            <div className="mt-4 flex flex-wrap gap-2">
              {allTags.map((tag) => {
                const attached = attachedTagNames.has(tag.name)
                return (
                  <button
                    key={tag.id}
                    type="button"
                    disabled={readOnly}
                    onClick={() => onToggleTag(tag)}
                    className={`rounded-full border px-3.5 py-1.5 text-xs font-medium transition-colors disabled:opacity-50 ${
                      attached
                        ? 'border-neutral-950 bg-neutral-950 text-white'
                        : 'border-neutral-200 bg-white text-neutral-600 hover:border-neutral-400'
                    }`}
                  >
                    {tag.name}
                  </button>
                )
              })}
            </div>
          ) : (
            <p className="mt-4 text-sm text-neutral-500">
              Chưa có thẻ nào trong hệ thống (thẻ được seed thủ công — xem KTBMS-TOURPACKAGE-EDS-000 §Scope).
            </p>
          )}
        </Card>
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
