import { createBrowserRouter, Navigate } from 'react-router-dom'

import DashboardLayout from './layouts/DashboardLayout'
import ProtectedRoute from '../features/auth/components/ProtectedRoute'
import LoginPage from '../features/auth/pages/LoginPage'
import DashboardPage from '../features/dashboard/pages/DashboardPage'
import LandingPage from '../features/marketing/pages/LandingPage'
import NotificationsPage from '../features/notification/pages/NotificationsPage'
import ProfilePage from '../features/profile/pages/ProfilePage'
import ToursPage from '../features/tour/pages/ToursPage'
import TrackingPage from '../features/tracking/pages/TrackingPage'

export const router = createBrowserRouter([
  {
    path: '/',
    element: <LandingPage />,
  },
  {
    path: '/login',
    element: <LoginPage />,
  },
  {
    element: <ProtectedRoute />,
    children: [
      {
        element: <DashboardLayout />,
        children: [
          { path: '/dashboard', element: <DashboardPage /> },
          { path: '/tours', element: <ToursPage /> },
          { path: '/tracking', element: <TrackingPage /> },
          { path: '/notifications', element: <NotificationsPage /> },
          { path: '/profile', element: <ProfilePage /> },
        ],
      },
    ],
  },
  {
    path: '*',
    element: <Navigate to="/dashboard" replace />,
  },
])
