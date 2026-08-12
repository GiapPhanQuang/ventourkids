import AnalyticsDashboard from './AnalyticsDashboard'

export default function TourManagerAnalyticsPage() {
  return (
    <AnalyticsDashboard
      role="tour-manager"
      crumbs={[
        { label: 'Dashboard' },
      ]}
      title="Dashboard Tour Manager"
      description="Điều hành hằng ngày: kế hoạch chờ duyệt, SLA, lịch 7 ngày tới, chất lượng vận hành và phân tích hệ thống."
    />
  )
}
