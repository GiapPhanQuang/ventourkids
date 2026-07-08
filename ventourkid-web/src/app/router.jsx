import { createBrowserRouter, Navigate } from 'react-router-dom'

import DashboardLayout from './layouts/DashboardLayout'
import RootLayout from './layouts/RootLayout'
import ProtectedRoute from '../features/auth/components/ProtectedRoute'
import AccessRoute from '../features/auth/components/AccessRoute'
import { PERMISSIONS, USER_ROLES } from '../features/auth/accessControl'
import LoginPage from '../features/auth/pages/LoginPage'
import RegisterPage from '../features/auth/pages/RegisterPage'
import SchoolRegistrationPage from '../features/auth/pages/SchoolRegistrationPage'
import PrivacyPolicyPage from '../features/legal/pages/PrivacyPolicyPage'
import TermsOfServicePage from '../features/legal/pages/TermsOfServicePage'
import DashboardPage from '../features/dashboard/pages/DashboardPage'
import NotificationsPage from '../features/notification/pages/NotificationsPage'
import ProfilePage from '../features/profile/pages/ProfilePage'
import ToursPage from '../features/tour/pages/ToursPage'
import TrackingPage from '../features/tracking/pages/TrackingPage'
import ModulePlaceholderPage from '../shared/components/ModulePlaceholderPage'
import LandingPage from '../shared/landing/pages/LandingPage'
import LiveOperationsPage from '../features/livestream/pages/LiveOperationsPage'
import LivestreamViewerPage from '../features/livestream/pages/LivestreamViewerPage'
import AdminSchoolRegistrationPage from '../management/approvals/pages/AdminSchoolRegistrationPage'
import UserManagementPage from '../management/accounts/pages/UserManagementPage'
import AuditLogListPage from '../management/admin/pages/AuditLogListPage'
import DataRetentionPoliciesPage from '../management/admin/pages/DataRetentionPoliciesPage'
import RegisteredSchoolsPage from '../management/admin/pages/RegisteredSchoolsPage'
import RolePermissionManagementPage from '../management/admin/pages/RolePermissionManagementPage'
import SessionManagementPage from '../management/admin/pages/SessionManagementPage'
import SystemPoliciesPage from '../management/admin/pages/SystemPoliciesPage'
import AiAssistantLauncherPage from '../features/ai-assistant/pages/AiAssistantLauncherPage'

const schoolOnly = (element, permission) => (
  <AccessRoute
    roles={[USER_ROLES.SCHOOL_REPRESENTATIVE]}
    permissions={permission ? [permission] : []}
  >
    {element}
  </AccessRoute>
)

const adminOnly = (element, permission) => (
  <AccessRoute roles={[USER_ROLES.ADMIN]} permissions={permission ? [permission] : []}>
    {element}
  </AccessRoute>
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
        path: '/login',
        element: <LoginPage />,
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
                path: '/schedule',
                element: schoolOnly(<ModulePlaceholderPage title="Lịch trình" description="Theo dõi lịch tour, sự kiện và các hạn chót của nhà trường." />, PERMISSIONS.TOUR_VIEW),
              },
              {
                path: '/tour-requests',
                element: schoolOnly(<ModulePlaceholderPage title="Yêu cầu tham quan" description="Tạo và theo dõi các yêu cầu tour của nhà trường." />, PERMISSIONS.TOUR_REQUEST_VIEW),
              },
              {
                path: '/tour-requests/new',
                element: schoolOnly(<ModulePlaceholderPage title="Tạo yêu cầu tham quan" description="Khởi tạo yêu cầu tour mới cho học sinh." />, PERMISSIONS.TOUR_REQUEST_VIEW),
              },
              {
                path: '/tours',
                element: <AccessRoute permissions={[PERMISSIONS.TOUR_VIEW]}><ToursPage /></AccessRoute>,
              },
              {
                path: '/tracking',
                element: <AccessRoute permissions={[PERMISSIONS.TRACKING_VIEW]}><TrackingPage /></AccessRoute>,
              },
              {
                path: '/students',
                element: schoolOnly(<ModulePlaceholderPage title="Danh sách học sinh" description="Quản lý roster và trạng thái liên kết phụ huynh." />, PERMISSIONS.ROSTER_VIEW),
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
                path: '/management/approvals',
                element: adminOnly(<AdminSchoolRegistrationPage />, PERMISSIONS.APPROVAL_VIEW),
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
                path: '/management/retention-policies',
                element: adminOnly(<DataRetentionPoliciesPage />, PERMISSIONS.DATA_RETENTION_MANAGE),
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
