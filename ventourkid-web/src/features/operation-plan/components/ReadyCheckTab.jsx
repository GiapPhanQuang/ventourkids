import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { CheckCircle2, Flag, Lock, Play, Radio, XCircle } from 'lucide-react'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import {
  completeOperationPlan,
  getOperationPlanReadyCheck,
  lockOperationPlan,
  startOperationPlan,
} from '../api/operationPlanApi'
import { READY_GATE_LABELS } from '../constants'

function ReadyCheckTab({ plan, reload }) {
  const [check, setCheck] = useState(null)
  const [loading, setLoading] = useState(true)
  const [locking, setLocking] = useState(false)
  const [starting, setStarting] = useState(false)
  const [completing, setCompleting] = useState(false)

  const fetchCheck = useCallback(() =>
    getOperationPlanReadyCheck(plan.id)
      .then(setCheck)
      .catch((error) => toast.error(error?.message || 'Không kiểm tra được điều kiện sẵn sàng.')),
  [plan.id])

  useEffect(() => {
    fetchCheck().finally(() => setLoading(false))
  }, [fetchCheck])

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
    if (!window.confirm('Xác nhận hoàn tất chuyến? Trạng thái sẽ chuyển sang COMPLETED.')) return
    setCompleting(true)
    try {
      await completeOperationPlan(plan.id, { reason: 'Hoàn tất từ tab Sẵn sàng' })
      toast.success('Đã hoàn tất chuyến (COMPLETED).')
      reload()
    } catch (error) {
      toast.error(error?.message || 'Không hoàn tất được chuyến.')
    } finally {
      setCompleting(false)
    }
  }

  if (loading || !check) return null

  return (
    <div className="space-y-4">
      <Card>
        <div className="space-y-3">
          {check.gates.map((gate) => (
            <div key={gate.code} className="flex items-start gap-2.5">
              {gate.passed ? (
                <CheckCircle2 size={17} className="mt-0.5 shrink-0 text-emerald-500" />
              ) : (
                <XCircle size={17} className="mt-0.5 shrink-0 text-red-500" />
              )}
              <div>
                <p className="text-sm font-medium text-neutral-900">{READY_GATE_LABELS[gate.code] || gate.code}</p>
                {gate.message && <p className="text-xs text-neutral-500">{gate.message}</p>}
              </div>
            </div>
          ))}
        </div>
        {check.warnings?.length > 0 && (
          <div className="mt-4 space-y-1 border-t border-neutral-100 pt-3">
            {check.warnings.map((w, i) => (
              <p key={i} className="text-xs text-amber-600">
                {w}
              </p>
            ))}
          </div>
        )}
      </Card>

      {plan.status === 'APPROVED' && (
        <Button icon={<Lock size={14} />} onClick={handleLock} disabled={!check.ready || locking}>
          Khoá & sẵn sàng
        </Button>
      )}
      {plan.status === 'READY' && (
        <div className="flex flex-wrap gap-2">
          <Button icon={<Play size={14} />} onClick={handleStart} disabled={starting}>
            {starting ? 'Đang bắt đầu...' : 'Bắt đầu chuyến'}
          </Button>
          <Link
            to={`/tracking?operationPlanId=${plan.id}`}
            className="inline-flex items-center gap-1.5 rounded-lg border border-neutral-300 px-3 py-2 text-sm font-medium text-neutral-800 hover:bg-neutral-50"
          >
            <Radio size={14} /> Tracking GPS
          </Link>
        </div>
      )}
      {plan.status === 'IN_PROGRESS' && (
        <div className="flex flex-wrap gap-2">
          <Button icon={<Flag size={14} />} onClick={handleComplete} disabled={completing}>
            {completing ? 'Đang hoàn tất...' : 'Hoàn tất chuyến'}
          </Button>
          <Link
            to={`/tracking?operationPlanId=${plan.id}`}
            className="inline-flex items-center gap-1.5 rounded-lg border border-neutral-300 px-3 py-2 text-sm font-medium text-neutral-800 hover:bg-neutral-50"
          >
            <Radio size={14} /> Mở Tracking GPS
          </Link>
        </div>
      )}
      {plan.status !== 'APPROVED' && plan.status !== 'READY' && plan.status !== 'IN_PROGRESS' && (
        <p className="text-xs text-neutral-400">
          Chỉ khoá được sau khi Quản lý tour duyệt (trạng thái "Đã duyệt"). Sau READY có thể bắt đầu chuyến và mở Tracking.
        </p>
      )}
    </div>
  )
}

export default ReadyCheckTab
