import { Navigate, Outlet, useLocation } from 'react-router-dom'

import { getDisplayName, getUserRole, isMobileOnlyRole } from '../accessControl'
import { useAuthStore } from '../store/authStore'

function ProtectedRoute() {
  const isAuthenticated = useAuthStore((state) => state.isAuthenticated)
  const user = useAuthStore((state) => state.user)
  const location = useLocation()

  if (!isAuthenticated || !user) {
    return <Navigate to="/login" replace state={{ from: location }} />
  }

  const role = getUserRole(user)
  if (isMobileOnlyRole(role)) {
    return (
      <Navigate
        to="/mobile-app"
        replace
        state={{
          displayName: getDisplayName(user),
          role,
          fromLogin: true,
        }}
      />
    )
  }

  return <Outlet />
}

export default ProtectedRoute
