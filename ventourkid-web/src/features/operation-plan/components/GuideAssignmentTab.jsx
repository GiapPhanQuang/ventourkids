import { useEffect, useState } from 'react'
import { toast } from 'sonner'
import { Plus, Search, Trash2, UserCog } from 'lucide-react'

import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import EmptyState from '../../../shared/components/ui/EmptyState'
import InlineSpinner from '../../../shared/components/ui/InlineSpinner'
import { assignAccompanyingVehicle } from '../api/operationVehicleApi'
import { searchTourGuideAvailability } from '../api/operationPlanApi'
import { rosterApi } from '../../roster/api/rosterApi'
import { getTourGuide, updateTourGuide } from '../../resource/api/tourGuideApi'

function availabilityBadge(guide) {
  const status = guide.availabilityStatus || 'AVAILABLE'
  if (status === 'IN_PROGRESS') {
    return {
      label: 'Đang thực thi',
      className: 'bg-red-100 text-red-800 border-red-200',
    }
  }
  if (status === 'TIME_OVERLAP') {
    return {
      label: 'Trùng giờ',
      className: 'bg-orange-100 text-orange-800 border-orange-200',
    }
  }
  if (status === 'ASSIGNED') {
    return {
      label: 'Đã gán tour khác',
      className: 'bg-amber-100 text-amber-900 border-amber-200',
    }
  }
  return {
    label: 'Rảnh',
    className: 'bg-emerald-100 text-emerald-800 border-emerald-200',
  }
}

/**
 * HDV không thuộc biên chế công ty NHƯNG vẫn làm việc lặp lại với công ty nhiều chuyến — nên vẫn
 * cần lưu trong registry (TourGuideProfile) để tái sử dụng. Mỗi HDV "trong chuyến này" là 1 dòng
 * booking_roster_accompanying (participantRole=TOUR_GUIDE) tham chiếu ngược về registry qua
 * userProfileId — giống cách Xe là 1 dòng operation_vehicle có thể link về registry xe (2026-07-24,
 * sửa lại theo góp ý: chia khối Card như VehiclesTab, cho nhập thêm info ngoài tên+SĐT).
 */
function VehiclePicker({
  value,
  vehicles,
  canEdit,
  onChange,
  busy = false,
  occupiedVehicleIds = new Set(),
}) {
  return (
    <span className="inline-flex items-center gap-1.5">
      {busy ? <InlineSpinner size={12} /> : null}
      <select
        value={value || ''}
        disabled={!canEdit || busy}
        onChange={(e) => onChange(e.target.value || null)}
        className="w-40 shrink-0 rounded-lg border border-neutral-300 px-2 py-1 text-xs disabled:bg-neutral-50"
      >
        <option value="">{busy ? 'Đang xếp xe…' : 'Chưa xếp xe'}</option>
        {vehicles.map((v) => {
          const occupied = occupiedVehicleIds.has(v.id) && v.id !== value
          return (
            <option key={v.id} value={v.id} disabled={occupied}>
              {v.vehicleType} {v.plateNumber ? `(${v.plateNumber})` : ''}
              {occupied ? ' — đã có HDV' : ''}
            </option>
          )
        })}
      </select>
    </span>
  )
}

const EMPTY_DRAFT = { guideCode: '', licenseUrl: '', dateOfBirth: '', idNumber: '', languages: '', note: '' }

function draftFromProfile(profile) {
  return {
    guideCode: profile.guideCode || '',
    licenseUrl: profile.licenseUrl || '',
    dateOfBirth: profile.attrs?.dateOfBirth || '',
    idNumber: profile.attrs?.idNumber || '',
    languages: profile.attrs?.languages || '',
    note: profile.attrs?.note || '',
  }
}

/** 1 HDV trong chuyến này — khối Card giống VehicleRow: info đọc từ registry, sửa được, xếp xe. */
function GuideCard({ adult, plan, canEdit, reload, occupiedVehicleIds }) {
  const [profile, setProfile] = useState(null)
  const [loadingProfile, setLoadingProfile] = useState(Boolean(adult.userProfileId))
  const [draft, setDraft] = useState(EMPTY_DRAFT)
  const [saving, setSaving] = useState(false)
  const [assigningVehicle, setAssigningVehicle] = useState(false)
  const [deleting, setDeleting] = useState(false)

  useEffect(() => {
    if (!adult.userProfileId) {
      return
    }
    getTourGuide(adult.userProfileId)
      .then((p) => {
        setProfile(p)
        setDraft(draftFromProfile(p))
      })
      .catch(() => setProfile(null))
      .finally(() => setLoadingProfile(false))
  }, [adult.userProfileId])

  const dirty = profile
    ? Object.keys(EMPTY_DRAFT).some((key) => draft[key] !== draftFromProfile(profile)[key])
    : false

  const handleSave = async () => {
    setSaving(true)
    try {
      const updated = await updateTourGuide(adult.userProfileId, {
        guideCode: draft.guideCode || null,
        licenseUrl: draft.licenseUrl || null,
        attrs: {
          dateOfBirth: draft.dateOfBirth || null,
          idNumber: draft.idNumber || null,
          languages: draft.languages || null,
          note: draft.note || null,
        },
      })
      setProfile(updated)
      toast.success('Đã lưu thông tin HDV.')
    } catch (error) {
      toast.error(error?.message || 'Lưu không thành công.')
    } finally {
      setSaving(false)
    }
  }

  const handleDelete = async () => {
    setDeleting(true)
    try {
      await rosterApi.deleteAccompanying(plan.bookingId, adult.id)
      toast.success('Đã xoá HDV khỏi chuyến.')
      reload()
    } catch (error) {
      toast.error(error?.message || 'Xoá không thành công.')
    } finally {
      setDeleting(false)
    }
  }

  const handleVehicleChange = async (vehicleId) => {
    setAssigningVehicle(true)
    try {
      await assignAccompanyingVehicle(plan.id, adult.id, { operationVehicleId: vehicleId })
      reload()
    } catch (error) {
      toast.error(error?.message || 'Xếp xe không thành công.')
    } finally {
      setAssigningVehicle(false)
    }
  }

  return (
    <Card>
      <div className="flex items-center justify-between">
        <div className="min-w-0">
          <p className="truncate text-sm font-medium text-neutral-900">{adult.fullName || adult.fullNameMasked}</p>
          <p className="text-xs text-neutral-500">
            {profile?.guideCode || '—'}
            {adult.phone ? ` · ${adult.phone}` : ''}
          </p>
        </div>
        {canEdit && (
          <button
            onClick={handleDelete}
            disabled={deleting}
            className="shrink-0 text-neutral-400 hover:text-red-500 disabled:opacity-50"
            title="Xoá HDV"
          >
            {deleting ? <InlineSpinner size={14} /> : <Trash2 size={15} />}
          </button>
        )}
      </div>

      {!loadingProfile && profile && (
        <>
          <div className="mt-3 grid gap-3 sm:grid-cols-2">
            <label className="text-xs text-neutral-500">
              Mã thẻ HDV
              <input
                value={draft.guideCode}
                disabled={!canEdit}
                placeholder="Số thẻ HDV thật khi đã có, mặc định là mã hệ thống"
                onChange={(e) => setDraft((d) => ({ ...d, guideCode: e.target.value }))}
                className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm disabled:bg-neutral-50"
              />
            </label>
            <label className="text-xs text-neutral-500">
              Link thẻ/giấy phép HDV
              <input
                value={draft.licenseUrl}
                disabled={!canEdit}
                onChange={(e) => setDraft((d) => ({ ...d, licenseUrl: e.target.value }))}
                className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm disabled:bg-neutral-50"
              />
            </label>
            <label className="text-xs text-neutral-500">
              Ngày sinh
              <input
                type="date"
                value={draft.dateOfBirth}
                disabled={!canEdit}
                onChange={(e) => setDraft((d) => ({ ...d, dateOfBirth: e.target.value }))}
                className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm disabled:bg-neutral-50"
              />
            </label>
            <label className="text-xs text-neutral-500">
              CCCD/CMND
              <input
                value={draft.idNumber}
                disabled={!canEdit}
                onChange={(e) => setDraft((d) => ({ ...d, idNumber: e.target.value }))}
                className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm disabled:bg-neutral-50"
              />
            </label>
            <label className="text-xs text-neutral-500">
              Ngôn ngữ
              <input
                value={draft.languages}
                disabled={!canEdit}
                placeholder="VD: Tiếng Anh, Tiếng Trung"
                onChange={(e) => setDraft((d) => ({ ...d, languages: e.target.value }))}
                className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm disabled:bg-neutral-50"
              />
            </label>
          </div>
          <label className="mt-3 block text-xs text-neutral-500">
            Ghi chú
            <input
              value={draft.note}
              disabled={!canEdit}
              onChange={(e) => setDraft((d) => ({ ...d, note: e.target.value }))}
              className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm disabled:bg-neutral-50"
            />
          </label>
        </>
      )}

      <div className="mt-3 flex items-center justify-between gap-3">
        <VehiclePicker
          value={adult.operationVehicleId}
          vehicles={plan.vehicles}
          canEdit={canEdit}
          busy={assigningVehicle}
          occupiedVehicleIds={occupiedVehicleIds}
          onChange={handleVehicleChange}
        />
        {canEdit && profile && (
          <Button size="sm" onClick={handleSave} disabled={!dirty || saving}>
            {saving ? (
              <>
                <InlineSpinner size={12} className="border-t-white" />
                Đang lưu…
              </>
            ) : (
              'Lưu'
            )}
          </Button>
        )}
      </div>
    </Card>
  )
}

function GuideAssignmentTab({ plan, accompanying, canEdit, reload }) {
  const guides = accompanying.filter((a) => a.participantRole === 'TOUR_GUIDE')
  const linkedProfileIds = new Set(guides.map((g) => g.userProfileId).filter(Boolean))
  const occupiedVehicleIds = new Set(
    guides.map((g) => g.operationVehicleId).filter(Boolean),
  )

  const [keyword, setKeyword] = useState('')
  const [searchResults, setSearchResults] = useState([])
  const [searching, setSearching] = useState(false)
  const [showNewCard, setShowNewCard] = useState(false)
  const [newFullName, setNewFullName] = useState('')
  const [newPhone, setNewPhone] = useState('')
  const [newGuideCode, setNewGuideCode] = useState('')
  const [newVehicleId, setNewVehicleId] = useState('')
  const [creating, setCreating] = useState(false)
  const [addingGuideId, setAddingGuideId] = useState(null)

  useEffect(() => {
    const term = keyword.trim()
    const timer = setTimeout(() => {
      if (term.length < 2) {
        setSearchResults([])
        setSearching(false)
        return
      }
      setSearching(true)
      searchTourGuideAvailability(plan.id, { keyword: term })
        .then((results) => setSearchResults(results.filter((g) => !linkedProfileIds.has(g.id))))
        .catch(() => setSearchResults([]))
        .finally(() => setSearching(false))
    }, 300)
    return () => clearTimeout(timer)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [keyword, plan.id])

  const handleSelectExisting = async (guide) => {
    if (!guide.available) {
      const ok = window.confirm(
        `${guide.fullName}: ${guide.summary || 'Đang bận tour khác'}.\nVẫn thêm vào chuyến này?`,
      )
      if (!ok) return
    }
    setAddingGuideId(guide.id)
    try {
      await rosterApi.addPlanGuide(plan.bookingId, { registryGuideId: guide.id })
      toast.success(`Đã thêm ${guide.fullName} vào chuyến.`)
      setKeyword('')
      setSearchResults([])
      reload()
    } catch (error) {
      toast.error(error?.message || 'Thêm HDV không thành công.')
    } finally {
      setAddingGuideId(null)
    }
  }

  const handleCreateNew = async () => {
    if (!newFullName.trim() || !newPhone.trim()) return
    setCreating(true)
    try {
      const created = await rosterApi.addPlanGuide(plan.bookingId, {
        fullName: newFullName.trim(),
        phone: newPhone.trim(),
        guideCode: newGuideCode.trim() || undefined,
      })
      if (newVehicleId) {
        await assignAccompanyingVehicle(plan.id, created.id, { operationVehicleId: newVehicleId })
      }
      toast.success('Đã thêm HDV vào chuyến.')
      setNewFullName('')
      setNewPhone('')
      setNewGuideCode('')
      setNewVehicleId('')
      setShowNewCard(false)
      reload()
    } catch (error) {
      toast.error(error?.message || 'Thêm HDV không thành công.')
    } finally {
      setCreating(false)
    }
  }

  if (guides.length === 0 && !canEdit) {
    return (
      <EmptyState icon={UserCog} title="Chưa có hướng dẫn viên nào" description="Chưa có HDV nào được thêm." />
    )
  }

  return (
    <div className="space-y-4">
      <p className="text-xs text-neutral-500">
        HDV không thuộc biên chế công ty nhưng vẫn lưu vào danh mục để dùng lại. Mỗi xe đang chở học sinh
        bắt buộc có đúng 1 HDV trước khi chuyển READY. Khi tìm HDV, hệ thống hiện trạng thái{' '}
        <span className="font-medium">Rảnh / Đã gán / Trùng giờ / Đang thực thi</span> theo các tour khác
        (PICKUP→DROPOFF) — trùng giờ với tour đã APPROVED+ sẽ bị chặn khi xếp xe.
      </p>

      {canEdit && (
        <div className="flex flex-wrap items-start gap-3">
          <div className="relative w-64">
            <div className="flex items-center gap-2 rounded-lg border border-neutral-300 px-2.5 py-1.5">
              <Search size={14} className="shrink-0 text-neutral-400" />
              <input
                value={keyword}
                onChange={(e) => setKeyword(e.target.value)}
                placeholder="Tìm theo tên, SĐT, mã HDV..."
                className="w-full text-sm outline-none"
              />
              {searching ? <InlineSpinner size={12} /> : null}
            </div>
            {keyword.trim().length >= 2 && (
              <div className="absolute z-10 mt-1 w-[22rem] max-w-[90vw] rounded-lg border border-neutral-200 bg-white shadow-lg">
                {searching ? (
                  <p className="flex items-center gap-2 px-3 py-2 text-xs text-neutral-400">
                    <InlineSpinner size={12} />
                    Đang tìm...
                  </p>
                ) : searchResults.length > 0 ? (
                  searchResults.map((g) => {
                    const badge = availabilityBadge(g)
                    const adding = addingGuideId === g.id
                    return (
                      <button
                        key={g.id}
                        type="button"
                        disabled={Boolean(addingGuideId)}
                        onClick={() => handleSelectExisting(g)}
                        className="block w-full border-b border-neutral-100 px-3 py-2.5 text-left last:border-b-0 hover:bg-neutral-50 disabled:opacity-60"
                      >
                        <div className="flex items-start justify-between gap-2">
                          <div className="min-w-0">
                            <span className="font-medium text-neutral-900">{g.fullName}</span>
                            <span className="ml-1.5 text-xs text-neutral-500">
                              {g.guideCode} · {g.phoneNumber}
                            </span>
                            {g.summary ? (
                              <p className="mt-0.5 text-[11px] leading-snug text-neutral-500">{g.summary}</p>
                            ) : null}
                            {adding ? (
                              <p className="mt-1 flex items-center gap-1.5 text-[11px] text-sky-700">
                                <InlineSpinner size={10} />
                                Đang thêm…
                              </p>
                            ) : null}
                          </div>
                          <span
                            className={`shrink-0 rounded-full border px-2 py-0.5 text-[10px] font-semibold ${badge.className}`}
                          >
                            {badge.label}
                          </span>
                        </div>
                      </button>
                    )
                  })
                ) : (
                  <p className="px-3 py-2 text-xs text-neutral-400">Không tìm thấy HDV phù hợp.</p>
                )}
              </div>
            )}
          </div>
          <Button size="sm" variant="outline" icon={<Plus size={14} />} onClick={() => setShowNewCard((v) => !v)}>
            Thêm HDV
          </Button>
        </div>
      )}

      {showNewCard && (
        <Card className="flex flex-wrap items-end gap-3">
          <label className="text-xs text-neutral-500">
            Họ tên HDV
            <input
              value={newFullName}
              onChange={(e) => setNewFullName(e.target.value)}
              placeholder="VD: Nguyễn Văn A"
              className="mt-1 w-48 rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm"
            />
          </label>
          <label className="text-xs text-neutral-500">
            SĐT
            <input
              value={newPhone}
              onChange={(e) => setNewPhone(e.target.value)}
              placeholder="Bắt buộc"
              className="mt-1 w-40 rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm"
            />
          </label>
          <label className="text-xs text-neutral-500">
            Mã thẻ HDV (tuỳ chọn)
            <input
              value={newGuideCode}
              onChange={(e) => setNewGuideCode(e.target.value)}
              placeholder="Để trống nếu chưa có"
              className="mt-1 w-40 rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm"
            />
          </label>
          <label className="text-xs text-neutral-500">
            Xếp xe (tuỳ chọn)
            <VehiclePicker
              value={newVehicleId}
              vehicles={plan.vehicles}
              canEdit
              occupiedVehicleIds={occupiedVehicleIds}
              onChange={setNewVehicleId}
            />
          </label>
          <Button
            size="sm"
            onClick={handleCreateNew}
            disabled={!newFullName.trim() || !newPhone.trim() || creating}
          >
            {creating ? (
              <>
                <InlineSpinner size={12} className="border-t-white" />
                Đang thêm…
              </>
            ) : (
              <>
                <Plus size={14} />
                Lưu
              </>
            )}
          </Button>
        </Card>
      )}

      {guides.length > 0 ? (
        <div className="grid gap-3 sm:grid-cols-2">
          {guides.map((g) => (
            <GuideCard
              key={g.id}
              adult={g}
              plan={plan}
              canEdit={canEdit}
              reload={reload}
              occupiedVehicleIds={occupiedVehicleIds}
            />
          ))}
        </div>
      ) : (
        <p className="py-4 text-center text-xs text-neutral-400">Chưa có HDV nào trong chuyến này.</p>
      )}
    </div>
  )
}

export default GuideAssignmentTab
