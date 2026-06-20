import { Navigate } from 'react-router-dom'

import { useAuthStore } from '../store/authStore'
import { canAccess } from '../accessControl'

function AccessRoute({ children, roles, permissions }) {
  const user = useAuthStore((state) => state.user)

  if (!canAccess(user, { roles, permissions })) {
    return <Navigate to="/dashboard" replace />
  }

  return children
}

export default AccessRoute
