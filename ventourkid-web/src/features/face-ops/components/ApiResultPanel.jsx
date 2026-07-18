import ContentCopyOutlinedIcon from '@mui/icons-material/ContentCopyOutlined'
import ErrorOutlineOutlinedIcon from '@mui/icons-material/ErrorOutlineOutlined'
import { Alert, Box, Button, Paper, Stack, Typography } from '@mui/material'

import { prettyJson } from '../utils/json'

function ApiResultPanel({ title = 'API response', result, error }) {
  const text = error ? prettyJson(error) : prettyJson(result)

  const copy = async () => {
    if (text) await navigator.clipboard.writeText(text)
  }

  return (
    <Paper
      variant="outlined"
      sx={{
        bgcolor: '#0F172A',
        borderColor: 'rgba(148,163,184,.24)',
        borderRadius: 1,
        color: '#E5E7EB',
        overflow: 'hidden',
      }}
    >
      <Stack
        alignItems="center"
        direction="row"
        justifyContent="space-between"
        sx={{ borderBottom: '1px solid rgba(148,163,184,.18)', px: 2, py: 1.25 }}
      >
        <Typography fontWeight={700} variant="subtitle2">{title}</Typography>
        <Button
          color="inherit"
          disabled={!text}
          onClick={copy}
          size="small"
          startIcon={<ContentCopyOutlinedIcon fontSize="small" />}
          variant="text"
        >
          Copy
        </Button>
      </Stack>
      {error ? (
        <Alert
          icon={<ErrorOutlineOutlinedIcon fontSize="inherit" />}
          severity="error"
          sx={{ borderRadius: 0 }}
        >
          Request failed
        </Alert>
      ) : null}
      <Box
        component="pre"
        sx={{
          fontFamily: 'ui-monospace, SFMono-Regular, Menlo, Consolas, monospace',
          fontSize: 12,
          lineHeight: 1.6,
          m: 0,
          maxHeight: 560,
          minHeight: 220,
          overflow: 'auto',
          p: 2,
          whiteSpace: 'pre-wrap',
          wordBreak: 'break-word',
        }}
      >
        {text || 'No response yet'}
      </Box>
    </Paper>
  )
}

export default ApiResultPanel
