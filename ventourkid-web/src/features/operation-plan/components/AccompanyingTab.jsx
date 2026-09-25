import { useCallback, useEffect, useMemo, useState } from 'react'
import { toast } from 'sonner'
import { MessageSquare, Pencil, Plus, Trash2, Users2 } from 'lucide-react'

import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import EmptyState from '../../../shared/components/ui/EmptyState'
import { useAuthStore } from '../../auth/store/authStore'
import { canInviteParents } from '../../auth/accessControl'
import { assignAccompanyingVehicle } from '../api/operationVehicleApi'
import { rosterApi } from '../../roster/api/rosterApi'
import { fieldInvitationApi } from '../../roster/api/parentInvitationApi'
import InviteFieldAdultDialog from '../../roster/components/InviteFieldAdultDialog'
import AccompanyingFormDialog from '../../roster/components/AccompanyingFormDialog'
import { accompanyingRoleLabel, displayPersonName } from '../../roster/constants'
import { OpPlanTabSkeleton } from './OpPlanLoadingSkeleton'

const INVITABLE_ROLES = new Set(['TEACHER', 'HOMEROOM_TEACHER', 'ACCOMPANYING_PARENT'])

const INVITE_OUTCOME_LABEL = {
  INVITED: 'Đã mời',
  RESENT: 'Gửi lại',
  LINKED_EXISTING: 'Đã liên kết',
  LINKED_EXISTING_ACTIVE: 'Đã liên kết',
  SKIPPED_NO_PHONE: 'Thiếu SĐT',
  SKIPPED_NO_CONTACT: 'Thiếu email/SĐT',
  SKIPPED_ROLE: 'Không mời (role)',
  FAILED: 'Lỗi',
  NOT_INVITED: 'Chưa mời',
}

function groupByClass(people) {
  const map = new Map()
  for (const p of people) {
    const key = p.assignedClassName || 'Chưa gán lớp'
    if (!map.has(key)) map.set(key, [])
    map.get(key).push(p)
  }
  return [...map.entries()].sort(([a], [b]) => a.localeCompare(b, 'vi'))
}

/**
 * GV/PH/y tế đi kèm — HDV (participantRole=TOUR_GUIDE) tách sang tab "Hướng dẫn viên" riêng
 * (2026-07-24, cùng đặc thù với HDV registry chính thức, xem GuideAssignmentTab).
 */
function AccompanyingRow({
  adult,
  plan,
  canEdit,
  reload,
  canInvite,
  selected,
  onToggleSelect,
  inviteOutcome,
  dualRoleHint,
  onEdit,
  onDelete,
  deleting,
  canManage,
}) {
  const invitable = INVITABLE_ROLES.has(adult.participantRole)

  const handleChange = async (e) => {
    try {
      await assignAccompanyingVehicle(plan.id, adult.id, { operationVehicleId: e.target.value || null })
      reload()
    } catch (error) {
      toast.error(error?.message || 'Xếp xe không thành công.')
    }
  }

  return (
    <div className="flex flex-col items-stretch justify-between gap-3 border-b border-neutral-100 py-2.5 last:border-0 sm:flex-row sm:items-center">
      <div className="flex min-w-0 items-start gap-2">
        {canInvite && invitable ? (
          <input
            type="checkbox"
            className="mt-1"
            checked={selected}
            onChange={() => onToggleSelect?.(adult.id)}
            aria-label={`Chọn ${displayPersonName(adult.fullName, adult.fullNameMasked, 'người đi kèm')}`}
          />
        ) : canInvite ? (
          <span className="mt-1 w-4" />
        ) : null}
        <div className="min-w-0">
          <p className="truncate text-sm font-medium text-neutral-900">{displayPersonName(adult.fullName, adult.fullNameMasked)}</p>
          <p className="text-xs text-neutral-500">
            {accompanyingRoleLabel(adult.participantRole)}
            {adult.assignedClassName ? ` · ${adult.assignedClassName}` : ''}
            {adult.phone || adult.phoneMasked ? ` · ${adult.phone || adult.phoneMasked}` : ''}
            {adult.email ? ` · ${adult.email}` : ''}
          </p>
          <div className="mt-1 flex flex-wrap gap-1">
            {inviteOutcome ? (
              <span className="rounded bg-sky-50 px-1.5 py-0.5 text-[10px] font-medium text-sky-700">
                {INVITE_OUTCOME_LABEL[inviteOutcome] || inviteOutcome}
              </span>
            ) : null}
            {dualRoleHint ? (
              <span className="rounded bg-amber-50 px-1.5 py-0.5 text-[10px] font-medium text-amber-800">
                {dualRoleHint}
              </span>
            ) : null}
          </div>
        </div>
      </div>
      <div className="flex shrink-0 items-center justify-end gap-1">
        <select
          value={adult.operationVehicleId || ''}
          disabled={!canEdit}
          onChange={handleChange}
          className="w-full rounded-lg border border-neutral-300 px-2 py-1 text-xs disabled:bg-neutral-50 sm:w-40"
        >
          <option value="">Chưa xếp xe</option>
          {plan.vehicles.map((v) => (
            <option key={v.id} value={v.id}>
              {v.externalLabel || v.vehicleType}
              {v.plateNumber ? ` (${v.plateNumber})` : ''}
              {v.externalLabel && v.vehicleType ? ` · ${v.vehicleType}` : ''}
            </option>
          ))}
        </select>
        {canManage ? (
          <>
            <button
              type="button"
              className="rounded-lg p-1.5 text-neutral-500 hover:bg-neutral-100 hover:text-neutral-900"
              onClick={() => onEdit?.(adult)}
              aria-label={`Sửa ${displayPersonName(adult.fullName, adult.fullNameMasked, 'người đi kèm')}`}
              title="Sửa"
            >
              <Pencil size={14} />
            </button>
            <button
              type="button"
              className="rounded-lg p-1.5 text-neutral-500 hover:bg-red-50 hover:text-red-600 disabled:opacity-50"
              onClick={() => onDelete?.(adult)}
              disabled={deleting}
              aria-label={`Xoá ${displayPersonName(adult.fullName, adult.fullNameMasked, 'người đi kèm')}`}
              title="Xoá"
            >
              <Trash2 size={14} />
            </button>
          </>
        ) : null}
      </div>
    </div>
  )
}

function ClassGroupedAdults({
  people,
  plan,
  canEdit,
  reload,
  emptyText,
  canInvite,
  selectedIds,
  onToggleSelect,
  inviteStatusMap,
  dualRoleByAdultId,
  onEdit,
  onDelete,
  deletingId,
  canManage,
}) {
  const groups = groupByClass(people)

  if (people.length === 0) {
    return <p className="py-4 text-center text-xs text-neutral-400">{emptyText}</p>
  }

  return (
    <div className="mt-2 space-y-3">
      {groups.map(([className, members]) => (
        <div key={className}>
          <div className="mb-1 flex flex-wrap items-center gap-2">
            <p className="text-xs font-semibold text-neutral-700">
              Lớp {className} · {members.length}
            </p>
          </div>
          {members.map((a) => (
            <AccompanyingRow
              key={a.id}
              adult={a}
              plan={plan}
              canEdit={canEdit}
              reload={reload}
              canInvite={canInvite}
              selected={selectedIds?.has(a.id)}
              onToggleSelect={onToggleSelect}
              inviteOutcome={inviteStatusMap?.[a.id]}
              dualRoleHint={dualRoleByAdultId?.[a.id]}
              onEdit={onEdit}
              onDelete={onDelete}
              deleting={deletingId === a.id}
              canManage={canManage}
            />
          ))}
        </div>
      ))}
    </div>
  )
}

function AccompanyingTab({
  plan,
  accompanying,
  canEdit,
  canManageRoster = canEdit,
  reload,
  loadingAccompanying = false,
}) {
  const user = useAuthStore((state) => state.user)
  const canInvite = canInviteParents(user)
  const [selectedIds, setSelectedIds] = useState(() => new Set())
  const [inviteStatusMap, setInviteStatusMap] = useState({})
  const [studentParentPhones, setStudentParentPhones] = useState(() => new Set())
  const [adultInviteModal, setAdultInviteModal] = useState({ open: false, isResend: false })
  const [adultForm, setAdultForm] = useState({ open: false, adult: null })
  const [deletingId, setDeletingId] = useState(null)

  const people = accompanying.filter((a) => a.participantRole !== 'TOUR_GUIDE')
  const canManage = canManageRoster && !plan.rosterLockedAt

  const loadInviteStatuses = useCallback(async () => {
    if (!canInvite || !plan.id) {
      setInviteStatusMap({})
      return
    }
    try {
      const invites = await fieldInvitationApi.listFieldInvitations(plan.id)
      const map = {}
      for (const inv of invites || []) {
        if (inv.accompanyingId) map[inv.accompanyingId] = inv.outcome
      }
      setInviteStatusMap(map)
    } catch {
      setInviteStatusMap({})
    }
  }, [canInvite, plan.id])

  const loadStudentPhones = useCallback(async () => {
    if (!plan.bookingId) {
      setStudentParentPhones(new Set())
      return
    }
    try {
      const data = await rosterApi.listStudents(plan.bookingId, {
        status: 'ACTIVE',
        page: 0,
        size: 500,
      })
      const phones = new Set()
      for (const s of data.content || []) {
        const phone = s.parentPhone || s.parentPhoneMasked
        if (phone) phones.add(phone)
      }
      setStudentParentPhones(phones)
    } catch {
      setStudentParentPhones(new Set())
    }
  }, [plan.bookingId])

  useEffect(() => {
    void loadInviteStatuses()
    void loadStudentPhones()
    setSelectedIds(new Set())
  }, [loadInviteStatuses, loadStudentPhones, accompanying.length])

  const dualRoleByAdultId = useMemo(() => {
    const map = {}
    for (const a of people) {
      if (a.participantRole !== 'ACCOMPANYING_PARENT') continue
      const phone = a.phone || a.phoneMasked
      if (phone && studentParentPhones.has(phone)) {
        map[a.id] = 'Cũng là PH của HS trên chuyến'
      }
    }
    return map
  }, [people, studentParentPhones])

  const toggleSelect = (id) => {
    setSelectedIds((prev) => {
      const next = new Set(prev)
      if (next.has(id)) next.delete(id)
      else next.add(id)
      return next
    })
  }

  const selectedAdults = useMemo(
    () => people.filter((a) => selectedIds.has(a.id)),
    [people, selectedIds],
  )

  const handleDelete = async (adult) => {
    const name = displayPersonName(adult.fullName, adult.fullNameMasked, 'người đi kèm này')
    if (!window.confirm(`Xoá ${name} khỏi danh sách người đi kèm?`)) return
    setDeletingId(adult.id)
    try {
      await rosterApi.deleteAccompanying(plan.bookingId, adult.id)
      toast.success('Đã xoá người đi kèm.')
      await reload?.()
    } catch (error) {
      toast.error(error?.message || 'Không xoá được người đi kèm.')
    } finally {
      setDeletingId(null)
    }
  }

  const listProps = {
    plan,
    canEdit,
    canManage,
    reload,
    canInvite,
    selectedIds,
    onToggleSelect: toggleSelect,
    inviteStatusMap,
    dualRoleByAdultId,
    onEdit: (adult) => setAdultForm({ open: true, adult }),
    onDelete: handleDelete,
    deletingId,
  }

  if (loadingAccompanying) {
    return <OpPlanTabSkeleton label="Đang tải người đi kèm…" />
  }

  if (people.length === 0) {
    return (
      <div className="space-y-3">
        {canManage ? (
          <div className="flex justify-end">
            <Button size="sm" icon={<Plus size={14} />} onClick={() => setAdultForm({ open: true, adult: null })}>
              Thêm người đi kèm
            </Button>
          </div>
        ) : null}
        <EmptyState
          icon={Users2}
          title="Chưa có người lớn đi kèm"
          description={
            canManage
              ? 'Người lớn đi kèm — import cùng file danh sách phân xe hoặc thêm phụ huynh/giáo viên trực tiếp tại đây.'
              : 'Danh sách đã chốt — không thêm tay giáo viên/phụ huynh.'
          }
        />
        <AccompanyingFormDialog
          open={adultForm.open}
          bookingId={plan.bookingId}
          vehicles={plan.vehicles}
          adult={adultForm.adult}
          onClose={() => setAdultForm({ open: false, adult: null })}
          onSaved={reload}
        />
      </div>
    )
  }

  const unassigned = people.filter((a) => !a.operationVehicleId)

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <p className="text-xs text-neutral-500">
          Giáo viên/phụ huynh đi kèm — phân xe cùng học sinh qua tab Phân xe.
        </p>
        <div className="flex flex-wrap items-center gap-2">
          {canManage ? (
            <Button
              size="sm"
              icon={<Plus size={14} />}
              onClick={() => setAdultForm({ open: true, adult: null })}
            >
              Thêm người đi kèm
            </Button>
          ) : null}
          {canInvite && (
            <>
              <Button
                size="sm"
                variant="outline"
                icon={<MessageSquare size={14} />}
                disabled={selectedIds.size === 0}
                onClick={() => setAdultInviteModal({ open: true, isResend: false })}
              >
                Mời cài app ({selectedIds.size})
              </Button>
              <Button
                size="sm"
                variant="ghost"
                disabled={selectedIds.size === 0}
                onClick={() => setAdultInviteModal({ open: true, isResend: true })}
              >
                Gửi lại
              </Button>
            </>
          )}
        </div>
      </div>
      {unassigned.length > 0 && (
        <p className="rounded-lg bg-amber-50 px-4 py-2.5 text-sm text-amber-700">
          {unassigned.length} người chưa xếp xe.
        </p>
      )}
      <div className="grid gap-4 lg:grid-cols-2">
        <Card>
          <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">
            Chưa xếp xe ({unassigned.length})
          </p>
          <ClassGroupedAdults
            people={unassigned}
            emptyText="Tất cả đã được xếp xe."
            {...listProps}
          />
        </Card>
        {plan.vehicles.map((vehicle) => {
          const members = people.filter((a) => a.operationVehicleId === vehicle.id)
          return (
            <Card key={vehicle.id}>
              <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">
                {vehicle.externalLabel || vehicle.vehicleType}
                {vehicle.plateNumber ? ` (${vehicle.plateNumber})` : ''} ({members.length})
              </p>
              <ClassGroupedAdults
                people={members}
                emptyText="Chưa có ai trên xe."
                {...listProps}
              />
            </Card>
          )
        })}
      </div>

      {canInvite && (
        <InviteFieldAdultDialog
          open={adultInviteModal.open}
          onClose={() => setAdultInviteModal({ open: false, isResend: false })}
          operationPlanId={plan.id}
          isResend={adultInviteModal.isResend}
          selectedAdults={selectedAdults}
          onSuccess={() => {
            void loadInviteStatuses()
            setSelectedIds(new Set())
          }}
        />
      )}
      <AccompanyingFormDialog
        open={adultForm.open}
        bookingId={plan.bookingId}
        vehicles={plan.vehicles}
        adult={adultForm.adult}
        onClose={() => setAdultForm({ open: false, adult: null })}
        onSaved={reload}
      />
    </div>
  )
}

export default AccompanyingTab
