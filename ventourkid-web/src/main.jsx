import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import './index.css'
import App from './app/App.jsx'
import { AppProviders } from './app/providers.jsx'
import AppErrorBoundary from './shared/components/AppErrorBoundary.jsx'
import { installChunkReloadHandlers } from './shared/utils/lazyWithChunkReload'

installChunkReloadHandlers()

createRoot(document.getElementById('root')).render(
  <StrictMode>
    <AppErrorBoundary>
      <AppProviders>
        <App />
      </AppProviders>
    </AppErrorBoundary>
  </StrictMode>,
)
