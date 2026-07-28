import { useState } from 'react'
import { toast } from 'sonner'
import { Lock } from 'lucide-react'

import Button from '../../../shared/components/ui/Button'
import { lockOperationPlanRoster } from '../api/operationPlanApi'

export default function LockRosterButton({ plan, booking, canEdit, studentCount, reload }) {
  const [loading, setLoading] = useState(false)
  const [dialogOpen, setDialogOpen] = useState(false)
  const [phoneConfirmed, setPhoneConfirmed] = useState(false)
  const [note, setNote] = useState('')

  const needsPhoneAttestation =
    booking?.channel === 'OFFLINE' || !plan.schoolRosterConfirmedAt

  const useDialog =
    booking?.channel === 'OFFLINE' ||
    (booking?.channel !== 'OFFLINE' && !plan.schoolRosterConfirmedAt)

  if (plan.rosterLockedAt) {
    return (
      <div className="flex flex-wrap items-center gap-2">
        <span className="inline-flex items-center gap-1.5 rounded-lg bg-emerald-50 px-3 py-1.5 text-xs font-medium text-emerald-700">
          <Lock size={14} />
          Đã chốt danh sách ({new Date(plan.rosterLockedAt).toLocaleString('vi-VN')})
        </span>
        {plan.schoolRosterConfirmedAt ? (
          <span className="rounded-lg bg-sky-50 px-2.5 py-1 text-[11px] font-medium text-sky-800">
            {plan.schoolRosterConfirmationChannel === 'PHONE_PROXY'
              ? 'Xác nhận hộ (ĐT)'
              : 'Trường đã xác nhận sĩ số'}
          </span>
        ) : null}
      </div>
    )
  }

  if (!canEdit) {
    return plan.schoolRosterConfirmedAt ? (
      <span className="rounded-lg bg-sky-50 px-2.5 py-1 text-[11px] font-medium text-sky-800">
        {plan.schoolRosterConfirmationChannel === 'PHONE_PROXY'
          ? 'Xác nhận hộ (ĐT) — chờ chốt danh sách'
          : 'Trường đã xác nhận sĩ số — chờ Ops chốt'}
      </span>
    ) : null
  }

  const doLock = async (payload) => {
    setLoading(true)
    try {
      await lockOperationPlanRoster(plan.id, payload)
      toast.success('Đã chốt danh sách học sinh.')
      setDialogOpen(false)
      reload()
    } catch (error) {
      toast.error(error?.message || 'Chốt danh sách không thành công.')
    } finally {
      setLoading(false)
    }
  }

  const handleClick = () => {
    if (useDialog) {
      setPhoneConfirmed(false)
      setNote('')
      setDialogOpen(true)
      return
    }
    void doLock({})
  }

  const handleConfirmDialog = () => {
    if (needsPhoneAttestation && booking?.channel === 'OFFLINE' && !phoneConfirmed) {
      toast.error('Cần xác nhận đã liên hệ trường qua điện thoại/tin nhắn.')
      return
    }
    if (booking?.channel !== 'OFFLINE' && !plan.schoolRosterConfirmedAt) {
      toast.error('Trường chưa xác nhận sĩ số trên web. Nhờ School Rep xác nhận, hoặc dùng kênh OFFLINE.')
      return
    }
    void doLock({
      schoolConfirmedViaPhone: booking?.channel === 'OFFLINE' ? true : undefined,
      confirmationNote: note.trim() || undefined,
    })
  }

  return (
    <>
      <div className="flex flex-wrap items-center gap-2">
        {plan.schoolRosterConfirmedAt ? (
          <span className="rounded-lg bg-sky-50 px-2.5 py-1 text-[11px] font-medium text-sky-800">
            {plan.schoolRosterConfirmationChannel === 'PHONE_PROXY'
              ? 'Xác nhận hộ (ĐT)'
              : 'Trường đã xác nhận sĩ số'}
          </span>
        ) : (
          <span className="rounded-lg bg-amber-50 px-2.5 py-1 text-[11px] font-medium text-amber-800">
            Chưa xác nhận sĩ số
          </span>
        )}
        <Button
          variant="outline"
          size="sm"
          icon={<Lock size={14} />}
          onClick={handleClick}
          disabled={loading || studentCount === 0}
          title={studentCount === 0 ? 'Chưa có học sinh nào để chốt' : undefined}
        >
          {loading ? 'Đang chốt...' : 'Chốt danh sách'}
        </Button>
      </div>

      {dialogOpen ? (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/40 p-4">
          <div className="w-full max-w-md space-y-3 rounded-xl bg-white p-4 shadow-xl">
            <h3 className="text-sm font-semibold text-neutral-900">Chốt danh sách học sinh</h3>
            {booking?.channel === 'OFFLINE' ? (
              <>
                <p className="text-xs text-neutral-600">
                  Booking OFFLINE — trường không dùng web. Xác nhận đã đối chiếu sĩ số với trường qua
                  điện thoại hoặc tin nhắn trước khi chốt.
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
                <label className="block text-xs text-neutral-500">
                  Ghi chú (tuỳ chọn)
                  <textarea
                    value={note}
                    onChange={(e) => setNote(e.target.value)}
                    rows={2}
                    className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm"
                    placeholder="Ví dụ: Đã gọi cô Mai — xác nhận 45 HS"
                  />
                </label>
              </>
            ) : (
              <p className="text-xs text-amber-700">
                Booking ONLINE — cần School Rep bấm &quot;Xác nhận sĩ số&quot; trên web trước khi Ops
                chốt danh sách.
              </p>
            )}
            <div className="flex justify-end gap-2 pt-1">
              <Button type="button" size="sm" variant="ghost" onClick={() => setDialogOpen(false)} disabled={loading}>
                Huỷ
              </Button>
              <Button
                type="button"
                size="sm"
                onClick={handleConfirmDialog}
                disabled={loading || (booking?.channel !== 'OFFLINE' && !plan.schoolRosterConfirmedAt)}
              >
                {loading ? 'Đang chốt…' : 'Xác nhận chốt'}
              </Button>
            </div>
          </div>
        </div>
      ) : null}
    </>
  )
}
