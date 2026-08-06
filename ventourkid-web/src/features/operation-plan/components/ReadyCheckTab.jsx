import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { CheckCircle2, Flag, Lock, Play, Radio, RefreshCw, XCircle } from 'lucide-react'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import InlineSpinner from '../../../shared/components/ui/InlineSpinner'
import {
  getOperationPlanReadyCheck,
  lockOperationPlan,
  startOperationPlan,
} from '../api/operationPlanApi'
import { completeTourClosing } from '../api/tourClosingApi'
import { READY_GATE_LABELS } from '../constants'
import { OpPlanTableSkeleton } from './OpPlanLoadingSkeleton'

function ReadyCheckTab({ plan, booking, reload, canEdit, canOperate = false, onNavigateTab }) {
  const [check, setCheck] = useState(null)
  const [loading, setLoading] = useState(true)
  const [refreshing, setRefreshing] = useState(false)
  const [locking, setLocking] = useState(false)
  const [starting, setStarting] = useState(false)
  const [completing, setCompleting] = useState(false)

  const needsPhoneProxy =
    booking?.channel === 'OFFLINE' || booking?.representativeHasAccount === false

  const fetchCheck = useCallback(() =>
    getOperationPlanReadyCheck(plan.id)
      .then(setCheck)
      .catch((error) => toast.error(error?.message || 'Không kiểm tra được điều kiện sẵn sàng.')),
  [plan.id])

  useEffect(() => {
    fetchCheck().finally(() => setLoading(false))
  }, [fetchCheck])

  const handleRefresh = async () => {
    setRefreshing(true)
    await fetchCheck()
    setRefreshing(false)
  }

  const handleLock = async () => {
    setLocking(true)
    try {
      await lockOperationPlan(plan.id)
      toast.success('Đã khoá kế hoạch — sẵn sàng vận hành.')
      reload()
    } catch (error) {
      toast.error(error?.message || 'Chưa thể khoá kế hoạch.')
      fetchCheck()
    } finally {
      setLocking(false)
    }
  }

  const handleStart = async () => {
    setStarting(true)
    try {
      await startOperationPlan(plan.id, { reason: 'Bắt đầu từ tab Sẵn sàng' })
      toast.success('Đã bắt đầu chuyến (IN_PROGRESS).')
      reload()
    } catch (error) {
      toast.error(error?.message || 'Không bắt đầu được chuyến.')
    } finally {
      setStarting(false)
    }
  }

  const handleComplete = async () => {
    if (!window.confirm('Hoàn tất qua closing checklist? Cần 4 hard gates OK.')) return
    setCompleting(true)
    try {
      await completeTourClosing(plan.id, { reason: 'Hoàn tất từ tab Sẵn sàng' })
      toast.success('Đã hoàn tất chuyến (COMPLETED).')
      reload()
    } catch (error) {
      const failed = error?.details?.details?.failedGates
      toast.error(
        failed?.length
          ? `${error.message}: ${failed.join(', ')} — mở tab Báo cáo sau tour`
          : error?.message || 'Không hoàn tất được chuyến.',
      )
    } finally {
      setCompleting(false)
    }
  }

  if (loading || !check) {
    return <OpPlanTableSkeleton rows={8} />
  }

  const passedCount = check.gates.filter((g) => g.passed).length
  const totalGates = check.gates.length
  const progressPct = totalGates ? Math.round((passedCount / totalGates) * 100) : 0
  const rosterGate = check.gates.find((g) => g.code === 'G11-roster')

  return (
    <div className="space-y-4">
      {needsPhoneProxy && rosterGate && !rosterGate.passed ? (
        <div className="rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-xs leading-relaxed text-amber-900">
          Booking này cần xác nhận sĩ số / chốt danh sách qua <strong>điện thoại (phone proxy)</strong> trên
          tab Danh sách — không chờ trường bấm trên portal.
        </div>
      ) : null}

      <Card>
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div>
            <p className="text-sm font-semibold text-slate-900">Điều kiện sẵn sàng</p>
            <p className="mt-1 text-xs text-slate-500">
              {passedCount}/{totalGates} điều kiện đạt · {check.ready ? 'Có thể khoá / bắt đầu' : 'Còn thiếu điều kiện bắt buộc'}
            </p>
          </div>
          <button
            type="button"
            onClick={handleRefresh}
            disabled={refreshing}
            className="inline-flex cursor-pointer items-center gap-1.5 rounded-lg border border-slate-200 px-3 py-1.5 text-xs font-medium text-slate-600 transition-colors hover:bg-slate-50 disabled:opacity-50"
          >
            <RefreshCw size={13} className={refreshing ? 'animate-spin' : ''} />
            Kiểm tra lại
          </button>
        </div>

        <div className="mt-4 h-2 overflow-hidden rounded-full bg-slate-100">
          <div
            className={`h-full rounded-full transition-all duration-300 ${check.ready ? 'bg-emerald-500' : 'bg-blue-500'}`}
            style={{ width: `${progressPct}%` }}
            role="progressbar"
            aria-valuenow={progressPct}
            aria-valuemin={0}
            aria-valuemax={100}
          />
        </div>

        <ul className="mt-5 divide-y divide-slate-100">
          {check.gates.map((gate) => {
            const canNavigate = !gate.passed && onNavigateTab && gate.fixTab
            const content = (
              <>
              {gate.passed ? (
                <CheckCircle2 size={18} className="mt-0.5 shrink-0 text-emerald-500" aria-hidden />
              ) : (
                <XCircle size={18} className="mt-0.5 shrink-0 text-red-500" aria-hidden />
              )}
              <div className="min-w-0">
                <p className="text-sm font-medium text-slate-900">{READY_GATE_LABELS[gate.code] || gate.code}</p>
                {gate.message ? (
                  <p className="mt-0.5 text-xs leading-relaxed text-slate-500">{gate.message}</p>
                ) : null}
              </div>
              </>
            )
            return canNavigate ? (
              <li key={gate.code}>
                <button
                  type="button"
                  onClick={() => onNavigateTab(gate.fixTab)}
                  className="flex w-full cursor-pointer items-start gap-3 rounded-lg py-3 text-left transition-colors hover:bg-blue-50 first:pt-0"
                >
                  {content}
                </button>
              </li>
            ) : (
              <li key={gate.code} className="flex items-start gap-3 py-3 first:pt-0 last:pb-0">
                {content}
              </li>
            )
          })}
        </ul>

        {check.warnings?.length > 0 ? (
          <div className="mt-4 space-y-1.5 rounded-lg border border-amber-200 bg-amber-50 px-3 py-2.5">
            {check.warnings.map((w, i) => (
              <p key={i} className="text-xs text-amber-800">
                {w}
              </p>
            ))}
          </div>
        ) : null}
      </Card>

      {canOperate && plan.status === 'APPROVED' && (
        <div className="relative">
          {locking ? (
            <div className="mb-3 flex items-center gap-2 rounded-lg border border-sky-200 bg-sky-50 px-3 py-2 text-xs text-sky-800">
              <InlineSpinner size={12} />
              Đang khoá kế hoạch & kích hoạt tracker — vui lòng chờ…
            </div>
          ) : null}
          <Button
            icon={locking ? <InlineSpinner size={14} className="border-t-white" /> : <Lock size={14} />}
            onClick={handleLock}
            disabled={!check.ready || locking}
          >
            {locking ? 'Đang khoá…' : 'Khoá & sẵn sàng'}
          </Button>
          {!check.ready ? (
            <p className="mt-2 text-xs text-amber-700">
              Nút khoá sẽ bật khi mọi điều kiện bắt buộc bên trên đều đạt.
            </p>
          ) : null}
        </div>
      )}
      {canOperate && plan.status === 'READY' && (
        <div className="flex flex-wrap gap-2">
          <Button
            icon={starting ? <InlineSpinner size={14} className="border-t-white" /> : <Play size={14} />}
            onClick={handleStart}
            disabled={starting}
          >
            {starting ? 'Đang bắt đầu…' : 'Bắt đầu chuyến'}
          </Button>
          <Link
            to={`/tracking?operationPlanId=${plan.id}`}
            className="inline-flex cursor-pointer items-center gap-1.5 rounded-lg border border-slate-300 px-3 py-2 text-sm font-medium text-slate-800 transition-colors hover:bg-slate-50"
          >
            <Radio size={14} /> Tracking GPS
          </Link>
        </div>
      )}
      {canOperate && plan.status === 'IN_PROGRESS' && (
        <div className="flex flex-wrap gap-2">
          <Button
            icon={completing ? <InlineSpinner size={14} className="border-t-white" /> : <Flag size={14} />}
            onClick={handleComplete}
            disabled={completing}
          >
            {completing ? 'Đang hoàn tất…' : 'Hoàn tất chuyến'}
          </Button>
          <Link
            to={`/tracking?operationPlanId=${plan.id}`}
            className="inline-flex cursor-pointer items-center gap-1.5 rounded-lg border border-slate-300 px-3 py-2 text-sm font-medium text-slate-800 transition-colors hover:bg-slate-50"
          >
            <Radio size={14} /> Mở Tracking GPS
          </Link>
        </div>
      )}
      {canOperate && plan.status !== 'APPROVED' && plan.status !== 'READY' && plan.status !== 'IN_PROGRESS' && (
        <p className="text-xs text-slate-500">
          Chỉ khoá được sau khi Quản lý tour duyệt (trạng thái &quot;Đã duyệt&quot;). Sau READY có thể bắt đầu chuyến và mở Tracking.
        </p>
      )}
    </div>
  )
}

export default ReadyCheckTab
