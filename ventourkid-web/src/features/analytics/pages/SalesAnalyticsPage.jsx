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
      description="Doanh số HĐ đã chốt (kể cả sau hủy) trong portfolio của bạn — Thu từ hủy chỉ tham chiếu; không gồm phản hồi sau tour."
    />
  )
}
