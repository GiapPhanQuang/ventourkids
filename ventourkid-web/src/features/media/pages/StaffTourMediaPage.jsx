import TourMediaGalleryPage from './TourMediaGalleryPage'

/** Staff (TM / Operator / Admin with MEDIA_VIEW) — approved tour media gallery, not moderation. */
export default function StaffTourMediaPage() {
  return <TourMediaGalleryPage audience="staff" />
}
