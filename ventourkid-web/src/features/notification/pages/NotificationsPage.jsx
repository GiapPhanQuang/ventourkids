import AppEmptyView from '../../../shared/components/AppEmptyView'
import AppPageHeader from '../../../shared/components/AppPageHeader'

function NotificationsPage() {
  return (
    <>
      <AppPageHeader title="Notifications" description="Review alerts and delivery status." />
      <AppEmptyView title="No notifications" description="Priority alerts will appear here." />
    </>
  )
}

export default NotificationsPage
