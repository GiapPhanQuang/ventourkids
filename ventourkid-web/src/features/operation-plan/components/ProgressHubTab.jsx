import { useCallback, useEffect, useState } from 'react'
import { CheckCircle2, ChevronRight, CircleAlert, RefreshCw, Users, Bus, ClipboardCheck } from 'lucide-react'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import { getOperationPlanReadyCheck } from '../api/operationPlanApi'
import { READY_GATE_LABELS } from '../constants'
import { OpPlanTableSkeleton } from './OpPlanLoadingSkeleton'

const STAGE_ORDER = ['ROSTER', 'SEATING', 'RESOURCES', 'CONSENT', 'ITINERARY', 'PREP', 'LAUNCH']
const STAGE_LABELS = {
  ROSTER: 'Danh sách',
  SEATING: 'Phân xe',
  RESOURCES: 'Tài nguyên',
  CONSENT: 'Đồng thuận',
  ITINERARY: 'Lịch trình',
  PREP: 'Chuẩn bị',
  LAUNCH: 'Sẵn sàng khởi hành',
}

function gateLabel(gate) {
  return READY_GATE_LABELS[gate.code] || gate.message || gate.code
}

export default function ProgressHubTab({
  plan,
  studentTotalActive = 0,
  faceEnrolledCount = 0,
  loadingRosterStats,
  onNavigateTab,
  reload,
}) {
  const [check, setCheck] = useState(null)
  const [loading, setLoading] = useState(true)
  const [refreshing, setRefreshing] = useState(false)

  const load = useCallback(async () => {
    try {
      setCheck(await getOperationPlanReadyCheck(plan.id))
    } catch (error) {
      toast.error(error?.message || 'Không kiểm tra được tiến độ sẵn sàng.')
    }
  }, [plan.id])

  useEffect(() => {
    load().finally(() => setLoading(false))
  }, [load])

  const handleRefresh = async () => {
    setRefreshing(true)
    await load()
    await reload?.()
    setRefreshing(false)
  }

  const gates = check?.gates || []
  const passedCount = gates.filter((gate) => gate.passed).length
  const progress = gates.length ? Math.round((passedCount / gates.length) * 100) : 0
  const nextGate = check?.nextAction || gates.find((gate) => !gate.passed)
  const stages = STAGE_ORDER.map((stage) => ({
    stage,
    gates: gates.filter((gate) => (gate.stage || 'LAUNCH') === stage),
  })).filter(({ gates: stageGates }) => stageGates.length > 0)

  if (loading) return <OpPlanTableSkeleton rows={7} />

  return (
    <div className="space-y-4">
      <Card className="border-blue-100 bg-gradient-to-br from-blue-50 to-white">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div>
            <p className="text-sm font-semibold text-slate-900">Tiến độ sẵn sàng vận hành</p>
            <p className="mt-1 text-xs text-slate-600">
              {passedCount}/{gates.length} điều kiện đã đạt
              {check?.ready ? ' · Kế hoạch đã sẵn sàng.' : ' · Hoàn tất điều kiện tiếp theo để tiếp tục.'}
            </p>
          </div>
          <button
            type="button"
            onClick={handleRefresh}
            disabled={refreshing}
            className="inline-flex cursor-pointer items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-600 transition-colors hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-50"
          >
            <RefreshCw size={13} className={refreshing ? 'animate-spin' : ''} />
            Kiểm tra lại
          </button>
        </div>
        <div className="mt-4 h-2 overflow-hidden rounded-full bg-slate-200">
          <div className="h-full rounded-full bg-blue-600 transition-all duration-300" style={{ width: `${progress}%` }} />
        </div>
        <div className="mt-4">
          {nextGate && !check?.ready ? (
            <div className="space-y-2">
              <p className="text-xs text-slate-600">
                Bước tiếp theo: <span className="font-semibold text-slate-900">{gateLabel(nextGate)}</span>
                {nextGate.message ? ` — ${nextGate.message}` : ''}
              </p>
              <Button
                size="sm"
                onClick={() => onNavigateTab?.(nextGate.fixTab)}
                disabled={!onNavigateTab || !nextGate.fixTab}
                icon={<ChevronRight size={15} />}
              >
                {nextGate.fixTab ? `Mở ${nextGate.fixTab}` : 'Xử lý điều kiện'}
              </Button>
            </div>
          ) : (
            <span className="inline-flex items-center gap-1.5 text-sm font-medium text-emerald-700">
              <CheckCircle2 size={16} /> Sẵn sàng cho bước vận hành tiếp theo
            </span>
          )}
        </div>
      </Card>

      <div className="grid gap-3 sm:grid-cols-3">
        <Card padded={false} className="p-3">
          <p className="flex items-center gap-1.5 text-xs text-slate-500"><Users size={14} /> Học sinh</p>
          <p className="mt-1 text-lg font-semibold text-slate-900">{loadingRosterStats ? '—' : studentTotalActive}</p>
        </Card>
        <Card padded={false} className="p-3">
          <p className="flex items-center gap-1.5 text-xs text-slate-500"><Bus size={14} /> Xe</p>
          <p className="mt-1 text-lg font-semibold text-slate-900">{plan.vehicles?.length || 0}</p>
        </Card>
        <Card padded={false} className="p-3">
          <p className="flex items-center gap-1.5 text-xs text-slate-500"><ClipboardCheck size={14} /> Khuôn mặt</p>
          <p className="mt-1 text-lg font-semibold text-slate-900">
            {loadingRosterStats ? '—' : `${faceEnrolledCount}/${studentTotalActive}`}
          </p>
        </Card>
      </div>

      {check?.softSignals?.length ? (
        <div className="flex flex-wrap gap-2 rounded-xl border border-slate-200 bg-slate-50 p-3">
          {check.softSignals.map((signal) => (
            <button
              key={signal.code}
              type="button"
              onClick={() => onNavigateTab?.(signal.fixTab)}
              disabled={!onNavigateTab || !signal.fixTab}
              className="inline-flex cursor-pointer items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs text-slate-700 transition-colors hover:border-blue-200 hover:bg-blue-50 disabled:cursor-default"
            >
              <CircleAlert size={13} className="text-blue-600" />
              {signal.message}
              {signal.total != null ? ` (${signal.remaining}/${signal.total})` : ''}
            </button>
          ))}
        </div>
      ) : null}

      <Card>
        <p className="text-sm font-semibold text-slate-900">Checklist theo giai đoạn</p>
        <div className="mt-4 space-y-5">
          {stages.map(({ stage, gates: stageGates }, stageIndex) => (
            <section key={stage}>
              <p className="mb-2 text-[11px] font-semibold uppercase tracking-wide text-slate-500">
                {stageIndex + 1}. {STAGE_LABELS[stage] || stage}
              </p>
              <div className="space-y-1">
                {stageGates.map((gate, gateIndex) => {
                  const clickable = !gate.passed && onNavigateTab && gate.fixTab
                  const content = (
                    <>
                      {gate.passed ? (
                        <CheckCircle2 size={17} className="shrink-0 text-emerald-600" />
                      ) : (
                        <CircleAlert size={17} className="shrink-0 text-amber-600" />
                      )}
                      <span className="min-w-0 flex-1 text-left">
                        <span className="block text-sm font-medium text-slate-800">
                          {gateIndex + 1}. {gateLabel(gate)}
                        </span>
                        {gate.message && gate.message !== gateLabel(gate) ? (
                          <span className="block text-xs text-slate-500">{gate.message}</span>
                        ) : null}
                      </span>
                      {clickable ? <ChevronRight size={16} className="shrink-0 text-blue-600" /> : null}
                    </>
                  )
                  return clickable ? (
                    <button
                      key={gate.code}
                      type="button"
                      onClick={() => onNavigateTab(gate.fixTab)}
                      className="flex w-full cursor-pointer items-start gap-3 rounded-lg px-2 py-2 text-left transition-colors hover:bg-blue-50"
                    >
                      {content}
                    </button>
                  ) : (
                    <div key={gate.code} className="flex items-start gap-3 rounded-lg px-2 py-2">
                      {content}
                    </div>
                  )
                })}
              </div>
            </section>
          ))}
        </div>
      </Card>
    </div>
  )
}
