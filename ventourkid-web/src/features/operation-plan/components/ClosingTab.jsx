import { useCallback, useEffect, useState } from 'react'
import {
  CheckCircle2,
  Flag,
  RefreshCw,
  FileText,
  XCircle,
  AlertTriangle,
} from 'lucide-react'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import { useAuthStore } from '../../auth/store/authStore'
import { hasAnyPermission, PERMISSIONS } from '../../auth/accessControl'
import {
  approveClosingReport,
  completeTourClosing,
  generateClosingReport,
  getTourClosingChecklist,
  getTourClosingReadyCheck,
  inspectClosingDevices,
  refreshClosingIncidents,
  rejectClosingReport,
  returnClosingDevices,
  confirmClosingHandover,
  confirmClosingFinalAttendance,
} from '../api/tourClosingApi'
import { OpPlanTableSkeleton } from './OpPlanLoadingSkeleton'
import { OP_PLAN_UI } from './opPlanUi'

const GATE_LABELS = {
  finalAttendance: 'Điểm danh cuối',
  handover: 'Bàn giao học sinh',
  devices: 'Thu hồi GPS',
  incidents: 'Sự cố đã chốt',
}

function GateRow({ code, ok }) {
  return (
    <div className="flex items-center justify-between rounded-lg border border-slate-200 px-3 py-2 text-sm">
      <span className="font-medium text-slate-800">{GATE_LABELS[code] || code}</span>
      {ok ? (
        <span className="inline-flex items-center gap-1 text-emerald-700">
          <CheckCircle2 size={16} /> OK
        </span>
      ) : (
        <span className="inline-flex items-center gap-1 text-amber-700">
          <XCircle size={16} /> Chưa đạt
        </span>
      )}
    </div>
  )
}

/**
 * WF5 Phase D — Operator closing checklist + complete + report.
 */
function ClosingTab({ plan, reload }) {
  const user = useAuthStore((s) => s.user)
  const canManage = hasAnyPermission(user, [
    PERMISSIONS.OPERATIONPLAN_MANAGE,
    PERMISSIONS.OPERATIONPLAN_APPROVE,
  ])

  const [checklist, setChecklist] = useState(null)
  const [ready, setReady] = useState(null)
  const [loading, setLoading] = useState(true)
  const [busy, setBusy] = useState(false)
  const [sessionId, setSessionId] = useState('')
  const [deviceCodes, setDeviceCodes] = useState('')

  const load = useCallback(async () => {
    try {
      const [c, r] = await Promise.all([
        getTourClosingChecklist(plan.id),
        getTourClosingReadyCheck(plan.id).catch(() => null),
      ])
      setChecklist(c)
      setReady(r)
    } catch (error) {
      toast.error(error?.message || 'Không tải được checklist đóng tour.')
      setChecklist(null)
      setReady(null)
    }
  }, [plan.id])

  useEffect(() => {
    setLoading(true)
    load().finally(() => setLoading(false))
  }, [load])

  const run = async (fn, successMsg) => {
    setBusy(true)
    try {
      await fn()
      if (successMsg) toast.success(successMsg)
      await load()
      reload?.()
    } catch (error) {
      const details = error?.details?.details
      const failed = details?.failedGates
      toast.error(
        failed?.length
          ? `${error.message}: ${failed.join(', ')}`
          : error?.message || 'Thao tác thất bại.',
      )
      await load()
    } finally {
      setBusy(false)
    }
  }

  if (loading || !checklist) {
    return <OpPlanTableSkeleton rows={6} />
  }

  const hardGates = ready?.hardGates || {
    finalAttendance: checklist.gates?.finalAttendance?.ok,
    handover: checklist.gates?.handover?.ok,
    devices: checklist.gates?.devices?.ok,
    incidents: checklist.gates?.incidents?.ok,
  }
  const isReady = ready?.ready ?? Object.values(hardGates).every(Boolean)
  const isCompleted = plan.status === 'COMPLETED' || checklist.status === 'COMPLETED'
  const vehicles = checklist.gates?.handover?.byVehicle || []
  const feedbacks = checklist.feedbacks || []

  return (
    <div className="space-y-4">
      <Card className={`${OP_PLAN_UI.surface} p-4`}>
        <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
          <div>
            <h3 className="text-sm font-semibold text-slate-900">Checklist đóng tour (WF5)</h3>
            <p className="text-xs text-slate-500">
              Trạng thái checklist: <strong>{checklist.status}</strong>
              {ready ? ` · Ready: ${isReady ? 'Có' : 'Chưa'}` : null}
            </p>
          </div>
          <Button
            size="sm"
            variant="outline"
            icon={<RefreshCw size={14} />}
            disabled={busy}
            onClick={() => run(load)}
          >
            Làm mới
          </Button>
        </div>

        <div className="grid gap-2 sm:grid-cols-2">
          {Object.entries(hardGates).map(([code, ok]) => (
            <GateRow key={code} code={code} ok={Boolean(ok)} />
          ))}
        </div>

        {!isReady && !isCompleted ? (
          <div className="mt-3 flex items-start gap-2 rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-xs text-amber-900">
            <AlertTriangle size={14} className="mt-0.5 shrink-0" />
            Completetour chỉ khi 4 hard gates OK. Report/feedback sau COMPLETED.
          </div>
        ) : null}
      </Card>

      {!isCompleted && canManage ? (
        <Card className={`${OP_PLAN_UI.surface} space-y-3 p-4`}>
          <h4 className="text-sm font-semibold text-slate-900">Thao tác Operator</h4>

          <div className="flex flex-wrap gap-2">
            <div className="flex min-w-[240px] flex-1 gap-2">
              <input
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
                placeholder="UUID attendance session đã CLOSED"
                value={sessionId}
                onChange={(e) => setSessionId(e.target.value)}
              />
              <Button
                size="sm"
                disabled={busy || !sessionId.trim()}
                onClick={() =>
                  run(
                    () =>
                      confirmClosingFinalAttendance(plan.id, {
                        sessionId: sessionId.trim(),
                      }),
                    'Đã xác nhận điểm danh cuối',
                  )
                }
              >
                Chốt điểm danh
              </Button>
            </div>
          </div>

          <div className="flex flex-wrap gap-2">
            {vehicles.map((v) => (
              <Button
                key={v.operationVehicleId}
                size="sm"
                variant={v.confirmed ? 'outline' : 'primary'}
                disabled={busy || v.confirmed}
                onClick={() =>
                  run(
                    () =>
                      confirmClosingHandover(plan.id, {
                        operationVehicleId: v.operationVehicleId,
                      }),
                    `Đã bàn giao: ${v.label || v.operationVehicleId}`,
                  )
                }
              >
                {v.confirmed ? `✓ ${v.label || 'Xe'}` : `Bàn giao ${v.label || 'xe'}`}
              </Button>
            ))}
            {vehicles.length === 0 ? (
              <p className="text-xs text-slate-500">Chưa có xe trên plan — handover chưa seed.</p>
            ) : null}
          </div>

          <div className="flex flex-wrap gap-2">
            <input
              className="min-w-[200px] flex-1 rounded-lg border border-slate-300 px-3 py-2 text-sm"
              placeholder="Mã GPS trả (cách nhau bởi dấu phẩy)"
              value={deviceCodes}
              onChange={(e) => setDeviceCodes(e.target.value)}
            />
            <Button
              size="sm"
              disabled={busy}
              onClick={() =>
                run(async () => {
                  const codes = deviceCodes
                    .split(',')
                    .map((s) => s.trim())
                    .filter(Boolean)
                  if (codes.length) {
                    await returnClosingDevices(plan.id, { deviceCodes: codes })
                  }
                  await inspectClosingDevices(plan.id)
                }, 'Đã kiểm tra thiết bị GPS')
              }
            >
              Trả + kiểm GPS
            </Button>
            <Button
              size="sm"
              variant="outline"
              disabled={busy}
              onClick={() => run(() => refreshClosingIncidents(plan.id), 'Đã refresh sự cố')}
            >
              Refresh sự cố
            </Button>
          </div>

          <Button
            size="sm"
            icon={<Flag size={14} />}
            disabled={busy || !isReady}
            onClick={() => {
              if (!window.confirm('Hoàn tất chuyến qua closing checklist?')) return
              run(
                () =>
                  completeTourClosing(plan.id, {
                    reason: 'Hoàn tất từ tab Đóng tour',
                  }),
                'Đã hoàn tất chuyến (COMPLETED)',
              )
            }}
          >
            Complete tour (closing)
          </Button>
        </Card>
      ) : null}

      {isCompleted && canManage ? (
        <Card className={`${OP_PLAN_UI.surface} space-y-3 p-4`}>
          <h4 className="text-sm font-semibold text-slate-900">Báo cáo sau tour (Phase C)</h4>
          <div className="flex flex-wrap gap-2">
            <Button
              size="sm"
              icon={<FileText size={14} />}
              disabled={busy}
              onClick={() => run(() => generateClosingReport(plan.id), 'Đã sinh report snapshot')}
            >
              Generate report
            </Button>
            <Button
              size="sm"
              disabled={busy || !checklist.reportSnapshot}
              onClick={() => run(() => approveClosingReport(plan.id), 'Đã duyệt report')}
            >
              Approve
            </Button>
            <Button
              size="sm"
              variant="outline"
              disabled={busy || !checklist.reportSnapshot}
              onClick={() =>
                run(
                  () => rejectClosingReport(plan.id, { reason: 'Cần bổ sung' }),
                  'Đã từ chối report',
                )
              }
            >
              Reject
            </Button>
          </div>
          {checklist.reportSnapshot ? (
            <pre className="max-h-48 overflow-auto rounded-lg bg-slate-50 p-3 text-[11px] text-slate-700">
              {JSON.stringify(checklist.reportSnapshot, null, 2)}
            </pre>
          ) : (
            <p className="text-xs text-slate-500">Chưa có report_snapshot.</p>
          )}
          <p className="text-xs text-slate-500">
            Report gate: {checklist.gates?.report?.ok ? 'OK' : 'Chưa duyệt'} · Feedbacks:{' '}
            {feedbacks.length}
          </p>
        </Card>
      ) : null}

      {feedbacks.length > 0 ? (
        <Card className={`${OP_PLAN_UI.surface} p-4`}>
          <h4 className="mb-2 text-sm font-semibold">Feedback đã nhận</h4>
          <ul className="space-y-2 text-sm">
            {feedbacks.map((f) => (
              <li key={f.id} className="rounded-lg border border-slate-200 px-3 py-2">
                <div className="font-medium">
                  {f.actorRole} · {f.rating}/5
                </div>
                <div className="text-xs text-slate-600">{f.comment || '—'}</div>
              </li>
            ))}
          </ul>
        </Card>
      ) : null}
    </div>
  )
}

export default ClosingTab
