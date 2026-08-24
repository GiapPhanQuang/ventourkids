import { Alert } from '@mui/material'

import { getUserRole, hasAnyPermission, PERMISSIONS, ROLE_LABELS, USER_ROLES, WEB_PORTAL_ROLES } from '../../auth/accessControl'
import { useAuthStore } from '../../auth/store/authStore'
import ModulePlaceholderPage from '../../../shared/components/ModulePlaceholderPage'
import AdminDashboardPage from './AdminDashboardPage'
import SalesDashboardPage from './SalesDashboardPage'
import SchoolDashboardPage from './SchoolDashboardPage'
import ParentDashboardPage from './ParentDashboardPage'
import TourOperatorDashboardPage from './TourOperatorDashboardPage'
import TourManagerAnalyticsPage from '../../analytics/pages/TourManagerAnalyticsPage'

function DashboardPage() {
  const user = useAuthStore((state) => state.user)
  const role = getUserRole(user)

  if (role === USER_ROLES.ADMIN && hasAnyPermission(user, [PERMISSIONS.DASHBOARD_ADMIN_VIEW])) {
    return <AdminDashboardPage />
  }
  if (
    role === USER_ROLES.SCHOOL_REPRESENTATIVE
    && hasAnyPermission(user, [PERMISSIONS.DASHBOARD_SCHOOL_VIEW])
  ) {
    return <SchoolDashboardPage />
  }
  if (role === USER_ROLES.PARENT) {
    return <ParentDashboardPage />
  }
  if (
    role === USER_ROLES.TOUR_OPERATOR_STAFF
    && hasAnyPermission(user, [PERMISSIONS.DASHBOARD_STAFF_VIEW])
  ) {
    return <TourOperatorDashboardPage />
  }
  if (
    role === USER_ROLES.SALES_STAFF
    && hasAnyPermission(user, [PERMISSIONS.DASHBOARD_STAFF_VIEW])
  ) {
    return <SalesDashboardPage />
  }
  if (
    role === USER_ROLES.TOUR_MANAGER
    && hasAnyPermission(user, [PERMISSIONS.DASHBOARD_STAFF_VIEW, PERMISSIONS.OPERATIONPLAN_VIEW])
  ) {
    return <TourManagerAnalyticsPage />
  }
  if (WEB_PORTAL_ROLES.includes(role) && hasAnyPermission(user, [PERMISSIONS.DASHBOARD_STAFF_VIEW])) {
    return (
      <ModulePlaceholderPage
        title={`Không gian ${ROLE_LABELS[role]}`}
        description="Tài khoản đã đăng nhập thành công. Bảng điều khiển nghiệp vụ cho vai trò này đang được hoàn thiện."
      />
    )
  }

  return (
    <Alert severity="warning">
      Tài khoản chưa được gán dashboard phù hợp. Vui lòng liên hệ quản trị viên.
    </Alert>
  )
}

export default DashboardPage
