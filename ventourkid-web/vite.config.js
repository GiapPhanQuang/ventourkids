import process from 'node:process'
import { defineConfig } from 'vite'
import react, { reactCompilerPreset } from '@vitejs/plugin-react'
import babel from '@rolldown/plugin-babel'
import tailwindcss from '@tailwindcss/vite'

const API_PROXY_TARGETS = (process.env.API_PROXY_TARGETS || 'http://localhost:8080,http://localhost:18080')
  .split(',')
  .map((target) => target.trim())
  .filter(Boolean)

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
        target: API_PROXY_TARGETS[0],
        changeOrigin: true,
        // Keep SSE streams open; default proxy timeouts can cut AI replies mid-token.
        timeout: 0,
        proxyTimeout: 0,
        configure: (proxy) => {
          proxy.on('error', (error, req, res) => {
            void error
            const currentTarget = req.__apiProxyTargetIndex || 0
            const nextTarget = API_PROXY_TARGETS[currentTarget + 1]
            if (!nextTarget || res.headersSent) return

            req.__apiProxyTargetIndex = currentTarget + 1
            proxy.web(req, res, {
              target: nextTarget,
              changeOrigin: true,
            })
          })
          proxy.on('proxyRes', (proxyRes, _req, res) => {
            const contentType = String(proxyRes.headers['content-type'] || '')
            if (contentType.includes('text/event-stream')) {
              // Prevent proxy/browser buffering that truncates chatbot SSE mid-answer.
              proxyRes.headers['cache-control'] = 'no-cache, no-transform'
              proxyRes.headers['x-accel-buffering'] = 'no'
              res.setHeader('Cache-Control', 'no-cache, no-transform')
              res.setHeader('X-Accel-Buffering', 'no')
              delete proxyRes.headers['content-length']
              if (typeof res.flushHeaders === 'function') res.flushHeaders()
            }
          })
        },
      },
    },
  },
  plugins: [
    tailwindcss(),
    react(),
    babel({ presets: [reactCompilerPreset()] })
  ],
})
