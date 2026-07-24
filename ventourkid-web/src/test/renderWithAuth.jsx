import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { render } from '@testing-library/react'

import { useAuthStore } from '../features/auth/store/authStore'

export function makeAuthUser(overrides = {}) {
  return {
    id: '00000000-0000-4000-8000-000000000001',
    role: 'TOUR_MANAGER',
    permissions: [],
    ...overrides,
  }
}

export function renderWithAuth(ui, { user, route = '/', path = route } = {}) {
  useAuthStore.setState({
    user: user ?? makeAuthUser(),
    isAuthenticated: Boolean(user),
    isInitialized: true,
  })

  return render(
    <MemoryRouter initialEntries={[route]}>
      <Routes>
        <Route path={path} element={ui} />
      </Routes>
    </MemoryRouter>,
  )
}
