import { useCallback, useEffect, useMemo, useState } from 'react'
import {
  AlertTriangle,
  CheckCircle2,
  Clock,
  Image,
  Link2,
  Loader2,
  MapPin,
  Play,
  ScanFace,
  ShieldAlert,
  Terminal,
  Users,
} from 'lucide-react'
import { toast } from 'sonner'

import {
  getCompletedPlansForDev,
  getDeveloperMode,
  getManualJobRun,
  getManualJobs,
  runAllManualJobs,
  runManualJob,
  setDeveloperMode,
} from '../api/adminManagementApi'
import AppLoading from '../../../shared/components/AppLoading'
import ConfirmDialog from '../../../shared/components/ConfirmDialog'
import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import PageHeader from '../../../shared/components/ui/PageHeader'

const JOB_META = {
  FACE_RETENTION: {
    icon: ScanFace,
    accent: 'border-l-rose-500',
    chip: 'bg-rose-50 text-rose-800 border-rose-200',
    severity: 'Xóa dữ liệu',
  },
  MEDIA_TELEMETRY_LIVESTREAM: {
    icon: Image,
    accent: 'border-l-amber-500',
    chip: 'bg-amber-50 text-amber-900 border-amber-200',
    severity: 'Xóa dữ liệu',
  },
  ROSTER_ANONYMIZE: {
    icon: Users,
    accent: 'border-l-violet-500',
    chip: 'bg-violet-50 text-violet-800 border-violet-200',
    severity: 'Ẩn danh',
  },
  EXPIRE_LINKS: {
    icon: Link2,
    accent: 'border-l-sky-500',
    chip: 'bg-sky-50 text-sky-800 border-sky-200',
    severity: 'Hết hạn liên kết',
  },
}

const DEFAULT_JOB_META = {
  icon: Terminal,
  accent: 'border-l-neutral-400',
  chip: 'bg-neutral-100 text-neutral-700 border-neutral-200',
  severity: 'Tác vụ',
}

const selectClass =
  'w-full cursor-pointer rounded-lg border border-neutral-200 bg-white px-3 py-2.5 text-sm text-neutral-900 outline-none transition-[border-color,box-shadow] duration-200 focus-visible:border-neutral-400 focus-visible:ring-2 focus-visible:ring-neutral-100 disabled:cursor-not-allowed disabled:bg-neutral-50 disabled:text-neutral-400'

function formatPlanLabel(plan) {
  const date = plan.plannedDate
    ? new Date(`${plan.plannedDate}T00:00:00`).toLocaleDateString('vi-VN')
    : '—'
  const school = plan.schoolName ? ` · ${plan.schoolName}` : ''
  const code = plan.operationPlanId ? String(plan.operationPlanId).slice(0, 8) : ''
  const codePart = code ? ` · #${code}` : ''
  return `${plan.tourName || 'Tour'} (${date})${school}${codePart}`
}

function formatElapsed(ms) {
  if (ms == null || Number.isNaN(Number(ms))) return '—'
  const value = Number(ms)
  if (value < 1000) return `${value} ms`
  return `${(value / 1000).toFixed(1)} s`
}

function jobMeta(key) {
  return JOB_META[key] || DEFAULT_JOB_META
}

function delay(ms) {
  return new Promise((resolve) => window.setTimeout(resolve, ms))
}

async function pollManualJobRun(runId) {
  if (!runId) {
    throw new Error('Hệ thống không trả về mã lần chạy tác vụ.')
  }
  for (let attempt = 0; attempt < 300; attempt += 1) {
    const current = await getManualJobRun(runId)
    if (current?.status === 'SUCCEEDED' || current?.status === 'FAILED') {
      return current
    }
    await delay(2000)
  }
  throw new Error('Tác vụ vẫn đang chạy nền. Hãy làm mới trang sau vài phút.')
}

function MetricCard({ icon: Icon, label, value, hint }) {
  return (
    <div className="rounded-xl border border-neutral-200 bg-white px-4 py-3">
      <div className="flex items-center gap-2 text-[11px] font-semibold uppercase tracking-wide text-neutral-500">
        <Icon size={13} aria-hidden />
        {label}
      </div>
      <p className="mt-1.5 text-2xl font-semibold tabular-nums text-neutral-950">{value}</p>
      {hint ? <p className="mt-0.5 text-xs text-neutral-500">{hint}</p> : null}
    </div>
  )
}

function DevToolsPage() {
  const [loading, setLoading] = useState(true)
  const [refreshing, setRefreshing] = useState(false)
  const [enabled, setEnabled] = useState(false)
  const [jobs, setJobs] = useState([])
  const [plans, setPlans] = useState([])
  const [selectedPlanId, setSelectedPlanId] = useState('')
  const [busyKey, setBusyKey] = useState('')
  const [lastResults, setLastResults] = useState([])
  const [toggling, setToggling] = useState(false)
  const [pendingJob, setPendingJob] = useState(null)

  const load = useCallback(async () => {
    const [mode, catalog] = await Promise.all([getDeveloperMode(), getManualJobs()])
    const modeOn = Boolean(mode?.enabled)
    setEnabled(modeOn)
    setJobs(catalog?.jobs || [])
    if (modeOn) {
      const completed = await getCompletedPlansForDev()
      const nextPlans = completed || []
      setPlans(nextPlans)
      setSelectedPlanId((current) => (
        nextPlans.some((plan) => plan.operationPlanId === current) ? current : ''
      ))
    } else {
      setPlans([])
      setSelectedPlanId('')
    }
  }, [])

  useEffect(() => {
    load()
      .catch((error) => toast.error(error.message || 'Không thể tải công cụ nhà phát triển'))
      .finally(() => setLoading(false))
  }, [load])

  const refresh = async () => {
    setRefreshing(true)
    try {
      await load()
      toast.success('Đã làm mới công cụ nhà phát triển.')
    } catch (error) {
      toast.error(error.message || 'Không thể làm mới dữ liệu.')
    } finally {
      setRefreshing(false)
    }
  }

  const selectedPlan = useMemo(
    () => plans.find((plan) => plan.operationPlanId === selectedPlanId) || null,
    [plans, selectedPlanId],
  )

  const actionableJobs = jobs.filter((job) => job.key !== 'RUN_ALL')

  const onToggleMode = async () => {
    if (toggling) return
    const next = !enabled
    setToggling(true)
    try {
      const mode = await setDeveloperMode(next)
      setEnabled(Boolean(mode?.enabled))
      toast.success(next ? 'Đã bật chế độ nhà phát triển' : 'Đã tắt chế độ nhà phát triển')
      await load()
    } catch (error) {
      toast.error(error.message || 'Không thể cập nhật chế độ nhà phát triển')
    } finally {
      setToggling(false)
    }
  }

  const runJob = async (jobKey) => {
    setBusyKey(jobKey)
    const planId = selectedPlanId || undefined
    try {
      const started = jobKey === 'RUN_ALL'
        ? await runAllManualJobs(planId)
        : await runManualJob(jobKey, planId)
      toast.message(started?.message || 'Đã xếp hàng tác vụ, đang chạy nền…')
      const finished = await pollManualJobRun(started?.runId)
      setLastResults(finished?.jobs || [])
      if (finished?.status === 'FAILED') {
        toast.error(finished?.message || 'Tác vụ thất bại')
      } else {
        toast.success(finished?.message || 'Đã chạy tác vụ')
        const hidesFromList = jobKey === 'RUN_ALL'
          || jobKey === 'FACE_RETENTION'
          || jobKey === 'MEDIA_TELEMETRY_LIVESTREAM'
          || jobKey === 'ROSTER_ANONYMIZE'
        if (planId && hidesFromList) {
          setPlans((current) => current.filter((plan) => plan.operationPlanId !== planId))
          setSelectedPlanId('')
        }
      }
    } catch (error) {
      toast.error(error.message || 'Không chạy được tác vụ')
    } finally {
      setBusyKey('')
    }
  }

  const requestRun = (jobKey, label) => {
    setPendingJob({ key: jobKey, label })
  }

  const confirmRun = async () => {
    const jobKey = pendingJob?.key
    setPendingJob(null)
    if (jobKey) await runJob(jobKey)
  }

  if (loading) return <AppLoading />

  const scopeHint = selectedPlan
    ? `Ép chạy: ${formatPlanLabel(selectedPlan)}`
    : 'Chế độ cron: chỉ plan đã đến hạn'

  return (
    <div className="space-y-5">
      <PageHeader
        crumbs={[
          { label: 'Quản trị', to: '/management/system-policies' },
          { label: 'Công cụ nhà phát triển' },
        ]}
        title="Công cụ nhà phát triển"
        description="Bật chế độ nhà phát triển, chọn tour đã hoàn thành (tuỳ chọn), rồi xếp hàng tác vụ sau tour. Việc xóa/ẩn danh chạy nền nên không bị hết thời gian chờ trình duyệt."
        onRefresh={refresh}
        refreshing={refreshing}
      />

      <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
        <MetricCard
          icon={ShieldAlert}
          label="Chế độ nhà phát triển"
          value={enabled ? 'Bật' : 'Tắt'}
          hint="Chính sách DEVELOPER_MODE"
        />
        <MetricCard
          icon={Terminal}
          label="Tác vụ thủ công"
          value={actionableJobs.length}
          hint="Sẵn sàng khi chế độ đang bật"
        />
        <MetricCard
          icon={MapPin}
          label="Tour đã hoàn thành"
          value={enabled ? plans.length : '—'}
          hint={enabled ? 'Đã hoàn thành, chưa chạy tác vụ lưu trữ' : 'Bật chế độ để tải danh sách'}
        />
        <MetricCard
          icon={selectedPlan ? AlertTriangle : Clock}
          label="Phạm vi chạy"
          value={selectedPlan ? '1 tour' : 'Cron'}
          hint={scopeHint}
        />
      </div>

      <div
        role="status"
        className="flex items-start gap-3 rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-950"
      >
        <AlertTriangle className="mt-0.5 shrink-0 text-amber-700" size={16} aria-hidden />
        <p>
          Các tác vụ này có thể <strong>xóa hoặc ẩn danh dữ liệu thật</strong>. Chỉ dùng khi kiểm thử.
          {' '}Khi <strong>đã chọn tour</strong>: ép chạy đúng tour đó (không cần chờ cửa sổ lưu trữ).
          {' '}Khi <strong>không chọn</strong>: chạy như cron — chỉ các plan đã đến hạn.
        </p>
      </div>

      <Card>
        <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <h2 className="text-sm font-semibold text-neutral-950">Chế độ nhà phát triển</h2>
            <p className="mt-1 max-w-xl text-xs leading-relaxed text-neutral-500">
              Lưu trong chính sách hệ thống <code className="rounded bg-neutral-100 px-1 py-0.5 font-mono text-[11px]">DEVELOPER_MODE</code>.
              Mặc định tắt. Tắt chế độ sẽ khóa toàn bộ nút chạy bên dưới.
            </p>
          </div>
          <div className="flex items-center gap-3">
            <button
              type="button"
              role="switch"
              aria-checked={enabled}
              aria-label="Chế độ nhà phát triển"
              disabled={toggling}
              onClick={onToggleMode}
              className={`relative inline-flex h-7 w-12 shrink-0 cursor-pointer items-center rounded-full border transition-colors duration-200 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-neutral-400 focus-visible:ring-offset-2 disabled:cursor-not-allowed disabled:opacity-50 ${
                enabled ? 'border-emerald-500 bg-emerald-500' : 'border-neutral-300 bg-neutral-200'
              }`}
            >
              <span
                className={`inline-block size-5 rounded-full bg-white shadow transition-transform duration-200 motion-reduce:transition-none ${
                  enabled ? 'translate-x-6' : 'translate-x-1'
                }`}
              />
            </button>
            <span className={`text-sm font-medium ${enabled ? 'text-emerald-700' : 'text-neutral-500'}`}>
              {toggling ? 'Đang cập nhật…' : enabled ? 'Đang bật' : 'Đang tắt'}
            </span>
          </div>
        </div>
      </Card>

      <Card className="space-y-4">
        <div className="flex flex-wrap items-center gap-2">
          <h2 className="text-sm font-semibold text-neutral-950">Chạy tác vụ thủ công</h2>
          <span
            className={`inline-flex items-center gap-1 rounded-md border px-1.5 py-0.5 text-[10px] font-semibold ${
              enabled
                ? 'border-emerald-200 bg-emerald-50 text-emerald-800'
                : 'border-neutral-200 bg-neutral-100 text-neutral-600'
            }`}
          >
            {enabled ? <CheckCircle2 size={11} aria-hidden /> : <ShieldAlert size={11} aria-hidden />}
            {enabled ? 'Sẵn sàng' : 'Cần bật chế độ nhà phát triển'}
          </span>
        </div>

        <label className="block">
          <span className="mb-1.5 block text-[11px] font-semibold uppercase tracking-wide text-neutral-500">
            Tour đã hoàn thành, chưa chạy tác vụ
          </span>
          <select
            className={selectClass}
            value={selectedPlanId}
            disabled={!enabled}
            onChange={(event) => setSelectedPlanId(event.target.value)}
          >
            <option value="">Không chọn — chạy mọi plan đã đến hạn (như cron)</option>
            {plans.map((plan) => (
              <option key={plan.operationPlanId} value={plan.operationPlanId}>
                {formatPlanLabel(plan)}
              </option>
            ))}
          </select>
        </label>

        {enabled && plans.length === 0 ? (
          <div className="rounded-lg border border-sky-200 bg-sky-50 px-3 py-2.5 text-sm text-sky-950">
            Chưa có tour đã hoàn thành mà chưa chạy tác vụ lưu trữ (khuôn mặt, media hoặc roster).
          </div>
        ) : null}

        {selectedPlan ? (
          <div className="rounded-lg border border-sky-200 bg-sky-50 px-3 py-2.5 text-sm text-sky-950">
            Đang chọn <strong>{formatPlanLabel(selectedPlan)}</strong> — các nút bên dưới sẽ <strong>ép xử lý tour này</strong> ngay.
          </div>
        ) : null}

        <div className={`space-y-3 ${enabled ? '' : 'opacity-60'}`}>
          {actionableJobs.map((job) => {
            const meta = jobMeta(job.key)
            const Icon = meta.icon
            const running = busyKey === job.key
            return (
              <article
                key={job.key}
                className="rounded-xl border border-neutral-200 bg-white transition-colors duration-200 hover:border-neutral-300"
              >
                <div className={`rounded-xl border-l-4 ${meta.accent} p-4 sm:p-5`}>
                  <div className="flex flex-col gap-4 md:flex-row md:items-center md:justify-between">
                    <div className="min-w-0 space-y-1.5">
                      <div className="flex flex-wrap items-center gap-2">
                        <Icon size={16} className="text-neutral-500" aria-hidden />
                        <h3 className="text-sm font-semibold text-neutral-950">{job.label}</h3>
                        <span className={`inline-flex items-center rounded-md border px-1.5 py-0.5 text-[10px] font-semibold ${meta.chip}`}>
                          {meta.severity}
                        </span>
                      </div>
                      <p className="font-mono text-[11px] text-neutral-400">{job.key}</p>
                      <p className="max-w-2xl text-xs leading-relaxed text-neutral-500">{job.description}</p>
                    </div>
                    <Button
                      type="button"
                      size="sm"
                      variant="danger"
                      icon={running ? <Loader2 size={14} className="animate-spin" /> : <Play size={14} />}
                      disabled={!enabled || Boolean(busyKey)}
                      onClick={() => requestRun(job.key, job.label)}
                      aria-label={`Chạy ${job.label}`}
                      className="shrink-0"
                    >
                      {running ? 'Đang chạy nền…' : 'Chạy'}
                    </Button>
                  </div>
                </div>
              </article>
            )
          })}
        </div>

        <div className="flex flex-wrap items-center justify-between gap-3 border-t border-neutral-100 pt-4">
          <p className="text-xs text-neutral-500">
            Tác vụ chạy nền nên không bị hết thời gian chờ 15 giây. Chạy tất cả lần lượt khuôn mặt, media, roster và hết hạn liên kết.
          </p>
          <Button
            type="button"
            size="sm"
            variant="outline"
            icon={busyKey === 'RUN_ALL' ? <Loader2 size={14} className="animate-spin" /> : <Play size={14} />}
            disabled={!enabled || Boolean(busyKey)}
            onClick={() => requestRun('RUN_ALL', 'Chạy tất cả')}
          >
            {busyKey === 'RUN_ALL' ? 'Đang chạy nền…' : 'Chạy tất cả'}
          </Button>
        </div>
      </Card>

      {lastResults.length > 0 ? (
        <Card className="space-y-3">
          <div className="flex items-center gap-2">
            <CheckCircle2 size={16} className="text-emerald-600" aria-hidden />
            <h2 className="text-sm font-semibold text-neutral-950">Kết quả gần nhất</h2>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full min-w-[640px] text-left text-sm">
              <thead>
                <tr className="border-b border-neutral-200 text-[11px] font-semibold uppercase tracking-wide text-neutral-500">
                  <th className="py-2 pr-3">Tác vụ</th>
                  <th className="py-2 pr-3">Đến hạn</th>
                  <th className="py-2 pr-3">Đã xử lý</th>
                  <th className="py-2 pr-3">Thời gian</th>
                  <th className="py-2">Thông báo</th>
                </tr>
              </thead>
              <tbody>
                {lastResults.map((result, index) => (
                  <tr
                    key={`${result.jobKey || 'job'}-${index}`}
                    className="border-b border-neutral-100 last:border-0"
                  >
                    <td className="py-2.5 pr-3 font-mono text-xs text-neutral-800">{result.jobKey || '—'}</td>
                    <td className="py-2.5 pr-3 tabular-nums">{result.duePlanCount ?? '—'}</td>
                    <td className="py-2.5 pr-3 tabular-nums font-medium">{result.processedCount ?? '—'}</td>
                    <td className="py-2.5 pr-3 tabular-nums text-neutral-600">{formatElapsed(result.elapsedMs)}</td>
                    <td className="py-2.5 text-neutral-600">{result.message || '—'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </Card>
      ) : null}

      <ConfirmDialog
        open={Boolean(pendingJob)}
        title="Xác nhận chạy tác vụ"
        description={
          pendingJob
            ? `${pendingJob.label}. ${selectedPlan ? `Ép xử lý ${formatPlanLabel(selectedPlan)}.` : 'Chạy theo cửa sổ cron (chỉ plan đã đến hạn).'} Thao tác có thể xóa hoặc ẩn danh dữ liệu thật và không hoàn tác được.`
            : ''
        }
        confirmText="Chạy ngay"
        cancelText="Hủy"
        onClose={() => setPendingJob(null)}
        onConfirm={confirmRun}
      />
    </div>
  )
}

export default DevToolsPage
