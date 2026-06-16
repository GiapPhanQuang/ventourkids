import AppEmptyView from '../../../shared/components/AppEmptyView'
import AppPageHeader from '../../../shared/components/AppPageHeader'

function TrackingPage() {
  return (
    <>
      <AppPageHeader title="Tracking" description="Monitor live tour and device locations." />
      <AppEmptyView title="No active tracking sessions" description="Live sessions will appear here." />
    </>
  )
}

export default TrackingPage
