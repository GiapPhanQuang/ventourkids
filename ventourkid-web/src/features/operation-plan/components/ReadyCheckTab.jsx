import { useCallback, useEffect, useState } from 'react'
import { CheckCircle2, Lock, XCircle } from 'lucide-react'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import { getOperationPlanReadyCheck, lockOperationPlan } from '../api/operationPlanApi'
import { READY_GATE_LABELS } from '../constants'

function ReadyCheckTab({ plan, reload }) {
  const [check, setCheck] = useState(null)
  const [loading, setLoading] = useState(true)
  const [locking, setLocking] = useState(false)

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
      {plan.status !== 'APPROVED' && (
        <p className="text-xs text-neutral-400">Chỉ khoá được sau khi Quản lý tour duyệt kế hoạch (trạng thái "Đã duyệt").</p>
      )}
    </div>
  )
}

export default ReadyCheckTab
