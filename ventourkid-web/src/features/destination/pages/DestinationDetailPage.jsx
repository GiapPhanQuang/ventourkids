import { useCallback, useEffect, useRef, useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import {
  Building2,
  ChevronDown,
  ChevronRight,
  Compass,
  Mail,
  MapPin,
  Phone,
  Search,
  User,
  DollarSign,
} from 'lucide-react'
import { useForm, useWatch } from 'react-hook-form'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import ConfirmDialog from '../../../shared/components/ConfirmDialog'
import Button from '../../../shared/components/ui/Button'
import PageHeader from '../../../shared/components/ui/PageHeader'
import StatusPill from '../../../shared/components/ui/StatusPill'
import { PERMISSIONS, hasAnyPermission } from '../../auth/accessControl'
import { useAuthStore } from '../../auth/store/authStore'
import DestinationLocationMap from '../components/DestinationLocationMap'
import {
  activateDestination,
  checkDestinationDuplicates,
  createDestination,
  deactivateDestination,
  getDestination,
  updateDestination,
} from '../api/destinationApi'
import { autocompletePlaces, getPlaceDetail } from '../api/map4dApi'
import { destinationSchema, toDestinationPayload } from '../schemas/destinationSchema'

const STATUS_LABELS = { ACTIVE: 'Đang hợp tác', INACTIVE: 'Ngừng hợp tác' }

const EMPTY_FORM = {
  name: '',
  contactFullName: '',
  phone: '',
  email: '',
  address: '',
  lastUpdatedPrice: '',
  latitude: '',
  longitude: '',
}

function hasHardDuplicate(matches) {
  return (matches || []).some((match) => match.matchStrength === 'HARD')
}

function buildDuplicatePayload({ name, address, phone, latitude, longitude }, excludeDestinationId) {
  const latRaw = latitude === '' || latitude == null ? null : Number(latitude)
  const lngRaw = longitude === '' || longitude == null ? null : Number(longitude)
  return {
    name: String(name || '').trim(),
    address: address || '',
    phone: phone || '',
    latitude: latRaw != null && !Number.isNaN(latRaw) ? latRaw : null,
    longitude: lngRaw != null && !Number.isNaN(lngRaw) ? lngRaw : null,
    excludeDestinationId,
  }
}

/* ─── Primitives ─────────────────────────────────────────── */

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

function Field({ label, error, hint, children }) {
  return (
    <label className="block">
      <span className="mb-1.5 block text-xs font-medium text-neutral-600">{label}</span>
      {children}
      {hint && !error && <p className="mt-1 text-xs text-neutral-400">{hint}</p>}
      {error && <p className="mt-1 text-xs font-medium text-red-500">{error.message}</p>}
    </label>
  )
}

const inputBase =
  'w-full rounded-xl border border-neutral-200 bg-white px-3.5 py-2.5 text-sm text-neutral-900 outline-none transition-all placeholder:text-neutral-400 focus:border-blue-400 focus:ring-2 focus:ring-blue-100 disabled:cursor-not-allowed disabled:bg-neutral-50 disabled:text-neutral-400'

function InfoRow({ icon: Icon, label, value }) {
  if (!value) return null
  return (
    <div className="flex items-start gap-3 py-2.5 border-b border-neutral-100 last:border-0">
      <div className="mt-0.5 flex h-7 w-7 shrink-0 items-center justify-center rounded-lg bg-neutral-100">
        <Icon size={13} className="text-neutral-500" />
      </div>
      <div className="min-w-0">
        <p className="text-[10px] font-semibold uppercase tracking-wide text-neutral-400">{label}</p>
        <p className="mt-0.5 text-sm text-neutral-700 break-words">{value}</p>
      </div>
    </div>
  )
}

function CoordBadge({ lat, lng }) {
  if (!lat && !lng) return null
  return (
    <div
      className="mt-3 flex items-center gap-2 rounded-xl border border-blue-100 bg-blue-50/60 px-3.5 py-2.5 text-xs font-medium text-blue-700 transition-colors hover:bg-blue-100"
    >
      <Compass size={14} />
      <span>
        {Number(lat).toFixed(5)}, {Number(lng).toFixed(5)}
      </span>
      <span className="ml-auto text-blue-400">Tọa độ</span>
    </div>
  )
}

/* ─── Page ───────────────────────────────────────────────── */

// KTBMS-DESTINATION-EDS-002 §4.2 — shared create/edit form. Status changes go
// through two separate action buttons (never a free status dropdown, Gap G3);
// read-only when the user lacks DESTINATION_MANAGE.
function DestinationDetailPage() {
  const { id } = useParams()
  const isNew = id === undefined || id === 'new'
  const navigate = useNavigate()
  const user = useAuthStore((state) => state.user)
  const canManage = hasAnyPermission(user, [PERMISSIONS.DESTINATION_MANAGE])
  const readOnly = !canManage

  const [destination, setDestination] = useState(null)
  const [loading, setLoading] = useState(!isNew)
  const [saving, setSaving] = useState(false)
  const [showExtra, setShowExtra] = useState(false)
  const [confirmAction, setConfirmAction] = useState(null)
  const [placeQuery, setPlaceQuery] = useState('')
  const [placeSuggestions, setPlaceSuggestions] = useState([])
  const [placeLoading, setPlaceLoading] = useState(false)
  const [placeDetailLoading, setPlaceDetailLoading] = useState(false)
  const [placeError, setPlaceError] = useState('')
  // After picking a suggestion we keep the address in the input but must not
  // re-open the dropdown by auto-searching that same committed string.
  const committedPlaceQueryRef = useRef(null)
  const [duplicateHints, setDuplicateHints] = useState([])
  const [duplicateCheckError, setDuplicateCheckError] = useState('')

  const {
    register,
    handleSubmit,
    reset,
    setValue,
    control,
    formState: { errors, isDirty },
  } = useForm({ resolver: zodResolver(destinationSchema), defaultValues: EMPTY_FORM })

  const watchedLat = useWatch({ control, name: 'latitude' })
  const watchedLng = useWatch({ control, name: 'longitude' })
  const watchedName = useWatch({ control, name: 'name' })
  const watchedPhone = useWatch({ control, name: 'phone' })
  const watchedAddress = useWatch({ control, name: 'address' })

  const hasHardDuplicateMatch = hasHardDuplicate(duplicateHints)

  useEffect(() => {
    if (!canManage) {
      setDuplicateHints([])
      setDuplicateCheckError('')
      return
    }
    const name = String(watchedName || '').trim()
    if (name.length < 2) {
      setDuplicateHints([])
      setDuplicateCheckError('')
      return
    }

    const timer = window.setTimeout(() => {
      checkDestinationDuplicates(buildDuplicatePayload(
        {
          name: watchedName,
          address: watchedAddress,
          phone: watchedPhone,
          latitude: watchedLat,
          longitude: watchedLng,
        },
        isNew ? null : id,
      ))
        .then((matches) => {
          setDuplicateHints(matches || [])
          setDuplicateCheckError('')
        })
        .catch((err) => {
          setDuplicateHints([])
          setDuplicateCheckError(err?.message || 'Không kiểm tra được đối tác trùng.')
        })
    }, 500)

    return () => window.clearTimeout(timer)
  }, [canManage, watchedName, watchedPhone, watchedAddress, watchedLat, watchedLng, id, isNew])

  useEffect(() => {
    const keyword = placeQuery.trim()
    if (
      committedPlaceQueryRef.current !== null &&
      placeQuery === committedPlaceQueryRef.current
    ) {
      const clearId = window.setTimeout(() => {
        setPlaceSuggestions([])
        setPlaceLoading(false)
        setPlaceError('')
      }, 0)
      return () => {
        window.clearTimeout(clearId)
      }
    }

    if (keyword.length < 2 || !canManage) {
      const clearId = window.setTimeout(() => {
        setPlaceSuggestions([])
        setPlaceLoading(false)
        setPlaceError('')
      }, 0)
      return () => {
        window.clearTimeout(clearId)
      }
    }

    const controller = new AbortController()
    const timer = window.setTimeout(() => {
      setPlaceLoading(true)
      autocompletePlaces(keyword, { signal: controller.signal })
        .then((items) => {
          if (controller.signal.aborted) return
          setPlaceSuggestions(items)
          setPlaceError('')
        })
        .catch((err) => {
          if (err.name === 'AbortError') return
          setPlaceSuggestions([])
          setPlaceError(err?.message || 'Không tải được gợi ý địa điểm.')
        })
        .finally(() => { if (!controller.signal.aborted) setPlaceLoading(false) })
    }, 350)

    return () => { window.clearTimeout(timer); controller.abort() }
  }, [placeQuery, canManage])

  useEffect(() => {
    if (isNew) return
    getDestination(id)
      .then((data) => {
        setDestination(data)
        reset({
          name: data.name ?? '',
          contactFullName: data.contactFullName ?? '',
          phone: data.phone ?? '',
          email: data.email ?? '',
          address: data.address ?? '',
          lastUpdatedPrice: data.lastUpdatedPrice ?? '',
          latitude: data.latitude ?? '',
          longitude: data.longitude ?? '',
        })
        if (data.lastUpdatedPrice != null || data.latitude != null || data.longitude != null) {
          setShowExtra(true)
        }
      })
      .catch((err) => {
        toast.error(err?.message || 'Không tải được thông tin đối tác.')
        navigate('/management/destinations')
      })
      .finally(() => setLoading(false))
  }, [id, isNew, navigate, reset])

  const onSubmit = async (values) => {
    setSaving(true)
    try {
      const duplicatePayload = buildDuplicatePayload(values, isNew ? null : id)
      const matches = await checkDestinationDuplicates(duplicatePayload)
      setDuplicateHints(matches || [])
      setDuplicateCheckError('')
      if (hasHardDuplicate(matches)) {
        toast.error('Đối tác trùng với bản ghi có sẵn — hãy mở bản ghi hiện có thay vì tạo mới.')
        return
      }

      if (isNew) {
        const created = await createDestination(toDestinationPayload(values))
        toast.success('Đã tạo đối tác điểm đến.')
        navigate(`/management/destinations/${created.id}`)
      } else {
        const updated = await updateDestination(id, toDestinationPayload(values))
        setDestination(updated)
        toast.success('Đã lưu thay đổi.')
      }
    } catch (err) {
      const apiMatches = err?.details?.details?.matches
      if (Array.isArray(apiMatches) && apiMatches.length > 0) {
        setDuplicateHints(apiMatches)
      }
      toast.error(err?.message || 'Lưu không thành công.')
    } finally {
      setSaving(false)
    }
  }

  const applyMap4dPlace = async (prediction) => {
    if (!prediction?.place_id) return
    setPlaceSuggestions([])
    setPlaceDetailLoading(true)
    try {
      const detail = await getPlaceDetail(prediction.place_id)
      const location = detail?.geometry?.location || {}
      const name = detail?.name || prediction.name || prediction.structured_formatting?.main_text || ''
      const address =
        detail?.formatted_address ||
        prediction.formatted_address ||
        prediction.description ||
        prediction.structured_formatting?.secondary_text ||
        ''

      if (name) setValue('name', name, { shouldDirty: true, shouldValidate: true })
      if (address) setValue('address', address, { shouldDirty: true, shouldValidate: true })
      if (location.lat != null) setValue('latitude', Number(location.lat), { shouldDirty: true, shouldValidate: true })
      if (location.lng != null) setValue('longitude', Number(location.lng), { shouldDirty: true, shouldValidate: true })

      const nextQuery = address || prediction.description || name
      committedPlaceQueryRef.current = nextQuery
      setPlaceQuery(nextQuery)
      setPlaceSuggestions([])
      setShowExtra(true)
      toast.success('Đã lấy tọa độ từ Map4D.')
    } catch (err) {
      toast.error(err?.message || 'Không lấy được chi tiết địa điểm.')
    } finally {
      setPlaceDetailLoading(false)
    }
  }

  const applyMapPick = useCallback(
    (coordinate, source = 'map') => {
      if (!coordinate || readOnly) return
      setValue('latitude', Number(coordinate.lat), { shouldDirty: true, shouldValidate: true })
      setValue('longitude', Number(coordinate.lng), { shouldDirty: true, shouldValidate: true })
      setShowExtra(true)
      if (source === 'gps') toast.success('Đã lấy vị trí hiện tại.')
      else if (source === 'map') toast.success('Đã chọn vị trí trên bản đồ.')
    },
    [readOnly, setValue],
  )

  const onChangeStatus = async () => {
    const action = confirmAction
    setConfirmAction(null)
    try {
      const updated =
        action === 'activate' ? await activateDestination(id) : await deactivateDestination(id)
      setDestination(updated)
      toast.success(action === 'activate' ? 'Đã kích hoạt đối tác.' : 'Đã ngừng hợp tác với đối tác.')
    } catch (err) {
      toast.error(err?.message || 'Thao tác không thành công.')
    }
  }

  if (loading) {
    return (
      <div className="animate-pulse space-y-6">
        <div className="h-10 w-64 rounded-xl bg-neutral-100" />
        <div className="grid gap-6 lg:grid-cols-2">
          <div className="h-96 rounded-2xl bg-neutral-100" />
          <div className="h-96 rounded-2xl bg-neutral-100" />
        </div>
      </div>
    )
  }

  return (
    <>
      <PageHeader
        eyebrow="Quản lý danh mục"
        title={isNew ? 'Thêm đối tác điểm đến' : (destination?.name || 'Đối tác điểm đến')}
        description={isNew ? 'Tạo mới một đối tác điểm đến trong danh mục.' : undefined}
        crumbs={[
          { label: 'Đối tác điểm đến', to: '/management/destinations' },
          { label: isNew ? 'Thêm mới' : (destination?.name || id) },
        ]}
        actions={
          !isNew && destination ? (
            <div className="flex items-center gap-2">
              <StatusPill status={destination.status} label={STATUS_LABELS[destination.status]} />
              {canManage && destination.status === 'ACTIVE' && (
                <Button variant="outline" size="sm" onClick={() => setConfirmAction('deactivate')}>
                  Ngừng hợp tác
                </Button>
              )}
              {canManage && destination.status === 'INACTIVE' && (
                <Button variant="outline" size="sm" onClick={() => setConfirmAction('activate')}>
                  Kích hoạt
                </Button>
              )}
            </div>
          ) : undefined
        }
      />

      <div className="grid items-start gap-6 lg:grid-cols-2">
        {/* ── LEFT: Form ── */}
        <form onSubmit={handleSubmit(onSubmit)} className="space-y-5">

          {/* Location search */}
          <div className="rounded-2xl border border-blue-100 bg-blue-50/50 p-4">
              <p className="mb-3 text-xs font-semibold text-blue-700">🔍 Tra cứu địa điểm tự động</p>
              <div className="relative">
                <div className="flex items-center gap-2 rounded-xl border border-neutral-200 bg-white px-3.5 py-2.5 text-sm transition-all focus-within:border-blue-400 focus-within:ring-2 focus-within:ring-blue-100">
                  <Search size={15} className="shrink-0 text-neutral-400" />
                  <input
                    aria-label="Tìm địa điểm"
                    className="w-full bg-transparent text-neutral-900 outline-none placeholder:text-neutral-400"
                    disabled={readOnly}
                    value={placeQuery}
                    placeholder="Nhập tên hoặc địa chỉ để điền tự động..."
                    onChange={(e) => {
                      if (readOnly) return
                      committedPlaceQueryRef.current = null
                      setPlaceQuery(e.target.value)
                    }}
                  />
                  {(placeLoading || placeDetailLoading) && (
                    <span className="shrink-0 text-xs text-neutral-400 animate-pulse">
                      {placeDetailLoading ? 'Đang lấy tọa độ...' : 'Đang tìm...'}
                    </span>
                  )}
                </div>

                {!readOnly && (placeSuggestions.length > 0 || (placeLoading && placeSuggestions.length === 0)) && (
                  <div className="absolute z-20 mt-1 max-h-72 w-full overflow-auto rounded-xl border border-neutral-200 bg-white py-1 shadow-xl">
                    {placeLoading && placeSuggestions.length === 0 && (
                      <div className="px-3 py-2 text-sm text-neutral-400">Đang tìm...</div>
                    )}
                    {placeSuggestions.map((item) => (
                      <button
                        key={item.place_id || item.reference || item.description}
                        type="button"
                        className="flex w-full items-start gap-3 px-3 py-2.5 text-left transition-colors hover:bg-neutral-50"
                        onClick={() => applyMap4dPlace(item)}
                      >
                        <MapPin className="mt-0.5 shrink-0 text-blue-400" size={15} />
                        <span className="min-w-0">
                          <span className="block truncate text-sm font-medium text-neutral-800">
                            {item.structured_formatting?.main_text || item.name || item.description}
                          </span>
                          <span className="block truncate text-xs text-neutral-500">
                            {item.structured_formatting?.secondary_text || item.formatted_address || item.description}
                          </span>
                        </span>
                      </button>
                    ))}
                  </div>
                )}
                {!readOnly && placeError && <p className="mt-1 text-xs text-red-500">{placeError}</p>}
              </div>
            </div>

          {/* Basic info */}
          <div className="rounded-2xl border border-neutral-200 bg-white p-5 shadow-sm">
            <SectionTitle icon={Building2}>Thông tin cơ bản</SectionTitle>
            <div className="space-y-4">
              <Field label="Tên đối tác / điểm đến *" error={errors.name}>
                <input className={inputBase} disabled={readOnly} placeholder="VD: Khu du lịch Bà Nà Hills" {...register('name')} />
              </Field>
              <Field label="Địa chỉ" error={errors.address}>
                <textarea className={inputBase} rows={2} disabled={readOnly} placeholder="Địa chỉ đầy đủ..." {...register('address')} />
              </Field>
            </div>
          </div>

          {/* Contact info */}
          <div className="rounded-2xl border border-neutral-200 bg-white p-5 shadow-sm">
            <SectionTitle icon={User}>Thông tin liên hệ</SectionTitle>
            <div className="grid gap-4 sm:grid-cols-2">
              <Field label="Người liên hệ" error={errors.contactFullName}>
                <input className={inputBase} disabled={readOnly} placeholder="Họ và tên" {...register('contactFullName')} />
              </Field>
              <Field label="Số điện thoại" error={errors.phone}>
                <input className={inputBase} disabled={readOnly} placeholder="0xxx xxx xxx" {...register('phone')} />
              </Field>
            </div>
            <div className="mt-4">
              <Field label="Email" error={errors.email}>
                <input type="email" className={inputBase} disabled={readOnly} placeholder="contact@example.com" {...register('email')} />
              </Field>
            </div>
          </div>

          {/* Extra info collapsible */}
          <div className="rounded-2xl border border-neutral-200 bg-white shadow-sm">
            <button
              type="button"
              className="flex w-full items-center justify-between px-5 py-4 text-sm font-semibold text-neutral-700 hover:text-neutral-900 transition-colors"
              onClick={() => setShowExtra((v) => !v)}
            >
              <span className="flex items-center gap-2">
                <DollarSign size={15} className="text-neutral-500" />
                Thông tin bổ sung (giá tham khảo, tọa độ)
              </span>
              {showExtra ? <ChevronDown size={15} className="text-neutral-400" /> : <ChevronRight size={15} className="text-neutral-400" />}
            </button>

            {showExtra && (
              <div className="border-t border-neutral-100 px-5 pb-5 pt-4">
                <div className="grid gap-4 sm:grid-cols-3">
                  <Field label="Giá tham khảo (VNĐ)" error={errors.lastUpdatedPrice}>
                    <input type="number" step="any" className={inputBase} disabled={readOnly} placeholder="0" {...register('lastUpdatedPrice')} />
                  </Field>
                  <Field label="Vĩ độ (Lat)" error={errors.latitude}>
                    <input type="number" step="any" className={inputBase} disabled={readOnly} placeholder="16.0544" {...register('latitude')} />
                  </Field>
                  <Field label="Kinh độ (Lng)" error={errors.longitude}>
                    <input type="number" step="any" className={inputBase} disabled={readOnly} placeholder="108.2022" {...register('longitude')} />
                  </Field>
                </div>
                <CoordBadge lat={watchedLat} lng={watchedLng} />
              </div>
            )}
          </div>

          {/* Actions */}
          {duplicateCheckError && (
            <div className="rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-900" role="alert">
              <p className="font-semibold">Không kiểm tra được đối tác trùng</p>
              <p className="mt-1 text-xs text-red-800">{duplicateCheckError}</p>
            </div>
          )}

          {duplicateHints.length > 0 && (
            <div
              className={`rounded-xl border px-4 py-3 text-sm ${
                hasHardDuplicateMatch
                  ? 'border-red-200 bg-red-50 text-red-950'
                  : 'border-amber-200 bg-amber-50 text-amber-950'
              }`}
              role="alert"
            >
              <p className="font-bold">
                {hasHardDuplicateMatch
                  ? 'Đối tác trùng — không thể lưu bản ghi mới'
                  : 'Phát hiện đối tác có thể trùng'}
              </p>
              <ul className="mt-3 space-y-2">
                {duplicateHints.map((dup) => (
                  <li
                    key={dup.destinationId}
                    className="flex items-start justify-between gap-3 rounded-lg bg-white/70 px-3 py-2"
                  >
                    <span>
                      <span className="font-semibold">{dup.name}</span>
                      <span className="mt-0.5 block text-xs text-amber-900/80">
                        {dup.address || '—'}
                        {dup.reason ? ` · ${dup.reason}` : ''}
                        {dup.matchStrength === 'HARD' ? ' · Không thể tạo mới' : ''}
                      </span>
                    </span>
                    <Button
                      type="button"
                      size="sm"
                      variant="outline"
                      onClick={() => navigate(`/management/destinations/${dup.destinationId}`)}
                    >
                      Xem
                    </Button>
                  </li>
                ))}
              </ul>
            </div>
          )}

          <div className="flex items-center gap-3 pt-1">
            {canManage && (
              <Button
                type="submit"
                disabled={saving || hasHardDuplicateMatch || (!isDirty && !isNew)}
              >
                {saving ? 'Đang lưu...' : isNew ? 'Lưu đối tác' : 'Lưu thay đổi'}
              </Button>
            )}
            <Button type="button" variant="ghost" onClick={() => navigate('/management/destinations')}>
              {readOnly ? 'Quay lại' : 'Huỷ'}
            </Button>
          </div>
        </form>

        {/* ── RIGHT: Map + summary ── */}
        <aside className="space-y-5 lg:sticky lg:top-6">
          <DestinationLocationMap
            latitude={watchedLat}
            longitude={watchedLng}
            readOnly={readOnly}
            onPickLocation={applyMapPick}
            className="h-[min(70vh,640px)]"
          />

          {!isNew && destination && (
            <div className="rounded-2xl border border-neutral-200 bg-white p-5 shadow-sm">
              <p className="mb-3 text-xs font-semibold uppercase tracking-wide text-neutral-400">
                Tổng quan
              </p>
              <div className="mb-4 flex items-center gap-3">
                <div
                  className="flex h-12 w-12 items-center justify-center rounded-xl text-sm font-bold text-white"
                  style={{ background: `hsl(${(destination.name?.charCodeAt(0) ?? 0) % 360} 55% 48%)` }}
                >
                  {destination.name?.split(' ').slice(-2).map((w) => w[0]).join('').toUpperCase() || '?'}
                </div>
                <div className="min-w-0">
                  <p className="truncate font-semibold text-neutral-900">{destination.name}</p>
                  <StatusPill status={destination.status} label={STATUS_LABELS[destination.status]} />
                </div>
              </div>
              <div className="divide-y divide-neutral-100">
                <InfoRow icon={MapPin} label="Địa chỉ" value={destination.address} />
                <InfoRow icon={User} label="Người liên hệ" value={destination.contactFullName} />
                <InfoRow icon={Phone} label="Điện thoại" value={destination.phone} />
                <InfoRow icon={Mail} label="Email" value={destination.email} />
              </div>
            </div>
          )}

          {readOnly && (
            <div className="rounded-2xl border border-amber-100 bg-amber-50 p-4">
              <p className="text-xs text-amber-700">
                Bạn đang xem ở chế độ chỉ đọc. Liên hệ quản trị viên để chỉnh sửa thông tin đối tác.
              </p>
            </div>
          )}
        </aside>
      </div>

      <ConfirmDialog
        open={confirmAction !== null}
        title={confirmAction === 'activate' ? 'Kích hoạt đối tác?' : 'Ngừng hợp tác?'}
        description={
          confirmAction === 'activate'
            ? 'Đối tác sẽ có thể được gắn vào hoạt động/gói tour mới.'
            : 'Đối tác sẽ không thể được gắn vào hoạt động/gói tour mới. Dữ liệu lịch sử vẫn được giữ nguyên.'
        }
        confirmText={confirmAction === 'activate' ? 'Kích hoạt' : 'Ngừng hợp tác'}
        cancelText="Huỷ"
        onClose={() => setConfirmAction(null)}
        onConfirm={onChangeStatus}
      />
    </>
  )
}

export default DestinationDetailPage
