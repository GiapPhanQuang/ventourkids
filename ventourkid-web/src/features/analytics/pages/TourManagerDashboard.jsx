import { useCallback, useEffect, useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { toast } from 'sonner'
import {
  Activity,
  AlertTriangle,
  BarChart3,
  CalendarRange,
  CheckCircle2,
  ChevronRight,
  CircleAlert,
  ClipboardCheck,
  ClipboardList,
  Compass,
  FilePen,
  FileText,
  Flame,
  Gauge,
  MessageSquareHeart,
  Package,
  Radio,
  Siren,
  Star,
  Users,
} from 'lucide-react'
import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  Legend,
  Line,
  LineChart,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts'

import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import Drawer from '../../../shared/components/ui/Drawer'
import EmptyState from '../../../shared/components/ui/EmptyState'
import PageHeader from '../../../shared/components/ui/PageHeader'
import {
  getAnalyticsOverview,
  getFeedbackAnalytics,
  getTourManagerDailyOps,
  getTourPackageStats,
  getTourStatusAnalytics,
} from '../api/analyticsApi'

const PLAN_STATUS_LABELS = {
  PENDING_PLANNING: 'Chờ nhận',
  PLANNING: 'Đang lên kế hoạch',
  IN_REVIEW: 'Chờ duyệt',
  APPROVED: 'Đã duyệt',
  READY: 'Sẵn sàng',
  IN_PROGRESS: 'Đang đi',
  COMPLETED: 'Hoàn thành',
  CANCELLED: 'Đã hủy',
}

const inputClass =
  'w-full rounded-lg border border-neutral-200 bg-white px-3 py-2 text-sm text-neutral-900 outline-none transition-[border-color,box-shadow] duration-200 focus-visible:border-neutral-400 focus-visible:ring-2 focus-visible:ring-neutral-100 disabled:bg-neutral-50'

const tooltipStyle = {
  borderRadius: 12,
  border: '1px solid #e5e5e5',
  boxShadow: '0 8px 24px rgba(15, 23, 42, 0.08)',
  fontSize: 12,
}

function yearStartIso(year) {
  return `${year}-01-01`
}

function yearEndIso(year) {
  return `${year}-12-31`
}

function formatMoney(value) {
  if (value == null) return '—'
  return `${Number(value).toLocaleString('vi-VN')} ₫`
}

function formatDay(iso) {
  if (!iso) return '—'
  const parsed = new Date(`${iso}T00:00:00`)
  if (Number.isNaN(parsed.getTime())) return iso
  return parsed.toLocaleDateString('vi-VN', {
    weekday: 'short',
    day: '2-digit',
    month: '2-digit',
  })
}

function MetricCard({ icon: Icon, label, value, hint, tone = 'neutral' }) {
  const tones = {
    neutral: 'text-neutral-950',
    warning: 'text-amber-800',
    danger: 'text-rose-800',
    success: 'text-emerald-800',
  }
  return (
    <div className="rounded-xl border border-neutral-200 bg-white px-4 py-3">
      <div className="flex items-center gap-2 text-[11px] font-semibold uppercase tracking-wide text-neutral-500">
        <Icon size={13} aria-hidden />
        {label}
      </div>
      <p className={`mt-1.5 text-2xl font-semibold tabular-nums ${tones[tone] || tones.neutral}`}>
        {value}
      </p>
      {hint ? <p className="mt-0.5 text-xs text-neutral-500">{hint}</p> : null}
    </div>
  )
}

function QueueRow({ to, icon: Icon, title, hint, count, severity = 'neutral' }) {
  const badge = {
    neutral: 'bg-neutral-100 text-neutral-700',
    warning: 'bg-amber-50 text-amber-800',
    danger: 'bg-rose-50 text-rose-800',
    success: 'bg-emerald-50 text-emerald-800',
  }
  const level = count > 0 ? severity : 'success'
  return (
    <Link
      to={to}
      className="flex cursor-pointer items-center gap-3 rounded-xl border border-neutral-200 bg-white px-3.5 py-3 transition-colors duration-200 hover:border-neutral-300 hover:bg-neutral-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-neutral-400"
    >
      <span className="flex size-9 shrink-0 items-center justify-center rounded-lg bg-neutral-100 text-neutral-600">
        <Icon size={16} aria-hidden />
      </span>
      <span className="min-w-0 flex-1">
        <span className="block text-sm font-semibold text-neutral-950">{title}</span>
        <span className="block text-xs text-neutral-500">{hint}</span>
      </span>
      <span className={`rounded-md px-2 py-0.5 text-sm font-semibold tabular-nums ${badge[level]}`}>
        {count}
      </span>
      <ChevronRight size={16} className="shrink-0 text-neutral-400" aria-hidden />
    </Link>
  )
}

function Panel({ icon: Icon, title, subtitle, children, className = '' }) {
  return (
    <Card className={`space-y-4 ${className}`}>
      <div className="flex items-start gap-3">
        <span className="flex size-9 shrink-0 items-center justify-center rounded-lg bg-neutral-100 text-neutral-700">
          <Icon size={16} aria-hidden />
        </span>
        <div className="min-w-0">
          <h2 className="text-sm font-semibold text-neutral-950">{title}</h2>
          {subtitle ? <p className="mt-0.5 text-xs leading-relaxed text-neutral-500">{subtitle}</p> : null}
        </div>
      </div>
      {children}
    </Card>
  )
}

function ChartSkeleton({ className = 'h-56' }) {
  return <div className={`animate-pulse rounded-xl bg-neutral-100 ${className}`} aria-hidden />
}

export default function TourManagerDashboard() {
  const nowYear = new Date().getFullYear()
  const [from, setFrom] = useState(yearStartIso(nowYear))
  const [to, setTo] = useState(yearEndIso(nowYear))
  const [loading, setLoading] = useState(true)
  const [overview, setOverview] = useState(null)
  const [tourStatus, setTourStatus] = useState(null)
  const [packages, setPackages] = useState([])
  const [feedback, setFeedback] = useState(null)
  const [dailyOps, setDailyOps] = useState(null)
  const [selectedPackage, setSelectedPackage] = useState(null)
  const [packageFeedback, setPackageFeedback] = useState(null)

  const load = useCallback(async () => {
    setLoading(true)
    try {
      const [ov, status, pkgs, fb, ops] = await Promise.all([
        getAnalyticsOverview({ audience: 'tour_manager', from, to }),
        getTourStatusAnalytics({ audience: 'tour_manager', from, to }),
        getTourPackageStats({ audience: 'tour_manager', from, to, limit: 20 }),
        getFeedbackAnalytics({ audience: 'tour_manager', from, to }),
        getTourManagerDailyOps({ audience: 'tour_manager', from, to }),
      ])
      setOverview(ov)
      setTourStatus(status)
      setPackages(Array.isArray(pkgs?.packages) ? pkgs.packages : [])
      setFeedback(fb)
      setDailyOps(ops)
    } catch (error) {
      toast.error(error?.message || 'Không tải được bảng điều khiển quản lý tour.')
      setOverview(null)
      setTourStatus(null)
      setPackages([])
      setFeedback(null)
      setDailyOps(null)
    } finally {
      setLoading(false)
    }
  }, [from, to])

  useEffect(() => {
    void load()
  }, [load])

  const pendingApproval = dailyOps?.actionRequired?.plansPendingApproval ?? 0
  const openIncidents = dailyOps?.actionRequired?.openIncidents ?? 0
  const overdueApproval = dailyOps?.slaSnapshot?.overdueApprovalPlans ?? 0
  const overdueReports = dailyOps?.slaSnapshot?.overduePostTourReports ?? 0
  const needsAction = pendingApproval + openIncidents
  const overdueTotal = overdueApproval + overdueReports

  const weekLoads = useMemo(
    () =>
      (dailyOps?.nextSevenDays?.loads || []).map((row) => ({
        ...row,
        label: formatDay(row.date),
        isHotspot: row.date === dailyOps?.nextSevenDays?.hotspotDate,
      })),
    [dailyOps],
  )

  const statusRows = useMemo(() => {
    return [...(tourStatus?.operationPlanStatuses || [])]
      .map((row) => ({
        status: row.status,
        label: PLAN_STATUS_LABELS[row.status] || row.status,
        count: row.count || 0,
      }))
      .sort((a, b) => b.count - a.count)
  }, [tourStatus])

  const statusMax = Math.max(1, ...statusRows.map((row) => row.count))

  const ratingBars = useMemo(
    () => (feedback?.ratingDistribution || []).map((b) => ({ rating: `${b.rating} sao`, count: b.count })),
    [feedback],
  )

  const topPackages = useMemo(() => packages.slice(0, 8), [packages])
  const bottomPackages = useMemo(() => {
    if (packages.length <= 1) return []
    return [...packages].sort((a, b) => a.bookingCount - b.bookingCount).slice(0, 5)
  }, [packages])

  // Quality health donut data
  const qualityDonutData = useMemo(() => {
    const withIncident = dailyOps?.qualitySnapshot?.plansWithIncident ?? 0
    const total = dailyOps?.qualitySnapshot?.totalPlans ?? 0
    const clean = Math.max(0, total - withIncident)
    return [
      { name: 'Tour có sự cố', value: withIncident, color: '#EF4444' },
      { name: 'Tour không sự cố', value: clean, color: '#10B981' },
    ]
  }, [dailyOps])

  // Student distribution data
  const studentDistributionData = useMemo(() => {
    const operating = dailyOps?.operatingSummary?.operatingStudentsCount ?? 0
    const total = dailyOps?.operatingSummary?.totalStudentsInPeriod ?? 0
    const other = Math.max(0, total - operating)
    return [
      { name: 'Đang đi tour', value: operating, color: '#6366F1' },
      { name: 'Đã/Chưa đi', value: other, color: '#E5E7EB' },
    ]
  }, [dailyOps])

  // Action items breakdown
  const actionItemsData = useMemo(() => {
    return [
      {
        name: 'Quá hạn duyệt',
        value: overdueApproval,
        color: '#DC2626',
        severity: 'critical',
      },
      {
        name: 'Quá hạn báo cáo',
        value: overdueReports,
        color: '#EA580C',
        severity: 'serious',
      },
      {
        name: 'Chờ duyệt',
        value: pendingApproval,
        color: '#F59E0B',
        severity: 'warning',
      },
      {
        name: 'Sự cố mở',
        value: openIncidents,
        color: '#EF4444',
        severity: 'critical',
      },
    ].filter((item) => item.value > 0)
  }, [overdueApproval, overdueReports, pendingApproval, openIncidents])

  // Overall quality score (0-100)
  const qualityScore = useMemo(() => {
    const avgRating = overview?.averageRating ?? 0
    const incidentRate = dailyOps?.qualitySnapshot?.incidentRatePct ?? 0
    const lowRatingCount = dailyOps?.qualitySnapshot?.lowRatingCount ?? 0
    const totalPlans = dailyOps?.qualitySnapshot?.totalPlans ?? 1

    // Rating component: 0-5 => 0-50 points
    const ratingScore = (avgRating / 5) * 50

    // Incident component: lower is better, 0% = 30 points, 100% = 0 points
    const incidentScore = Math.max(0, 30 - (incidentRate / 100) * 30)

    // Low rating component: 0 low ratings = 20 points, all low = 0 points
    const lowRatingRatio = lowRatingCount / Math.max(1, totalPlans)
    const lowRatingScore = Math.max(0, 20 - lowRatingRatio * 20)

    const total = Math.round(ratingScore + incidentScore + lowRatingScore)
    return Math.min(100, Math.max(0, total))
  }, [overview, dailyOps])

  const qualityScoreColor = useMemo(() => {
    if (qualityScore >= 80) return '#10B981' // green
    if (qualityScore >= 60) return '#F59E0B' // amber
    if (qualityScore >= 40) return '#F97316' // orange
    return '#EF4444' // red
  }, [qualityScore])

  const qualityScoreData = useMemo(() => [
    { name: 'Score', value: qualityScore, color: qualityScoreColor },
    { name: 'Remaining', value: 100 - qualityScore, color: '#F3F4F6' },
  ], [qualityScore, qualityScoreColor])

  const openPackageDrilldown = async (pkg) => {
    setSelectedPackage(pkg)
    setPackageFeedback(null)
    try {
      const fb = await getFeedbackAnalytics({
        audience: 'tour_manager',
        from,
        to,
        tourPackageId: pkg.tourPackageId,
      })
      setPackageFeedback(fb)
    } catch (error) {
      toast.error(error?.message || 'Không tải phản hồi gói tour.')
    }
  }

  return (
    <div className="space-y-5">
      <PageHeader
        crumbs={[{ label: 'Bảng điều khiển' }]}
        title="Bảng điều khiển quản lý tour"
        description="Hàng đợi duyệt, SLA, lịch 7 ngày tới và chất lượng vận hành theo khoảng ngày đã lọc."
        onRefresh={load}
        refreshing={loading}
        actions={
          <Button size="sm" variant="outline" to="/tour-manager/post-tour-reports">
            Báo cáo sau tour
          </Button>
        }
      />

      <Card className="space-y-3">
        <p className="text-[11px] font-semibold uppercase tracking-wide text-neutral-500">Bộ lọc</p>
        <div className="flex flex-col gap-3 lg:flex-row lg:items-end lg:justify-between">
          <div className="flex flex-wrap items-end gap-3">
            <label className="min-w-[10rem]">
              <span className="mb-1.5 block text-[11px] font-semibold uppercase tracking-wide text-neutral-500">
                Từ ngày
              </span>
              <input
                type="date"
                className={inputClass}
                value={from}
                onChange={(event) => setFrom(event.target.value)}
              />
            </label>
            <label className="min-w-[10rem]">
              <span className="mb-1.5 block text-[11px] font-semibold uppercase tracking-wide text-neutral-500">
                Đến ngày
              </span>
              <input
                type="date"
                className={inputClass}
                value={to}
                onChange={(event) => setTo(event.target.value)}
              />
            </label>
            <Button size="sm" onClick={load} disabled={loading}>
              {loading ? 'Đang tải…' : 'Áp dụng'}
            </Button>
          </div>
          <p className="max-w-xl text-xs leading-relaxed text-neutral-500">
            Doanh thu tour:{' '}
            <span className="font-medium tabular-nums text-neutral-700">{formatMoney(overview?.totalRevenue)}</span>
            {' '}· Thu từ hủy:{' '}
            <span className="font-medium tabular-nums text-neutral-700">{formatMoney(overview?.cancellationIncome)}</span>
            {' '}({overview?.cancellationCount ?? 0} lần) · HĐ còn hiệu lực theo ngày vận hành; hủy muộn tách phần giữ lại.
          </p>
        </div>
      </Card>

      {overdueTotal > 0 ? (
        <div
          role="status"
          className="flex items-start gap-3 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-950"
        >
          <AlertTriangle className="mt-0.5 shrink-0 text-rose-700" size={16} aria-hidden />
          <p>
            Có <strong>{overdueTotal} mục quá hạn SLA</strong>
            {overdueApproval > 0 ? ` · ${overdueApproval} kế hoạch trễ mốc duyệt` : ''}
            {overdueReports > 0 ? ` · ${overdueReports} báo cáo sau tour chưa chốt` : ''}
            . Ưu tiên xử lý trước khi nhận tour mới.
          </p>
        </div>
      ) : needsAction > 0 ? (
        <div
          role="status"
          className="flex items-start gap-3 rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-950"
        >
          <Siren className="mt-0.5 shrink-0 text-amber-700" size={16} aria-hidden />
          <p>
            Có <strong>{needsAction} việc cần xử lý trong ngày</strong>
            {pendingApproval > 0 ? ` · ${pendingApproval} kế hoạch chờ duyệt` : ''}
            {openIncidents > 0 ? ` · ${openIncidents} sự cố đang mở` : ''}.
          </p>
        </div>
      ) : !loading ? (
        <div
          role="status"
          className="flex items-start gap-3 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-950"
        >
          <CheckCircle2 className="mt-0.5 shrink-0 text-emerald-700" size={16} aria-hidden />
          <p>Không có mục quá hạn. Hàng đợi duyệt và sự cố đang trong ngưỡng bình thường.</p>
        </div>
      ) : null}

      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-6">
        <MetricCard
          icon={Radio}
          label="Tour đang vận hành"
          value={loading ? '—' : dailyOps?.operatingSummary?.operatingToursCount ?? 0}
          hint={`${dailyOps?.operatingSummary?.operatingStudentsCount ?? 0} học sinh đang đi`}
          tone={(dailyOps?.operatingSummary?.operatingToursCount ?? 0) > 0 ? 'success' : 'neutral'}
        />
        <MetricCard
          icon={Users}
          label="Tổng số học sinh"
          value={loading ? '—' : dailyOps?.operatingSummary?.totalStudentsInPeriod ?? 0}
          hint="Học sinh trong kỳ lọc"
          tone="neutral"
        />
        <MetricCard
          icon={ClipboardList}
          label="Kế hoạch trong kỳ"
          value={loading ? '—' : overview?.bookingCount ?? 0}
          hint="Theo ngày vận hành"
        />
        <MetricCard
          icon={ClipboardCheck}
          label="Cần xử lý"
          value={loading ? '—' : needsAction}
          hint="Chờ duyệt + sự cố mở"
          tone={needsAction > 0 ? 'warning' : 'success'}
        />
        <MetricCard
          icon={AlertTriangle}
          label="Quá hạn SLA"
          value={loading ? '—' : overdueTotal}
          hint="Duyệt kế hoạch + báo cáo sau tour"
          tone={overdueTotal > 0 ? 'danger' : 'success'}
        />
        <MetricCard
          icon={Star}
          label="Điểm phản hồi TB"
          value={loading ? '—' : overview?.averageRating != null ? `${overview.averageRating}/5` : '—'}
          hint={`${overview?.ratingCount ?? 0} đánh giá phụ huynh / trường`}
          tone="success"
        />
      </div>

      <Panel
        icon={Radio}
        title={`Tour đang vận hành (${dailyOps?.operatingSummary?.operatingToursCount ?? 0})`}
        subtitle={`Tổng số ${dailyOps?.operatingSummary?.operatingStudentsCount ?? 0} học sinh đang tham gia tour thực tế trên trường`}
      >
        {loading ? (
          <div className="h-32 animate-pulse rounded-xl bg-neutral-100" />
        ) : !dailyOps?.operatingSummary?.operatingPlans?.length ? (
          <EmptyState
            icon={Radio}
            title="Không có tour nào đang vận hành"
            description="Hiện tại không có kế hoạch tour nào ở trạng thái Đang đi (IN_PROGRESS)."
          />
        ) : (
          <div className="space-y-3">
            {dailyOps.operatingSummary.operatingPlans.map((plan) => (
              <div
                key={plan.operationPlanId}
                className="flex flex-col gap-3 rounded-xl border border-neutral-200 bg-white p-4 transition-colors duration-200 hover:border-neutral-300 sm:flex-row sm:items-center sm:justify-between"
              >
                <div className="min-w-0 flex-1 space-y-1">
                  <div className="flex items-center gap-2">
                    <span className="inline-flex items-center gap-1.5 rounded-full bg-emerald-100 px-2.5 py-0.5 text-xs font-semibold text-emerald-800">
                      <span className="size-1.5 animate-pulse rounded-full bg-emerald-600" />
                      Đang đi tour
                    </span>
                    {plan.openIncidentsCount > 0 ? (
                      <span className="inline-flex items-center gap-1 rounded-full bg-rose-100 px-2.5 py-0.5 text-xs font-semibold text-rose-800">
                        <AlertTriangle size={12} />
                        {plan.openIncidentsCount} sự cố
                      </span>
                    ) : null}
                  </div>
                  <h3 className="truncate text-sm font-semibold text-neutral-950">
                    {plan.tourPackageName || 'Chương trình tour'}
                  </h3>
                  <p className="text-xs text-neutral-500">
                    {plan.schoolName ? `Trường ${plan.schoolName}` : 'Đoàn học sinh'}
                    {' · '}
                    <span className="font-medium text-neutral-700">{plan.studentCount} học sinh</span>
                    {plan.plannedDate ? ` · Ngày đi ${formatDay(plan.plannedDate)}` : ''}
                  </p>
                </div>
                <div className="flex shrink-0 items-center gap-2">
                  <Button size="sm" variant="outline" to="/tracking">
                    Live GPS
                  </Button>
                  <Button size="sm" variant="ghost" to="/tour-manager/operation-plans">
                    Xem kế hoạch
                  </Button>
                </div>
              </div>
            ))}
          </div>
        )}
      </Panel>

      <div className="flex flex-wrap gap-2">
        {[
          { to: '/tour-manager/operation-plans', label: 'Hàng đợi duyệt', icon: ClipboardCheck },
          { to: '/tour-manager/incidents', label: 'Sự cố', icon: CircleAlert },
          { to: '/tour-manager/post-tour-reports', label: 'Báo cáo sau tour', icon: FileText },
          { to: '/tour-manager/contract-templates', label: 'Mẫu hợp đồng', icon: FilePen },
        ].map((item) => {
          const Icon = item.icon
          return (
            <Link
              key={item.to}
              to={item.to}
              className="inline-flex cursor-pointer items-center gap-1.5 rounded-full border border-neutral-200 bg-white px-3 py-1.5 text-xs font-medium text-neutral-700 transition-colors duration-200 hover:border-neutral-300 hover:bg-neutral-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-neutral-400"
            >
              <Icon size={13} aria-hidden />
              {item.label}
            </Link>
          )
        })}
      </div>

      <div className="grid gap-4 lg:grid-cols-2">
        <Panel icon={Siren} title="Cần xử lý ngay" subtitle="Vào hàng đợi tương ứng để xử lý trong ngày">
          <div className="space-y-2">
            <QueueRow
              to="/tour-manager/operation-plans"
              icon={ClipboardCheck}
              title="Kế hoạch chờ duyệt"
              hint="Trạng thái IN_REVIEW"
              count={pendingApproval}
              severity="warning"
            />
            <QueueRow
              to="/tour-manager/incidents"
              icon={CircleAlert}
              title="Sự cố đang mở"
              hint="OPEN / ACKNOWLEDGED / ESCALATED"
              count={openIncidents}
              severity="danger"
            />
          </div>
        </Panel>

        <Panel icon={AlertTriangle} title="Quá hạn / SLA" subtitle="Đã trễ so với mốc vận hành">
          <div className="space-y-2">
            <QueueRow
              to="/tour-manager/operation-plans"
              icon={ClipboardCheck}
              title="Quá hạn mốc duyệt"
              hint="Plan IN_REVIEW đã qua ngày vận hành"
              count={overdueApproval}
              severity="danger"
            />
            <QueueRow
              to="/tour-manager/post-tour-reports"
              icon={FileText}
              title="Quá hạn báo cáo sau tour"
              hint="Plan COMPLETED chưa chốt checklist"
              count={overdueReports}
              severity="danger"
            />
          </div>
        </Panel>
      </div>

      <div className="grid gap-4 lg:grid-cols-2">
        <Panel
          icon={CalendarRange}
          title="Lịch vận hành 7 ngày tới"
          subtitle={
            dailyOps?.nextSevenDays?.hotspotDate
              ? `Ngày cao điểm: ${formatDay(dailyOps.nextSevenDays.hotspotDate)} (${dailyOps.nextSevenDays.hotspotCount} tour)`
              : 'Chưa có ngày cao điểm'
          }
        >
          {loading ? (
            <ChartSkeleton />
          ) : weekLoads.length === 0 ? (
            <EmptyState icon={CalendarRange} title="Không có lịch" description="Chưa có kế hoạch trong 7 ngày tới." />
          ) : (
            <div className="h-56">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={weekLoads} margin={{ top: 8, right: 8, left: 0, bottom: 0 }}>
                  <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="#e5e5e5" />
                  <XAxis dataKey="label" tick={{ fontSize: 11, fill: '#737373' }} axisLine={false} tickLine={false} />
                  <YAxis allowDecimals={false} tick={{ fontSize: 11, fill: '#737373' }} axisLine={false} tickLine={false} />
                  <Tooltip contentStyle={tooltipStyle} formatter={(value) => [value, 'Số tour']} />
                  <Bar dataKey="planCount" radius={[6, 6, 0, 0]} maxBarSize={36}>
                    {weekLoads.map((entry, index) => (
                      <Cell key={`cell-${index}`} fill={entry.isHotspot ? '#EF4444' : '#6366F1'} />
                    ))}
                  </Bar>
                </BarChart>
              </ResponsiveContainer>
            </div>
          )}
        </Panel>

        <Panel icon={Gauge} title="Chất lượng vận hành" subtitle="Theo phạm vi lọc hiện tại">
          <div className="grid gap-3 sm:grid-cols-2">
            <MetricCard
              icon={Flame}
              label="Rating dưới ngưỡng"
              value={dailyOps?.qualitySnapshot?.lowRatingCount ?? 0}
              hint="Feedback 1–3 sao"
              tone={(dailyOps?.qualitySnapshot?.lowRatingCount ?? 0) > 0 ? 'warning' : 'success'}
            />
            <MetricCard
              icon={CircleAlert}
              label="Tour có sự cố"
              value={`${dailyOps?.qualitySnapshot?.incidentRatePct ?? 0}%`}
              hint={`${dailyOps?.qualitySnapshot?.plansWithIncident ?? 0}/${dailyOps?.qualitySnapshot?.totalPlans ?? 0} tour`}
              tone={(dailyOps?.qualitySnapshot?.incidentRatePct ?? 0) > 0 ? 'warning' : 'neutral'}
            />
          </div>
        </Panel>
      </div>

      <Panel
        icon={Gauge}
        title="Chỉ số sức khỏe vận hành"
        subtitle="Tổng hợp rating, tỷ lệ sự cố và phản hồi kém — 0-100 điểm"
      >
        {loading ? (
          <ChartSkeleton className="h-64" />
        ) : (
          <div className="flex flex-col items-center gap-4">
            <div className="relative h-48 w-48">
              <ResponsiveContainer width="100%" height="100%">
                <PieChart>
                  <Pie
                    data={qualityScoreData}
                    cx="50%"
                    cy="50%"
                    startAngle={180}
                    endAngle={0}
                    innerRadius={65}
                    outerRadius={85}
                    paddingAngle={0}
                    dataKey="value"
                  >
                    {qualityScoreData.map((entry, index) => (
                      <Cell key={`cell-${index}`} fill={entry.color} stroke="none" />
                    ))}
                  </Pie>
                </PieChart>
              </ResponsiveContainer>
              <div className="absolute inset-0 flex flex-col items-center justify-center pb-6">
                <p className="text-5xl font-bold tabular-nums" style={{ color: qualityScoreColor }}>
                  {qualityScore}
                </p>
                <p className="text-sm font-medium text-neutral-500">/ 100 điểm</p>
              </div>
            </div>
            <div className="grid w-full grid-cols-3 gap-2 text-center">
              <div className="rounded-lg bg-neutral-50 px-3 py-2">
                <p className="text-xs text-neutral-500">Đánh giá TB</p>
                <p className="mt-0.5 text-lg font-semibold text-neutral-800">
                  {overview?.averageRating?.toFixed(1) ?? '—'}/5
                </p>
              </div>
              <div className="rounded-lg bg-neutral-50 px-3 py-2">
                <p className="text-xs text-neutral-500">Tỷ lệ sự cố</p>
                <p className="mt-0.5 text-lg font-semibold text-neutral-800">
                  {dailyOps?.qualitySnapshot?.incidentRatePct ?? 0}%
                </p>
              </div>
              <div className="rounded-lg bg-neutral-50 px-3 py-2">
                <p className="text-xs text-neutral-500">Rating thấp</p>
                <p className="mt-0.5 text-lg font-semibold text-neutral-800">
                  {dailyOps?.qualitySnapshot?.lowRatingCount ?? 0}
                </p>
              </div>
            </div>
            <div className="w-full space-y-1 text-xs text-neutral-600">
              <p className="flex items-center gap-2">
                <span className="size-2 rounded-full bg-emerald-500" />
                <span>80-100: Xuất sắc</span>
              </p>
              <p className="flex items-center gap-2">
                <span className="size-2 rounded-full bg-amber-500" />
                <span>60-79: Tốt</span>
              </p>
              <p className="flex items-center gap-2">
                <span className="size-2 rounded-full bg-orange-500" />
                <span>40-59: Cần cải thiện</span>
              </p>
              <p className="flex items-center gap-2">
                <span className="size-2 rounded-full bg-rose-500" />
                <span>&lt;40: Cần hành động ngay</span>
              </p>
            </div>
          </div>
        )}
      </Panel>

      <div className="grid gap-4 lg:grid-cols-2">
        <Panel
          icon={Activity}
          title="Phân bố chất lượng tour"
          subtitle={`${dailyOps?.qualitySnapshot?.totalPlans ?? 0} tour trong kỳ · Tỷ lệ sự cố ${dailyOps?.qualitySnapshot?.incidentRatePct ?? 0}%`}
        >
          {loading ? (
            <ChartSkeleton className="h-64" />
          ) : !dailyOps?.qualitySnapshot?.totalPlans ? (
            <EmptyState
              icon={Activity}
              title="Chưa có dữ liệu"
              description="Khi có tour vận hành, biểu đồ chất lượng sẽ hiện ở đây."
            />
          ) : (
            <div className="flex items-center gap-6">
              <div className="h-52 flex-1">
                <ResponsiveContainer width="100%" height="100%">
                  <PieChart>
                    <Pie
                      data={qualityDonutData}
                      cx="50%"
                      cy="50%"
                      innerRadius={60}
                      outerRadius={90}
                      paddingAngle={2}
                      dataKey="value"
                    >
                      {qualityDonutData.map((entry, index) => (
                        <Cell key={`cell-${index}`} fill={entry.color} />
                      ))}
                    </Pie>
                    <Tooltip
                      contentStyle={tooltipStyle}
                      formatter={(value, name) => [value, name]}
                    />
                  </PieChart>
                </ResponsiveContainer>
              </div>
              <div className="flex-1 space-y-3">
                {qualityDonutData.map((item, idx) => (
                  <div key={idx} className="flex items-center gap-3">
                    <div
                      className="size-4 shrink-0 rounded"
                      style={{ backgroundColor: item.color }}
                      aria-hidden
                    />
                    <div className="min-w-0 flex-1">
                      <p className="text-sm font-medium text-neutral-800">{item.name}</p>
                      <p className="text-xs text-neutral-500">
                        {item.value} tour (
                        {dailyOps?.qualitySnapshot?.totalPlans > 0
                          ? Math.round((item.value / dailyOps.qualitySnapshot.totalPlans) * 100)
                          : 0}
                        %)
                      </p>
                    </div>
                  </div>
                ))}
              </div>
            </div>
          )}
        </Panel>

        <Panel
          icon={Users}
          title="Phân bố học sinh"
          subtitle={`${dailyOps?.operatingSummary?.totalStudentsInPeriod ?? 0} học sinh tổng · ${dailyOps?.operatingSummary?.operatingStudentsCount ?? 0} đang đi tour`}
        >
          {loading ? (
            <ChartSkeleton className="h-64" />
          ) : !dailyOps?.operatingSummary?.totalStudentsInPeriod ? (
            <EmptyState
              icon={Users}
              title="Chưa có dữ liệu"
              description="Khi có booking với học sinh, biểu đồ sẽ hiện ở đây."
            />
          ) : (
            <div className="flex items-center gap-6">
              <div className="h-52 flex-1">
                <ResponsiveContainer width="100%" height="100%">
                  <PieChart>
                    <Pie
                      data={studentDistributionData}
                      cx="50%"
                      cy="50%"
                      innerRadius={60}
                      outerRadius={90}
                      paddingAngle={2}
                      dataKey="value"
                    >
                      {studentDistributionData.map((entry, index) => (
                        <Cell key={`cell-${index}`} fill={entry.color} />
                      ))}
                    </Pie>
                    <Tooltip
                      contentStyle={tooltipStyle}
                      formatter={(value, name) => [`${value} học sinh`, name]}
                    />
                  </PieChart>
                </ResponsiveContainer>
              </div>
              <div className="flex-1 space-y-3">
                {studentDistributionData.map((item, idx) => (
                  <div key={idx} className="flex items-center gap-3">
                    <div
                      className="size-4 shrink-0 rounded"
                      style={{ backgroundColor: item.color }}
                      aria-hidden
                    />
                    <div className="min-w-0 flex-1">
                      <p className="text-sm font-medium text-neutral-800">{item.name}</p>
                      <p className="text-xs text-neutral-500">
                        {item.value} học sinh (
                        {dailyOps?.operatingSummary?.totalStudentsInPeriod > 0
                          ? Math.round(
                              (item.value / dailyOps.operatingSummary.totalStudentsInPeriod) * 100,
                            )
                          : 0}
                        %)
                      </p>
                    </div>
                  </div>
                ))}
              </div>
            </div>
          )}
        </Panel>
      </div>

      {actionItemsData.length > 0 && (
        <Panel
          icon={ClipboardCheck}
          title="Chi tiết việc cần xử lý"
          subtitle="Phân tích các hạng mục theo mức độ ưu tiên"
        >
          {loading ? (
            <ChartSkeleton className="h-48" />
          ) : (
            <div className="h-48">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={actionItemsData} layout="horizontal" margin={{ top: 8, right: 8, left: 0, bottom: 0 }}>
                  <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="#e5e5e5" />
                  <XAxis type="category" dataKey="name" tick={{ fontSize: 11, fill: '#737373' }} axisLine={false} tickLine={false} />
                  <YAxis type="number" allowDecimals={false} tick={{ fontSize: 11, fill: '#737373' }} axisLine={false} tickLine={false} />
                  <Tooltip
                    contentStyle={tooltipStyle}
                    formatter={(value, name, props) => [value, props.payload.name]}
                  />
                  <Bar dataKey="value" radius={[6, 6, 0, 0]} maxBarSize={60}>
                    {actionItemsData.map((entry, index) => (
                      <Cell key={`cell-${index}`} fill={entry.color} />
                    ))}
                  </Bar>
                </BarChart>
              </ResponsiveContainer>
            </div>
          )}
        </Panel>
      )}

      <div className="grid gap-4 lg:grid-cols-2">
        <Panel
          icon={MessageSquareHeart}
          title="Phản hồi sau tour"
          subtitle={
            feedback?.averageRating != null
              ? `Trung bình ${feedback.averageRating}/5 · ${feedback.ratingCount} đánh giá`
              : 'Đánh giá 1–5 từ phụ huynh / trường'
          }
        >
          {loading ? (
            <ChartSkeleton />
          ) : !feedback?.ratingCount ? (
            <EmptyState
              icon={Star}
              title="Chưa có phản hồi"
              description="Khi tour hoàn tất và có feedback, phân bố sao sẽ hiện ở đây."
            />
          ) : (
            <>
              <div className="h-44">
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={ratingBars} margin={{ top: 8, right: 8, left: 0, bottom: 0 }}>
                    <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="#e5e5e5" />
                    <XAxis dataKey="rating" tick={{ fontSize: 11, fill: '#737373' }} axisLine={false} tickLine={false} />
                    <YAxis allowDecimals={false} tick={{ fontSize: 11, fill: '#737373' }} axisLine={false} tickLine={false} />
                    <Tooltip contentStyle={tooltipStyle} />
                    <Bar dataKey="count" fill="#10B981" name="Số đánh giá" radius={[6, 6, 0, 0]} maxBarSize={40} />
                  </BarChart>
                </ResponsiveContainer>
              </div>
              <ul className="max-h-44 space-y-2 overflow-y-auto border-t border-neutral-100 pt-3">
                {(feedback.recent || []).slice(0, 6).map((item, idx) => (
                  <li
                    key={`${item.operationPlanId}-${idx}`}
                    className="rounded-lg border border-neutral-100 bg-neutral-50 px-3 py-2 text-xs"
                  >
                    <div className="flex items-center justify-between gap-2">
                      <span className="font-semibold text-neutral-800">
                        {item.rating} sao · {item.actorRole || '—'}
                      </span>
                      <span className="truncate text-neutral-400">{item.packageName || '—'}</span>
                    </div>
                    {item.comment ? <p className="mt-1 leading-relaxed text-neutral-600">{item.comment}</p> : null}
                  </li>
                ))}
              </ul>
            </>
          )}
        </Panel>

        <Panel icon={BarChart3} title="Tình trạng kế hoạch" subtitle="Toàn hệ thống trong kỳ lọc — so sánh theo số lượng">
          {loading ? (
            <ChartSkeleton />
          ) : statusRows.length === 0 ? (
            <EmptyState icon={ClipboardList} title="Không có dữ liệu trạng thái" description="Thử đổi khoảng ngày lọc." />
          ) : (
            <ul className="space-y-2.5">
              {statusRows.map((row) => (
                <li key={row.status}>
                  <div className="mb-1 flex items-center justify-between gap-2 text-xs">
                    <span className="font-medium text-neutral-800">{row.label}</span>
                    <span className="tabular-nums font-semibold text-neutral-600">{row.count}</span>
                  </div>
                  <div className="h-2 overflow-hidden rounded-full bg-neutral-100">
                    <div
                      className="h-full rounded-full bg-indigo-500 transition-[width] duration-200"
                      style={{ width: `${Math.round((row.count / statusMax) * 100)}%` }}
                    />
                  </div>
                </li>
              ))}
            </ul>
          )}
        </Panel>
      </div>

      <Panel
        icon={Package}
        title="Gói tour được đặt nhiều / ít"
        subtitle="Toàn hệ thống — chọn gói để xem phản hồi"
      >
        {loading ? (
          <ChartSkeleton className="h-80" />
        ) : topPackages.length === 0 ? (
          <EmptyState icon={Package} title="Chưa có booking theo gói" description="Khi có booking gắn gói tour, biểu đồ sẽ hiện." />
        ) : (
          <div className="grid gap-6 lg:grid-cols-[1.4fr_1fr]">
            <div className="h-80">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={topPackages} layout="vertical" margin={{ left: 8, right: 16, top: 4, bottom: 4 }}>
                  <CartesianGrid strokeDasharray="3 3" horizontal={false} stroke="#e5e5e5" />
                  <XAxis type="number" allowDecimals={false} tick={{ fontSize: 11, fill: '#737373' }} axisLine={false} />
                  <YAxis
                    type="category"
                    dataKey="packageName"
                    width={128}
                    tick={{ fontSize: 11, fill: '#262626' }}
                    axisLine={false}
                    tickLine={false}
                  />
                  <Tooltip
                    contentStyle={tooltipStyle}
                    formatter={(value, name) => {
                      if (name === 'bookingCount') return [value, 'Số booking']
                      if (name === 'revenue') return [formatMoney(value), 'Doanh thu']
                      return [value, name]
                    }}
                  />
                  <Bar
                    dataKey="bookingCount"
                    fill="#6366F1"
                    radius={[0, 6, 6, 0]}
                    maxBarSize={22}
                    cursor="pointer"
                    onClick={(data) => data?.tourPackageId && openPackageDrilldown(data)}
                  />
                </BarChart>
              </ResponsiveContainer>
            </div>
            <div className="rounded-xl border border-neutral-200 bg-neutral-50 p-4">
              <p className="text-[11px] font-semibold uppercase tracking-wide text-neutral-500">Đặt ít nhất</p>
              {bottomPackages.length === 0 ? (
                <p className="mt-3 text-sm text-neutral-500">Chưa đủ dữ liệu để xếp hạng thấp.</p>
              ) : (
                <ul className="mt-3 space-y-1.5">
                  {bottomPackages.map((pkg, index) => (
                    <li key={pkg.tourPackageId}>
                      <button
                        type="button"
                        onClick={() => openPackageDrilldown(pkg)}
                        className="flex w-full cursor-pointer items-center gap-3 rounded-xl border border-neutral-200 bg-white px-3 py-2.5 text-left transition-colors duration-200 hover:border-neutral-300 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-neutral-400"
                      >
                        <span className="flex size-7 shrink-0 items-center justify-center rounded-lg bg-neutral-100 text-xs font-semibold text-neutral-500">
                          {index + 1}
                        </span>
                        <span className="min-w-0 flex-1 truncate text-sm font-medium text-neutral-800">
                          {pkg.packageName}
                        </span>
                        <span className="shrink-0 tabular-nums text-xs font-semibold text-neutral-500">
                          {pkg.bookingCount}
                        </span>
                      </button>
                    </li>
                  ))}
                </ul>
              )}
            </div>
          </div>
        )}
      </Panel>

      <Drawer
        open={!!selectedPackage}
        onClose={() => {
          setSelectedPackage(null)
          setPackageFeedback(null)
        }}
        title={selectedPackage?.packageName || 'Chi tiết gói tour'}
        widthClassName="w-full max-w-md"
      >
        {selectedPackage ? (
          <div className="space-y-4">
            <div className="grid grid-cols-3 gap-2">
              <div className="rounded-xl border border-neutral-200 bg-white px-3 py-2.5 text-center">
                <p className="text-[10px] font-semibold uppercase tracking-wide text-neutral-400">Booking</p>
                <p className="mt-1 text-sm font-semibold tabular-nums">{selectedPackage.bookingCount}</p>
              </div>
              <div className="rounded-xl border border-neutral-200 bg-white px-3 py-2.5 text-center">
                <p className="text-[10px] font-semibold uppercase tracking-wide text-neutral-400">Xác nhận</p>
                <p className="mt-1 text-sm font-semibold tabular-nums">{selectedPackage.confirmedCount}</p>
              </div>
              <div className="rounded-xl border border-neutral-200 bg-white px-3 py-2.5 text-center">
                <p className="text-[10px] font-semibold uppercase tracking-wide text-neutral-400">Doanh thu HĐ</p>
                <p className="mt-1 text-sm font-semibold tabular-nums">{formatMoney(selectedPackage.revenue)}</p>
              </div>
            </div>
            <div className="rounded-xl border border-neutral-200 bg-neutral-50 p-4">
              <p className="text-xs font-semibold uppercase tracking-wide text-neutral-500">Phản hồi</p>
              <p className="mt-1 text-sm font-semibold text-neutral-900">
                {packageFeedback?.averageRating != null
                  ? `${packageFeedback.averageRating}/5 (${packageFeedback.ratingCount})`
                  : selectedPackage.averageRating != null
                    ? `${selectedPackage.averageRating}/5 (${selectedPackage.ratingCount})`
                    : '—'}
              </p>
              {(packageFeedback?.recent || []).length > 0 ? (
                <ul className="mt-3 space-y-2">
                  {packageFeedback.recent.slice(0, 5).map((item, idx) => (
                    <li key={`${item.operationPlanId}-pkg-${idx}`} className="text-xs text-neutral-600">
                      <span className="font-semibold text-neutral-800">{item.rating} sao</span>
                      {item.comment ? ` — ${item.comment}` : ''}
                    </li>
                  ))}
                </ul>
              ) : (
                <p className="mt-2 text-xs text-neutral-500">Chưa có bình luận trong khoảng ngày.</p>
              )}
            </div>
            <Button variant="outline" size="sm" to="/management/tour-packages" className="w-full">
              Mở danh sách gói tour
            </Button>
          </div>
        ) : null}
      </Drawer>
    </div>
  )
}
