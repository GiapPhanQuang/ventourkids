import { useCallback, useEffect, useMemo, useState } from 'react'
import { toast } from 'sonner'
import {
  BarChart3,
  CircleAlert,
  ClipboardCheck,
  CalendarRange,
  ClipboardList,
  Flame,
  Gauge,
  MessageSquareHeart,
  OctagonAlert,
  Package,
  Star,
  Siren,
  TrendingUp,
  Wallet,
} from 'lucide-react'
import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  Legend,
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
import SalesBookingMetricCard from '../../booking/components/SalesBookingMetricCard'
import { SALES_BOOKING_UI } from '../../booking/components/salesBookingUi'
import {
  getAnalyticsOverview,
  getFeedbackAnalytics,
  getMonthlyRevenue,
  getMonthlyRevenueDetail,
  getTourManagerDailyOps,
  getTourPackageStats,
  getTourStatusAnalytics,
} from '../api/analyticsApi'

const MONTH_LABELS = ['T1', 'T2', 'T3', 'T4', 'T5', 'T6', 'T7', 'T8', 'T9', 'T10', 'T11', 'T12']
const PIE_COLORS = ['#0c4a6e', '#0369a1', '#0284c7', '#059669', '#d97706', '#7c3aed', '#dc2626', '#64748b']

const BOOKING_STATUS_LABELS = {
  DRAFT: 'Nháp',
  PENDING: 'Chờ xử lý',
  IN_CONSULTATION: 'Tư vấn',
  PROPOSAL_SENT: 'Đã gửi đề xuất',
  ACCEPTED: 'Đã chấp nhận',
  CONFIRMED: 'Đã xác nhận',
  ONGOING: 'Đang diễn ra',
  CANCELLED: 'Đã hủy',
  COMPLETED: 'Hoàn thành',
}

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

function formatMoney(value) {
  if (value == null) return '—'
  return Number(value).toLocaleString('vi-VN')
}

function yearStartIso(year) {
  return `${year}-01-01`
}

function yearEndIso(year) {
  return `${year}-12-31`
}

/**
 * @param {{ role: 'sales' | 'tour-manager', crumbs?: Array, title?: string, description?: string }} props
 */
export default function AnalyticsDashboard({
  role = 'sales',
  crumbs = [],
  title = 'Phân tích',
  description = '',
}) {
  const audience = role === 'tour-manager' ? 'tour_manager' : 'sales'
  const isSales = role === 'sales'
  const nowYear = new Date().getFullYear()
  const [year, setYear] = useState(nowYear)
  // Default through year-end so upcoming visit dates (e.g. confirmed tours next week) still appear.
  // Revenue KPIs still only count contracts with revenue_recognized_at.
  const [from, setFrom] = useState(yearStartIso(nowYear))
  const [to, setTo] = useState(yearEndIso(nowYear))
  const [loading, setLoading] = useState(true)

  const [overview, setOverview] = useState(null)
  const [monthly, setMonthly] = useState(null)
  const [tourStatus, setTourStatus] = useState(null)
  const [packages, setPackages] = useState([])
  const [feedback, setFeedback] = useState(null)
  const [dailyOps, setDailyOps] = useState(null)

  const [selectedMonth, setSelectedMonth] = useState(null)
  const [monthDetail, setMonthDetail] = useState(null)
  const [monthLoading, setMonthLoading] = useState(false)

  const [selectedPackage, setSelectedPackage] = useState(null)
  const [packageFeedback, setPackageFeedback] = useState(null)

  const load = useCallback(async () => {
    setLoading(true)
    try {
      if (isSales) {
        const [ov, rev, status, pkgs] = await Promise.all([
          getAnalyticsOverview({ audience, from, to }),
          getMonthlyRevenue({ audience, year }),
          getTourStatusAnalytics({ audience, from, to }),
          getTourPackageStats({ audience, from, to, limit: 20 }),
        ])
        setOverview(ov)
        setMonthly(rev)
        setTourStatus(status)
        setPackages(Array.isArray(pkgs?.packages) ? pkgs.packages : [])
        setFeedback(null)
        setDailyOps(null)
      } else {
        const [ov, status, pkgs, fb, ops] = await Promise.all([
          getAnalyticsOverview({ audience, from, to }),
          getTourStatusAnalytics({ audience, from, to }),
          getTourPackageStats({ audience, from, to, limit: 20 }),
          getFeedbackAnalytics({ audience, from, to }),
          getTourManagerDailyOps({ audience, from, to }),
        ])
        setOverview(ov)
        setMonthly(null)
        setTourStatus(status)
        setPackages(Array.isArray(pkgs?.packages) ? pkgs.packages : [])
        setFeedback(fb)
        setDailyOps(ops)
      }
    } catch (error) {
      toast.error(error?.message || 'Không tải được dữ liệu phân tích.')
      setOverview(null)
      setMonthly(null)
      setTourStatus(null)
      setPackages([])
      setFeedback(null)
      setDailyOps(null)
    } finally {
      setLoading(false)
    }
  }, [audience, from, isSales, to, year])

  useEffect(() => {
    void load()
  }, [load])

  const revenueChartData = useMemo(() => {
    const months = monthly?.months || []
    return months.map((m) => ({
      month: m.month,
      label: MONTH_LABELS[m.month - 1] || `T${m.month}`,
      revenue: Number(m.revenue || 0),
      contractCount: m.contractCount || 0,
    }))
  }, [monthly])

  const statusChartData = useMemo(() => {
    const rows = isSales ? tourStatus?.bookingStatuses || [] : tourStatus?.operationPlanStatuses || []
    const labels = isSales ? BOOKING_STATUS_LABELS : PLAN_STATUS_LABELS
    return rows.map((row) => ({
      status: row.status,
      label: labels[row.status] || row.status,
      count: row.count,
    }))
  }, [isSales, tourStatus])

  const topPackages = useMemo(() => packages.slice(0, 8), [packages])
  const bottomPackages = useMemo(() => {
    if (packages.length <= 1) return []
    return [...packages].sort((a, b) => a.bookingCount - b.bookingCount).slice(0, 5)
  }, [packages])

  const ratingBars = useMemo(
    () => (feedback?.ratingDistribution || []).map((b) => ({ rating: `${b.rating}★`, count: b.count })),
    [feedback],
  )

  const openMonthDrilldown = async (month) => {
    setSelectedMonth(month)
    setMonthLoading(true)
    setMonthDetail(null)
    try {
      const detail = await getMonthlyRevenueDetail({ audience: 'sales', year, month })
      setMonthDetail(detail)
    } catch (error) {
      toast.error(error?.message || 'Không tải chi tiết tháng.')
    } finally {
      setMonthLoading(false)
    }
  }

  const openPackageDrilldown = async (pkg) => {
    setSelectedPackage(pkg)
    setPackageFeedback(null)
    if (!isSales) {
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
  }

  const onYearChange = (nextYear) => {
    const y = Number(nextYear)
    setYear(y)
    setFrom(yearStartIso(y))
    setTo(yearEndIso(y))
  }

  return (
    <div className="space-y-5">
      <PageHeader
        crumbs={crumbs}
        title={title}
        description={description}
        onRefresh={load}
        refreshing={loading}
      />

      {/* Filters */}
      <Card className="overflow-hidden !p-0">
        <div className="border-b border-slate-100 bg-gradient-to-r from-sky-50/80 via-white to-emerald-50/40 px-5 py-4">
          <p className={SALES_BOOKING_UI.sectionLabel}>
            <CalendarRange size={12} aria-hidden />
            Bộ lọc
          </p>
          <div className="mt-3 flex flex-wrap items-end gap-3">
            {isSales ? (
              <label className="min-w-[7rem]">
                <span className={SALES_BOOKING_UI.label}>Năm doanh thu</span>
                <select
                  className={`${SALES_BOOKING_UI.input} ${SALES_BOOKING_UI.focusRing}`}
                  value={year}
                  onChange={(e) => onYearChange(e.target.value)}
                >
                  {[nowYear, nowYear - 1, nowYear - 2].map((y) => (
                    <option key={y} value={y}>
                      {y}
                    </option>
                  ))}
                </select>
              </label>
            ) : null}
            <label className="min-w-[10rem]">
              <span className={SALES_BOOKING_UI.label}>Từ ngày</span>
              <input
                type="date"
                className={`${SALES_BOOKING_UI.input} ${SALES_BOOKING_UI.focusRing}`}
                value={from}
                onChange={(e) => setFrom(e.target.value)}
              />
            </label>
            <label className="min-w-[10rem]">
              <span className={SALES_BOOKING_UI.label}>Đến ngày</span>
              <input
                type="date"
                className={`${SALES_BOOKING_UI.input} ${SALES_BOOKING_UI.focusRing}`}
                value={to}
                onChange={(e) => setTo(e.target.value)}
              />
            </label>
            <Button size="sm" onClick={load} disabled={loading} className="mb-0.5">
              Áp dụng
            </Button>
            {!isSales ? (
              <Button size="sm" variant="outline" to="/tour-manager/post-tour-reports" className="mb-0.5 ml-auto">
                Báo cáo sau tour
              </Button>
            ) : null}
          </div>
          <p className="mt-3 text-xs leading-relaxed text-slate-500">
            {isSales
              ? 'Booking/funnel lọc theo ngày tham quan. Doanh thu chỉ đếm HĐ đã ghi nhận (finalize), không phải mọi booking đã xác nhận.'
              : 'Phạm vi: kế hoạch vận hành toàn hệ thống và phản hồi sau tour.'}
          </p>
        </div>
      </Card>

      {/* KPI row */}
      <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
        {isSales ? (
          <>
            <SalesBookingMetricCard
              icon={Wallet}
              label="Doanh thu đã ghi nhận"
              value={`${formatMoney(overview?.totalRevenue)} ₫`}
              hint="HĐ đã finalize trong kỳ"
              tone="info"
            />
            <SalesBookingMetricCard
              icon={TrendingUp}
              label="Hợp đồng ghi nhận"
              value={overview?.recognizedContractCount ?? 0}
              hint="Số HĐ có doanh thu"
              tone="success"
            />
            <SalesBookingMetricCard
              icon={ClipboardList}
              label="Booking của tôi"
              value={overview?.bookingCount ?? 0}
              hint="Theo ngày tham quan"
              tone="neutral"
            />
            <SalesBookingMetricCard
              icon={Package}
              label="Gói đang bán"
              value={packages.length}
              hint="Có ít nhất 1 booking"
              tone="warning"
            />
          </>
        ) : (
          <>
            <SalesBookingMetricCard
              icon={ClipboardList}
              label="Kế hoạch trong kỳ"
              value={overview?.bookingCount ?? 0}
              hint="Theo planned date"
              tone="info"
            />
            <SalesBookingMetricCard
              icon={Star}
              label="Điểm phản hồi TB"
              value={overview?.averageRating != null ? `${overview.averageRating}/5` : '—'}
              hint={`${overview?.ratingCount ?? 0} đánh giá`}
              tone="success"
            />
            <SalesBookingMetricCard
              icon={MessageSquareHeart}
              label="Số đánh giá"
              value={overview?.ratingCount ?? 0}
              hint="Parent + SchoolRep"
              tone="warning"
            />
            <SalesBookingMetricCard
              icon={Wallet}
              label="Doanh thu org (tham chiếu)"
              value={`${formatMoney(overview?.totalRevenue)} ₫`}
              hint="Không gắn portfolio Sales"
              tone="neutral"
            />
          </>
        )}
      </div>

      {!isSales ? (
        <>
          <div className="grid gap-4 lg:grid-cols-2">
            <ChartPanel
              icon={Siren}
              title="Cần xử lý ngay"
              subtitle="Các mục cần can thiệp trong ngày"
            >
              <div className="grid gap-3 sm:grid-cols-2">
                <SalesBookingMetricCard
                  icon={ClipboardCheck}
                  label="Kế hoạch chờ duyệt"
                  value={dailyOps?.actionRequired?.plansPendingApproval ?? 0}
                  hint="Trạng thái IN_REVIEW"
                  tone="warning"
                />
                <SalesBookingMetricCard
                  icon={CircleAlert}
                  label="Incident đang mở"
                  value={dailyOps?.actionRequired?.openIncidents ?? 0}
                  hint="OPEN / ACKNOWLEDGED / ESCALATED"
                  tone="neutral"
                />
              </div>
            </ChartPanel>

            <ChartPanel
              icon={OctagonAlert}
              title="Quá hạn / SLA"
              subtitle="Các mục đã trễ so với mốc vận hành"
            >
              <div className="grid gap-3 sm:grid-cols-2">
                <SalesBookingMetricCard
                  icon={ClipboardCheck}
                  label="Quá hạn mốc duyệt"
                  value={dailyOps?.slaSnapshot?.overdueApprovalPlans ?? 0}
                  hint="Plan IN_REVIEW đã qua ngày vận hành"
                  tone="warning"
                />
                <SalesBookingMetricCard
                  icon={MessageSquareHeart}
                  label="Quá hạn báo cáo sau tour"
                  value={dailyOps?.slaSnapshot?.overduePostTourReports ?? 0}
                  hint="Plan COMPLETED chưa chốt checklist"
                  tone="warning"
                />
              </div>
            </ChartPanel>
          </div>

          <div className="grid gap-4 lg:grid-cols-2">
            <ChartPanel
              icon={CalendarRange}
              title="Lịch vận hành 7 ngày tới"
              subtitle={dailyOps?.nextSevenDays?.hotspotDate
                ? `Ngày cao điểm: ${dailyOps.nextSevenDays.hotspotDate} (${dailyOps.nextSevenDays.hotspotCount} tour)`
                : 'Chưa có ngày cao điểm'}
            >
              <div className="h-56">
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={dailyOps?.nextSevenDays?.loads || []} margin={{ top: 8, right: 8, left: 0, bottom: 0 }}>
                    <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="#e2e8f0" />
                    <XAxis dataKey="date" tick={{ fontSize: 11, fill: '#64748b' }} axisLine={false} tickLine={false} />
                    <YAxis allowDecimals={false} tick={{ fontSize: 11, fill: '#64748b' }} axisLine={false} tickLine={false} />
                    <Tooltip contentStyle={tooltipStyle} formatter={(value) => [value, 'Số tour']} />
                    <Bar dataKey="planCount" fill="#0284c7" radius={[8, 8, 0, 0]} maxBarSize={40} />
                  </BarChart>
                </ResponsiveContainer>
              </div>
            </ChartPanel>

            <ChartPanel
              icon={Gauge}
              title="Chất lượng vận hành"
              subtitle="Theo phạm vi lọc hiện tại"
            >
              <div className="grid gap-3 sm:grid-cols-2">
                <SalesBookingMetricCard
                  icon={Flame}
                  label="Rating dưới ngưỡng"
                  value={dailyOps?.qualitySnapshot?.lowRatingCount ?? 0}
                  hint="Tổng feedback từ 1-3 sao"
                  tone="warning"
                />
                <SalesBookingMetricCard
                  icon={CircleAlert}
                  label="Tỉ lệ tour có sự cố"
                  value={`${dailyOps?.qualitySnapshot?.incidentRatePct ?? 0}%`}
                  hint={`${dailyOps?.qualitySnapshot?.plansWithIncident ?? 0}/${dailyOps?.qualitySnapshot?.totalPlans ?? 0} tour`}
                  tone="neutral"
                />
              </div>
            </ChartPanel>
          </div>

          <ChartPanel
            icon={TrendingUp}
            title="Quick actions"
            subtitle="Lối tắt điều hành hằng ngày của quản lý tour"
          >
            <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
              <Button to="/tour-manager/operation-plans" size="sm" variant="outline">Hàng đợi duyệt kế hoạch</Button>
              <Button to="/tour-manager/incidents" size="sm" variant="outline">Quản lý sự cố</Button>
              <Button to="/tour-manager/post-tour-reports" size="sm" variant="outline">Báo cáo sau tour</Button>
              <Button to="/tour-manager/contract-templates" size="sm" variant="outline">Mẫu hợp đồng</Button>
              <Button to="/tour-manager/analytics" size="sm" variant="outline">Trang phân tích chi tiết</Button>
            </div>
          </ChartPanel>
        </>
      ) : null}

      {/* Charts */}
      <div className="grid gap-4 lg:grid-cols-2">
        {isSales ? (
          <ChartPanel
            icon={BarChart3}
            title={`Doanh thu theo tháng · ${year}`}
            subtitle="Click cột để xem danh sách HĐ trong tháng"
          >
            {loading ? (
              <ChartSkeleton />
            ) : revenueChartData.every((d) => d.revenue === 0) ? (
              <EmptyState
                icon={Wallet}
                title="Chưa có doanh thu"
                description="Hoàn tất HĐ sau khi xác nhận số tiền để ghi nhận doanh thu."
              />
            ) : (
              <div className="h-72">
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={revenueChartData} margin={{ top: 8, right: 8, left: 0, bottom: 0 }}>
                    <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="#e2e8f0" />
                    <XAxis dataKey="label" tick={{ fontSize: 11, fill: '#64748b' }} axisLine={false} tickLine={false} />
                    <YAxis
                      tick={{ fontSize: 11, fill: '#64748b' }}
                      axisLine={false}
                      tickLine={false}
                      tickFormatter={(v) => `${Math.round(v / 1e6)}tr`}
                    />
                    <Tooltip
                      cursor={{ fill: 'rgba(14, 165, 233, 0.06)' }}
                      contentStyle={tooltipStyle}
                      formatter={(value) => [`${formatMoney(value)} ₫`, 'Doanh thu']}
                    />
                    <Bar
                      dataKey="revenue"
                      fill="#0284c7"
                      radius={[8, 8, 0, 0]}
                      maxBarSize={36}
                      cursor="pointer"
                      onClick={(data) => data?.month && openMonthDrilldown(data.month)}
                    />
                  </BarChart>
                </ResponsiveContainer>
              </div>
            )}
          </ChartPanel>
        ) : (
          <ChartPanel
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
                      <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="#e2e8f0" />
                      <XAxis dataKey="rating" tick={{ fontSize: 11, fill: '#64748b' }} axisLine={false} tickLine={false} />
                      <YAxis allowDecimals={false} tick={{ fontSize: 11, fill: '#64748b' }} axisLine={false} tickLine={false} />
                      <Tooltip contentStyle={tooltipStyle} />
                      <Bar dataKey="count" fill="#7c3aed" name="Số đánh giá" radius={[8, 8, 0, 0]} maxBarSize={40} />
                    </BarChart>
                  </ResponsiveContainer>
                </div>
                <ul className="mt-4 max-h-44 space-y-2 overflow-y-auto border-t border-slate-100 pt-4">
                  {(feedback.recent || []).slice(0, 6).map((item, idx) => (
                    <li
                      key={`${item.operationPlanId}-${idx}`}
                      className="rounded-xl border border-slate-100 bg-slate-50/80 px-3 py-2.5 text-xs"
                    >
                      <div className="flex items-center justify-between gap-2">
                        <span className="font-semibold text-slate-800">
                          {item.rating}★ · {item.actorRole || '—'}
                        </span>
                        <span className="truncate text-slate-400">{item.packageName || '—'}</span>
                      </div>
                      {item.comment ? <p className="mt-1 leading-relaxed text-slate-600">{item.comment}</p> : null}
                    </li>
                  ))}
                </ul>
              </>
            )}
          </ChartPanel>
        )}

        <ChartPanel
          icon={isSales ? ClipboardList : BarChart3}
          title={isSales ? 'Funnel booking' : 'Tình trạng kế hoạch vận hành'}
          subtitle={
            isSales
              ? 'Trạng thái booking trong portfolio của bạn'
              : 'Trạng thái operation plan toàn hệ thống'
          }
        >
          {loading ? (
            <ChartSkeleton />
          ) : statusChartData.length === 0 ? (
            <EmptyState
              icon={ClipboardList}
              title="Không có dữ liệu trạng thái"
              description="Thử đổi khoảng ngày lọc."
            />
          ) : (
            <div className="h-72">
              <ResponsiveContainer width="100%" height="100%">
                <PieChart>
                  <Pie
                    data={statusChartData}
                    dataKey="count"
                    nameKey="label"
                    cx="50%"
                    cy="48%"
                    innerRadius={52}
                    outerRadius={88}
                    paddingAngle={2}
                    label={({ label, percent }) => `${label} ${(percent * 100).toFixed(0)}%`}
                  >
                    {statusChartData.map((entry, index) => (
                      <Cell key={entry.status} fill={PIE_COLORS[index % PIE_COLORS.length]} stroke="#fff" strokeWidth={2} />
                    ))}
                  </Pie>
                  <Tooltip contentStyle={tooltipStyle} />
                  <Legend wrapperStyle={{ fontSize: 12 }} />
                </PieChart>
              </ResponsiveContainer>
            </div>
          )}
        </ChartPanel>

        <ChartPanel
          className="lg:col-span-2"
          icon={Package}
          title={isSales ? 'Gói tour bạn đang bán' : 'Gói tour được đặt nhiều / ít'}
          subtitle={
            isSales
              ? 'Chỉ tính booking thuộc Sales của bạn'
              : 'Toàn hệ thống — chọn gói để xem phản hồi'
          }
        >
          {loading ? (
            <ChartSkeleton tall />
          ) : topPackages.length === 0 ? (
            <EmptyState icon={Package} title="Chưa có booking theo gói" description="Khi có booking gắn gói tour, biểu đồ sẽ hiện." />
          ) : (
            <div className="grid gap-6 lg:grid-cols-[1.4fr_1fr]">
              <div className="h-80">
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={topPackages} layout="vertical" margin={{ left: 8, right: 16, top: 4, bottom: 4 }}>
                    <CartesianGrid strokeDasharray="3 3" horizontal={false} stroke="#e2e8f0" />
                    <XAxis type="number" allowDecimals={false} tick={{ fontSize: 11, fill: '#64748b' }} axisLine={false} />
                    <YAxis
                      type="category"
                      dataKey="packageName"
                      width={128}
                      tick={{ fontSize: 11, fill: '#334155' }}
                      axisLine={false}
                      tickLine={false}
                    />
                    <Tooltip
                      contentStyle={tooltipStyle}
                      formatter={(value, name) => {
                        if (name === 'bookingCount') return [value, 'Số booking']
                        if (name === 'revenue') return [`${formatMoney(value)} ₫`, 'Doanh thu']
                        return [value, name]
                      }}
                    />
                    <Bar
                      dataKey="bookingCount"
                      fill="#059669"
                      radius={[0, 8, 8, 0]}
                      maxBarSize={22}
                      cursor="pointer"
                      onClick={(data) => data?.tourPackageId && openPackageDrilldown(data)}
                    />
                  </BarChart>
                </ResponsiveContainer>
              </div>
              <div className="rounded-2xl border border-slate-100 bg-slate-50/70 p-4">
                <p className={SALES_BOOKING_UI.sectionLabel}>Đặt ít nhất</p>
                {bottomPackages.length === 0 ? (
                  <p className="mt-3 text-sm text-slate-500">Chưa đủ dữ liệu để xếp hạng thấp.</p>
                ) : (
                  <ul className="mt-3 space-y-1.5">
                    {bottomPackages.map((pkg, index) => (
                      <li key={pkg.tourPackageId}>
                        <button
                          type="button"
                          onClick={() => openPackageDrilldown(pkg)}
                          className={`flex w-full items-center gap-3 rounded-xl bg-white px-3 py-2.5 text-left shadow-sm ring-1 ring-slate-100 transition hover:ring-sky-200 ${SALES_BOOKING_UI.focusRing}`}
                        >
                          <span className="flex size-7 shrink-0 items-center justify-center rounded-lg bg-slate-100 text-xs font-semibold text-slate-500">
                            {index + 1}
                          </span>
                          <span className="min-w-0 flex-1 truncate text-sm font-medium text-slate-800">
                            {pkg.packageName}
                          </span>
                          <span className="shrink-0 tabular-nums text-xs font-semibold text-slate-500">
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
        </ChartPanel>
      </div>

      {/* Sales month drill-down */}
      <Drawer
        open={isSales && selectedMonth != null}
        onClose={() => {
          setSelectedMonth(null)
          setMonthDetail(null)
        }}
        title={selectedMonth != null ? `Hợp đồng · tháng ${selectedMonth}/${year}` : ''}
        widthClassName="w-full max-w-xl"
      >
        {monthLoading ? (
          <p className="text-sm text-slate-500">Đang tải…</p>
        ) : !monthDetail?.items?.length ? (
          <EmptyState icon={Wallet} title="Không có hợp đồng" description="Tháng này chưa ghi nhận doanh thu." />
        ) : (
          <div className="overflow-x-auto rounded-xl border border-slate-100">
            <table className="min-w-full text-left text-sm">
              <thead className="bg-slate-50 text-[11px] uppercase tracking-wide text-slate-500">
                <tr>
                  <th className="px-3 py-2.5 font-semibold">Trường</th>
                  <th className="px-3 py-2.5 font-semibold">Gói</th>
                  <th className="px-3 py-2.5 font-semibold">Số tiền</th>
                </tr>
              </thead>
              <tbody>
                {monthDetail.items.map((row) => (
                  <tr key={row.contractId} className="border-t border-slate-100">
                    <td className="px-3 py-2.5 font-medium text-slate-800">{row.schoolName || '—'}</td>
                    <td className="px-3 py-2.5 text-slate-600">{row.packageName || '—'}</td>
                    <td className="px-3 py-2.5 tabular-nums text-slate-900">
                      {formatMoney(row.confirmedTotalAmount)} ₫
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Drawer>

      {/* Package drill-down */}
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
              <MiniStat label="Booking" value={selectedPackage.bookingCount} />
              <MiniStat label="Xác nhận" value={selectedPackage.confirmedCount} />
              <MiniStat label="Doanh thu" value={`${formatMoney(selectedPackage.revenue)} ₫`} />
            </div>
            {!isSales ? (
              <div className="rounded-xl border border-slate-100 bg-slate-50/80 p-4">
                <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">Phản hồi</p>
                <p className="mt-1 text-sm font-semibold text-slate-900">
                  {packageFeedback?.averageRating != null
                    ? `${packageFeedback.averageRating}/5 (${packageFeedback.ratingCount})`
                    : selectedPackage.averageRating != null
                      ? `${selectedPackage.averageRating}/5 (${selectedPackage.ratingCount})`
                      : '—'}
                </p>
                {(packageFeedback?.recent || []).length > 0 ? (
                  <ul className="mt-3 space-y-2">
                    {packageFeedback.recent.slice(0, 5).map((item, idx) => (
                      <li key={`${item.operationPlanId}-pkg-${idx}`} className="text-xs text-slate-600">
                        <span className="font-semibold text-slate-800">{item.rating}★</span>
                        {item.comment ? ` — ${item.comment}` : ''}
                      </li>
                    ))}
                  </ul>
                ) : (
                  <p className="mt-2 text-xs text-slate-500">Chưa có bình luận trong khoảng ngày.</p>
                )}
              </div>
            ) : null}
            <Button variant="outline" size="sm" to="/management/tour-packages" className="w-full">
              Mở danh sách gói tour
            </Button>
          </div>
        ) : null}
      </Drawer>
    </div>
  )
}

const tooltipStyle = {
  borderRadius: 12,
  border: '1px solid #e2e8f0',
  boxShadow: '0 8px 24px rgba(15, 23, 42, 0.08)',
  fontSize: 12,
}

function ChartPanel({ icon: Icon, title, subtitle, children, className = '' }) {
  return (
    <Card className={`!p-0 overflow-hidden ${className}`}>
      <div className="border-b border-slate-100 px-5 py-4">
        <div className="flex items-start gap-3">
          <span className="flex size-9 shrink-0 items-center justify-center rounded-xl bg-sky-50 text-sky-700">
            <Icon size={16} aria-hidden />
          </span>
          <div className="min-w-0">
            <h2 className="text-sm font-semibold text-slate-900">{title}</h2>
            {subtitle ? <p className="mt-0.5 text-xs leading-relaxed text-slate-500">{subtitle}</p> : null}
          </div>
        </div>
      </div>
      <div className="p-5">{children}</div>
    </Card>
  )
}

function ChartSkeleton({ tall }) {
  return (
    <div
      className={`animate-pulse rounded-2xl bg-gradient-to-br from-slate-100 to-slate-50 ${tall ? 'h-80' : 'h-72'}`}
      aria-hidden
    />
  )
}

function MiniStat({ label, value }) {
  return (
    <div className="rounded-xl border border-slate-100 bg-white px-3 py-2.5 text-center shadow-sm">
      <p className="text-[10px] font-semibold uppercase tracking-wide text-slate-400">{label}</p>
      <p className="mt-1 text-sm font-semibold tabular-nums text-slate-900">{value}</p>
    </div>
  )
}
