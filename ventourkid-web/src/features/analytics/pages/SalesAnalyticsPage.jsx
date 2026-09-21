import AnalyticsDashboard from './AnalyticsDashboard'

export default function SalesAnalyticsPage() {
  return (
    <AnalyticsDashboard
      role="sales"
      crumbs={[
        { label: 'Kinh doanh', to: '/sales/bookings' },
        { label: 'Phân tích' },
      ]}
      title="Phân tích kinh doanh"
      description="Doanh số HĐ đã chốt còn hiệu lực trong portfolio của bạn. HĐ hủy bị trừ khỏi doanh số; Thu từ hủy chỉ là phần giữ lại, không cộng lại."
    />
  )
}
