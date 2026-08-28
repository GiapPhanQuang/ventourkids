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

function GuideAssignmentTab({ plan, canEdit, reload }) {
  const [board, setBoard] = useState(null)
  const [loadingBoard, setLoadingBoard] = useState(true)
  const [keyword, setKeyword] = useState('')
  const [searchResults, setSearchResults] = useState([])
  const [searching, setSearching] = useState(false)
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

  useEffect(() => {
    void loadBoard()
  }, [loadBoard])

  const refresh = async () => {
    await loadBoard()
    reload?.()
  }

  useEffect(() => {
    const term = keyword.trim()
    const timer = setTimeout(() => {
      if (term.length < 2) {
        setSearchResults([])
        setSearching(false)
        return
      }
      setSearching(true)
      searchTourGuideAvailability(plan.id, { keyword: term, intent: 'SEARCH' })
        .then((results) => setSearchResults(results.filter((g) => !linkedProfileIds.has(g.id))))
        .catch(() => setSearchResults([]))
        .finally(() => setSearching(false))
    }, 300)
    return () => clearTimeout(timer)
  }, [keyword, plan.id, linkedProfileIds])

  const handleSelectExisting = async (guide) => {
    setAddingGuideId(guide.id)
    try {
      await rosterApi.addPlanGuide(plan.bookingId, { registryGuideId: guide.id })
      toast.success(`Đã thêm ${guide.fullName} vào chuyến.`)
      setKeyword('')
      setSearchResults([])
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
            {keyword.trim().length >= 2 ? (
              <div className="absolute z-10 mt-1 w-[22rem] max-w-[90vw] rounded-lg border border-neutral-200 bg-white shadow-lg">
                {searching ? (
                  <p className="flex items-center gap-2 px-3 py-2 text-xs text-neutral-400">
                    <InlineSpinner size={12} />
                    Đang tìm...
                  </p>
                ) : searchResults.length > 0 ? (
                  searchResults.map((g) => {
                    const badge = availabilityBadge(g.availabilityStatus)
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
            ) : null}
          </div>
          <Button size="sm" variant="outline" icon={<Plus size={14} />} onClick={() => setShowNewCard((v) => !v)}>
            Thêm HDV
          </Button>
        </div>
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
                          <p className="text-sm font-medium text-violet-800">{v.guide.fullName}</p>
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
                            {g.fullName || g.phone || g.phoneMasked}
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
                      {g.fullName || g.phone || g.phoneMasked}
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
