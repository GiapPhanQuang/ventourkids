import { useCallback, useEffect, useMemo, useState } from 'react'
import { toast } from 'sonner'
import { Bus, Plus, Search, Trash2, UserCog } from 'lucide-react'

import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import EmptyState from '../../../shared/components/ui/EmptyState'
import InlineSpinner from '../../../shared/components/ui/InlineSpinner'
import { clearVehicleGuidePlacement, placeVehicleGuide } from '../api/operationVehicleApi'
import { getGuideAssignmentBoard, searchTourGuideAvailability } from '../api/operationPlanApi'
import { rosterApi } from '../../roster/api/rosterApi'
import { displayPersonName } from '../../roster/constants'

function availabilityBadge(status) {
  if (status === 'IN_PROGRESS') {
    return { label: 'Đang thực thi', className: 'bg-red-100 text-red-800 border-red-200' }
  }
  if (status === 'TIME_OVERLAP') {
    return { label: 'Trùng giờ', className: 'bg-orange-100 text-orange-800 border-orange-200' }
  }
  if (status === 'ASSIGNED') {
    return { label: 'Đã gán tour khác', className: 'bg-amber-100 text-amber-900 border-amber-200' }
  }
  return { label: 'Rảnh', className: 'bg-emerald-100 text-emerald-800 border-emerald-200' }
}

function matchesGuideKeyword(guide, keyword) {
  const term = keyword.trim().toLowerCase()
  if (!term) return true
  const hay = [displayPersonName(guide.fullName, guide.fullNameMasked, ''), guide.guideCode, guide.phoneNumber, guide.email, guide.summary]
    .filter(Boolean)
    .join(' ')
    .toLowerCase()
  return hay.includes(term)
}

const AVAILABILITY_SORT_RANK = {
  AVAILABLE: 0,
  ASSIGNED: 1,
  TIME_OVERLAP: 2,
  IN_PROGRESS: 3,
}

function compareGuidesForPicker(a, b) {
  const rankA = AVAILABILITY_SORT_RANK[a.availabilityStatus] ?? 9
  const rankB = AVAILABILITY_SORT_RANK[b.availabilityStatus] ?? 9
  if (rankA !== rankB) return rankA - rankB
  return (a.fullName || '').localeCompare(b.fullName || '', 'vi')
}

function GuideAssignmentTab({ plan, canEdit, reload }) {
  const [board, setBoard] = useState(null)
  const [loadingBoard, setLoadingBoard] = useState(true)
  const [keyword, setKeyword] = useState('')
  const [availableOnly, setAvailableOnly] = useState(false)
  const [catalog, setCatalog] = useState([])
  const [loadingCatalog, setLoadingCatalog] = useState(false)
  const [showNewCard, setShowNewCard] = useState(false)
  const [newFullName, setNewFullName] = useState('')
  const [newPhone, setNewPhone] = useState('')
  const [newGuideCode, setNewGuideCode] = useState('')
  const [creating, setCreating] = useState(false)
  const [addingGuideId, setAddingGuideId] = useState(null)
  const [placingVehicleId, setPlacingVehicleId] = useState(null)
  const [clearingVehicleId, setClearingVehicleId] = useState(null)
  const [removingGuideId, setRemovingGuideId] = useState(null)

  const linkedProfileIds = useMemo(
    () => new Set((board?.guidesOnPlan || []).map((g) => g.profileId).filter(Boolean)),
    [board],
  )

  const loadBoard = useCallback(async () => {
    if (!plan?.id) return
    setLoadingBoard(true)
    try {
      const data = await getGuideAssignmentBoard(plan.id)
      setBoard(data)
    } catch (error) {
      toast.error(error?.message || 'Không tải được bảng gán HDV.')
      setBoard(null)
    } finally {
      setLoadingBoard(false)
    }
  }, [plan.id])

  const loadCatalog = useCallback(async () => {
    if (!plan?.id) return
    setLoadingCatalog(true)
    try {
      const results = await searchTourGuideAvailability(plan.id, { intent: 'SEARCH' })
      setCatalog(Array.isArray(results) ? results : [])
    } catch (error) {
      toast.error(error?.message || 'Không tải được danh sách HDV.')
      setCatalog([])
    } finally {
      setLoadingCatalog(false)
    }
  }, [plan.id])

  useEffect(() => {
    void loadBoard()
  }, [loadBoard])

  useEffect(() => {
    void loadCatalog()
  }, [loadCatalog])

  const refresh = async () => {
    await Promise.all([loadBoard(), loadCatalog()])
    reload?.()
  }

  const selectableGuides = useMemo(
    () => catalog.filter((g) => !linkedProfileIds.has(g.id)).slice().sort(compareGuidesForPicker),
    [catalog, linkedProfileIds],
  )

  const filteredGuides = useMemo(() => {
    return selectableGuides.filter((g) => {
      if (availableOnly && g.availabilityStatus !== 'AVAILABLE') return false
      return matchesGuideKeyword(g, keyword)
    })
  }, [selectableGuides, keyword, availableOnly])

  const handleSelectExisting = async (guide) => {
    setAddingGuideId(guide.id)
    try {
      await rosterApi.addPlanGuide(plan.bookingId, { registryGuideId: guide.id })
      toast.success(`Đã thêm ${displayPersonName(guide.fullName, guide.fullNameMasked)} vào chuyến.`)
      await refresh()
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
      await rosterApi.addPlanGuide(plan.bookingId, {
        fullName: newFullName.trim(),
        phone: newPhone.trim(),
        guideCode: newGuideCode.trim() || undefined,
      })
      toast.success('Đã thêm HDV vào chuyến.')
      setNewFullName('')
      setNewPhone('')
      setNewGuideCode('')
      setShowNewCard(false)
      await refresh()
    } catch (error) {
      toast.error(error?.message || 'Thêm HDV không thành công.')
    } finally {
      setCreating(false)
    }
  }

  const handlePlaceGuide = async (vehicleId, payload) => {
    setPlacingVehicleId(vehicleId)
    try {
      await placeVehicleGuide(plan.id, vehicleId, payload)
      toast.success('Đã gán HDV lên xe.')
      await refresh()
    } catch (error) {
      toast.error(error?.message || 'Gán HDV không thành công.')
    } finally {
      setPlacingVehicleId(null)
    }
  }

  const handleClearGuide = async (vehicleId) => {
    setClearingVehicleId(vehicleId)
    try {
      await clearVehicleGuidePlacement(plan.id, vehicleId)
      toast.success('Đã gỡ HDV khỏi xe.')
      await refresh()
    } catch (error) {
      toast.error(error?.message || 'Gỡ HDV không thành công.')
    } finally {
      setClearingVehicleId(null)
    }
  }

  const handleRemoveFromPlan = async (guide) => {
    setRemovingGuideId(guide.accompanyingId)
    try {
      await rosterApi.deleteAccompanying(plan.bookingId, guide.accompanyingId)
      toast.success('Đã xoá HDV khỏi chuyến.')
      await refresh()
    } catch (error) {
      toast.error(error?.message || 'Xoá HDV không thành công.')
    } finally {
      setRemovingGuideId(null)
    }
  }

  const scrollToVehicle = (vehicleId) => {
    document.getElementById(`guide-slot-${vehicleId}`)?.scrollIntoView({ behavior: 'smooth', block: 'center' })
  }

  const summary = board?.summary
  const vehicles = board?.vehicles || []
  const guidesOnPlan = board?.guidesOnPlan || []
  const unassignedGuides = guidesOnPlan.filter((g) => !g.vehicleId)

  if (!canEdit && !loadingBoard && guidesOnPlan.length === 0 && vehicles.length === 0) {
    return (
      <EmptyState icon={UserCog} title="Chưa có hướng dẫn viên nào" description="Chưa có HDV nào được thêm." />
    )
  }

  return (
    <div className="space-y-4">
      <p className="text-xs text-neutral-500">
        Mỗi xe có HS cần đúng 1 HDV trước READY. Trùng giờ với tour APPROVED+ sẽ bị chặn khi gán xe.
      </p>

      {loadingBoard ? (
        <p className="flex items-center gap-2 text-sm text-neutral-500">
          <InlineSpinner size={14} />
          Đang tải bảng gán HDV…
        </p>
      ) : null}

      {summary && summary.totalLoadedVehicles > 0 ? (
        <div
          className={`rounded-lg border px-3 py-2 text-sm ${
            summary.missingCount > 0
              ? 'border-amber-200 bg-amber-50 text-amber-900'
              : 'border-emerald-200 bg-emerald-50 text-emerald-900'
          }`}
        >
          Đã gán {summary.assignedCount}/{summary.totalLoadedVehicles} xe có học sinh.
          {summary.missingCount > 0 ? (
            <button
              type="button"
              className="ml-2 underline"
              onClick={() => scrollToVehicle(summary.missingVehicleIds?.[0])}
            >
              Xem xe thiếu HDV
            </button>
          ) : null}
        </div>
      ) : null}

      {canEdit ? (
        <section className="space-y-2">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h3 className="text-sm font-semibold text-neutral-900">Chọn HDV từ danh sách</h3>
            <Button size="sm" variant="outline" icon={<Plus size={14} />} onClick={() => setShowNewCard((v) => !v)}>
              Thêm HDV mới
            </Button>
          </div>
          <div className="overflow-hidden rounded-lg border border-neutral-200 bg-white">
            <div className="flex flex-wrap items-center gap-2 border-b border-neutral-100 px-2.5 py-2">
              <label className="flex min-w-[12rem] flex-1 items-center gap-2">
                <Search size={14} className="shrink-0 text-neutral-400" />
                <input
                  value={keyword}
                  onChange={(e) => setKeyword(e.target.value)}
                  placeholder="Lọc theo tên, SĐT, mã HDV..."
                  className="w-full text-sm outline-none"
                  aria-label="Lọc danh sách hướng dẫn viên"
                />
              </label>
              <label className="flex shrink-0 cursor-pointer items-center gap-1.5 text-[11px] text-neutral-600">
                <input
                  type="checkbox"
                  className="rounded border-neutral-300"
                  checked={availableOnly}
                  onChange={(e) => setAvailableOnly(e.target.checked)}
                />
                Chỉ hiện rảnh
              </label>
              {loadingCatalog ? <InlineSpinner size={12} /> : null}
            </div>
            {loadingCatalog ? (
              <p className="flex items-center gap-2 px-3 py-3 text-xs text-neutral-400">
                <InlineSpinner size={12} />
                Đang tải danh sách HDV…
              </p>
            ) : filteredGuides.length > 0 ? (
              <ul className="max-h-52 divide-y divide-neutral-100 overflow-y-auto">
                {filteredGuides.map((g) => {
                  const badge = availabilityBadge(g.availabilityStatus)
                  const adding = addingGuideId === g.id
                  const busy = g.availabilityStatus && g.availabilityStatus !== 'AVAILABLE'
                  return (
                    <li key={g.id}>
                      <button
                        type="button"
                        disabled={Boolean(addingGuideId)}
                        onClick={() => handleSelectExisting(g)}
                        className="block w-full px-3 py-2 text-left hover:bg-neutral-50 disabled:opacity-60"
                      >
                        <div className="flex items-center justify-between gap-2">
                          <div className="min-w-0">
                            <p className="truncate text-sm font-medium text-neutral-900">{displayPersonName(g.fullName, g.fullNameMasked)}</p>
                            <p className="truncate text-[11px] text-neutral-500">
                              {[g.guideCode, g.phoneNumber].filter(Boolean).join(' · ')}
                              {busy && g.summary ? ` · ${g.summary}` : ''}
                            </p>
                            {adding ? (
                              <p className="mt-0.5 flex items-center gap-1.5 text-[11px] text-sky-700">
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
                    </li>
                  )
                })}
              </ul>
            ) : (
              <p className="px-3 py-3 text-xs text-neutral-400">
                {keyword.trim() || availableOnly
                  ? 'Không có HDV nào khớp bộ lọc.'
                  : selectableGuides.length === 0
                    ? 'Tất cả HDV đã có trong chuyến, hoặc chưa có HDV nào trong hệ thống.'
                    : 'Không có HDV phù hợp.'}
              </p>
            )}
            {selectableGuides.length > 0 ? (
              <p className="border-t border-neutral-100 px-3 py-1.5 text-[11px] text-neutral-400">
                {filteredGuides.length}/{selectableGuides.length} HDV
                {filteredGuides.length > 6 ? ' · cuộn để xem thêm' : ''}
                {' · bấm một dòng để thêm vào chuyến'}
              </p>
            ) : null}
          </div>
        </section>
      ) : null}

      {showNewCard ? (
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
                Lưu vào chuyến
              </>
            )}
          </Button>
        </Card>
      ) : null}

      <section className="space-y-2">
        <h3 className="flex items-center gap-1.5 text-sm font-semibold text-neutral-900">
          <Bus size={15} className="text-sky-600" />
          Xe cần HDV
        </h3>
        {vehicles.length === 0 ? (
          <p className="text-xs text-neutral-400">
            Chưa có xe nào đang chở học sinh — xếp HS lên xe trước để kiểm tra HDV.
          </p>
        ) : (
          <ul className="space-y-2">
            {vehicles.map((v) => (
              <li key={v.id} id={`guide-slot-${v.id}`}>
                <Card className={!v.coverageOk ? 'border-amber-200' : undefined}>
                  <div className="flex flex-wrap items-start justify-between gap-3">
                    <div className="min-w-0">
                      <p className="truncate text-sm font-medium text-neutral-900">{v.label}</p>
                      <p className="text-xs text-neutral-500">
                        {v.studentCount} học sinh
                        {v.plateNumber ? ` · ${v.plateNumber}` : ''}
                      </p>
                    </div>
                    {v.guide ? (
                      <div className="flex flex-wrap items-center gap-2">
                        <div className="text-right">
                          <p className="text-sm font-medium text-violet-800">{displayPersonName(v.guide.fullName, v.guide.fullNameMasked)}</p>
                          <p className="text-xs text-neutral-500">{v.guide.phone || v.guide.phoneMasked || '—'}</p>
                        </div>
                        {canEdit ? (
                          <Button
                            size="sm"
                            variant="ghost"
                            disabled={clearingVehicleId === v.id}
                            onClick={() => handleClearGuide(v.id)}
                          >
                            {clearingVehicleId === v.id ? 'Đang gỡ…' : 'Gỡ'}
                          </Button>
                        ) : null}
                      </div>
                    ) : canEdit ? (
                      <select
                        value=""
                        disabled={placingVehicleId === v.id || unassignedGuides.length === 0}
                        onChange={(e) => {
                          const accompanyingId = e.target.value
                          e.target.value = ''
                          if (!accompanyingId) return
                          const guide = unassignedGuides.find((g) => g.accompanyingId === accompanyingId)
                          if (guide?.placeBlocked) {
                            toast.error(guide.summary || 'HDV đang trùng giờ / đang thực thi tour khác.')
                            return
                          }
                          void handlePlaceGuide(v.id, { accompanyingId })
                        }}
                        className="rounded-lg border border-neutral-300 px-2.5 py-1.5 text-xs disabled:bg-neutral-50"
                        title="Gán HDV cho xe"
                      >
                        <option value="">
                          {placingVehicleId === v.id
                            ? 'Đang gán…'
                            : unassignedGuides.length === 0
                              ? 'Thêm HDV vào chuyến trước'
                              : '+ Gán HDV cho xe...'}
                        </option>
                        {unassignedGuides.map((g) => (
                          <option
                            key={g.accompanyingId}
                            value={g.accompanyingId}
                            disabled={g.placeBlocked}
                          >
                            {displayPersonName(g.fullName, g.fullNameMasked, g.phone || g.phoneMasked || '—')}
                            {g.placeBlocked ? ` — ${g.summary || 'bị chặn'}` : ''}
                          </option>
                        ))}
                      </select>
                    ) : (
                      <p className="text-xs text-amber-700">Chưa gán HDV</p>
                    )}
                  </div>
                </Card>
              </li>
            ))}
          </ul>
        )}
      </section>

      <section className="space-y-2">
        <h3 className="flex items-center gap-1.5 text-sm font-semibold text-neutral-900">
          <UserCog size={15} className="text-violet-600" />
          HDV trong chuyến
        </h3>
        {guidesOnPlan.length === 0 ? (
          <p className="py-2 text-center text-xs text-neutral-400">Chưa có HDV nào trong chuyến này.</p>
        ) : (
          <ul className="divide-y divide-neutral-100 rounded-lg border border-neutral-200 bg-white">
            {guidesOnPlan.map((g) => {
              const badge = availabilityBadge(g.availabilityStatus)
              return (
                <li
                  key={g.accompanyingId}
                  className="flex flex-wrap items-center justify-between gap-2 px-3 py-2.5"
                >
                  <div className="min-w-0">
                    <p className="truncate text-sm font-medium text-neutral-900">
                      {displayPersonName(g.fullName, g.fullNameMasked, g.phone || g.phoneMasked || '—')}
                    </p>
                    <p className="text-xs text-neutral-500">
                      {g.phone || g.phoneMasked || '—'}
                      {g.vehicleLabel ? ` · ${g.vehicleLabel}` : ' · Chưa xếp xe'}
                    </p>
                  </div>
                  <div className="flex items-center gap-2">
                    <span
                      className={`rounded-full border px-2 py-0.5 text-[10px] font-semibold ${badge.className}`}
                      title={g.summary || ''}
                    >
                      {badge.label}
                    </span>
                    {canEdit ? (
                      <button
                        type="button"
                        disabled={removingGuideId === g.accompanyingId}
                        onClick={() => handleRemoveFromPlan(g)}
                        className="text-neutral-400 hover:text-red-500 disabled:opacity-50"
                        title="Xoá khỏi chuyến"
                      >
                        {removingGuideId === g.accompanyingId ? (
                          <InlineSpinner size={14} />
                        ) : (
                          <Trash2 size={15} />
                        )}
                      </button>
                    ) : null}
                  </div>
                </li>
              )
            })}
          </ul>
        )}
      </section>
    </div>
  )
}

export default GuideAssignmentTab
