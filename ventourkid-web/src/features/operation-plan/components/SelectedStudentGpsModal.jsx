import { useEffect, useMemo, useState } from 'react'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import InlineSpinner from '../../../shared/components/ui/InlineSpinner'
import { listTrackers } from '../../resource/api/trackerApi'
import {
  assignSelectedStudentTracker,
  listPlanTrackerAssignments,
} from '../api/opPlanTrackingApi'
import { buildStudentTrackerOptions } from '../utils/studentTrackerOptions'

export default function SelectedStudentGpsModal({ open, student, plan, onClose, onDone }) {
  const [deviceCode, setDeviceCode] = useState('')
  const [reason, setReason] = useState('')
  const [schoolConfirmed, setSchoolConfirmed] = useState(false)
  const [trackers, setTrackers] = useState([])
  const [assignments, setAssignments] = useState([])
  const [loadingTrackers, setLoadingTrackers] = useState(false)
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    if (!open || !plan?.id) return
    setDeviceCode('')
    setReason('')
    setSchoolConfirmed(false)
    setLoadingTrackers(true)
    Promise.all([
      listTrackers().then(
        (items) => (items || []).filter((item) => item.status === 'AVAILABLE' || item.status === 'IN_USE'),
      ),
      listPlanTrackerAssignments(plan.id).catch(() => []),
    ])
      .then(([trackerItems, assignmentItems]) => {
        setTrackers(trackerItems)
        setAssignments(assignmentItems)
      })
      .catch(() => {
        setTrackers([])
        setAssignments([])
      })
      .finally(() => setLoadingTrackers(false))
  }, [open, plan?.id, student?.id])

  const trackerOptions = useMemo(
    () => buildStudentTrackerOptions({
      trackers,
      plan,
      assignments,
      currentStudentId: student?.id,
    }),
    [trackers, plan, assignments, student?.id],
  )

  if (!open || !student) return null

  const handleSubmit = async (e) => {
    e.preventDefault()
    const selected = trackerOptions.find((t) => t.deviceCode === deviceCode)
    if (!deviceCode.trim()) {
      toast.error('Chọn thiết bị GPS.')
      return
    }
    if (selected?.disabled) {
      toast.error('Thiết bị này không thể gán cho học sinh.')
      return
    }
    if (!reason.trim()) {
      toast.error('Nhập lý do theo dõi học sinh.')
      return
    }
    if (!schoolConfirmed) {
      toast.error('Cần xác nhận nhà trường đã ủy quyền.')
      return
    }
    setSaving(true)
    try {
      await assignSelectedStudentTracker({
        deviceCode: deviceCode.trim(),
        operationPlanId: plan.id,
        rosterStudentId: student.id,
        selectedTrackerReason: reason.trim(),
        schoolConfirmedAuthorization: true,
      })
      toast.success('Đã gán GPS cho học sinh.')
      onDone?.()
      onClose?.()
    } catch (error) {
      toast.error(error?.message || 'Gán GPS không thành công.')
    } finally {
      setSaving(false)
    }
  }

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/40 p-4">
      <form onSubmit={handleSubmit} className="w-full max-w-md space-y-3 rounded-xl bg-white p-4 shadow-xl">
        <h3 className="text-sm font-semibold text-neutral-900">Gán GPS học sinh đặc biệt</h3>
        <p className="text-xs text-neutral-500">
          {student.fullName || student.fullNameMasked}
          {student.className ? ` · ${student.className}` : ''}
        </p>
        <label className="block text-xs text-neutral-500">
          <span className="flex items-center gap-1.5">
            Thiết bị GPS
            {loadingTrackers ? <InlineSpinner size={12} /> : null}
          </span>
          <select
            value={deviceCode}
            disabled={loadingTrackers || saving}
            onChange={(e) => setDeviceCode(e.target.value)}
            className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm disabled:bg-neutral-50 disabled:text-neutral-400"
          >
            <option value="">
              {loadingTrackers ? 'Đang tải thiết bị…' : '— Chọn thiết bị —'}
            </option>
            {trackerOptions.map((t) => (
              <option key={t.id || t.deviceCode} value={t.deviceCode} disabled={t.disabled}>
                {t.label || t.deviceCode}
              </option>
            ))}
          </select>
        </label>
        <p className="text-[11px] text-neutral-400">
          Thiết bị đang gắn xe hoặc đã reserve cho xe trong plan sẽ bị khoá, không chọn được.
        </p>
        <label className="block text-xs text-neutral-500">
          Lý do theo dõi
          <textarea
            value={reason}
            disabled={saving}
            onChange={(e) => setReason(e.target.value)}
            rows={2}
            className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm"
            placeholder="Ví dụ: HS cần theo dõi y tế theo yêu cầu nhà trường"
          />
        </label>
        <label className="flex items-start gap-2 text-xs text-neutral-700">
          <input
            type="checkbox"
            checked={schoolConfirmed}
            disabled={saving}
            onChange={(e) => setSchoolConfirmed(e.target.checked)}
            className="mt-0.5"
          />
          Nhà trường đã xác nhận ủy quyền gán GPS cho học sinh này
        </label>
        <div className="flex justify-end gap-2 pt-1">
          <Button type="button" size="sm" variant="ghost" onClick={onClose} disabled={saving}>
            Huỷ
          </Button>
          <Button type="submit" size="sm" disabled={saving || loadingTrackers || !deviceCode}>
            {saving ? (
              <>
                <InlineSpinner size={12} className="border-t-white" />
                Đang gán…
              </>
            ) : (
              'Gán GPS'
            )}
          </Button>
        </div>
      </form>
    </div>
  )
}
