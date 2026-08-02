import { createTheme } from '@mui/material/styles'

export const theme = createTheme({
  palette: {
    mode: 'light',
    primary: {
      main: '#2B6CB0',
      dark: '#0D1B2A',
      light: '#90CDF4',
    },
    secondary: {
      main: '#319795',
    },
    success: { main: '#38A169' },
    warning: { main: '#ED8936' },
    error: { main: '#E53E3E' },
    info: { main: '#4299E1' },
    background: {
      default: '#F7FAFC',
      paper: '#FFFFFF',
    },
    text: {
      primary: '#1A202C',
      secondary: '#4A5568',
    },
    divider: '#E2E8F0',
  },
  shape: {
    borderRadius: 8,
  },
  typography: {
    // Keep htmlFontSize at 16 so rem values scale with the bumped html font-size in index.css.
    htmlFontSize: 16,
    fontSize: 15,
    fontFamily:
      'Roboto, ui-sans-serif, system-ui, -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif',
    h1: { fontSize: '2.5rem', fontWeight: 700, letterSpacing: 0, lineHeight: 1.25 },
    h2: { fontSize: '2rem', fontWeight: 700, letterSpacing: 0, lineHeight: 1.3 },
    h3: { fontSize: '1.75rem', fontWeight: 700, letterSpacing: 0, lineHeight: 1.35 },
    h4: { fontSize: '1.5rem', fontWeight: 700, letterSpacing: 0, lineHeight: 1.35 },
    h5: { fontSize: '1.25rem', fontWeight: 700, letterSpacing: 0, lineHeight: 1.4 },
    h6: { fontSize: '1.125rem', fontWeight: 700, letterSpacing: 0, lineHeight: 1.4 },
    subtitle1: { fontSize: '1.0625rem', lineHeight: 1.5 },
    subtitle2: { fontSize: '0.9375rem', fontWeight: 600, lineHeight: 1.5 },
    body1: { fontSize: '1rem', lineHeight: 1.6 },
    body2: { fontSize: '0.9375rem', lineHeight: 1.55 },
    button: {
      fontSize: '0.9375rem',
      fontWeight: 700,
      textTransform: 'none',
    },
    caption: { fontSize: '0.8125rem', lineHeight: 1.45 },
    overline: { fontSize: '0.75rem', letterSpacing: '0.06em', lineHeight: 1.5 },
  },
  components: {
    MuiButton: {
      styleOverrides: {
        root: {
          boxShadow: 'none',
          fontSize: '0.9375rem',
        },
      },
    },
    MuiInputBase: {
      styleOverrides: {
        root: {
          fontSize: '1rem',
        },
      },
    },
    MuiInputLabel: {
      styleOverrides: {
        root: {
          fontSize: '1rem',
        },
      },
    },
    MuiFormHelperText: {
      styleOverrides: {
        root: {
          fontSize: '0.8125rem',
        },
      },
    },
    MuiTableCell: {
      styleOverrides: {
        root: {
          fontSize: '0.9375rem',
        },
        head: {
          fontSize: '0.875rem',
          fontWeight: 700,
        },
      },
    },
    MuiChip: {
      styleOverrides: {
        root: {
          fontSize: '0.8125rem',
        },
      },
    },
    MuiListItemText: {
      styleOverrides: {
        primary: {
          fontSize: '0.9375rem',
          fontWeight: 600,
        },
        secondary: {
          fontSize: '0.8125rem',
        },
      },
    },
    MuiPaper: {
      styleOverrides: {
        root: {
          backgroundImage: 'none',
        },
      },
    },
  },
})
