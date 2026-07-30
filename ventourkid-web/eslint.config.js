import js from '@eslint/js'
import globals from 'globals'
import reactHooks from 'eslint-plugin-react-hooks'
import reactRefresh from 'eslint-plugin-react-refresh'
import { defineConfig, globalIgnores } from 'eslint/config'

export default defineConfig([
  // Build outputs (incl. tracked dist-* artifacts) OOM eslint on small CI runners.
  globalIgnores(['dist', 'dist-*', 'dist-ssr', 'coverage', '.npm', 'node_modules']),
  {
    files: ['src/**/*.{js,jsx}', '*.{js,jsx}'],
    extends: [
      js.configs.recommended,
      reactHooks.configs.flat.recommended,
      reactRefresh.configs.vite,
    ],
    languageOptions: {
      globals: globals.browser,
      parserOptions: { ecmaFeatures: { jsx: true } },
    },
    rules: {
      // Data-fetch / form-reset in useEffect is common in this app; the rule
      // flags legitimate patterns that would need a large refactor to satisfy.
      'react-hooks/set-state-in-effect': 'off',
    },
  },
])
