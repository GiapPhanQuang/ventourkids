import { useCallback, useEffect, useMemo, useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { Trash2 } from 'lucide-react'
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
import { listActivities } from '../../activity/api/activityApi'
import {
  addItineraryItem,
  archiveTourPackage,
  attachTag,
  createTourPackage,
  deactivateTourPackage,
  detachTag,
  getTourPackage,
  listItineraryItems,
  listTags,
  publishTourPackage,
  reactivateTourPackage,
  removeItineraryItem,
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

// PICKUP always first, DROPOFF always last, NORMAL in the middle by time
// (mirrors TourPackageServiceImpl.findItineraryItems).
const KIND_RANK = { PICKUP: 0, NORMAL: 1, DROPOFF: 2 }
function sortItinerary(items) {
  return [...items].sort((a, b) => {
    const rank = (KIND_RANK[a.kind] ?? 1) - (KIND_RANK[b.kind] ?? 1)
    return rank !== 0 ? rank : new Date(a.startTime) - new Date(b.startTime)
  })
}
const anchorLabel = (kind) =>
  kind === 'PICKUP' ? 'Đón học sinh (điểm-neo trường)' : 'Trả học sinh (điểm-neo trường)'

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
  const [activities, setActivities] = useState([])
  const [newItemStartTime, setNewItemStartTime] = useState('')
  const [newItemActivityId, setNewItemActivityId] = useState('')
  const [newItemKind, setNewItemKind] = useState('NORMAL')
  const [itineraryError, setItineraryError] = useState(null)
  const [removingItemId, setRemovingItemId] = useState(null)

  // Tags tab state
  const [allTags, setAllTags] = useState([])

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
    // The activity picker is needed in both create and edit modes.
    if (isNew) {
      listActivities({ status: 'ACTIVE' })
        .then(setActivities)
        .catch((error) => toast.error(error?.message || 'Không tải được hoạt động.'))
      return
    }
    Promise.all([listItineraryItems(id), listActivities({ status: 'ACTIVE' })])
      .then(([items, activeActivities]) => {
        setItineraryItems(items)
        setActivities(activeActivities)
      })
      .catch((error) => toast.error(error?.message || 'Không tải được lịch trình.'))
  }, [isNew, activeTab, id])

  useEffect(() => {
    if (isNew || activeTab !== TAB_TAGS) return
    listTags()
      .then(setAllTags)
      .catch((error) => toast.error(error?.message || 'Không tải được danh sách thẻ.'))
  }, [isNew, activeTab, id])

  const onSubmit = async (values) => {
    setSaving(true)
    try {
      if (isNew) {
        // Itinerary is captured inline and submitted together (like the booking proposal flow).
        const created = await createTourPackage({
          ...toTourPackagePayload(values),
          itinerary: sortItinerary(itineraryItems).map((it) => ({
            kind: it.kind,
            startTime: it.startTime,
            activityId: it.kind === 'NORMAL' ? it.activityId : null,
          })),
        })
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

  const onAddItineraryItem = async () => {
    setItineraryError(null)
    if (!newItemStartTime) {
      setItineraryError('Vui lòng chọn thời điểm.')
      return
    }
    if (newItemKind === 'NORMAL' && !newItemActivityId) {
      setItineraryError('Vui lòng chọn hoạt động.')
      return
    }
    // At most one PICKUP and one DROPOFF per package (matches the backend guard).
    if (newItemKind !== 'NORMAL' && itineraryItems.some((it) => it.kind === newItemKind)) {
      setItineraryError('Gói tour đã có điểm đón/trả loại này.')
      return
    }
    const startIso = new Date(newItemStartTime).toISOString()

    // Create mode: accumulate locally and submit the whole itinerary with the package.
    if (isNew) {
      const activity =
        newItemKind === 'NORMAL' ? activities.find((a) => a.id === newItemActivityId) : null
      setItineraryItems((items) => [
        ...items,
        {
          id: `tmp-${crypto.randomUUID()}`,
          kind: newItemKind,
          startTime: startIso,
          activityId: newItemKind === 'NORMAL' ? newItemActivityId : null,
          activityName: activity ? activity.name : anchorLabel(newItemKind),
          destinationName: activity ? activity.destinationName : null,
        },
      ])
      setNewItemStartTime('')
      setNewItemActivityId('')
      setNewItemKind('NORMAL')
      return
    }

    // Edit mode: persist immediately against the existing package.
    try {
      await addItineraryItem(id, {
        startTime: startIso,
        kind: newItemKind,
        // Anchor slots (PICKUP/DROPOFF) are generic — no activity; the real
        // school activity is resolved by kind when a booking is created.
        activityId: newItemKind === 'NORMAL' ? newItemActivityId : null,
      })
      const items = await listItineraryItems(id)
      setItineraryItems(items)
      setNewItemStartTime('')
      setNewItemActivityId('')
      setNewItemKind('NORMAL')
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
                      setItineraryError(null)
                    }}
                  >
                    <option value="NORMAL">Điểm tham quan</option>
                    <option value="PICKUP">Đón học sinh (đầu lịch trình)</option>
                    <option value="DROPOFF">Trả học sinh (cuối lịch trình)</option>
                  </select>
                  <input
                    type="datetime-local"
                    className={inputClasses}
                    value={newItemStartTime}
                    onChange={(event) => setNewItemStartTime(event.target.value)}
                  />
                </div>
                {newItemKind === 'NORMAL' ? (
                  <select
                    className={inputClasses}
                    value={newItemActivityId}
                    aria-invalid={Boolean(itineraryError)}
                    onChange={(event) => setNewItemActivityId(event.target.value)}
                  >
                    <option value="">— Chọn hoạt động (chỉ hoạt động đang cung cấp) —</option>
                    {activities.map((activity) => (
                      <option key={activity.id} value={activity.id}>
                        {activity.name} · {activity.destinationName}
                      </option>
                    ))}
                  </select>
                ) : (
                  <p className="rounded-lg bg-neutral-50 px-3 py-2 text-xs text-neutral-500">
                    Điểm đón/trả là mốc chung của gói (chỉ cần giờ). Hoạt động đón/trả thật sẽ tự gắn
                    theo điểm-neo của từng trường khi tạo booking từ gói này.
                  </p>
                )}
                <div className="flex justify-end">
                  <Button type="button" onClick={onAddItineraryItem}>
                    Thêm điểm dừng
                  </Button>
                </div>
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
                        {item.activityName}
                      </p>
                      <p className="text-xs text-neutral-400">
                        {new Date(item.startTime).toLocaleString('vi-VN')}
                        {item.destinationName ? ` · ${item.destinationName}` : ''}
                      </p>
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
