import { useEffect, useMemo, useState } from 'react'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import {
  bookingRequiresPhoneProxy,
  phoneProxyAttestationCopy,
} from '../../booking/utils/bookingChannel'
import {
  AUTHORIZATION_SCOPE_LABELS,
  AUTHORIZATION_SCOPES,
  recordAuthorizationsBySchool,
  recordAuthorizationsByStaff,
} from '../api/authorizationRecordApi'

/**
 * School-managed paper consent — record FACE_ATTENDANCE for selected students.
 * mode: 'school' (School Rep ONLINE only) | 'staff' (Ops/Sale; phone attestation when required)
 *
 * Pass `booking` (preferred) or legacy `bookingChannel` + `representativeHasAccount`.
 */
export default function RecordAuthorizationDialog({
  open,
  onClose,
  operationPlanId,
  students = [],
  booking,
  bookingChannel,
  representativeHasAccount,
  mode = 'staff',
  onSuccess,
}) {
  const [scopes, setScopes] = useState(() =>
    Object.fromEntries(AUTHORIZATION_SCOPES.map((s) => [s, true])),
  )
  const [phoneConfirmed, setPhoneConfirmed] = useState(false)
  const [note, setNote] = useState('')
  const [saving, setSaving] = useState(false)

  const resolvedBooking = booking || {
    channel: bookingChannel,
    representativeHasAccount,
  }
  const isOffline = resolvedBooking.channel === 'OFFLINE'
  // School mode is ONLINE-only (BE AUTHZ_OFFLINE_USE_PROXY).
  const effectiveMode = mode === 'school' && !isOffline ? 'school' : 'staff'
  const needsPhoneAttestation =
    effectiveMode === 'staff' && bookingRequiresPhoneProxy(resolvedBooking)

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
    if (mode === 'school' && isOffline) {
      toast.error('Booking OFFLINE — ủy quyền ghi nhận bởi Sales/Ops kèm xác nhận điện thoại.')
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
      if (effectiveMode === 'school') {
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
          Trường đã thu giấy ngoài app. Ghi đồng thuận điểm danh khuôn mặt theo từng học sinh đã chọn
          {students.length ? ` (${students.length})` : ''}.
          {names.length ? (
            <span className="mt-1 block text-neutral-500">
              {names.join(', ')}
              {students.length > names.length ? ` +${students.length - names.length}` : ''}
            </span>
          ) : null}
        </p>

        {mode === 'school' && isOffline ? (
          <p className="rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-xs text-amber-900">
            Booking OFFLINE — nhà trường không ghi ủy quyền trên portal. Nhờ Sales/Ops ghi nhận hộ kèm
            xác nhận điện thoại.
          </p>
        ) : null}

        <div className="space-y-2 rounded-lg border border-neutral-200 p-3">
          {AUTHORIZATION_SCOPES.map((scope) => (
            <label key={scope} className="flex items-center gap-2 text-sm text-neutral-800">
              <input
                type="checkbox"
                checked={Boolean(scopes[scope])}
                onChange={(e) =>
                  setScopes((prev) => ({ ...prev, [scope]: e.target.checked }))
                }
                disabled={mode === 'school' && isOffline}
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
            <p className="text-xs text-neutral-600">{phoneProxyAttestationCopy(resolvedBooking)}</p>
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
          <Button
            type="button"
            size="sm"
            onClick={handleSave}
            disabled={saving || students.length === 0 || (mode === 'school' && isOffline)}
          >
            {saving ? 'Đang lưu…' : 'Lưu ủy quyền'}
          </Button>
        </div>
      </div>
    </div>
  )
}
