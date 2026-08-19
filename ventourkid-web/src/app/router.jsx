/* eslint-disable react-refresh/only-export-components -- route configuration intentionally owns lazy page components. */
import { lazy, Suspense } from 'react'
import { createBrowserRouter, Navigate } from 'react-router-dom'

import DashboardLayout from './layouts/DashboardLayout'
import RootLayout from './layouts/RootLayout'
import ProtectedRoute from '../features/auth/components/ProtectedRoute'
import AccessRoute from '../features/auth/components/AccessRoute'
import { PERMISSIONS, USER_ROLES } from '../features/auth/accessControl'
import ForgotPasswordPage from '../features/auth/pages/ForgotPasswordPage'
import InviteLandingPage from '../features/auth/pages/InviteLandingPage'
import LoginPage from '../features/auth/pages/LoginPage'
import MobileAppPortalPage from '../features/auth/pages/MobileAppPortalPage'
import RegisterPage from '../features/auth/pages/RegisterPage'
import SchoolRegistrationPage from '../features/auth/pages/SchoolRegistrationPage'
import PrivacyPolicyPage from '../features/legal/pages/PrivacyPolicyPage'
import TermsOfServicePage from '../features/legal/pages/TermsOfServicePage'
import DashboardPage from '../features/dashboard/pages/DashboardPage'
import ParentTourHistoryDetailPage from '../features/dashboard/pages/ParentTourHistoryDetailPage'
import NotificationsPage from '../features/notification/pages/NotificationsPage'
import ProfilePage from '../features/profile/pages/ProfilePage'
import TrackingPage from '../features/tracking/pages/TrackingPage'
import ModulePlaceholderPage from '../shared/components/ModulePlaceholderPage'
import LandingPage from '../shared/landing/pages/LandingPage'
import ContactPage from '../shared/landing/pages/ContactPage'
import StudentRosterPage from '../features/roster/pages/StudentRosterPage'
import LiveOperationsPage from '../features/livestream/pages/LiveOperationsPage'
import LivestreamViewerPage from '../features/livestream/pages/LivestreamViewerPage'
import ReplayHistoryPage from '../features/livestream/pages/ReplayHistoryPage'
import ReplayPlayerPage from '../features/livestream/pages/ReplayPlayerPage'
import ParentVodPickerPage from '../features/livestream/pages/ParentVodPickerPage'
import UserManagementPage from '../management/accounts/pages/UserManagementPage'
import AuditLogListPage from '../management/admin/pages/AuditLogListPage'
import DataRetentionPoliciesPage from '../management/admin/pages/DataRetentionPoliciesPage'
import DevToolsPage from '../management/admin/pages/DevToolsPage'
import GpsDeviceAssignmentPage from '../management/admin/pages/GpsDeviceAssignmentPage'
import GpsDeviceManagementPage from '../management/admin/pages/GpsDeviceManagementPage'
import GpsDeviceReplacementPage from '../management/admin/pages/GpsDeviceReplacementPage'
import RegisteredSchoolsPage from '../management/admin/pages/RegisteredSchoolsPage'
import RolePermissionManagementPage from '../management/admin/pages/RolePermissionManagementPage'
import SessionManagementPage from '../management/admin/pages/SessionManagementPage'
import SystemPoliciesPage from '../management/admin/pages/SystemPoliciesPage'
import AiChatbotManagementPage from '../management/admin/pages/AiChatbotManagementPage'
import ContactSiteManagementPage from '../management/admin/pages/ContactSiteManagementPage'
import MediaManagementPage from '../management/admin/pages/MediaManagementPage'
import MediaReviewPage from '../management/admin/pages/MediaReviewPage'
import AiKnowledgeChunksPage from '../management/admin/pages/AiKnowledgeChunksPage'
import AiAssistantLauncherPage from '../features/ai-assistant/pages/AiAssistantLauncherPage'

import BookingQueuePage from '../features/booking/pages/sales/BookingQueuePage'
import CreateOfflineBookingPage from '../features/booking/pages/sales/CreateOfflineBookingPage'
import SalesBookingDetailPage from '../features/booking/pages/sales/BookingDetailPage'
import CreateProposalPage from '../features/booking/pages/sales/CreateProposalPage'
import UploadContractPage from '../features/booking/pages/sales/UploadContractPage'
import SubmitApprovalPage from '../features/booking/pages/sales/SubmitApprovalPage'
import ContractRevenuePage from '../features/booking/pages/sales/ContractRevenuePage'
import ContractTemplatePage from '../features/booking/pages/manager/ContractTemplatePage'
import SalesAnalyticsPage from '../features/analytics/pages/SalesAnalyticsPage'
import TourManagerAnalyticsPage from '../features/analytics/pages/TourManagerAnalyticsPage'
import CreateBookingRequestPage from '../features/booking/pages/schoolRep/CreateBookingRequestPage'
import BookingListPage from '../features/booking/pages/schoolRep/BookingListPage'
import SchoolRepBookingDetailPage from '../features/booking/pages/schoolRep/BookingDetailPage'
import ProposalReviewPage from '../features/booking/pages/schoolRep/ProposalReviewPage'
import ReviewOperationPlanPage from '../features/booking/pages/schoolRep/ReviewOperationPlanPage'
import SchoolTourMediaPage from '../features/media/pages/SchoolTourMediaPage'
import SchoolLivestreamPage from '../features/livestream/pages/SchoolLivestreamPage'
import SchoolTourIncidentsPage from '../features/incident/pages/SchoolTourIncidentsPage'
import DestinationListPage from '../features/destination/pages/DestinationListPage'
import DestinationDetailPage from '../features/destination/pages/DestinationDetailPage'
import ActivityListPage from '../features/activity/pages/ActivityListPage'
import ActivityDetailPage from '../features/activity/pages/ActivityDetailPage'
import TourPackageListPage from '../features/tourpackage/pages/TourPackageListPage'
import TourPackageDetailPage from '../features/tourpackage/pages/TourPackageDetailPage'
import PublicTourPackageListPage from '../features/tourpackage/pages/PublicTourPackageListPage'
import PublicTourPackageDetailPage from '../features/tourpackage/pages/PublicTourPackageDetailPage'
import FaceOpsConsolePage from '../features/face-ops/pages/FaceOpsConsolePage'
import AttendanceHistoryPage from '../features/attendance/pages/AttendanceHistoryPage'
import AttendanceHistoryDetailPage from '../features/attendance/pages/AttendanceHistoryDetailPage'
import IncidentManagementPage from '../features/incident/pages/IncidentManagementPage'
import IncidentStatisticsPage from '../features/incident/pages/IncidentStatisticsPage'
import PublicBlogListPage from '../features/blog/pages/PublicBlogListPage'
import PublicBlogDetailPage from '../features/blog/pages/PublicBlogDetailPage'
import BlogPostListPage from '../features/blog/pages/BlogPostListPage'
import BlogPostEditorPage from '../features/blog/pages/BlogPostEditorPage'
import TourGuideListPage from '../features/resource/pages/TourGuideListPage'
import TourGuideDetailPage from '../features/resource/pages/TourGuideDetailPage'
import TransportProviderListPage from '../features/resource/pages/TransportProviderListPage'
import TransportProviderDetailPage from '../features/resource/pages/TransportProviderDetailPage'
import VehicleListPage from '../features/resource/pages/VehicleListPage'
import VehicleDetailPage from '../features/resource/pages/VehicleDetailPage'
import TrackerListPage from '../features/resource/pages/TrackerListPage'
import TrackerDetailPage from '../features/resource/pages/TrackerDetailPage'
import PublicConsentPage from '../features/consent/pages/PublicConsentPage'
const OperationPlanQueuePage = lazy(() => import('../features/operation-plan/pages/OperationPlanQueuePage'))
const OperationPlanWorkspacePage = lazy(() => import('../features/operation-plan/pages/OperationPlanWorkspacePage'))
const OperationPlanReviewQueuePage = lazy(() => import('../features/operation-plan/pages/OperationPlanReviewQueuePage'))
const OperationPlanReviewPage = lazy(() => import('../features/operation-plan/pages/OperationPlanReviewPage'))
const CompletedTourReportsPage = lazy(() => import('../features/operation-plan/pages/CompletedTourReportsPage'))
const CompletedTourReportDetailPage = lazy(() => import('../features/operation-plan/pages/CompletedTourReportDetailPage'))

function OperationPlanRouteFallback() {
  return (
    <div className="flex min-h-56 items-center justify-center" role="status" aria-live="polite">
      <span className="size-7 animate-spin rounded-full border-2 border-slate-200 border-t-blue-600" aria-hidden />
      <span className="ml-3 text-sm font-medium text-slate-600">Đang mở kế hoạch vận hành…</span>
    </div>
  )
}

const operationPlanRoute = (page) => <Suspense fallback={<OperationPlanRouteFallback />}>{page}</Suspense>

const schoolOnly = (element, permission) => (
  <AccessRoute
    roles={[USER_ROLES.SCHOOL_REPRESENTATIVE]}
    permissions={permission ? [permission] : []}
  >
    {element}
  </AccessRoute>
)

const adminOnly = (element, permission) => (
  <AccessRoute permissions={permission ? [permission] : []}>
    {element}
  </AccessRoute>
)

const requirePerm = (element, ...permissions) => (
  <AccessRoute permissions={permissions}>{element}</AccessRoute>
)

export const router = createBrowserRouter([
  {
    element: <RootLayout />,
    children: [
      {
        path: '/',
        element: <Navigate to="/home" replace />,
      },
      {
        path: '/home',
        element: <LandingPage />,
      },
      {
        path: '/contact',
        element: <ContactPage />,
      },
      {
        path: '/login',
        element: <LoginPage />,
      },
      {
        path: '/mobile-app',
        element: <MobileAppPortalPage />,
      },
      {
        path: '/invite/:token',
        element: <InviteLandingPage />,
      },
      {
        path: '/consent/:token',
        element: <PublicConsentPage />,
      },
      {
        path: '/forgot-password',
        element: <ForgotPasswordPage />,
      },
      {
        path: '/reset-password',
        element: <ForgotPasswordPage />,
      },
      {
        path: '/register',
        element: <RegisterPage />,
      },
      {
        path: '/register/school',
        element: <SchoolRegistrationPage />,
      },
      {
        path: '/privacy-policy',
        element: <PrivacyPolicyPage />,
      },
      {
        path: '/terms-of-service',
        element: <TermsOfServicePage />,
      },
      // === Tour Package public browsing (UC-PUB-02/03/04) ===
      // Deliberately OUTSIDE ProtectedRoute/DashboardLayout and with no
      // AccessRoute: BR-69 requires public content to work without login
      // (KTBMS-TOURPACKAGE-EDS-003 §1). Path is /tour-packages, NOT the
      // existing protected /tours route (different feature).
      { path: '/tour-packages', element: <PublicTourPackageListPage /> },
      { path: '/tour-packages/:id', element: <PublicTourPackageDetailPage /> },
      // UC-PUB-05 — public news and announcements; published content only.
      { path: '/blog', element: <PublicBlogListPage /> },
      { path: '/blog/:slug', element: <PublicBlogDetailPage /> },
      {
        path: '/ai-assistant',
        element: <AiAssistantLauncherPage redirectTo="/home" />,
      },
      {
        element: <ProtectedRoute />,
        children: [
          {
            element: <DashboardLayout />,
            children: [
              { path: '/dashboard', element: <DashboardPage /> },
              {
                path: '/parent/tours/:tourId/history',
                element: <ParentTourHistoryDetailPage />,
              },
              {
                path: '/parent/vod',
                element: <ParentVodPickerPage />,
              },
              {
                path: '/schedule',
                element: schoolOnly(<ModulePlaceholderPage title="Lịch trình" description="Theo dõi lịch tour, sự kiện và các hạn chót của nhà trường." />, PERMISSIONS.TOUR_VIEW),
              },
              {
                path: '/tour-requests',
                element: <Navigate to="/school-rep/bookings" replace />,
              },
              {
                path: '/tour-requests/new',
                element: <Navigate to="/school-rep/bookings/new" replace />,
              },
              // === Booking feature (MF02) — School Representative ===
              // packageId route param optional — Tour Package Management module chưa có, cho phép
              // tạo booking trực tiếp (nhập mã gói tour thủ công) qua /school-rep/bookings/new.
              { path: '/school-rep/tours/:packageId/book', element: schoolOnly(<CreateBookingRequestPage />) },
              { path: '/school-rep/bookings/new', element: schoolOnly(<CreateBookingRequestPage />) },
              { path: '/school-rep/bookings', element: schoolOnly(<BookingListPage />) },
              { path: '/school-rep/bookings/:id', element: schoolOnly(<SchoolRepBookingDetailPage />) },
              { path: '/school-rep/bookings/:id/proposal', element: schoolOnly(<ProposalReviewPage />) },
              { path: '/school-rep/bookings/:id/plan', element: schoolOnly(<ReviewOperationPlanPage />) },
              { path: '/school-rep/media', element: schoolOnly(<SchoolTourMediaPage />) },
              { path: '/school-rep/tours/:tourId/media', element: schoolOnly(<SchoolTourMediaPage />) },
              { path: '/school-rep/livestream', element: schoolOnly(<SchoolLivestreamPage />) },
              { path: '/school-rep/tours/:tourId/livestream', element: schoolOnly(<SchoolLivestreamPage />) },
              { path: '/school-rep/incidents', element: schoolOnly(<SchoolTourIncidentsPage />) },
              { path: '/school-rep/tours/:tourId/incidents', element: schoolOnly(<SchoolTourIncidentsPage />) },
              // === Booking feature (MF02) — Sales Staff ===
              { path: '/sales/bookings', element: requirePerm(<BookingQueuePage />, PERMISSIONS.BOOKING_VIEW) },
              // Kênh OFFLINE (ADR-ALT-01): sale tạo booking hộ trường không dùng hệ thống.
              { path: '/sales/bookings/new', element: requirePerm(<CreateOfflineBookingPage />, PERMISSIONS.BOOKING_MANAGE) },
              { path: '/sales/bookings/:id', element: requirePerm(<SalesBookingDetailPage />, PERMISSIONS.BOOKING_VIEW) },
              { path: '/sales/bookings/:id/proposal/new', element: requirePerm(<CreateProposalPage />, PERMISSIONS.BOOKING_MANAGE) },
              { path: '/sales/bookings/:id/contract/upload', element: requirePerm(<UploadContractPage />, PERMISSIONS.CONTRACT_MANAGE) },
              { path: '/sales/contracts/:contractId/submit', element: requirePerm(<SubmitApprovalPage />, PERMISSIONS.CONTRACT_MANAGE) },
              { path: '/sales/contract-revenue', element: requirePerm(<ContractRevenuePage />, PERMISSIONS.CONTRACT_MANAGE) },
              {
                path: '/sales/analytics',
                element: (
                  <AccessRoute
                    roles={[USER_ROLES.SALES_STAFF]}
                    permissions={[PERMISSIONS.CONTRACT_MANAGE, PERMISSIONS.BOOKING_VIEW]}
                  >
                    <SalesAnalyticsPage />
                  </AccessRoute>
                ),
              },
              {
                path: '/tour-manager/analytics',
                element: (
                  <AccessRoute
                    roles={[USER_ROLES.TOUR_MANAGER]}
                    permissions={[PERMISSIONS.OPERATIONPLAN_VIEW, PERMISSIONS.OPERATIONPLAN_APPROVE]}
                  >
                    <TourManagerAnalyticsPage />
                  </AccessRoute>
                ),
              },
              { path: '/tour-manager/contract-templates', element: requirePerm(<ContractTemplatePage />, PERMISSIONS.CONTRACT_APPROVE) },
              // === Incident Management (Epic 17) ===
              { path: '/tour-manager/incidents', element: requirePerm(<IncidentManagementPage />, PERMISSIONS.INCIDENT_MANAGE) },
              { path: '/tour-manager/incidents/statistics', element: requirePerm(<IncidentStatisticsPage />, PERMISSIONS.INCIDENT_MANAGE) },
              {
                path: '/tracking',
                element: <AccessRoute permissions={[PERMISSIONS.TRACKING_VIEW]}><TrackingPage /></AccessRoute>,
              },
              {
                path: '/operations/gps-assignments',
                element: requirePerm(<GpsDeviceAssignmentPage />, PERMISSIONS.TRACKING_ASSIGN),
              },
              {
                path: '/operations/gps-replacements',
                element: requirePerm(<GpsDeviceReplacementPage />, PERMISSIONS.TRACKING_REPLACE),
              },

              {
                path: '/face-ops',
                element: requirePerm(<FaceOpsConsolePage />, PERMISSIONS.ATTENDANCE_OPERATE),
              },
              {
                path: '/attendance/history',
                element: requirePerm(<AttendanceHistoryPage />, PERMISSIONS.ATTENDANCE_OPERATE),
              },
              {
                path: '/attendance/history/:tourId',
                element: requirePerm(<AttendanceHistoryDetailPage />, PERMISSIONS.ATTENDANCE_OPERATE),
              },
              {
                path: '/students',
                element: (
                  <AccessRoute permissions={[PERMISSIONS.ROSTER_VIEW]}>
                    <StudentRosterPage />
                  </AccessRoute>
                ),
              },
              {
                path: '/documents',
                element: schoolOnly(<ModulePlaceholderPage title="Hồ sơ & chấp thuận" description="Duyệt hồ sơ và theo dõi từng phạm vi chấp thuận." />, PERMISSIONS.DOCUMENT_REVIEW),
              },
              {
                path: '/teachers',
                element: schoolOnly(<ModulePlaceholderPage title="Giáo viên & giám sát" description="Quản lý tài khoản và phân công giám sát tour." />, PERMISSIONS.TEACHER_VIEW),
              },
              {
                path: '/messages',
                element: schoolOnly(<ModulePlaceholderPage title="Tin nhắn" description="Trao đổi với phụ huynh, giáo viên và đội ngũ tour." />, PERMISSIONS.MESSAGE_VIEW),
              },
              {
                path: '/management/schools',
                element: adminOnly(<RegisteredSchoolsPage />, PERMISSIONS.SCHOOL_MANAGE),
              },
              {
                path: '/management/users',
                element: adminOnly(<UserManagementPage />, PERMISSIONS.ACCOUNT_MANAGE),
              },
              {
                path: '/management/roles',
                element: adminOnly(<RolePermissionManagementPage />, PERMISSIONS.ROLE_MANAGE),
              },
              {
                path: '/management/audit-logs',
                element: adminOnly(<AuditLogListPage />, PERMISSIONS.AUDIT_LOG_VIEW),
              },
              {
                path: '/management/sessions',
                element: adminOnly(<SessionManagementPage />, PERMISSIONS.SESSION_MANAGE),
              },
              {
                path: '/management/system-policies',
                element: adminOnly(<SystemPoliciesPage />, PERMISSIONS.SYSTEM_POLICY_MANAGE),
              },
              {
                path: '/management/contact-site',
                element: adminOnly(<ContactSiteManagementPage />, PERMISSIONS.SYSTEM_POLICY_MANAGE),
              },
              {
                path: '/management/ai-assistant',
                element: adminOnly(<AiChatbotManagementPage />, PERMISSIONS.AI_CHATBOT_MANAGE),
              },
              {
                path: '/management/media',
                element: adminOnly(<MediaManagementPage />, PERMISSIONS.MEDIA_MANAGE),
              },
              {
                path: '/management/media-review',
                element: (
                  <AccessRoute permissions={[PERMISSIONS.MEDIA_MODERATE]}>
                    <MediaReviewPage />
                  </AccessRoute>
                ),
              },
              {
                path: '/management/ai-knowledge-chunks',
                element: adminOnly(<AiKnowledgeChunksPage />, PERMISSIONS.AI_CHATBOT_MANAGE),
              },
              {
                path: '/management/retention-policies',
                element: adminOnly(<DataRetentionPoliciesPage />, PERMISSIONS.DATA_RETENTION_MANAGE),
              },
              {
                path: '/management/dev-tools',
                element: adminOnly(<DevToolsPage />, PERMISSIONS.DATA_RETENTION_MANAGE),
              },
              // === Catalog management (ADR-05: permission-only gating, no roles prop —
              // any role the admin grants the permission to can use these screens) ===
              {
                path: '/management/gps-devices',
                element: adminOnly(<GpsDeviceManagementPage />, PERMISSIONS.GPS_DEVICE_MANAGE),
              },
              {
                path: '/management/destinations',
                element: <AccessRoute permissions={[PERMISSIONS.DESTINATION_VIEW]}><DestinationListPage /></AccessRoute>,
              },
              {
                path: '/management/destinations/new',
                element: <AccessRoute permissions={[PERMISSIONS.DESTINATION_MANAGE]}><DestinationDetailPage /></AccessRoute>,
              },
              {
                path: '/management/destinations/:id',
                element: <AccessRoute permissions={[PERMISSIONS.DESTINATION_VIEW]}><DestinationDetailPage /></AccessRoute>,
              },
              {
                path: '/management/activities',
                element: <AccessRoute permissions={[PERMISSIONS.ACTIVITY_VIEW]}><ActivityListPage /></AccessRoute>,
              },
              {
                path: '/management/activities/new',
                element: <AccessRoute permissions={[PERMISSIONS.ACTIVITY_MANAGE]}><ActivityDetailPage /></AccessRoute>,
              },
              {
                path: '/management/activities/:id',
                element: <AccessRoute permissions={[PERMISSIONS.ACTIVITY_VIEW]}><ActivityDetailPage /></AccessRoute>,
              },
              {
                path: '/management/tour-packages',
                element: <AccessRoute permissions={[PERMISSIONS.TOURPACKAGE_VIEW]}><TourPackageListPage /></AccessRoute>,
              },
              {
                path: '/management/tour-packages/new',
                element: <AccessRoute permissions={[PERMISSIONS.TOURPACKAGE_MANAGE]}><TourPackageDetailPage /></AccessRoute>,
              },
              {
                path: '/management/tour-packages/:id',
                element: <AccessRoute permissions={[PERMISSIONS.TOURPACKAGE_VIEW]}><TourPackageDetailPage /></AccessRoute>,
              },
              {
                path: '/management/blog-posts',
                element: <AccessRoute permissions={[PERMISSIONS.BLOG_MANAGE]}><BlogPostListPage /></AccessRoute>,
              },
              {
                path: '/management/blog-posts/new',
                element: <AccessRoute permissions={[PERMISSIONS.BLOG_MANAGE]}><BlogPostEditorPage /></AccessRoute>,
              },
              {
                path: '/management/blog-posts/:id',
                element: <AccessRoute permissions={[PERMISSIONS.BLOG_MANAGE]}><BlogPostEditorPage /></AccessRoute>,
              },
              // === Resource management (ADR-RESOURCE-00: permission-only gating, admin-first seed) ===
              {
                path: '/management/tour-guides',
                element: <AccessRoute permissions={[PERMISSIONS.TOURGUIDE_VIEW]}><TourGuideListPage /></AccessRoute>,
              },
              {
                path: '/management/tour-guides/new',
                element: <AccessRoute permissions={[PERMISSIONS.TOURGUIDE_MANAGE]}><TourGuideDetailPage /></AccessRoute>,
              },
              {
                path: '/management/tour-guides/:id',
                element: <AccessRoute permissions={[PERMISSIONS.TOURGUIDE_VIEW]}><TourGuideDetailPage /></AccessRoute>,
              },
              {
                path: '/management/transport-providers',
                element: <AccessRoute permissions={[PERMISSIONS.TRANSPORT_PROVIDER_VIEW]}><TransportProviderListPage /></AccessRoute>,
              },
              {
                path: '/management/transport-providers/new',
                element: <AccessRoute permissions={[PERMISSIONS.TRANSPORT_PROVIDER_MANAGE]}><TransportProviderDetailPage /></AccessRoute>,
              },
              {
                path: '/management/transport-providers/:id',
                element: <AccessRoute permissions={[PERMISSIONS.TRANSPORT_PROVIDER_VIEW]}><TransportProviderDetailPage /></AccessRoute>,
              },
              {
                path: '/management/vehicles',
                element: <AccessRoute permissions={[PERMISSIONS.VEHICLE_VIEW]}><VehicleListPage /></AccessRoute>,
              },
              {
                path: '/management/vehicles/new',
                element: <AccessRoute permissions={[PERMISSIONS.VEHICLE_MANAGE]}><VehicleDetailPage /></AccessRoute>,
              },
              {
                path: '/management/vehicles/:id',
                element: <AccessRoute permissions={[PERMISSIONS.VEHICLE_VIEW]}><VehicleDetailPage /></AccessRoute>,
              },
              {
                path: '/management/trackers',
                element: <AccessRoute permissions={[PERMISSIONS.TRACKER_VIEW]}><TrackerListPage /></AccessRoute>,
              },
              {
                path: '/management/trackers/new',
                element: <AccessRoute permissions={[PERMISSIONS.TRACKER_MANAGE]}><TrackerDetailPage /></AccessRoute>,
              },
              {
                path: '/management/trackers/:id',
                element: <AccessRoute permissions={[PERMISSIONS.TRACKER_VIEW]}><TrackerDetailPage /></AccessRoute>,
              },
              // === Operation Plan (ADR-OPPLAN-state-machine-and-seed — KTBMS-OPPLAN-EDS-003) ===
              {
                path: '/operator/operation-plans',
                element: <AccessRoute permissions={[PERMISSIONS.OPERATIONPLAN_VIEW]}>{operationPlanRoute(<OperationPlanQueuePage />)}</AccessRoute>,
              },
              {
                path: '/operator/operation-plans/:id',
                element: <AccessRoute permissions={[PERMISSIONS.OPERATIONPLAN_VIEW]}>{operationPlanRoute(<OperationPlanWorkspacePage />)}</AccessRoute>,
              },
              {
                path: '/tour-manager/operation-plans',
                element: <AccessRoute permissions={[PERMISSIONS.OPERATIONPLAN_APPROVE]}>{operationPlanRoute(<OperationPlanReviewQueuePage />)}</AccessRoute>,
              },
              {
                path: '/tour-manager/operation-plans/:id/review',
                element: <AccessRoute permissions={[PERMISSIONS.OPERATIONPLAN_APPROVE]}>{operationPlanRoute(<OperationPlanReviewPage />)}</AccessRoute>,
              },
              {
                path: '/tour-manager/post-tour-reports',
                element: <AccessRoute permissions={[PERMISSIONS.OPERATIONPLAN_VIEW]}>{operationPlanRoute(<CompletedTourReportsPage />)}</AccessRoute>,
              },
              {
                path: '/tour-manager/operation-plans/:id/post-tour-report',
                element: <AccessRoute permissions={[PERMISSIONS.OPERATIONPLAN_VIEW]}>{operationPlanRoute(<CompletedTourReportDetailPage />)}</AccessRoute>,
              },
              { path: '/notifications', element: <NotificationsPage /> },
              { path: '/assistant', element: <AiAssistantLauncherPage redirectTo="/dashboard" /> },
              { path: '/profile', element: <ProfilePage /> },
              {
                path: '/operations/live',
                element: (
                  <AccessRoute permissions={[PERMISSIONS.LIVESTREAM_VIEW]}>
                    <LiveOperationsPage />
                  </AccessRoute>
                ),
              },
              {
                path: '/tours/:tourId/livestream',
                element: <LivestreamViewerPage />,
              },
              {
                path: '/tours/:tourId/livestream/history',
                element: <ReplayHistoryPage />,
              },
              {
                path: '/tours/:tourId/livestream/sessions/:sessionId/replay',
                element: <ReplayPlayerPage />,
              },
            ],
          },

        ],
      },
      {
        path: '*',
        element: <Navigate to="/dashboard" replace />,
      },
    ],
  },
])
