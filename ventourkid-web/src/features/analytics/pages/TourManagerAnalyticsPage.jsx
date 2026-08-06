import AnalyticsDashboard from './AnalyticsDashboard'

export default function TourManagerAnalyticsPage() {
  return (
    <AnalyticsDashboard
      role="tour-manager"
      crumbs={[
        { label: 'Quản lý tour', to: '/tour-manager/operation-plans' },
        { label: 'Phân tích' },
      ]}
      title="Phân tích Tour Manager"
      description="Tình trạng kế hoạch vận hành, phản hồi sau tour và độ phổ biến gói — không gồm funnel Sales / doanh thu cá nhân."
    />
  )
}
