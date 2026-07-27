import { useEffect, useMemo, useState } from 'react'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import {
  AUTHORIZATION_SCOPE_LABELS,
  AUTHORIZATION_SCOPES,
  recordAuthorizationsBySchool,
  recordAuthorizationsByStaff,
} from '../api/authorizationRecordApi'

/**
 * School-managed paper consent (BR-23/24) — record 4 scopes for selected students.
 * mode: 'school' (School Rep ONLINE) | 'staff' (Ops/Sale; OFFLINE needs phone attestation)
 */
export default function RecordAuthorizationDialog({
  open,
  onClose,
  operationPlanId,
  students = [],
  bookingChannel,
  mode = 'staff',
  onSuccess,
}) {
  const [scopes, setScopes] = useState(() =>
    Object.fromEntries(AUTHORIZATION_SCOPES.map((s) => [s, true])),
  )
  const [phoneConfirmed, setPhoneConfirmed] = useState(false)
  const [note, setNote] = useState('')
  const [saving, setSaving] = useState(false)

  const needsPhoneAttestation = mode === 'staff' && bookingChannel === 'OFFLINE'

  useEffect(() => {
    if (!open) return
    setScopes(Object.fromEntries(AUTHORIZATION_SCOPES.map((s) => [s, true])))
    setPhoneConfirmed(false)
    setNote('')
  }, [open])

  const names = useMemo(
    () =>
      students
        .slice(0, 5)
        .map((s) => s.fullName || s.fullNameMasked || s.id?.slice(0, 8))
        .filter(Boolean),
    [students],
  )

  if (!open) return null

  const handleSave = async () => {
    if (!operationPlanId || students.length === 0) {
      toast.error('Chọn ít nhất một học sinh.')
      return
    }
    if (needsPhoneAttestation && !phoneConfirmed) {
      toast.error('Cần xác nhận đã liên hệ trường qua điện thoại/tin nhắn.')
      return
    }

    const records = []
    for (const student of students) {
      for (const scope of AUTHORIZATION_SCOPES) {
        records.push({
          rosterStudentId: student.id,
          scope,
          authorized: Boolean(scopes[scope]),
        })
      }
    }

    setSaving(true)
    try {
      const payload = {
        records,
        confirmationNote: note.trim() || undefined,
        schoolConfirmedViaPhone: needsPhoneAttestation ? true : undefined,
      }
      if (mode === 'school') {
        await recordAuthorizationsBySchool(operationPlanId, payload)
      } else {
        await recordAuthorizationsByStaff(operationPlanId, payload)
      }
      toast.success(`Đã ghi nhận ủy quyền cho ${students.length} học sinh.`)
      onSuccess?.()
      onClose?.()
    } catch (error) {
      toast.error(error?.message || 'Ghi nhận ủy quyền không thành công.')
    } finally {
      setSaving(false)
    }
  }

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/40 p-4">
      <div className="w-full max-w-lg space-y-3 rounded-xl bg-white p-4 shadow-xl">
        <h3 className="text-sm font-semibold text-neutral-900">Ghi nhận ủy quyền (giấy)</h3>
        <p className="text-xs text-neutral-600">
          Trường đã thu giấy ngoài app. Ghi 4 phạm vi theo từng học sinh đã chọn
          {students.length ? ` (${students.length})` : ''}.
          {names.length ? (
            <span className="mt-1 block text-neutral-500">
              {names.join(', ')}
              {students.length > names.length ? ` +${students.length - names.length}` : ''}
            </span>
          ) : null}
        </p>

        <div className="space-y-2 rounded-lg border border-neutral-200 p-3">
          {AUTHORIZATION_SCOPES.map((scope) => (
            <label key={scope} className="flex items-center gap-2 text-sm text-neutral-800">
              <input
                type="checkbox"
                checked={Boolean(scopes[scope])}
                onChange={(e) =>
                  setScopes((prev) => ({ ...prev, [scope]: e.target.checked }))
                }
              />
              {AUTHORIZATION_SCOPE_LABELS[scope] || scope}
            </label>
          ))}
          <p className="text-[11px] text-neutral-500">
            Bỏ tick = ghi nhận &quot;không ủy quyền&quot; cho scope đó (có thể cập nhật sau).
          </p>
        </div>

        {needsPhoneAttestation ? (
          <>
            <p className="text-xs text-neutral-600">
              Booking OFFLINE — xác nhận đã đối chiếu giấy ủy quyền với trường qua điện thoại hoặc tin
              nhắn.
            </p>
            <label className="flex items-start gap-2 text-xs text-neutral-800">
              <input
                type="checkbox"
                className="mt-0.5"
                checked={phoneConfirmed}
                onChange={(e) => setPhoneConfirmed(e.target.checked)}
              />
              Đã xác nhận với trường qua điện thoại/tin nhắn
            </label>
          </>
        ) : null}

        <label className="block text-xs text-neutral-500">
          Ghi chú (tuỳ chọn)
          <textarea
            value={note}
            onChange={(e) => setNote(e.target.value)}
            rows={2}
            className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm"
            placeholder="Ví dụ: Đã nhận bản scan giấy ủy quyền lớp 3A"
          />
        </label>

        <div className="flex justify-end gap-2 pt-1">
          <Button type="button" size="sm" variant="ghost" onClick={onClose} disabled={saving}>
            Huỷ
          </Button>
          <Button type="button" size="sm" onClick={handleSave} disabled={saving || students.length === 0}>
            {saving ? 'Đang lưu…' : 'Lưu ủy quyền'}
          </Button>
        </div>
      </div>
    </div>
  )
}
