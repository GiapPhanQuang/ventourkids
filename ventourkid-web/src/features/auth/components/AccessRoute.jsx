import Forbidden403Page from '../../../shared/components/Forbidden403Page'
import { useAuthStore } from '../store/authStore'
import { canAccess } from '../accessControl'

function AccessRoute({ children, roles, permissions }) {
  const user = useAuthStore((state) => state.user)

  if (!canAccess(user, { roles, permissions })) {
    return <Forbidden403Page requiredRoles={roles} requiredPermissions={permissions} />
  }

  return children
}

export default AccessRoute
