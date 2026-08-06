import { defineConfig } from 'vite'
import react, { reactCompilerPreset } from '@vitejs/plugin-react'
import babel from '@rolldown/plugin-babel'
import tailwindcss from '@tailwindcss/vite'

// https://vite.dev/config/
export default defineConfig({
  // Only the browser-specific Map4D key may be exposed to the client bundle.
  envPrefix: ['VITE_', 'GOOGLE_CLIENT_ID', 'MAP4D_WEB_API_KEY'],
  envDir: '../../',
  test: {
    environment: 'jsdom',
    globals: true,
    setupFiles: './src/test/setup.js',
    css: false,
    server: {
      deps: {
        inline: ['@mui/material', 'react-transition-group'],
      },
    },
  },
  server: {
    headers: {
      'Cross-Origin-Opener-Policy': 'same-origin-allow-popups',
    },
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
        // Keep SSE streams open; default proxy timeouts can cut AI replies mid-token.
        timeout: 0,
        proxyTimeout: 0,
      },
    },
  },
  plugins: [
    tailwindcss(),
    react(),
    babel({ presets: [reactCompilerPreset()] })
  ],
})
