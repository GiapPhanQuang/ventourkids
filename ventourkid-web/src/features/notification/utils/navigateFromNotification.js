/**
 * Navigate from an in-app notification so the target page can refetch even when
 * the user is already on the same URL (React Router otherwise no-ops).
 */
export function navigateFromNotification(navigate, actionPath) {
  if (!actionPath) {
    navigate('/notifications')
    return
  }
  navigate(actionPath, {
    state: { notificationNavAt: Date.now() },
  })
}
