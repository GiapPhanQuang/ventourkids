import AnalyticsDashboard from './AnalyticsDashboard'

export default function SalesAnalyticsPage() {
  return (
    <AnalyticsDashboard
      role="sales"
      crumbs={[
        { label: 'Sales', to: '/sales/bookings' },
        { label: 'Phân tích' },
      ]}
      title="Phân tích Sales"
      description="Doanh thu HĐ và funnel booking trong portfolio của bạn — không gồm phản hồi sau tour hay kế hoạch vận hành."
    />
  )
}
